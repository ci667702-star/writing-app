package com.writingstudio.domain.usecase

import com.writingstudio.core.markdown.ImageReferences
import com.writingstudio.core.markdown.TextCounter
import com.writingstudio.core.markdown.TextStats
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.repository.ImageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 본문 저장: 원본 Markdown 은 그대로 저장하고, 본문 글자 수를 함께 계산해 둔다. */
class SaveChapterContentUseCase(
    private val chapters: ChapterRepository,
) {
    /** @return 저장된 본문의 통계. 챕터가 이미 삭제됐으면 null */
    suspend operator fun invoke(chapterId: String, markdown: String, knownStats: TextStats? = null): TextStats? {
        // 편집 화면이 같은 본문으로 이미 센 통계가 있으면 다시 파싱하지 않는다
        val stats = knownStats ?: withContext(Dispatchers.Default) { TextCounter.count(markdown) }
        val saved = chapters.saveContent(chapterId, markdown, stats.characters)
        return if (saved) stats else null
    }
}

/**
 * 챕터 삭제. 이 챕터에서만 쓰이던 이미지는 파일까지 정리하고,
 * 다른 챕터나 표지에서 쓰이는 이미지는 남겨 둔다.
 */
class DeleteChapterUseCase(
    private val chapters: ChapterRepository,
    private val images: ImageRepository,
) {
    suspend operator fun invoke(chapterId: String) {
        val chapter = chapters.getChapter(chapterId) ?: return
        val candidates = buildSet {
            addAll(ImageReferences.extract(chapter.markdownContent))
            // 이전 버전에서만 쓰이던 이미지도 버전과 함께 정리 대상
            chapters.getVersions(chapterId).forEach { addAll(ImageReferences.extract(it.markdownContent)) }
            images.getImages(chapter.bookId).filter { it.chapterId == chapterId }.forEach { add(it.relativePath) }
        }
        chapters.deleteChapterRecord(chapterId)
        for (path in candidates) {
            // 다른 작품에 등록된 이미지는 그 작품의 이미지 관리에서 다루도록 남겨 둔다
            val owner = images.getByPath(path)?.bookId
            if (owner == null || owner == chapter.bookId) images.deleteIfUnused(path)
        }
    }
}
