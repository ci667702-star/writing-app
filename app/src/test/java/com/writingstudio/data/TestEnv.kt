package com.writingstudio.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.storage.ImageStorage
import com.writingstudio.data.backup.BackupManager
import com.writingstudio.data.repository.BookRepositoryImpl
import com.writingstudio.data.repository.ChapterRepositoryImpl
import com.writingstudio.data.repository.ImageRepositoryImpl
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.repository.SettingsRepository
import com.writingstudio.domain.usecase.DeleteBookUseCase
import com.writingstudio.domain.usecase.DeleteChapterUseCase
import com.writingstudio.domain.usecase.RestoreVersionUseCase
import com.writingstudio.domain.usecase.SaveChapterContentUseCase
import com.writingstudio.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.nio.file.Files

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<AppSettings> = state
    override suspend fun current(): AppSettings = state.value
    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        state.value = transform(state.value)
    }
    override suspend fun replace(settings: AppSettings) {
        state.value = settings
    }
}

/** 메모리 DB + 임시 폴더로 만든 테스트용 앱 구성 */
class TestEnv : AutoCloseable {
    private val context: Context = ApplicationProvider.getApplicationContext()
    var now = 1_000_000L
    val clock = { now }

    val root: File = Files.createTempDirectory("ws-test").toFile()
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val storage = ImageStorage(root)
    val settings = FakeSettingsRepository()

    val books = BookRepositoryImpl(db, clock)
    val chapters = ChapterRepositoryImpl(db, clock)
    val images = ImageRepositoryImpl(db, storage, importer = null, clock = clock)

    val saveContent = SaveChapterContentUseCase(chapters)
    val deleteChapter = DeleteChapterUseCase(chapters, images)
    val deleteBook = DeleteBookUseCase(books, chapters, images)
    val trash = TrashUseCase(books, chapters, deleteBook, deleteChapter, clock)
    val restoreVersion = RestoreVersionUseCase(chapters, saveContent)

    val backup = BackupManager(db, storage, settings, root, "1.0.0-test", 1, clock)

    /** 앱 저장소에 이미지 파일을 하나 만든다 (실제 이미지일 필요는 없음) */
    fun createImageFile(name: String, bytes: ByteArray = byteArrayOf(1, 2, 3)): String {
        val path = "images/$name"
        storage.writeAtomically(path) { it.write(bytes) }
        return path
    }

    fun fileExists(path: String): Boolean = storage.resolve(path)?.isFile == true

    override fun close() {
        db.close()
        root.deleteRecursively()
    }
}
