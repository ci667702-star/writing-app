package com.writingstudio.feature.book

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.writingstudio.data.local.normalizeTags
import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.BookStatus
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ImageRepository
import com.writingstudio.domain.repository.SettingsRepository
import kotlinx.coroutines.launch

/**
 * 작품 생성/수정 폼. 짧은 입력값이라 Compose 상태를 ViewModel 이 직접 들고 있어
 * 화면 회전에도 입력이 유지된다.
 */
class BookEditViewModel(
    private val bookId: String?,
    private val books: BookRepository,
    private val images: ImageRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    val isNew: Boolean = bookId == null

    var loading by mutableStateOf(true)
        private set
    var saving by mutableStateOf(false)
        private set
    var importingCover by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    var title by mutableStateOf("")
    var author by mutableStateOf("")
    var genre by mutableStateOf("")
    var description by mutableStateOf("")
    var authorNote by mutableStateOf("")
    var status by mutableStateOf(BookStatus.ONGOING)
    var coverPath by mutableStateOf<String?>(null)
        private set
    val tags = mutableStateListOf<String>()
    var tagInput by mutableStateOf("")
    var titleError by mutableStateOf(false)
        private set

    private var initial: BookDraft? = null

    init {
        viewModelScope.launch {
            if (bookId != null) {
                val book = books.getBook(bookId)
                if (book != null) {
                    title = book.title
                    author = book.author
                    genre = book.genre.orEmpty()
                    description = book.description
                    authorNote = book.authorNote
                    status = book.status
                    coverPath = book.coverImagePath
                    tags.addAll(book.tags)
                }
            } else {
                author = settings.current().defaultAuthor
            }
            initial = draft()
            loading = false
        }
    }

    private fun draft() = BookDraft(
        title = title,
        author = author,
        description = description,
        authorNote = authorNote,
        coverImagePath = coverPath,
        genre = genre.ifBlank { null },
        status = status,
        tags = tags.toList() + pendingTags(),
    )

    private fun pendingTags(): List<String> = tagInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun hasChanges(): Boolean = !loading && draft() != initial

    fun onTitleChange(value: String) {
        title = value
        if (value.isNotBlank()) titleError = false
    }

    /** 입력창의 값을 태그로 확정 (쉼표로 여러 개 입력 가능) */
    fun commitTagInput() {
        val merged = normalizeTags(tags.toList() + pendingTags())
        tags.clear()
        tags.addAll(merged)
        tagInput = ""
    }

    fun onTagInputChange(value: String) {
        tagInput = value
        if (value.endsWith(",")) commitTagInput()
    }

    fun removeTag(tag: String) {
        tags.remove(tag)
    }

    fun pickCover(uri: Uri) = viewModelScope.launch {
        importingCover = true
        try {
            // 파일만 먼저 복사해 둔다. DB 등록은 저장할 때 (취소하면 고아 파일로 남아 나중에 자동 정리됨)
            coverPath = images.importToStorage(uri)
        } catch (e: Exception) {
            message = "표지 이미지를 가져오지 못했어요: ${e.message.orEmpty()}"
        } finally {
            importingCover = false
        }
    }

    fun removeCover() {
        coverPath = null
    }

    fun consumeMessage() {
        message = null
    }

    fun save(onSaved: (String) -> Unit) {
        if (saving) return
        if (title.isBlank()) {
            titleError = true
            return
        }
        commitTagInput()
        saving = true
        viewModelScope.launch {
            try {
                val draft = draft()
                val id = if (bookId == null) {
                    books.createBook(draft)
                } else {
                    books.updateBook(bookId, draft)
                    bookId
                }
                draft.coverImagePath?.let { images.register(id, null, it) }
                initial = draft
                onSaved(id)
            } catch (e: Exception) {
                message = "저장하지 못했어요: ${e.message.orEmpty()}"
            } finally {
                saving = false
            }
        }
    }
}
