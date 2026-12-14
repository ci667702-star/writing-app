package com.writingstudio.data.backup

import kotlinx.serialization.Serializable
import java.io.File

/**
 * 백업 ZIP 구조
 * ```
 * manifest.json                  ← 이 파일 (형식/버전/개수)
 * database/library.json          ← 작품·챕터 메타데이터·태그·이미지 목록
 * books/<bookId>/<chapterId>.md  ← 챕터 본문 (Markdown 원본 그대로)
 * images/<파일>                   ← 이미지 원본
 * settings/settings.json         ← 앱 설정
 * ```
 */
@Serializable
data class BackupManifest(
    val format: String = FORMAT,
    val backupVersion: Int = BACKUP_VERSION,
    val appVersion: String,
    val appVersionCode: Int,
    val createdAt: Long,
    val bookCount: Int,
    val chapterCount: Int,
    val imageCount: Int,
    /** 데이터 구조(DB 스키마) 버전 */
    val dataVersion: Int,
) {
    companion object {
        const val FORMAT = "PersonalWritingStudioBackup"
        const val BACKUP_VERSION = 1
    }
}

@Serializable
data class LibraryJson(
    val books: List<BookJson> = emptyList(),
    val chapters: List<ChapterJson> = emptyList(),
    val tags: List<TagJson> = emptyList(),
    val images: List<ImageJson> = emptyList(),
)

@Serializable
data class BookJson(
    val id: String,
    val title: String,
    val author: String = "",
    val description: String = "",
    val authorNote: String = "",
    val coverImagePath: String? = null,
    val genre: String? = null,
    val status: String = "ONGOING",
    val createdAt: Long,
    val updatedAt: Long,
    val sortOrder: Int = 0,
    /** 휴지통에 넣은 시각 (dataVersion 2부터) */
    val deletedAt: Long? = null,
)

@Serializable
data class ChapterJson(
    val id: String,
    val bookId: String,
    val title: String,
    val sortOrder: Int,
    val wordCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
    /** ZIP 안의 본문 파일 경로 */
    val contentFile: String,
    /** 휴지통에 넣은 시각 (dataVersion 2부터) */
    val deletedAt: Long? = null,
)

@Serializable
data class TagJson(val id: String, val bookId: String, val name: String)

@Serializable
data class ImageJson(
    val id: String,
    val bookId: String,
    val chapterId: String? = null,
    val relativePath: String,
    val createdAt: Long,
)

enum class RestoreMode {
    /** 지금 데이터를 모두 지우고 백업으로 바꾼다. 설정도 백업 값으로 바뀐다. */
    OVERWRITE,

    /** 백업에 있는 작품만 덮어쓰고 나머지 작품은 그대로 둔다. 설정은 유지한다. */
    MERGE,
}

data class BackupPreview(
    val file: File,
    val manifest: BackupManifest,
    val bookTitles: List<String>,
    /** 목록에는 있지만 ZIP 안에 파일이 없는 이미지 수 */
    val missingImages: Int,
)

data class RestoreResult(
    val bookCount: Int,
    val chapterCount: Int,
    val imageCount: Int,
    val skippedItems: Int,
)

data class SafetyBackup(
    val file: File,
    val createdAt: Long,
    val reason: String,
    val sizeBytes: Long,
)

/** 사용자에게 그대로 보여 줄 수 있는 메시지를 가진 백업/복원 오류 */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)
