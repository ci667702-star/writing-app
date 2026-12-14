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
            (SELECT COUNT(*) FROM chapters c WHERE c.bookId = b.id AND c.deletedAt IS NULL) AS chapterCount,
            (SELECT COALESCE(SUM(c.wordCount), 0) FROM chapters c WHERE c.bookId = b.id AND c.deletedAt IS NULL) AS totalWordCount
        FROM books b
        WHERE b.deletedAt IS NULL
        """,
    )
    fun observeBooksWithStats(): Flow<List<BookWithStats>>

    /** 휴지통에 있는 작품은 null (작품 화면이 닫힌다) */
    @Query("SELECT * FROM books WHERE id = :id AND deletedAt IS NULL")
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

    // ---- 휴지통 ----

    @Query("UPDATE books SET deletedAt = :time WHERE id = :id")
    suspend fun setDeletedAt(id: String, time: Long?)

    @Query(
        """
        SELECT b.id, b.title, b.coverImagePath, b.deletedAt,
            (SELECT COUNT(*) FROM chapters c WHERE c.bookId = b.id AND c.deletedAt IS NULL) AS chapterCount
        FROM books b WHERE b.deletedAt IS NOT NULL ORDER BY b.deletedAt DESC
        """,
    )
    fun observeTrashed(): Flow<List<TrashedBookRow>>

    /** [before] 보다 먼저 휴지통에 들어간 작품 (null 이면 전부) */
    @Query("SELECT id FROM books WHERE deletedAt IS NOT NULL AND (:before IS NULL OR deletedAt < :before)")
    suspend fun trashedIds(before: Long?): List<String>
}

@Dao
interface ChapterDao {
    @Query(
        """
        SELECT id, bookId, title, sortOrder, wordCount, createdAt, updatedAt FROM chapters
        WHERE bookId = :bookId AND deletedAt IS NULL ORDER BY sortOrder, createdAt
        """,
    )
    fun observeMetas(bookId: String): Flow<List<ChapterMetaRow>>

    @Query(
        """
        SELECT id, bookId, title, sortOrder, wordCount, createdAt, updatedAt FROM chapters
        WHERE bookId = :bookId AND deletedAt IS NULL ORDER BY sortOrder, createdAt
        """,
    )
    suspend fun getMetas(bookId: String): List<ChapterMetaRow>

    @Query("SELECT id, bookId, title, sortOrder, wordCount, createdAt, updatedAt FROM chapters WHERE id = :id")
    fun observeMeta(id: String): Flow<ChapterMetaRow?>

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun get(id: String): ChapterEntity?

    /** 휴지통에 있는 챕터까지 모두 (작품을 완전히 지울 때 등) */
    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY sortOrder, createdAt")
    suspend fun getForBook(bookId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId AND deletedAt IS NULL ORDER BY sortOrder, createdAt")
    suspend fun getActiveForBook(bookId: String): List<ChapterEntity>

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

    /**
     * 대소문자 구분 없이 찾기. SQLite lower() 는 영문만 바꾸므로 검색어에 영문이 있을 때만 쓴다
     * (본문 전체를 소문자로 복사하므로 느리다).
     */
    @Query(
        """
        SELECT c.id AS chapterId, c.bookId AS bookId, b.title AS bookTitle, c.title AS chapterTitle,
            substr(c.markdownContent, max(1, instr(lower(c.markdownContent), lower(:query)) - 40), 160) AS snippet
        FROM chapters c JOIN books b ON b.id = c.bookId
        WHERE (instr(lower(c.markdownContent), lower(:query)) > 0 OR instr(lower(c.title), lower(:query)) > 0)
            AND c.deletedAt IS NULL AND b.deletedAt IS NULL
        ORDER BY c.updatedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun searchIgnoreCase(query: String, limit: Int): List<ChapterSearchRow>

    /** 그대로 찾기. 한글·숫자처럼 대소문자가 없는 검색어용으로, 본문을 복사하지 않아 3~10배 빠르다. */
    @Query(
        """
        SELECT c.id AS chapterId, c.bookId AS bookId, b.title AS bookTitle, c.title AS chapterTitle,
            substr(c.markdownContent, max(1, instr(c.markdownContent, :query) - 40), 160) AS snippet
        FROM chapters c JOIN books b ON b.id = c.bookId
        WHERE (instr(c.markdownContent, :query) > 0 OR instr(c.title, :query) > 0)
            AND c.deletedAt IS NULL AND b.deletedAt IS NULL
        ORDER BY c.updatedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun searchExact(query: String, limit: Int): List<ChapterSearchRow>

    @Query(
        """
        SELECT c.id AS chapterId, c.title AS chapterTitle, b.id AS bookId, b.title AS bookTitle
        FROM chapters c JOIN books b ON b.id = c.bookId
        WHERE c.id = :id AND c.deletedAt IS NULL AND b.deletedAt IS NULL
        """,
    )
    fun observeRecent(id: String): Flow<RecentChapterRow?>

    // ---- 휴지통 ----

    @Query("UPDATE chapters SET deletedAt = :time WHERE id = :id")
    suspend fun setDeletedAt(id: String, time: Long?)

    /** 따로 휴지통에 넣은 챕터 (작품째 휴지통에 있는 챕터는 작품과 함께 다룬다) */
    @Query(
        """
        SELECT c.id, c.bookId, b.title AS bookTitle, c.title, c.wordCount, c.deletedAt
        FROM chapters c JOIN books b ON b.id = c.bookId
        WHERE c.deletedAt IS NOT NULL AND b.deletedAt IS NULL
        ORDER BY c.deletedAt DESC
        """,
    )
    fun observeTrashed(): Flow<List<TrashedChapterRow>>

    /** [before] 보다 먼저 휴지통에 들어간 챕터 (null 이면 전부) */
    @Query("SELECT id FROM chapters WHERE deletedAt IS NOT NULL AND (:before IS NULL OR deletedAt < :before)")
    suspend fun trashedIds(before: Long?): List<String>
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

@Dao
interface VersionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(version: ChapterVersionEntity)

    /** 챕터마다 최근 [keep] 개만 남긴다 */
    @Query(
        """
        DELETE FROM chapter_versions WHERE chapterId = :chapterId AND id NOT IN (
            SELECT id FROM chapter_versions WHERE chapterId = :chapterId ORDER BY createdAt DESC, rowid DESC LIMIT :keep
        )
        """,
    )
    suspend fun prune(chapterId: String, keep: Int)

    @Query(
        """
        SELECT v.id, v.chapterId, c.bookId, b.title AS bookTitle, c.title AS chapterTitle,
            v.title AS versionTitle, v.wordCount, v.savedAt, v.createdAt, v.reason
        FROM chapter_versions v JOIN chapters c ON c.id = v.chapterId JOIN books b ON b.id = c.bookId
        WHERE c.deletedAt IS NULL AND b.deletedAt IS NULL
        ORDER BY v.createdAt DESC, v.rowid DESC
        """,
    )
    fun observeAll(): Flow<List<VersionMetaRow>>

    @Query(
        """
        SELECT v.id, v.chapterId, c.bookId, b.title AS bookTitle, c.title AS chapterTitle,
            v.title AS versionTitle, v.wordCount, v.savedAt, v.createdAt, v.reason
        FROM chapter_versions v JOIN chapters c ON c.id = v.chapterId JOIN books b ON b.id = c.bookId
        WHERE v.chapterId = :chapterId
        ORDER BY v.createdAt DESC, v.rowid DESC
        """,
    )
    fun observeForChapter(chapterId: String): Flow<List<VersionMetaRow>>

    @Query("SELECT * FROM chapter_versions WHERE id = :id")
    suspend fun get(id: String): ChapterVersionEntity?

    @Query("SELECT * FROM chapter_versions WHERE chapterId = :chapterId ORDER BY createdAt DESC, rowid DESC")
    suspend fun getForChapter(chapterId: String): List<ChapterVersionEntity>

    @Query("SELECT * FROM chapter_versions WHERE chapterId = :chapterId ORDER BY createdAt DESC, rowid DESC LIMIT 1")
    suspend fun latest(chapterId: String): ChapterVersionEntity?

    @Query("SELECT COUNT(*) FROM chapter_versions WHERE chapterId = :chapterId")
    suspend fun countForChapter(chapterId: String): Int

    /** 이전 버전 본문에서 쓰이는 이미지는 지우지 않도록 확인용 */
    @Query("SELECT COUNT(*) FROM chapter_versions WHERE instr(markdownContent, :needle) > 0")
    suspend fun countReferencing(needle: String): Int
}
