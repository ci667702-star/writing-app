package com.writingstudio.domain.usecase

import com.writingstudio.domain.model.VersionReason
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository

/**
 * 휴지통. 작품·챕터를 지우면 먼저 여기로 옮기고(되살릴 수 있음),
 * '완전히 삭제'하거나 [RETENTION_DAYS] 일이 지나면 그때 이미지 파일까지 정리하며 지운다.
 */
class TrashUseCase(
    private val books: BookRepository,
    private val chapters: ChapterRepository,
    private val deleteBook: DeleteBookUseCase,
    private val deleteChapter: DeleteChapterUseCase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun trashBook(id: String) = books.moveToTrash(id)
    suspend fun restoreBook(id: String) = books.restoreFromTrash(id)
    suspend fun trashChapter(id: String) = chapters.moveToTrash(id)
    suspend fun restoreChapter(id: String) = chapters.restoreFromTrash(id)

    suspend fun purgeBook(id: String) = deleteBook(id)
    suspend fun purgeChapter(id: String) = deleteChapter(id)

    /** 휴지통 비우기. @return 완전히 지운 항목 수 */
    suspend fun emptyTrash(): Int = purge(before = null)

    /** 보관 기간이 지난 항목을 완전히 지운다 (앱 시작 시). @return 지운 항목 수 */
    suspend fun purgeExpired(): Int = purge(before = clock() - RETENTION_MILLIS)

    private suspend fun purge(before: Long?): Int {
        val chapterIds = chapters.trashedIds(before)
        chapterIds.forEach { deleteChapter(it) }
        val bookIds = books.trashedIds(before)
        bookIds.forEach { deleteBook(it) }
        return chapterIds.size + bookIds.size
    }

    companion object {
        const val RETENTION_DAYS = 30
        const val RETENTION_MILLIS = RETENTION_DAYS * 24L * 60 * 60 * 1000
    }
}

/**
 * 편집 화면 밖(서랍 메뉴의 '기록')에서 챕터를 이전 버전으로 되돌린다.
 * 지금 본문은 '되돌리기 전' 버전으로 남겨 두므로 되돌린 것을 다시 되돌릴 수 있다.
 */
class RestoreVersionUseCase(
    private val chapters: ChapterRepository,
    private val saveContent: SaveChapterContentUseCase,
) {
    /** @return 성공 여부 */
    suspend operator fun invoke(versionId: String): Boolean {
        val version = chapters.getVersion(versionId) ?: return false
        val chapter = chapters.getChapter(version.chapterId) ?: return false
        if (chapter.markdownContent == version.markdownContent) return true
        chapters.addVersion(
            chapterId = chapter.id,
            title = chapter.title,
            markdown = chapter.markdownContent,
            wordCount = chapter.wordCount,
            savedAt = chapter.updatedAt,
            reason = VersionReason.BEFORE_RESTORE,
        )
        return saveContent(chapter.id, version.markdownContent) != null
    }
}
