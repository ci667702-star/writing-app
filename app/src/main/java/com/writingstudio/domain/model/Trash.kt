package com.writingstudio.domain.model

/** 휴지통에 있는 작품 */
data class TrashedBook(
    val id: String,
    val title: String,
    val coverImagePath: String?,
    val deletedAt: Long,
    val chapterCount: Int,
)

/** 따로 휴지통에 넣은 챕터 */
data class TrashedChapter(
    val id: String,
    val bookId: String,
    val bookTitle: String,
    val title: String,
    val wordCount: Int,
    val deletedAt: Long,
)

/** 버전을 남긴 이유 */
enum class VersionReason(val label: String) {
    /** 편집 화면에서 처음 저장하기 직전의 내용 (편집 세션마다 하나) */
    BEFORE_EDIT("편집 전"),

    /** 이전 버전으로 되돌리기 직전의 내용 */
    BEFORE_RESTORE("되돌리기 전"),
    ;

    companion object {
        fun fromStored(value: String): VersionReason = entries.firstOrNull { it.name == value } ?: BEFORE_EDIT
    }
}

/** 목록용 버전 정보 (본문 제외) */
data class ChapterVersionMeta(
    val id: String,
    val chapterId: String,
    val bookId: String,
    val bookTitle: String,
    /** 지금 챕터 제목 */
    val chapterTitle: String,
    /** 그때의 챕터 제목 */
    val versionTitle: String,
    val wordCount: Int,
    val savedAt: Long,
    val createdAt: Long,
    val reason: VersionReason,
)

data class ChapterVersion(
    val id: String,
    val chapterId: String,
    val title: String,
    val markdownContent: String,
    val wordCount: Int,
    val savedAt: Long,
    val createdAt: Long,
    val reason: VersionReason,
)
