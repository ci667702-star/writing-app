package com.writingstudio.domain.model

data class BookImage(
    val id: String,
    val bookId: String,
    val chapterId: String?,
    /** 앱 전용 저장소 기준 상대 경로. Markdown 에도 이 경로가 그대로 들어간다: ![설명](images/uuid.jpg) */
    val relativePath: String,
    val createdAt: Long,
)

/** 이미지가 어디에서 쓰이고 있는지 */
data class ImageUsage(
    val chapters: List<ChapterRef>,
    val coverOf: List<BookRef>,
    /** 이전 버전 기록에서 쓰이는 횟수 (되돌릴 때 이미지가 남아 있도록 지우지 않는다) */
    val versionCount: Int = 0,
) {
    val isUsed: Boolean get() = chapters.isNotEmpty() || coverOf.isNotEmpty() || versionCount > 0
    val count: Int get() = chapters.size + coverOf.size + versionCount

    companion object {
        val UNUSED = ImageUsage(emptyList(), emptyList())
    }
}
