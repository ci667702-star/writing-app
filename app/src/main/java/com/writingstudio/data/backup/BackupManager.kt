package com.writingstudio.data.backup

import androidx.room.withTransaction
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.database.BookEntity
import com.writingstudio.core.database.ChapterEntity
import com.writingstudio.core.database.ImageEntity
import com.writingstudio.core.database.TagEntity
import com.writingstudio.core.datastore.SettingsRepositoryImpl
import com.writingstudio.core.markdown.ImageReferences
import com.writingstudio.core.storage.ImageStorage
import com.writingstudio.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * 전체 데이터 백업(ZIP)과 복원.
 *
 * 복원 순서 (중간에 실패해도 기존 데이터가 망가지지 않도록):
 * 1. ZIP 검증 (형식, 버전, 파일 존재, 경로 안전성)
 * 2. 현재 상태를 안전 백업으로 저장 (실패하면 중단)
 * 3. 이미지를 임시 폴더에 풀고, 본문을 메모리로 읽는다
 * 4. 이미지를 앱 저장소로 옮긴다 (새 파일 추가만 하므로 기존 데이터에 영향 없음)
 * 5. DB 를 하나의 트랜잭션으로 교체한다 (실패하면 자동 롤백)
 * 6. 설정 복원, 임시 폴더 정리
 */
class BackupManager(
    private val db: AppDatabase,
    private val imageStorage: ImageStorage,
    private val settingsRepository: SettingsRepository,
    workDir: File,
    private val appVersionName: String,
    private val appVersionCode: Int,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val safetyDir = File(workDir, SAFETY_DIR)
    private val stagingRoot = File(workDir, STAGING_DIR)
    private val mutex = Mutex()

    /** 외부(SAF)에서 고른 파일을 복원 전에 복사해 둘 위치 */
    fun incomingFile(): File = File(stagingRoot, "incoming.zip").also { it.parentFile?.mkdirs() }

    // ------------------------------------------------------------------ 백업

    suspend fun writeBackup(target: File): BackupManifest = mutex.withLock { writeBackupLocked(target) }

    private suspend fun writeBackupLocked(target: File): BackupManifest = withContext(Dispatchers.IO) {
        // 일관된 스냅샷을 위해 한 트랜잭션 안에서 읽는다
        val snapshot = db.withTransaction {
            Snapshot(
                books = db.bookDao().getAll(),
                chapters = db.chapterDao().getAll(),
                tags = db.tagDao().getAll(),
                images = db.imageDao().getAll(),
            )
        }
        val settings = settingsRepository.current()

        val referenced = linkedSetOf<String>()
        snapshot.images.mapTo(referenced) { it.relativePath }
        snapshot.books.mapNotNullTo(referenced) { it.coverImagePath }
        snapshot.chapters.forEach { referenced += ImageReferences.extract(it.markdownContent) }
        val imageFiles = referenced
            .filter { ImageReferences.isSafeRelativePath(it) }
            .mapNotNull { path -> imageStorage.resolve(path)?.takeIf { it.isFile }?.let { path to it } }

        val manifest = BackupManifest(
            appVersion = appVersionName,
            appVersionCode = appVersionCode,
            createdAt = clock(),
            bookCount = snapshot.books.size,
            chapterCount = snapshot.chapters.size,
            imageCount = imageFiles.size,
            dataVersion = AppDatabase.SCHEMA_VERSION,
        )
        val library = LibraryJson(
            books = snapshot.books.map { it.toJson() },
            chapters = snapshot.chapters.map { it.toJson(contentPath(it.bookId, it.id)) },
            tags = snapshot.tags.map { TagJson(it.id, it.bookId, it.name) },
            images = snapshot.images.map { ImageJson(it.id, it.bookId, it.chapterId, it.relativePath, it.createdAt) },
        )

        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                ZipOutputStream(BufferedOutputStream(fos)).use { zip ->
                    zip.putText(MANIFEST, json.encodeToString(BackupManifest.serializer(), manifest))
                    zip.putText(LIBRARY, json.encodeToString(LibraryJson.serializer(), library))
                    for (chapter in snapshot.chapters) {
                        zip.putText(contentPath(chapter.bookId, chapter.id), chapter.markdownContent)
                    }
                    for ((path, file) in imageFiles) {
                        zip.putNextEntry(ZipEntry(path))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    zip.putText(SETTINGS, SettingsRepositoryImpl.encode(settings))
                    zip.finish()
                    zip.flush()
                    fos.fd.sync()
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) throw IOException("백업 파일 이름을 바꾸지 못했습니다")
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
        manifest
    }

    /** 복원·전체 삭제 직전의 상태를 앱 안에 보관한다. 최근 [KEEP_SAFETY]개만 남긴다. */
    suspend fun createSafetyBackup(reason: String): File = mutex.withLock { createSafetyBackupLocked(reason) }

    private suspend fun createSafetyBackupLocked(reason: String): File {
        val safeReason = reason.filter { it.isLetterOrDigit() }.ifEmpty { "manual" }
        val file = File(safetyDir, "safety_${clock()}_$safeReason.zip")
        writeBackupLocked(file)
        pruneSafetyBackups()
        return file
    }

    fun listSafetyBackups(): List<SafetyBackup> =
        safetyDir.listFiles { f -> f.isFile && f.name.startsWith("safety_") && f.name.endsWith(".zip") }
            .orEmpty()
            .mapNotNull { f ->
                val parts = f.nameWithoutExtension.split('_')
                val time = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                SafetyBackup(f, time, parts.getOrNull(2).orEmpty(), f.length())
            }
            .sortedByDescending { it.createdAt }

    private fun pruneSafetyBackups() {
        listSafetyBackups().drop(KEEP_SAFETY).forEach { it.file.delete() }
    }

    // ------------------------------------------------------------------ 검증

    /** ZIP 을 열어 형식과 내용을 검사한다. 문제가 있으면 [BackupException]. */
    suspend fun inspect(file: File): BackupPreview = withContext(Dispatchers.IO) {
        openZip(file).use { zip -> validate(zip, file).preview }
    }

    private class Validated(val preview: BackupPreview, val library: LibraryJson, val imagePaths: Set<String>)

    private fun validate(zip: ZipFile, file: File): Validated {
        val names = mutableSetOf<String>()
        for (entry in zip.entries()) {
            if (!isSafeEntryName(entry.name)) throw BackupException("안전하지 않은 경로가 들어 있는 파일이에요: ${entry.name}")
            names += entry.name
        }
        if (MANIFEST !in names) throw BackupException("Writing Studio 백업 파일이 아니에요 (manifest.json 없음)")

        val manifest = try {
            json.decodeFromString(BackupManifest.serializer(), zip.readText(MANIFEST, MAX_JSON_BYTES))
        } catch (e: SerializationException) {
            throw BackupException("백업 정보(manifest.json)를 읽을 수 없어요", e)
        } catch (e: IllegalArgumentException) {
            throw BackupException("백업 정보(manifest.json)를 읽을 수 없어요", e)
        }
        if (manifest.format != BackupManifest.FORMAT) throw BackupException("Writing Studio 백업 파일이 아니에요")
        if (manifest.backupVersion > BackupManifest.BACKUP_VERSION || manifest.dataVersion > AppDatabase.SCHEMA_VERSION) {
            throw BackupException("더 새로운 버전의 앱(${manifest.appVersion})에서 만든 백업이에요. 앱을 업데이트한 뒤 복원해 주세요.")
        }
        if (LIBRARY !in names) throw BackupException("작품 목록(database/library.json)이 없어요")

        val library = try {
            json.decodeFromString(LibraryJson.serializer(), zip.readText(LIBRARY, MAX_JSON_BYTES))
        } catch (e: SerializationException) {
            throw BackupException("작품 목록을 읽을 수 없어요. 파일이 손상되었을 수 있어요.", e)
        } catch (e: IllegalArgumentException) {
            throw BackupException("작품 목록을 읽을 수 없어요. 파일이 손상되었을 수 있어요.", e)
        }

        val bookIds = library.books.map { it.id }.toSet()
        if (bookIds.size != library.books.size) throw BackupException("작품 목록에 중복된 항목이 있어요")
        for (chapter in library.chapters) {
            if (chapter.bookId !in bookIds) continue
            if (!chapter.contentFile.startsWith("books/") || chapter.contentFile !in names) {
                throw BackupException("'${chapter.title}' 챕터 본문 파일이 백업에 없어요")
            }
        }

        // 복원할 이미지: 목록/표지/본문에서 참조하고 ZIP 안에 실제로 있는 것
        val wanted = linkedSetOf<String>()
        library.images.mapTo(wanted) { it.relativePath }
        library.books.mapNotNullTo(wanted) { it.coverImagePath }
        val safeWanted = wanted.filter { ImageReferences.isSafeRelativePath(it) }.toSet()
        val present = safeWanted.filter { it in names }.toSet()
        val missing = library.images.count { it.relativePath !in present }
        // 본문에서만 참조하는 이미지도 함께 가져온다 (목록에서 빠진 경우 대비)
        val contentImages = names.filter { it.startsWith("${ImageReferences.DIRECTORY}/") && ImageReferences.isSafeRelativePath(it) }

        val preview = BackupPreview(
            file = file,
            manifest = manifest,
            bookTitles = library.books.sortedBy { it.sortOrder }.map { it.title },
            missingImages = missing,
        )
        return Validated(preview, library, present + contentImages)
    }

    // ------------------------------------------------------------------ 복원

    suspend fun restore(source: File, mode: RestoreMode): RestoreResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            stagingRoot.mkdirs()
            // 안전 백업 정리 때 원본이 지워지지 않도록 안전 백업 폴더의 파일은 먼저 복사해 둔다
            val file = if (source.parentFile?.canonicalPath == safetyDir.canonicalPath) {
                File(stagingRoot, "source.zip").also { source.copyTo(it, overwrite = true) }
            } else {
                source
            }
            try {
                restoreLocked(file, mode)
            } finally {
                File(stagingRoot, "images").deleteRecursively()
                File(stagingRoot, "source.zip").delete()
            }
        }
    }

    private suspend fun restoreLocked(file: File, mode: RestoreMode): RestoreResult {
        openZip(file).use { zip ->
            val validated = validate(zip, file)
            val library = validated.library

            createSafetyBackupLocked(if (mode == RestoreMode.OVERWRITE) "restore" else "merge")

            // 본문 읽기
            val bookIds = library.books.map { it.id }.toSet()
            var skipped = 0
            val chapters = library.chapters.mapNotNull { c ->
                if (c.bookId !in bookIds) {
                    skipped++
                    return@mapNotNull null
                }
                val content = zip.readText(c.contentFile, MAX_CHAPTER_BYTES)
                ChapterEntity(c.id, c.bookId, c.title, content, c.sortOrder, c.wordCount, c.createdAt, c.updatedAt, c.deletedAt)
            }
            val chapterIds = chapters.map { it.id }.toSet()

            // 이미지를 임시 폴더에 푼 다음 저장소로 옮긴다
            val stagedImages = File(stagingRoot, "images").apply { deleteRecursively(); mkdirs() }
            for (path in validated.imagePaths) {
                val entry = zip.getEntry(path) ?: continue
                val target = File(stagedImages, path.substringAfter('/'))
                zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
            val imagesDir = imageStorage.imagesDir
            stagedImages.listFiles().orEmpty().forEach { staged ->
                val dest = File(imagesDir, staged.name)
                if (!staged.renameTo(dest)) {
                    staged.copyTo(dest, overwrite = true)
                    staged.delete()
                }
            }

            val books = library.books.map { it.toEntity() }
            val tags = library.tags.filter { it.bookId in bookIds }.map { TagEntity(it.id, it.bookId, it.name) }
            val images = library.images
                .filter { it.bookId in bookIds && it.relativePath in validated.imagePaths }
                .map { ImageEntity(it.id, it.bookId, it.chapterId?.takeIf { id -> id in chapterIds }, it.relativePath, it.createdAt) }
            skipped += library.tags.size - tags.size + library.images.size - images.size

            // DB 교체: 하나의 트랜잭션 → 실패하면 전부 롤백
            db.withTransaction {
                when (mode) {
                    RestoreMode.OVERWRITE -> db.bookDao().deleteAll()
                    RestoreMode.MERGE -> books.forEach { db.bookDao().delete(it.id) }
                }
                db.bookDao().insertAll(books)
                db.chapterDao().insertAll(chapters)
                db.tagDao().insertAll(tags)
                db.imageDao().upsertAll(images)
            }

            if (mode == RestoreMode.OVERWRITE && zip.getEntry(SETTINGS) != null) {
                runCatching {
                    val restored = SettingsRepositoryImpl.decode(zip.readText(SETTINGS, MAX_JSON_BYTES))
                    val current = settingsRepository.current()
                    settingsRepository.replace(restored.copy(lastBackupAt = current.lastBackupAt, helpSeen = true))
                }
            }
            return RestoreResult(books.size, chapters.size, validated.imagePaths.size, skipped)
        }
    }

    /** 앱 시작 시: 중단된 복원/백업의 흔적을 지운다. */
    fun cleanupLeftovers() {
        stagingRoot.deleteRecursively()
        safetyDir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
    }

    // ------------------------------------------------------------------ 도우미

    private class Snapshot(
        val books: List<BookEntity>,
        val chapters: List<ChapterEntity>,
        val tags: List<TagEntity>,
        val images: List<ImageEntity>,
    )

    private fun openZip(file: File): ZipFile = try {
        ZipFile(file)
    } catch (e: ZipException) {
        throw BackupException("ZIP 파일을 열 수 없어요. 손상되었거나 백업 파일이 아니에요.", e)
    } catch (e: IOException) {
        throw BackupException("파일을 읽을 수 없어요", e)
    }

    private fun ZipOutputStream.putText(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun ZipFile.readText(name: String, maxBytes: Long): String {
        val entry = getEntry(name) ?: throw BackupException("백업에 $name 파일이 없어요")
        getInputStream(entry).use { input ->
            val bytes = input.readNBytesCompat(maxBytes)
            return bytes.toString(Charsets.UTF_8)
        }
    }

    private fun java.io.InputStream.readNBytesCompat(maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw BackupException("백업 안의 파일이 너무 커요")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun BookEntity.toJson() = BookJson(
        id, title, author, description, authorNote, coverImagePath, genre, status, createdAt, updatedAt, sortOrder, deletedAt,
    )

    private fun BookJson.toEntity() = BookEntity(
        id = id,
        title = title,
        author = author,
        description = description,
        authorNote = authorNote,
        coverImagePath = coverImagePath?.takeIf { ImageReferences.isSafeRelativePath(it) },
        genre = genre,
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
        sortOrder = sortOrder,
        deletedAt = deletedAt,
    )

    private fun ChapterEntity.toJson(contentFile: String) = ChapterJson(
        id, bookId, title, sortOrder, wordCount, createdAt, updatedAt, contentFile, deletedAt,
    )

    companion object {
        const val MANIFEST = "manifest.json"
        const val LIBRARY = "database/library.json"
        const val SETTINGS = "settings/settings.json"
        const val SAFETY_DIR = "safety_backups"
        const val STAGING_DIR = "restore_staging"
        const val KEEP_SAFETY = 3
        private const val MAX_JSON_BYTES = 64L * 1024 * 1024
        private const val MAX_CHAPTER_BYTES = 64L * 1024 * 1024

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun contentPath(bookId: String, chapterId: String) = "books/$bookId/$chapterId.md"

        fun defaultFileName(time: Long): String = "WritingStudio_Backup_${Formatters.fileStamp(time)}.zip"

        /** ZIP 경로 조작(../, 절대 경로) 방지 */
        fun isSafeEntryName(name: String): Boolean =
            name.isNotEmpty() &&
                name.length < 512 &&
                !name.startsWith("/") &&
                !name.contains('\\') &&
                !name.contains(':') &&
                name.split('/').none { it == ".." || it == "." }
    }
}
