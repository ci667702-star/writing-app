package com.writingstudio.data.local

import com.writingstudio.core.database.BookEntity
import com.writingstudio.core.database.ChapterEntity
import com.writingstudio.core.database.ChapterMetaRow
import com.writingstudio.core.database.ChapterRefRow
import com.writingstudio.core.database.ImageEntity
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.BookImage
import com.writingstudio.domain.model.BookStatus
import com.writingstudio.domain.model.Chapter
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.domain.model.ChapterRef

fun BookEntity.toDomain(tags: List<String>): Book = Book(
    id = id,
    title = title,
    author = author,
    description = description,
    authorNote = authorNote,
    coverImagePath = coverImagePath,
    genre = genre,
    status = BookStatus.fromStored(status),
    tags = tags,
    createdAt = createdAt,
    updatedAt = updatedAt,
    sortOrder = sortOrder,
)

fun ChapterEntity.toDomain(): Chapter = Chapter(
    id = id,
    bookId = bookId,
    title = title,
    markdownContent = markdownContent,
    sortOrder = sortOrder,
    wordCount = wordCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun ChapterMetaRow.toDomain(): ChapterMeta = ChapterMeta(id, bookId, title, sortOrder, wordCount, createdAt, updatedAt)

fun ChapterRefRow.toDomain(): ChapterRef = ChapterRef(id, bookId, title)

fun ImageEntity.toDomain(): BookImage = BookImage(id, bookId, chapterId, relativePath, createdAt)

/** 태그 입력 정리: 앞뒤 공백 제거, 빈 값/중복 제거 (입력 순서 유지) */
fun normalizeTags(tags: List<String>): List<String> =
    tags.map { it.trim().removePrefix("#").trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
