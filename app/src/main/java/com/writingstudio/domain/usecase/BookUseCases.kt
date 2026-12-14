package com.writingstudio.domain.usecase

import com.writingstudio.core.markdown.ImageReferences
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.repository.ImageRepository

/**
 * 작품 삭제.
 * 1. 이 작품의 이미지 중 다른 작품에서도 쓰이는 것은 그 작품 소속으로 옮겨 보존한다.
 * 2. DB 에서 작품을 지운다 (챕터/태그/이미지 행은 CASCADE).
 * 3. 더 이상 아무 데서도 쓰이지 않는 이미지 파일을 지운다.
 */
class DeleteBookUseCase(
    private val books: BookRepository,
    private val chapters: ChapterRepository,
    private val images: ImageRepository,
) {
    suspend operator fun invoke(bookId: String) {
        val book = books.getBook(bookId) ?: return
        val candidates = mutableSetOf<String>()

        for (image in images.getImages(bookId)) {
            val usage = images.usageOf(image.relativePath)
            val otherBookId = usage.chapters.firstOrNull { it.bookId != bookId }?.bookId
                ?: usage.coverOf.firstOrNull { it.id != bookId }?.id
            if (otherBookId != null) {
                images.moveToBook(image.id, otherBookId)
            } else {
                candidates += image.relativePath
            }
        }
        // DB 에 등록되지 않았지만 본문/표지에서 참조하던 파일도 정리 대상
        book.coverImagePath?.let { candidates += it }
        for (chapter in chapters.getChapters(bookId, includeTrashed = true)) {
            candidates += ImageReferences.extract(chapter.markdownContent)
            chapters.getVersions(chapter.id).forEach { candidates += ImageReferences.extract(it.markdownContent) }
        }

        books.deleteBookRecords(bookId)
        // 다른 작품 소속으로 남은 이미지(행이 있는 것)는 건드리지 않는다
        candidates
            .filter { path -> images.getByPath(path) == null }
            .forEach { path -> images.deleteIfUnused(path) }
    }
}

/** 이미지 관리 화면: 쓰이지 않는 이미지 일괄 정리 */
class CleanupUnusedImagesUseCase(
    private val images: ImageRepository,
) {
    /** @return 지운 개수 */
    suspend operator fun invoke(bookId: String): Int =
        images.getImages(bookId).count { images.deleteIfUnused(it.relativePath) }
}
