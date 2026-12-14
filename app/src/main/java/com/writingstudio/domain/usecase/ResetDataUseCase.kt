package com.writingstudio.domain.usecase

import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ImageRepository
import com.writingstudio.domain.repository.SettingsRepository

/**
 * 모든 작품·챕터·이미지 삭제. 설정은 유지한다.
 *
 * 되돌릴 수 있도록 먼저 안전 백업을 만든다. 안전 백업이 실패하면 아무것도 지우지 않는다.
 */
class ResetDataUseCase(
    private val books: BookRepository,
    private val images: ImageRepository,
    private val settings: SettingsRepository,
    private val createSafetyBackup: suspend () -> Unit,
) {
    suspend operator fun invoke() {
        createSafetyBackup()
        for (book in books.getAllBooks()) {
            books.deleteBookRecords(book.id)
        }
        images.cleanupOrphanFiles(graceMillis = 0)
        settings.update { it.copy(lastEditedChapterId = null) }
    }
}
