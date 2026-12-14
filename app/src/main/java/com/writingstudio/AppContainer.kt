package com.writingstudio

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.datastore.SettingsRepositoryImpl
import com.writingstudio.core.datastore.settingsDataStore
import com.writingstudio.core.pdf.PdfBookExporter
import com.writingstudio.core.storage.ExportFiles
import com.writingstudio.core.storage.ImageImporter
import com.writingstudio.core.storage.ImageStorage
import com.writingstudio.data.backup.BackupManager
import com.writingstudio.data.repository.BookRepositoryImpl
import com.writingstudio.data.repository.ChapterRepositoryImpl
import com.writingstudio.data.repository.ImageRepositoryImpl
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.repository.ImageRepository
import com.writingstudio.domain.repository.SettingsRepository
import com.writingstudio.domain.usecase.CleanupUnusedImagesUseCase
import com.writingstudio.domain.usecase.DeleteBookUseCase
import com.writingstudio.domain.usecase.DeleteChapterUseCase
import com.writingstudio.domain.usecase.ResetDataUseCase
import com.writingstudio.domain.usecase.RestoreVersionUseCase
import com.writingstudio.domain.usecase.SaveChapterContentUseCase
import com.writingstudio.domain.usecase.TrashUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 수동 의존성 주입 컨테이너. 앱 전체에서 하나만 존재한다.
 * (규모에 비해 Hilt 같은 DI 프레임워크는 과하다고 판단)
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** 화면이 사라져도 끝까지 실행돼야 하는 작업(저장 등)용 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase = AppDatabase.create(appContext)
    val imageStorage = ImageStorage(appContext.filesDir)
    val exportFiles = ExportFiles(appContext)

    val settingsRepository: SettingsRepository = SettingsRepositoryImpl(appContext.settingsDataStore)
    val bookRepository: BookRepository = BookRepositoryImpl(database)
    val chapterRepository: ChapterRepository = ChapterRepositoryImpl(database)
    val imageRepository: ImageRepository =
        ImageRepositoryImpl(database, imageStorage, ImageImporter(appContext.contentResolver, imageStorage))

    val saveChapterContent = SaveChapterContentUseCase(chapterRepository)
    val deleteChapter = DeleteChapterUseCase(chapterRepository, imageRepository)
    val deleteBook = DeleteBookUseCase(bookRepository, chapterRepository, imageRepository)
    val cleanupUnusedImages = CleanupUnusedImagesUseCase(imageRepository)
    val trash = TrashUseCase(bookRepository, chapterRepository, deleteBook, deleteChapter)
    val restoreVersion = RestoreVersionUseCase(chapterRepository, saveChapterContent)

    val pdfExporter: PdfBookExporter by lazy { PdfBookExporter(imageStorage) }
    val backupManager: BackupManager by lazy {
        BackupManager(
            db = database,
            imageStorage = imageStorage,
            settingsRepository = settingsRepository,
            workDir = appContext.filesDir,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
        )
    }
    val resetData: ResetDataUseCase by lazy {
        ResetDataUseCase(bookRepository, imageRepository, settingsRepository) {
            backupManager.createSafetyBackup(reason = "reset")
        }
    }

    /** 앱 시작 시 정리 작업: 고아 이미지 파일, 오래된 임시 파일, 중단된 복원 작업 흔적 */
    fun runStartupMaintenance() {
        appScope.launch(Dispatchers.IO) {
            runCatching { backupManager.cleanupLeftovers() }
            runCatching { trash.purgeExpired() }
            runCatching { imageRepository.cleanupOrphanFiles(ORPHAN_GRACE_MILLIS) }
            runCatching { exportFiles.purgeOld() }
        }
    }

    companion object {
        /** 막 가져온 이미지가 DB 등록 전에 지워지지 않도록 두는 유예 시간 */
        const val ORPHAN_GRACE_MILLIS = 60L * 60 * 1000
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer 가 제공되지 않았습니다") }

/** 화면(내비게이션 항목)에 묶인 ViewModel 을 컨테이너 의존성으로 만든다. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}
