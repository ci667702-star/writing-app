package com.writingstudio.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [BookEntity::class, ChapterEntity::class, TagEntity::class, ImageEntity::class],
    version = AppDatabase.SCHEMA_VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun chapterDao(): ChapterDao
    abstract fun tagDao(): TagDao
    abstract fun imageDao(): ImageDao

    companion object {
        const val NAME = "writing_studio.db"

        /** 스키마 버전. 백업 manifest의 dataVersion 으로도 기록된다. */
        const val SCHEMA_VERSION = 1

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
    val ALL: Array<Migration> = arrayOf()
}
