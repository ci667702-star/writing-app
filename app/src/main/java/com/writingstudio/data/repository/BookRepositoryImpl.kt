package com.writingstudio.data.repository

import androidx.room.withTransaction
import com.writingstudio.core.common.newId
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.database.BookEntity
import com.writingstudio.core.database.TagEntity
import com.writingstudio.data.local.normalizeTags
import com.writingstudio.data.local.toDomain
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.model.TrashedBook
import com.writingstudio.domain.repository.BookRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class BookRepositoryImpl(
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : BookRepository {

    private val bookDao = db.bookDao()
    private val tagDao = db.tagDao()

    override fun observeBookSummaries(): Flow<List<BookSummary>> =
        combine(bookDao.observeBooksWithStats(), tagDao.observeAll()) { books, tags ->
            val tagsByBook = tags.groupBy({ it.bookId }, { it.name })
            books.map { row ->
                BookSummary(
                    book = row.book.toDomain(tagsByBook[row.book.id].orEmpty()),
                    chapterCount = row.chapterCount,
                    totalWordCount = row.totalWordCount,
                )
            }
        }

    override fun observeBook(id: String): Flow<Book?> =
        combine(bookDao.observeBook(id), tagDao.observeAll()) { book, tags ->
            book?.toDomain(tags.filter { it.bookId == id }.map { it.name })
        }

    override suspend fun getBook(id: String): Book? {
        val entity = bookDao.getBook(id) ?: return null
        return entity.toDomain(tagDao.getForBook(id).map { it.name })
    }

    override suspend fun getAllBooks(): List<Book> {
        val tags = tagDao.getAll().groupBy({ it.bookId }, { it.name })
        return bookDao.getAll().map { it.toDomain(tags[it.id].orEmpty()) }
    }

    override suspend fun createBook(draft: BookDraft): String {
        val id = newId()
        val now = clock()
        db.withTransaction {
            bookDao.insert(
                BookEntity(
                    id = id,
                    title = draft.title.trim(),
                    author = draft.author.trim(),
                    description = draft.description,
                    authorNote = draft.authorNote,
                    coverImagePath = draft.coverImagePath,
                    genre = draft.genre?.trim()?.takeIf { it.isNotEmpty() },
                    status = draft.status.name,
                    createdAt = now,
                    updatedAt = now,
                    // 새 작품은 '직접 정렬'에서 맨 앞에 온다
                    sortOrder = bookDao.minSortOrder() - 1,
                ),
            )
            replaceTags(id, draft.tags)
        }
        return id
    }

    override suspend fun updateBook(id: String, draft: BookDraft) {
        db.withTransaction {
            val current = bookDao.getBook(id) ?: return@withTransaction
            bookDao.update(
                current.copy(
                    title = draft.title.trim(),
                    author = draft.author.trim(),
                    description = draft.description,
                    authorNote = draft.authorNote,
                    coverImagePath = draft.coverImagePath,
                    genre = draft.genre?.trim()?.takeIf { it.isNotEmpty() },
                    status = draft.status.name,
                    updatedAt = clock(),
                ),
            )
            replaceTags(id, draft.tags)
        }
    }

    private suspend fun replaceTags(bookId: String, tags: List<String>) {
        tagDao.deleteForBook(bookId)
        tagDao.insertAll(normalizeTags(tags).map { TagEntity(id = newId(), bookId = bookId, name = it) })
    }

    override suspend fun setCover(id: String, relativePath: String?) {
        bookDao.setCover(id, relativePath, clock())
    }

    override suspend fun reorderBooks(orderedIds: List<String>) {
        db.withTransaction {
            orderedIds.forEachIndexed { index, bookId -> bookDao.updateSortOrder(bookId, index) }
        }
    }

    override suspend fun deleteBookRecords(id: String) {
        bookDao.delete(id)
    }

    override suspend fun moveToTrash(id: String) {
        bookDao.setDeletedAt(id, clock())
    }

    override suspend fun restoreFromTrash(id: String) {
        bookDao.setDeletedAt(id, null)
    }

    override fun observeTrash(): Flow<List<TrashedBook>> =
        bookDao.observeTrashed().map { rows ->
            rows.map { TrashedBook(it.id, it.title, it.coverImagePath, it.deletedAt, it.chapterCount) }
        }

    override suspend fun trashedIds(before: Long?): List<String> = bookDao.trashedIds(before)
}
