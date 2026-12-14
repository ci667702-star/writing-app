package com.writingstudio.data

import com.writingstudio.data.backup.BackupException
import com.writingstudio.data.backup.BackupManager
import com.writingstudio.data.backup.RestoreMode
import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {
    private val env = TestEnv()
    private val out = File(env.root, "out").apply { mkdirs() }

    @After
    fun tearDown() = env.close()

    private suspend fun seed(): Seeded {
        val bookId = env.books.createBook(BookDraft(title = "백업 작품", author = "작가", tags = listOf("태그")))
        val cover = env.createImageFile("cover.jpg", byteArrayOf(9, 9, 9))
        env.books.setCover(bookId, cover)
        env.images.register(bookId, null, cover)
        val c1 = env.chapters.createChapter(bookId, "1화")
        val c2 = env.chapters.createChapter(bookId, "2화")
        val img = env.createImageFile("inline.jpg", byteArrayOf(4, 5, 6, 7))
        env.images.register(bookId, c1, img)
        env.saveContent(c1, "# 시작\n\n\"대사\"\n줄바꿈 유지\n\n![그림]($img)")
        env.saveContent(c2, "둘째 화 **본문**")
        env.settings.update { it.copy(themeMode = ThemeMode.DARK, defaultAuthor = "작가") }
        return Seeded(bookId, c1, c2, img, cover)
    }

    private data class Seeded(val bookId: String, val c1: String, val c2: String, val img: String, val cover: String)

    @Test
    fun `backup contains manifest, library, chapters, images and settings`() = runBlocking {
        val s = seed()
        val file = File(out, "b.zip")
        val manifest = env.backup.writeBackup(file)

        assertEquals(1, manifest.bookCount)
        assertEquals(2, manifest.chapterCount)
        assertEquals(2, manifest.imageCount)
        ZipFile(file).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertTrue(BackupManager.MANIFEST in names)
            assertTrue(BackupManager.LIBRARY in names)
            assertTrue(BackupManager.SETTINGS in names)
            assertTrue(BackupManager.contentPath(s.bookId, s.c1) in names)
            assertTrue(s.img in names)
            assertTrue(s.cover in names)
        }
        val preview = env.backup.inspect(file)
        assertEquals(listOf("백업 작품"), preview.bookTitles)
        assertEquals(0, preview.missingImages)
    }

    @Test
    fun `overwrite restore brings back exactly the backed up data`() = runBlocking {
        val s = seed()
        val file = File(out, "b.zip")
        env.backup.writeBackup(file)
        val originalBody = env.chapters.getChapter(s.c1)!!.markdownContent

        // 백업 이후 데이터가 바뀜: 작품 삭제 + 새 작품 + 설정 변경
        env.deleteBook(s.bookId)
        assertFalse(env.fileExists(s.img))
        val other = env.books.createBook(BookDraft(title = "나중 작품"))
        env.settings.update { it.copy(themeMode = ThemeMode.LIGHT) }

        val result = env.backup.restore(file, RestoreMode.OVERWRITE)

        assertEquals(1, result.bookCount)
        assertNull(env.books.getBook(other))
        val book = env.books.getBook(s.bookId)!!
        assertEquals("백업 작품", book.title)
        assertEquals(listOf("태그"), book.tags)
        assertEquals(s.cover, book.coverImagePath)
        assertEquals(originalBody, env.chapters.getChapter(s.c1)!!.markdownContent)
        assertEquals(listOf(s.c1, s.c2), env.chapters.getChapterMetas(s.bookId).map { it.id })
        assertTrue(env.fileExists(s.img))
        assertEquals(listOf<Byte>(4, 5, 6, 7), env.storage.resolve(s.img)!!.readBytes().toList())
        assertEquals(ThemeMode.DARK, env.settings.current().themeMode)
        // 복원 직전 상태가 안전 백업으로 남는다
        assertEquals(1, env.backup.listSafetyBackups().size)
    }

    @Test
    fun `merge restore keeps books that are not in the backup`() = runBlocking {
        val s = seed()
        val file = File(out, "b.zip")
        env.backup.writeBackup(file)
        env.saveContent(s.c2, "백업 뒤에 고친 본문")
        val other = env.books.createBook(BookDraft(title = "다른 작품"))
        env.settings.update { it.copy(themeMode = ThemeMode.LIGHT) }

        env.backup.restore(file, RestoreMode.MERGE)

        assertEquals("다른 작품", env.books.getBook(other)!!.title)
        assertEquals("둘째 화 **본문**", env.chapters.getChapter(s.c2)!!.markdownContent)
        assertEquals(ThemeMode.LIGHT, env.settings.current().themeMode) // 합치기는 설정을 바꾸지 않음
    }

    @Test
    fun `restoring the same backup twice is stable`() = runBlocking {
        seed()
        val file = File(out, "b.zip")
        env.backup.writeBackup(file)
        env.backup.restore(file, RestoreMode.OVERWRITE)
        env.backup.restore(file, RestoreMode.OVERWRITE)
        assertEquals(1, env.books.getAllBooks().size)
        assertEquals(2, env.chapters.getChapters(env.books.getAllBooks().single().id).size)
    }

    @Test
    fun `safety backups are limited`() = runBlocking {
        seed()
        repeat(5) {
            env.now += 1_000
            env.backup.createSafetyBackup("reset")
        }
        assertEquals(BackupManager.KEEP_SAFETY, env.backup.listSafetyBackups().size)
    }

    @Test
    fun `restore from a safety backup works even when it gets pruned`() = runBlocking {
        val s = seed()
        repeat(BackupManager.KEEP_SAFETY) {
            env.now += 1_000
            env.backup.createSafetyBackup("reset")
        }
        val oldest = env.backup.listSafetyBackups().last()
        env.deleteBook(s.bookId)
        env.now += 1_000
        // 복원하면서 새 안전 백업이 생기고 가장 오래된 것(복원 대상)은 지워진다
        env.backup.restore(oldest.file, RestoreMode.OVERWRITE)
        assertEquals("백업 작품", env.books.getBook(s.bookId)!!.title)
    }

    @Test
    fun `rejects files that are not backups`() = runBlocking {
        val notZip = File(out, "x.zip").apply { writeText("hello") }
        expectBackupError { env.backup.inspect(notZip) }

        val noManifest = zipOf(File(out, "n.zip"), "readme.txt" to "hi")
        expectBackupError { env.backup.inspect(noManifest) }

        val wrongFormat = zipOf(File(out, "w.zip"), BackupManager.MANIFEST to """{"format":"Other","appVersion":"1","appVersionCode":1,"createdAt":0,"bookCount":0,"chapterCount":0,"imageCount":0,"dataVersion":1}""")
        expectBackupError { env.backup.inspect(wrongFormat) }
    }

    @Test
    fun `rejects backups from a newer app`() = runBlocking {
        val newer = zipOf(
            File(out, "new.zip"),
            BackupManager.MANIFEST to """{"format":"PersonalWritingStudioBackup","backupVersion":1,"appVersion":"9.0","appVersionCode":90,"createdAt":0,"bookCount":0,"chapterCount":0,"imageCount":0,"dataVersion":99}""",
            BackupManager.LIBRARY to "{}",
        )
        expectBackupError { env.backup.inspect(newer) }
    }

    @Test
    fun `rejects path traversal entries and leaves data untouched`() = runBlocking {
        val s = seed()
        val evil = zipOf(
            File(out, "evil.zip"),
            BackupManager.MANIFEST to """{"format":"PersonalWritingStudioBackup","backupVersion":1,"appVersion":"1","appVersionCode":1,"createdAt":0,"bookCount":0,"chapterCount":0,"imageCount":0,"dataVersion":1}""",
            BackupManager.LIBRARY to "{}",
            "../../evil.txt" to "x",
        )
        expectBackupError { env.backup.restore(evil, RestoreMode.OVERWRITE) }
        assertEquals("백업 작품", env.books.getBook(s.bookId)!!.title)
        assertFalse(File(env.root.parentFile, "evil.txt").exists())
    }

    @Test
    fun `missing chapter body is rejected before anything changes`() = runBlocking {
        val s = seed()
        val broken = zipOf(
            File(out, "broken.zip"),
            BackupManager.MANIFEST to """{"format":"PersonalWritingStudioBackup","backupVersion":1,"appVersion":"1","appVersionCode":1,"createdAt":0,"bookCount":1,"chapterCount":1,"imageCount":0,"dataVersion":1}""",
            BackupManager.LIBRARY to """{"books":[{"id":"b","title":"t","createdAt":0,"updatedAt":0}],"chapters":[{"id":"c","bookId":"b","title":"1","sortOrder":0,"createdAt":0,"updatedAt":0,"contentFile":"books/b/c.md"}]}""",
        )
        expectBackupError { env.backup.restore(broken, RestoreMode.OVERWRITE) }
        assertEquals(1, env.books.getAllBooks().size)
        assertEquals(s.bookId, env.books.getAllBooks().single().id)
        assertTrue(env.backup.listSafetyBackups().isEmpty())
    }

    private suspend fun expectBackupError(block: suspend () -> Unit) {
        try {
            block()
            fail("BackupException 이 나야 합니다")
        } catch (_: BackupException) {
        }
    }

    private fun zipOf(file: File, vararg entries: Pair<String, String>): File {
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }
}
