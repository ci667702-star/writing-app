package com.writingstudio.feature.book

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.usecase.DeleteBookUseCase
import com.writingstudio.domain.usecase.DeleteChapterUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BookDetailViewModel(
    private val bookId: String,
    books: BookRepository,
    private val chapters: ChapterRepository,
    private val deleteChapterUseCase: DeleteChapterUseCase,
    private val deleteBookUseCase: DeleteBookUseCase,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val book: Book? = null,
        val chapters: List<ChapterMeta> = emptyList(),
    ) {
        val totalChars: Int get() = chapters.sumOf { it.wordCount }
    }

    sealed interface Event {
        data class OpenChapter(val chapterId: String) : Event
        data object Closed : Event
    }

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    val state: StateFlow<UiState> = combine(books.observeBook(bookId), chapters.observeChapters(bookId)) { book, list ->
        UiState(loading = false, book = book, chapters = list)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun suggestedChapterTitle(): String = "챕터 ${state.value.chapters.size + 1}"

    fun addChapter(title: String) = viewModelScope.launch {
        val id = chapters.createChapter(bookId, title.ifBlank { suggestedChapterTitle() })
        _events.send(Event.OpenChapter(id))
    }

    fun renameChapter(id: String, title: String) = viewModelScope.launch {
        if (title.isNotBlank()) chapters.renameChapter(id, title)
    }

    fun deleteChapter(id: String) = viewModelScope.launch { deleteChapterUseCase(id) }

    /** 메뉴의 '위로/아래로 이동' */
    fun moveChapter(id: String, delta: Int) = viewModelScope.launch {
        val ids = state.value.chapters.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return@launch
        ids.add(to, ids.removeAt(from))
        chapters.reorderChapters(bookId, ids)
    }

    /** 드래그 앤 드롭이 끝났을 때 */
    fun saveOrder(orderedIds: List<String>) = viewModelScope.launch {
        if (orderedIds != state.value.chapters.map { it.id }) chapters.reorderChapters(bookId, orderedIds)
    }

    fun deleteBook() = viewModelScope.launch {
        deleteBookUseCase(bookId)
        _events.send(Event.Closed)
    }
}
