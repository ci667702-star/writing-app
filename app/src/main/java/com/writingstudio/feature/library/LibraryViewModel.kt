package com.writingstudio.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.model.LibraryLayout
import com.writingstudio.domain.model.LibrarySort
import com.writingstudio.domain.model.RecentChapter
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.repository.SettingsRepository
import com.writingstudio.domain.usecase.TrashUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

class LibraryViewModel(
    private val books: BookRepository,
    chapters: ChapterRepository,
    private val settings: SettingsRepository,
    private val trash: TrashUseCase,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val books: List<BookSummary> = emptyList(),
        val layout: LibraryLayout = LibraryLayout.GRID,
        val sort: LibrarySort = LibrarySort.UPDATED,
        val recent: RecentChapter? = null,
        val showHelpTip: Boolean = false,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recent = settings.settings
        .map { it.lastEditedChapterId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else chapters.observeRecent(id) }

    val state: StateFlow<UiState> = combine(books.observeBookSummaries(), settings.settings, recent) { list, s, r ->
        UiState(
            loading = false,
            books = sortBooks(list, s.librarySort),
            layout = s.libraryLayout,
            sort = s.librarySort,
            recent = r,
            showHelpTip = !s.helpSeen,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun toggleLayout() = viewModelScope.launch {
        settings.update {
            it.copy(libraryLayout = if (it.libraryLayout == LibraryLayout.GRID) LibraryLayout.LIST else LibraryLayout.GRID)
        }
    }

    fun setSort(sort: LibrarySort) = viewModelScope.launch { settings.update { it.copy(librarySort = sort) } }

    fun dismissHelpTip() = viewModelScope.launch { settings.update { it.copy(helpSeen = true) } }

    /** 휴지통으로 옮긴다 (되살릴 수 있음) */
    fun deleteBook(id: String) = viewModelScope.launch { trash.trashBook(id) }

    fun restoreBook(id: String) = viewModelScope.launch { trash.restoreBook(id) }

    fun saveManualOrder(orderedIds: List<String>) = viewModelScope.launch { books.reorderBooks(orderedIds) }

    companion object {
        private val collator: Collator = Collator.getInstance(Locale.KOREAN)

        fun sortBooks(list: List<BookSummary>, sort: LibrarySort): List<BookSummary> = when (sort) {
            LibrarySort.UPDATED -> list.sortedByDescending { it.book.updatedAt }
            LibrarySort.CREATED -> list.sortedByDescending { it.book.createdAt }
            LibrarySort.TITLE -> list.sortedWith { a, b -> collator.compare(a.book.title, b.book.title) }
            LibrarySort.MANUAL -> list.sortedBy { it.book.sortOrder }
        }
    }
}
