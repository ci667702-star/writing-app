package com.writingstudio.domain.repository

import android.net.Uri
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.BookImage
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.model.Chapter
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.domain.model.ImageUsage
import com.writingstudio.domain.model.RecentChapter
import com.writingstudio.domain.model.SearchHit
import kotlinx.coroutines.flow.Flow
import java.io.File

interface BookRepository {
    fun observeBookSummaries(): Flow<List<BookSummary>>
    fun observeBook(id: String): Flow<Book?>
    suspend fun getBook(id: String): Book?
    suspend fun getAllBooks(): List<Book>

    /** @return 새 작품 id */
    suspend fun createBook(draft: BookDraft): String
    suspend fun updateBook(id: String, draft: BookDraft)
    suspend fun setCover(id: String, relativePath: String?)
    suspend fun reorderBooks(orderedIds: List<String>)

    /** DB 행만 지운다 (챕터/태그/이미지 행은 CASCADE). 파일 정리는 DeleteBookUseCase 가 한다. */
    suspend fun deleteBookRecords(id: String)
}

interface ChapterRepository {
    fun observeChapters(bookId: String): Flow<List<ChapterMeta>>
    fun observeChapterMeta(id: String): Flow<ChapterMeta?>
    suspend fun getChapter(id: String): Chapter?
    suspend fun getChapterMetas(bookId: String): List<ChapterMeta>
    suspend fun getChapters(bookId: String): List<Chapter>

    /** @return 새 챕터 id */
    suspend fun createChapter(bookId: String, title: String): String
    suspend fun renameChapter(id: String, title: String)

    /** 본문 저장. 작품의 수정일도 함께 갱신한다. @return 저장 성공 여부 (챕터가 없으면 false) */
    suspend fun saveContent(id: String, markdown: String, wordCount: Int): Boolean
    suspend fun reorderChapters(bookId: String, orderedIds: List<String>)
    suspend fun deleteChapterRecord(id: String)
    suspend fun search(query: String, limit: Int = 100): List<SearchHit>
    fun observeRecent(chapterId: String): Flow<RecentChapter?>
}

interface ImageRepository {
    /** 갤러리 이미지를 앱 전용 저장소로 복사한다(DB 등록 전). @return 상대 경로 */
    suspend fun importToStorage(uri: Uri): String
    suspend fun register(bookId: String, chapterId: String?, relativePath: String): BookImage
    fun observeImages(bookId: String): Flow<List<BookImage>>
    suspend fun getImages(bookId: String): List<BookImage>
    suspend fun getByPath(relativePath: String): BookImage?
    suspend fun usageOf(relativePath: String): ImageUsage
    suspend fun moveToBook(imageId: String, bookId: String)

    /** DB 행과 파일을 모두 지운다. 사용 여부 확인은 호출하는 쪽 책임. */
    suspend fun delete(relativePath: String)

    /** 어디에서도 쓰이지 않으면 DB 행과 파일을 지운다. @return 지웠는지 */
    suspend fun deleteIfUnused(relativePath: String): Boolean

    /** DB 에도 없고 본문/표지에서도 참조하지 않는 파일 중 graceMillis 보다 오래된 것을 지운다. */
    suspend fun cleanupOrphanFiles(graceMillis: Long): Int

    fun resolve(relativePath: String): File?
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun update(transform: (AppSettings) -> AppSettings)
    suspend fun replace(settings: AppSettings)
}
