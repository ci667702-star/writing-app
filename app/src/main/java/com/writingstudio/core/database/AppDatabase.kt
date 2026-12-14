package com.writingstudio.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BookEntity::class, ChapterEntity::class, TagEntity::class, ImageEntity::class, ChapterVersionEntity::class],
    version = AppDatabase.SCHEMA_VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun chapterDao(): ChapterDao
    abstract fun tagDao(): TagDao
    abstract fun imageDao(): ImageDao
    abstract fun versionDao(): VersionDao

    companion object {
        const val NAME = "writing_studio.db"

        /** 스키마 버전. 백업 manifest의 dataVersion 으로도 기록된다. */
        const val SCHEMA_VERSION = 2

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                // fallbackToDestructiveMigration 은 사용하지 않는다: 원고가 지워지느니 앱이 실패하는 편이 낫다.
                .build()
    }
}

/**
 * 스키마를 바꿀 때:
 * 1. Entity 수정 후 [AppDatabase.SCHEMA_VERSION] 을 1 올린다.
 * 2. 여기에 Migration(old, new) 을 추가한다. (app/schemas 에 내보낸 JSON으로 변경점을 확인)
 * 3. 백업 복원 코드(BackupManager)가 이전 dataVersion 을 읽을 수 있는지 확인한다.
 */
object Migrations {
    /** 1 → 2: 휴지통(deletedAt)과 챕터 버전 기록 */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `books` ADD COLUMN `deletedAt` INTEGER")
            db.execSQL("ALTER TABLE `chapters` ADD COLUMN `deletedAt` INTEGER")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chapter_versions` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `markdownContent` TEXT NOT NULL, `wordCount` INTEGER NOT NULL, " +
                    "`savedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `reason` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chapter_versions_chapterId_createdAt` " +
                    "ON `chapter_versions` (`chapterId`, `createdAt`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
