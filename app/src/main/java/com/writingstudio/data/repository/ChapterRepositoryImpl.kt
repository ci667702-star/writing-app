package com.writingstudio.data.repository

import androidx.room.withTransaction
import com.writingstudio.core.common.newId
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.database.ChapterEntity
import com.writingstudio.data.local.toDomain
import com.writingstudio.domain.model.Chapter
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.domain.model.RecentChapter
import com.writingstudio.domain.model.SearchHit
import com.writingstudio.domain.repository.ChapterRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChapterRepositoryImpl(
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ChapterRepository {

    private val chapterDao = db.chapterDao()
    private val bookDao = db.bookDao()

    override fun observeChapters(bookId: String): Flow<List<ChapterMeta>> =
        chapterDao.observeMetas(bookId).map { rows -> rows.map { it.toDomain() } }

    override fun observeChapterMeta(id: String): Flow<ChapterMeta?> =
        chapterDao.observeMeta(id).map { it?.toDomain() }

    override suspend fun getChapter(id: String): Chapter? = chapterDao.get(id)?.toDomain()

    override suspend fun getChapterMetas(bookId: String): List<ChapterMeta> =
        chapterDao.getMetas(bookId).map { it.toDomain() }

    override suspend fun getChapters(bookId: String): List<Chapter> =
        chapterDao.getForBook(bookId).map { it.toDomain() }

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
        return chapterDao.search(q, limit).map {
            SearchHit(it.chapterId, it.bookId, it.bookTitle, it.chapterTitle, it.snippet)
        }
    }

    override fun observeRecent(chapterId: String): Flow<RecentChapter?> =
        chapterDao.observeRecent(chapterId).map { row ->
            row?.let { RecentChapter(it.chapterId, it.chapterTitle, it.bookId, it.bookTitle) }
        }
}
