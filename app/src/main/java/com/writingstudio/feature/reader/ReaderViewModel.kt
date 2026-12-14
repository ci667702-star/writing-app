package com.writingstudio.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.writingstudio.core.markdown.MarkdownParser
import com.writingstudio.core.markdown.MdBlock
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderViewModel(
    initialChapterId: String,
    private val chapters: ChapterRepository,
    private val books: BookRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val missing: Boolean = false,
        val chapterId: String = "",
        val bookTitle: String = "",
        val chapterTitle: String = "",
        val index: Int = 0,
        val count: Int = 0,
        val blocks: List<MdBlock> = emptyList(),
        val previousId: String? = null,
        val nextId: String? = null,
    )

    private val currentId = MutableStateFlow(initialChapterId)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState> = currentId
        .mapLatest { id -> load(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private suspend fun load(id: String): UiState {
        val chapter = chapters.getChapter(id) ?: return UiState(loading = false, missing = true)
        val metas = chapters.getChapterMetas(chapter.bookId)
        val index = metas.indexOfFirst { it.id == id }.coerceAtLeast(0)
        val book = books.getBook(chapter.bookId)
        val blocks = withContext(Dispatchers.Default) { MarkdownParser.parse(chapter.markdownContent) }
        return UiState(
            loading = false,
            chapterId = id,
            bookTitle = book?.title.orEmpty(),
            chapterTitle = chapter.title,
            index = index,
            count = metas.size,
            blocks = blocks,
            previousId = metas.getOrNull(index - 1)?.id,
            nextId = metas.getOrNull(index + 1)?.id,
        )
    }

    fun goTo(chapterId: String) {
        currentId.value = chapterId
    }

    fun saveSettings(settings: AppSettings) = viewModelScope.launch {
        settingsRepository.update {
            it.copy(
                readerFont = settings.readerFont,
                readerFontSize = settings.readerFontSize,
                readerLineSpacing = settings.readerLineSpacing,
                readerMarginDp = settings.readerMarginDp,
                readerMaxWidthDp = settings.readerMaxWidthDp,
                readerTheme = settings.readerTheme,
            )
        }
    }
}
