package com.writingstudio.feature.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.writingstudio.core.markdown.ImageReferences
import com.writingstudio.core.markdown.MarkdownParser
import com.writingstudio.core.markdown.MdBlock
import com.writingstudio.core.markdown.TextCounter
import com.writingstudio.core.markdown.TextStats
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import com.writingstudio.domain.repository.ImageRepository
import com.writingstudio.domain.repository.SettingsRepository
import com.writingstudio.domain.usecase.SaveChapterContentUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class EditorViewModel(
    private val chapterId: String,
    private val chapters: ChapterRepository,
    private val books: BookRepository,
    private val images: ImageRepository,
    private val settingsRepository: SettingsRepository,
    private val saveChapterContent: SaveChapterContentUseCase,
    /** 화면을 나가도 저장이 끝까지 실행되도록 앱 수명 스코프에서 저장한다 */
    private val appScope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    sealed interface SaveState {
        data class Saved(val at: Long?) : SaveState
        data object Dirty : SaveState
        data object Saving : SaveState
        data class Failed(val reason: String) : SaveState
    }

    data class UiState(
        val loading: Boolean = true,
        val missing: Boolean = false,
        val bookId: String = "",
        val bookTitle: String = "",
        val chapterTitle: String = "",
        val stats: TextStats = TextStats.EMPTY,
        val saveState: SaveState = SaveState.Saved(null),
        val previewBlocks: List<MdBlock>? = null,
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
        val importingImage: Boolean = false,
    ) {
        val isPreview: Boolean get() = previewBlocks != null
    }

    sealed interface Event {
        data class InsertImage(val markdown: String) : Event
        data class Message(val text: String) : Event
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val history = EditHistory()

    /** EditText 의 최신 텍스트. 입력 스레드(메인)에서 쓰고 저장 코루틴에서 읽는다. */
    @Volatile
    var text: String = ""
        private set

    /** 화면 회전 후 커서 복원용 */
    var selection: Pair<Int, Int> = 0 to 0
        private set

    private var savedText: String = ""
    private val saveMutex = Mutex()
    private var autosaveJob: Job? = null
    private var statsJob: Job? = null

    init {
        history.onChanged = {
            _state.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }
        }
        viewModelScope.launch {
            val chapter = chapters.getChapter(chapterId)
            if (chapter == null) {
                _state.update { it.copy(loading = false, missing = true) }
                return@launch
            }
            val book = books.getBook(chapter.bookId)
            text = chapter.markdownContent
            savedText = chapter.markdownContent
            val stats = withContext(Dispatchers.Default) { TextCounter.count(chapter.markdownContent) }
            _state.update {
                it.copy(
                    loading = false,
                    bookId = chapter.bookId,
                    bookTitle = book?.title.orEmpty(),
                    chapterTitle = chapter.title,
                    stats = stats,
                    saveState = SaveState.Saved(chapter.updatedAt),
                )
            }
            settingsRepository.update { it.copy(lastEditedChapterId = chapterId) }
        }
        // 제목 변경 반영 (본문은 읽지 않는 가벼운 흐름)
        viewModelScope.launch {
            chapters.observeChapterMeta(chapterId).filterNotNull().collect { meta ->
                _state.update { it.copy(chapterTitle = meta.title) }
            }
        }
    }

    fun onTextChanged(newText: String) {
        if (newText == text) return
        text = newText
        if (_state.value.saveState != SaveState.Dirty) _state.update { it.copy(saveState = SaveState.Dirty) }
        scheduleStats()
        if (settings.value.autosaveEnabled) scheduleAutosave()
    }

    fun onSelectionChanged(start: Int, end: Int) {
        selection = start to end
    }

    private fun scheduleStats() {
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            delay(STATS_DEBOUNCE_MILLIS)
            val snapshot = text
            val stats = withContext(Dispatchers.Default) { TextCounter.count(snapshot) }
            _state.update { it.copy(stats = stats) }
        }
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(settings.value.autosaveDelaySeconds.coerceAtLeast(1) * 1_000L)
            save()
        }
    }

    /** 지금 바로 저장. 화면 이탈·백그라운드 전환 시 호출된다. */
    fun save(): Job = appScope.launch { saveInternal() }

    private suspend fun saveInternal() = saveMutex.withLock {
        if (_state.value.loading || _state.value.missing) return@withLock
        val snapshot = text
        if (snapshot == savedText) {
            if (_state.value.saveState !is SaveState.Saved) {
                _state.update { it.copy(saveState = SaveState.Saved(clock())) }
            }
            return@withLock
        }
        _state.update { it.copy(saveState = SaveState.Saving) }
        try {
            val stats = saveChapterContent(chapterId, snapshot)
            if (stats == null) {
                _state.update { it.copy(saveState = SaveState.Failed("챕터가 삭제되었습니다")) }
                return@withLock
            }
            savedText = snapshot
            _state.update {
                it.copy(
                    stats = if (text == snapshot) stats else it.stats,
                    saveState = if (text == snapshot) SaveState.Saved(clock()) else SaveState.Dirty,
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(saveState = SaveState.Failed(e.message ?: "알 수 없는 오류")) }
        }
    }

    fun togglePreview() {
        if (_state.value.isPreview) {
            _state.update { it.copy(previewBlocks = null) }
        } else {
            viewModelScope.launch {
                val snapshot = text
                val blocks = withContext(Dispatchers.Default) { MarkdownParser.parse(snapshot) }
                _state.update { it.copy(previewBlocks = blocks) }
            }
        }
    }

    fun renameChapter(title: String) = viewModelScope.launch {
        if (title.isNotBlank()) chapters.renameChapter(chapterId, title)
    }

    /** 갤러리 이미지를 앱 저장소로 복사·등록한 뒤 본문에 넣을 Markdown 을 보낸다. */
    fun importImage(uri: Uri) = viewModelScope.launch {
        val bookId = _state.value.bookId
        if (bookId.isEmpty()) return@launch
        _state.update { it.copy(importingImage = true) }
        try {
            val path = images.importToStorage(uri)
            images.register(bookId, chapterId, path)
            _events.send(Event.InsertImage(ImageReferences.markdownFor(path)))
        } catch (e: Exception) {
            _events.send(Event.Message("이미지를 가져오지 못했어요: ${e.message.orEmpty()}"))
        } finally {
            _state.update { it.copy(importingImage = false) }
        }
    }

    override fun onCleared() {
        // viewModelScope 는 이미 취소됐으므로 앱 스코프에서 마지막 저장
        appScope.launch { saveInternal() }
        super.onCleared()
    }

    companion object {
        private const val STATS_DEBOUNCE_MILLIS = 400L
    }
}
