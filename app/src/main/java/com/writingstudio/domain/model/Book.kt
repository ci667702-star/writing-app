package com.writingstudio.domain.model

enum class BookStatus(val label: String) {
    ONGOING("연재 중"),
    COMPLETE("완결"),
    HIATUS("휴재"),
    ;

    companion object {
        fun fromStored(value: String?): BookStatus = entries.firstOrNull { it.name == value } ?: ONGOING
    }
}

data class Book(
    val id: String,
    val title: String,
    val author: String,
    val description: String,
    val authorNote: String,
    val coverImagePath: String?,
    val genre: String?,
    val status: BookStatus,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
    val sortOrder: Int,
)

data class BookSummary(
    val book: Book,
    val chapterCount: Int,
    val totalWordCount: Int,
)

/** 작품 생성/수정 폼에서 넘어오는 값 */
data class BookDraft(
    val title: String,
    val author: String = "",
    val description: String = "",
    val authorNote: String = "",
    val coverImagePath: String? = null,
    val genre: String? = null,
    val status: BookStatus = BookStatus.ONGOING,
    val tags: List<String> = emptyList(),
)

data class BookRef(val id: String, val title: String)
