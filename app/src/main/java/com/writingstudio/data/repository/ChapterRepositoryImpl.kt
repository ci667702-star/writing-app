package com.writingstudio.data.repository

import androidx.room.withTransaction
import com.writingstudio.core.common.newId
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.database.ChapterEntity
import com.writingstudio.core.database.ChapterVersionEntity
import com.writingstudio.data.local.toDomain
import com.writingstudio.domain.model.Chapter
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.domain.model.ChapterVersion
import com.writingstudio.domain.model.ChapterVersionMeta
import com.writingstudio.domain.model.RecentChapter
import com.writingstudio.domain.model.SearchHit
import com.writingstudio.domain.model.TrashedChapter
import com.writingstudio.domain.model.VersionReason
import com.writingstudio.domain.repository.ChapterRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChapterRepositoryImpl(
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ChapterRepository {

    private val chapterDao = db.chapterDao()
    private val bookDao = db.bookDao()
    private val versionDao = db.versionDao()

    override fun observeChapters(bookId: String): Flow<List<ChapterMeta>> =
        chapterDao.observeMetas(bookId).map { rows -> rows.map { it.toDomain() } }

    override fun observeChapterMeta(id: String): Flow<ChapterMeta?> =
        chapterDao.observeMeta(id).map { it?.toDomain() }

    override suspend fun getChapter(id: String): Chapter? = chapterDao.get(id)?.toDomain()

    override suspend fun getChapterMetas(bookId: String): List<ChapterMeta> =
        chapterDao.getMetas(bookId).map { it.toDomain() }

    override suspend fun getChapters(bookId: String, includeTrashed: Boolean): List<Chapter> =
        (if (includeTrashed) chapterDao.getForBook(bookId) else chapterDao.getActiveForBook(bookId)).map { it.toDomain() }

    override suspend fun createChapter(bookId: String, title: String): String {
        val id = newId()
        val now = clock()
        db.withTransaction {
            chapterDao.insert(
                ChapterEntity(
                    id = id,
                    bookId = bookId,
                    title = title.trim(),
                    markdownContent = "",
                    sortOrder = chapterDao.maxSortOrder(bookId) + 1,
                    wordCount = 0,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            bookDao.touch(bookId, now)
        }
        return id
    }

    override suspend fun renameChapter(id: String, title: String) {
        val now = clock()
        db.withTransaction {
            val chapter = chapterDao.get(id) ?: return@withTransaction
            chapterDao.rename(id, title.trim(), now)
            bookDao.touch(chapter.bookId, now)
        }
    }

    override suspend fun saveContent(id: String, markdown: String, wordCount: Int): Boolean {
        val now = clock()
        return db.withTransaction {
            val chapter = chapterDao.get(id) ?: return@withTransaction false
            val updated = chapterDao.updateContent(id, markdown, wordCount, now) > 0
            if (updated) bookDao.touch(chapter.bookId, now)
            updated
        }
    }

    override suspend fun reorderChapters(bookId: String, orderedIds: List<String>) {
        db.withTransaction {
            orderedIds.forEachIndexed { index, chapterId -> chapterDao.updateSortOrder(chapterId, index) }
            bookDao.touch(bookId, clock())
        }
    }

    override suspend fun deleteChapterRecord(id: String) {
        db.withTransaction {
            val chapter = chapterDao.get(id) ?: return@withTransaction
            chapterDao.delete(id)
            bookDao.touch(chapter.bookId, clock())
        }
    }

    override suspend fun search(query: String, limit: Int): List<SearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val hasLatin = q.any { it in 'a'..'z' || it in 'A'..'Z' }
        val rows = if (hasLatin) chapterDao.searchIgnoreCase(q, limit) else chapterDao.searchExact(q, limit)
        return rows.map {
            SearchHit(it.chapterId, it.bookId, it.bookTitle, it.chapterTitle, it.snippet)
        }
    }

    override fun observeRecent(chapterId: String): Flow<RecentChapter?> =
        chapterDao.observeRecent(chapterId).map { row ->
            row?.let { RecentChapter(it.chapterId, it.chapterTitle, it.bookId, it.bookTitle) }
        }

    // ---- 휴지통 ----

    override suspend fun moveToTrash(id: String) {
        val now = clock()
        db.withTransaction {
            val chapter = chapterDao.get(id) ?: return@withTransaction
            chapterDao.setDeletedAt(id, now)
            bookDao.touch(chapter.bookId, now)
        }
    }

    override suspend fun restoreFromTrash(id: String) {
        val now = clock()
        db.withTransaction {
            val chapter = chapterDao.get(id) ?: return@withTransaction
            chapterDao.setDeletedAt(id, null)
            bookDao.touch(chapter.bookId, now)
        }
    }

    override fun observeTrash(): Flow<List<TrashedChapter>> =
        chapterDao.observeTrashed().map { rows ->
            rows.map { TrashedChapter(it.id, it.bookId, it.bookTitle, it.title, it.wordCount, it.deletedAt) }
        }

    override suspend fun trashedIds(before: Long?): List<String> = chapterDao.trashedIds(before)

    // ---- 버전 기록 ----

    override fun observeVersions(chapterId: String?): Flow<List<ChapterVersionMeta>> =
        (if (chapterId == null) versionDao.observeAll() else versionDao.observeForChapter(chapterId)).map { rows ->
            rows.map {
                ChapterVersionMeta(
                    id = it.id,
                    chapterId = it.chapterId,
                    bookId = it.bookId,
                    bookTitle = it.bookTitle,
                    chapterTitle = it.chapterTitle,
                    versionTitle = it.versionTitle,
                    wordCount = it.wordCount,
                    savedAt = it.savedAt,
                    createdAt = it.createdAt,
                    reason = VersionReason.fromStored(it.reason),
                )
            }
        }

    override suspend fun getVersion(id: String): ChapterVersion? = versionDao.get(id)?.toDomain()

    override suspend fun getVersions(chapterId: String): List<ChapterVersion> =
        versionDao.getForChapter(chapterId).map { it.toDomain() }

    override suspend fun addVersion(
        chapterId: String,
        title: String,
        markdown: String,
        wordCount: Int,
        savedAt: Long,
        reason: VersionReason,
    ): Boolean = db.withTransaction {
        if (chapterDao.get(chapterId) == null) return@withTransaction false
        if (versionDao.latest(chapterId)?.markdownContent == markdown) return@withTransaction false
        versionDao.insert(
            ChapterVersionEntity(
                id = newId(),
                chapterId = chapterId,
                title = title,
                markdownContent = markdown,
                wordCount = wordCount,
                savedAt = savedAt,
                createdAt = clock(),
                reason = reason.name,
            ),
        )
        versionDao.prune(chapterId, MAX_VERSIONS)
        true
    }

    private fun ChapterVersionEntity.toDomain() = ChapterVersion(
        id = id,
        chapterId = chapterId,
        title = title,
        markdownContent = markdownContent,
        wordCount = wordCount,
        savedAt = savedAt,
        createdAt = createdAt,
        reason = VersionReason.fromStored(reason),
    )

    companion object {
        /** 챕터마다 보관하는 이전 버전 수 */
        const val MAX_VERSIONS = 5
    }
}
