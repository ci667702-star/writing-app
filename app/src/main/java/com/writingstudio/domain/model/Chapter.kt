package com.writingstudio.domain.model

/** 본문을 제외한 챕터 정보 (목록 표시용) */
data class ChapterMeta(
    val id: String,
    val bookId: String,
    val title: String,
    val sortOrder: Int,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

data class Chapter(
    val id: String,
    val bookId: String,
    val title: String,
    val markdownContent: String,
    val sortOrder: Int,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ChapterRef(val id: String, val bookId: String, val title: String)

data class SearchHit(
    val chapterId: String,
    val bookId: String,
    val bookTitle: String,
    val chapterTitle: String,
    val snippet: String,
)

data class RecentChapter(
    val chapterId: String,
    val chapterTitle: String,
    val bookId: String,
    val bookTitle: String,
)
