package com.writingstudio.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query(
        """
        SELECT b.*,
            (SELECT COUNT(*) FROM chapters c WHERE c.bookId = b.id) AS chapterCount,
            (SELECT COALESCE(SUM(c.wordCount), 0) FROM chapters c WHERE c.bookId = b.id) AS totalWordCount
        FROM books b
        """,
    )
    fun observeBooksWithStats(): Flow<List<BookWithStats>>

    @Query("SELECT * FROM books WHERE id = :id")
    fun observeBook(id: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getBook(id: String): BookEntity?

    @Query("SELECT * FROM books ORDER BY sortOrder")
    suspend fun getAll(): List<BookEntity>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    /** 부모 테이블이므로 REPLACE를 쓰지 않는다 (REPLACE는 삭제 후 삽입이라 챕터가 CASCADE로 지워짐). */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(books: List<BookEntity>)

    @Update
    suspend fun update(book: BookEntity)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM books")
    suspend fun deleteAll()

    @Query("SELECT COALESCE(MIN(sortOrder), 0) FROM books")
    suspend fun minSortOrder(): Int

    @Query("UPDATE books SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: String, time: Long)

    @Query("UPDATE books SET sortOrder = :order WHERE id = :id")
    suspend fun updateSortOrder(id: String, order: Int)

    @Query("UPDATE books SET coverImagePath = :path, updatedAt = :time WHERE id = :id")
    suspend fun setCover(id: String, path: String?, time: Long)

    @Query("SELECT id, title FROM books WHERE coverImagePath = :path")
    suspend fun booksUsingCover(path: String): List<BookRefRow>
}

@Dao
interface ChapterDao {
    @Query(
        """
        SELECT id, bookId, title, sortOrder, wordCount, createdAt, updatedAt FROM chapters
        WHERE bookId = :bookId ORDER BY sortOrder, createdAt
        """,
    )
    fun observeMetas(bookId: String): Flow<List<ChapterMetaRow>>

    @Query(
        """
        SELECT id, bookId, title, sortOrder, wordCount, createdAt, updatedAt FROM chapters
        WHERE bookId = :bookId ORDER BY sortOrder, createdAt
        """,
    )
    suspend fun getMetas(bookId: String): List<ChapterMetaRow>

    @Query("SELECT id, bookId, title, sortOrder, wordCount, createdAt, updatedAt FROM chapters WHERE id = :id")
    fun observeMeta(id: String): Flow<ChapterMetaRow?>

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun get(id: String): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY sortOrder, createdAt")
    suspend fun getForBook(bookId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapters ORDER BY bookId, sortOrder")
    suspend fun getAll(): List<ChapterEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(chapter: ChapterEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(chapters: List<ChapterEntity>)

    @Query("UPDATE chapters SET markdownContent = :content, wordCount = :wordCount, updatedAt = :time WHERE id = :id")
    suspend fun updateContent(id: String, content: String, wordCount: Int, time: Long): Int

    @Query("UPDATE chapters SET title = :title, updatedAt = :time WHERE id = :id")
    suspend fun rename(id: String, title: String, time: Long)

    @Query("UPDATE chapters SET sortOrder = :order WHERE id = :id")
    suspend fun updateSortOrder(id: String, order: Int)

    @Query("DELETE FROM chapters WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM chapters WHERE bookId = :bookId")
    suspend fun maxSortOrder(bookId: String): Int

    /** 본문에 needle(예: 이미지 상대 경로)이 들어 있는 챕터 */
    @Query("SELECT id, bookId, title FROM chapters WHERE instr(markdownContent, :needle) > 0")
    suspend fun findReferencing(needle: String): List<ChapterRefRow>

    @Query(
        """
        SELECT c.id AS chapterId, c.bookId AS bookId, b.title AS bookTitle, c.title AS chapterTitle,
            substr(c.markdownContent, max(1, instr(lower(c.markdownContent), lower(:query)) - 40), 160) AS snippet
        FROM chapters c JOIN books b ON b.id = c.bookId
        WHERE instr(lower(c.markdownContent), lower(:query)) > 0 OR instr(lower(c.title), lower(:query)) > 0
        ORDER BY c.updatedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun search(query: String, limit: Int): List<ChapterSearchRow>

    @Query(
        """
        SELECT c.id AS chapterId, c.title AS chapterTitle, b.id AS bookId, b.title AS bookTitle
        FROM chapters c JOIN books b ON b.id = c.bookId WHERE c.id = :id
        """,
    )
    fun observeRecent(id: String): Flow<RecentChapterRow?>
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY rowid")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE bookId = :bookId ORDER BY rowid")
    suspend fun getForBook(bookId: String): List<TagEntity>

    @Query("SELECT * FROM tags ORDER BY rowid")
    suspend fun getAll(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(tags: List<TagEntity>)

    @Query("DELETE FROM tags WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: String)
}

@Dao
interface ImageDao {
    /** images 테이블은 다른 테이블의 부모가 아니므로 REPLACE가 안전하다. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(image: ImageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(images: List<ImageEntity>)

    @Query("SELECT * FROM images WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeForBook(bookId: String): Flow<List<ImageEntity>>

    @Query("SELECT * FROM images WHERE bookId = :bookId ORDER BY createdAt DESC")
    suspend fun getForBook(bookId: String): List<ImageEntity>

    @Query("SELECT * FROM images WHERE relativePath = :path")
    suspend fun getByPath(path: String): ImageEntity?

    @Query("SELECT * FROM images")
    suspend fun getAll(): List<ImageEntity>

    @Query("SELECT relativePath FROM images")
    suspend fun allPaths(): List<String>

    @Query("DELETE FROM images WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE images SET bookId = :bookId WHERE id = :id")
    suspend fun moveToBook(id: String, bookId: String)
}
