package com.writingstudio.domain.repository

import android.net.Uri
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.BookImage
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.model.Chapter
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.domain.model.ChapterVersion
import com.writingstudio.domain.model.ChapterVersionMeta
import com.writingstudio.domain.model.ImageUsage
import com.writingstudio.domain.model.RecentChapter
import com.writingstudio.domain.model.SearchHit
import com.writingstudio.domain.model.TrashedBook
import com.writingstudio.domain.model.TrashedChapter
import com.writingstudio.domain.model.VersionReason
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

    // 휴지통
    suspend fun moveToTrash(id: String)
    suspend fun restoreFromTrash(id: String)
    fun observeTrash(): Flow<List<TrashedBook>>

    /** [before] 보다 먼저 휴지통에 들어간 작품 id (null 이면 전부) */
    suspend fun trashedIds(before: Long?): List<String>
}

interface ChapterRepository {
    fun observeChapters(bookId: String): Flow<List<ChapterMeta>>
    fun observeChapterMeta(id: String): Flow<ChapterMeta?>
    suspend fun getChapter(id: String): Chapter?
    suspend fun getChapterMetas(bookId: String): List<ChapterMeta>
    /** @param includeTrashed 휴지통에 있는 챕터도 포함할지 (작품을 완전히 지울 때 등) */
    suspend fun getChapters(bookId: String, includeTrashed: Boolean = false): List<Chapter>

    /** @return 새 챕터 id */
    suspend fun createChapter(bookId: String, title: String): String
    suspend fun renameChapter(id: String, title: String)

    /** 본문 저장. 작품의 수정일도 함께 갱신한다. @return 저장 성공 여부 (챕터가 없으면 false) */
    suspend fun saveContent(id: String, markdown: String, wordCount: Int): Boolean
    suspend fun reorderChapters(bookId: String, orderedIds: List<String>)
    suspend fun deleteChapterRecord(id: String)
    suspend fun search(query: String, limit: Int = 100): List<SearchHit>
    fun observeRecent(chapterId: String): Flow<RecentChapter?>

    // 휴지통
    suspend fun moveToTrash(id: String)
    suspend fun restoreFromTrash(id: String)
    fun observeTrash(): Flow<List<TrashedChapter>>
    suspend fun trashedIds(before: Long?): List<String>

    // 버전 기록
    /** @param chapterId null 이면 모든 챕터 (휴지통에 있는 것 제외) */
    fun observeVersions(chapterId: String?): Flow<List<ChapterVersionMeta>>
    suspend fun getVersion(id: String): ChapterVersion?
    suspend fun getVersions(chapterId: String): List<ChapterVersion>

    /**
     * 버전을 남기고 챕터마다 최근 [maxVersions] 개만 보관한다.
     * 가장 최근 버전과 내용이 같으면 남기지 않는다. @return 새로 남겼는지
     */
    suspend fun addVersion(
        chapterId: String,
        title: String,
        markdown: String,
        wordCount: Int,
        savedAt: Long,
        reason: VersionReason,
    ): Boolean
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
