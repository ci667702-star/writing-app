package com.writingstudio.core.database

import androidx.room.Embedded

/** 서재 목록용: 본문을 읽지 않고 통계만 함께 가져온다. */
data class BookWithStats(
    @Embedded val book: BookEntity,
    val chapterCount: Int,
    val totalWordCount: Int,
)

/** 챕터 목록용: 긴 Markdown 본문을 제외한 메타데이터. */
data class ChapterMetaRow(
    val id: String,
    val bookId: String,
    val title: String,
    val sortOrder: Int,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ChapterRefRow(
    val id: String,
    val bookId: String,
    val title: String,
)

data class BookRefRow(
    val id: String,
    val title: String,
)

data class ChapterSearchRow(
    val chapterId: String,
    val bookId: String,
    val bookTitle: String,
    val chapterTitle: String,
    val snippet: String,
)

data class RecentChapterRow(
    val chapterId: String,
    val chapterTitle: String,
    val bookId: String,
    val bookTitle: String,
)

data class TrashedBookRow(
    val id: String,
    val title: String,
    val coverImagePath: String?,
    val deletedAt: Long,
    val chapterCount: Int,
)

data class TrashedChapterRow(
    val id: String,
    val bookId: String,
    val bookTitle: String,
    val title: String,
    val wordCount: Int,
    val deletedAt: Long,
)

data class VersionMetaRow(
    val id: String,
    val chapterId: String,
    val bookId: String,
    val bookTitle: String,
    val chapterTitle: String,
    val versionTitle: String,
    val wordCount: Int,
    val savedAt: Long,
    val createdAt: Long,
    val reason: String,
)
