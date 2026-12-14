package com.writingstudio.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.database.Migrations
import com.writingstudio.data.repository.BookRepositoryImpl
import com.writingstudio.data.repository.ChapterRepositoryImpl
import com.writingstudio.domain.model.VersionReason
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * 이전 버전 앱이 만든 DB(스키마 1)를 지금 앱이 열 때 원고가 그대로 남는지 확인한다.
 * Room 은 마이그레이션 뒤 실제 테이블 구조가 기대와 다르면 예외를 던지므로 SQL 오타도 여기서 잡힌다.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun createVersion1Database(name: String) {
        context.deleteDatabase(name)
        val schema = JSONObject(File("schemas/com.writingstudio.core.database.AppDatabase/1.json").readText())
            .getJSONObject("database")
        val db = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.execSQL(
            "INSERT INTO books (id, title, author, description, authorNote, coverImagePath, genre, status, createdAt, updatedAt, sortOrder) " +
                "VALUES ('b1', '옛 작품', '나', '', '', NULL, NULL, 'ONGOING', 1, 2, 0)",
        )
        db.execSQL(
            "INSERT INTO chapters (id, bookId, title, markdownContent, sortOrder, wordCount, createdAt, updatedAt) " +
                "VALUES ('c1', 'b1', '1화', '옛날에 쓴 본문', 0, 7, 1, 2)",
        )
        db.version = 1
        db.close()
    }

    @Test
    fun `migrating 1 to 2 keeps manuscripts and enables trash and versions`() = runBlocking {
        val name = "migration-test.db"
        createVersion1Database(name)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val books = BookRepositoryImpl(db)
            val chapters = ChapterRepositoryImpl(db)
            assertEquals("옛날에 쓴 본문", chapters.getChapter("c1")!!.markdownContent)
            assertEquals(listOf("옛 작품"), books.observeBookSummaries().first().map { it.book.title })

            assertTrue(chapters.addVersion("c1", "1화", "더 옛날 본문", 6, 1, VersionReason.BEFORE_EDIT))
            books.moveToTrash("b1")
            assertEquals(listOf("b1"), books.observeTrash().first().map { it.id })
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
