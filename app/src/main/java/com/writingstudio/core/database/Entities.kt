package com.writingstudio.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [Index("updatedAt"), Index("sortOrder")],
)
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val description: String,
    val authorNote: String,
    /** 앱 전용 저장소 기준 상대 경로 (예: images/uuid.jpg). 절대 경로는 저장하지 않는다. */
    val coverImagePath: String?,
    val genre: String?,
    /** [com.writingstudio.domain.model.BookStatus] 의 name */
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val sortOrder: Int,
    /** 휴지통으로 옮긴 시각. null 이면 휴지통에 없음 */
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["bookId", "sortOrder"])],
)
data class ChapterEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val title: String,
    /** 사용자가 작성한 Markdown 원본. 렌더링/내보내기를 위해 절대 변형하지 않는다. */
    val markdownContent: String,
    val sortOrder: Int,
    /**
     * 본문 글자 수(공백 포함). Markdown 기호, 링크 주소, 이미지 경로는 제외하고 센 값이다.
     * 원본 길이는 markdownContent.length 로 따로 구한다.
     */
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    /** 휴지통으로 옮긴 시각. null 이면 휴지통에 없음 */
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "tags",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["bookId", "name"], unique = true)],
)
data class TagEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val name: String,
)

/**
 * 이미지 메타데이터. 파일 자체는 앱 전용 내부 저장소(filesDir/images)에 있다.
 * DB 행이 지워져도 파일은 남을 수 있으므로 파일 정리는 이미지 유스케이스가 따로 담당한다.
 */
@Entity(
    tableName = "images",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("bookId"), Index("chapterId"), Index(value = ["relativePath"], unique = true)],
)
data class ImageEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val chapterId: String?,
    val relativePath: String,
    val createdAt: Long,
)

/**
 * 챕터의 이전 버전. 편집 화면에 들어갔다 나오는 한 번(편집 세션)마다 '편집 전' 내용을 하나 남기고,
 * 챕터마다 최근 [com.writingstudio.data.repository.ChapterRepositoryImpl.MAX_VERSIONS] 개만 보관한다.
 * 챕터를 완전히 지우면 함께 지워진다. 백업 파일에는 넣지 않는다.
 */
@Entity(
    tableName = "chapter_versions",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["chapterId", "createdAt"])],
)
data class ChapterVersionEntity(
    @PrimaryKey val id: String,
    val chapterId: String,
    /** 그때의 챕터 제목 */
    val title: String,
    val markdownContent: String,
    val wordCount: Int,
    /** 이 내용이 저장됐던 시각 */
    val savedAt: Long,
    /** 기록을 남긴 시각 (정렬 기준) */
    val createdAt: Long,
    /** [com.writingstudio.domain.model.VersionReason] 의 name */
    val reason: String,
)
