package com.writingstudio.feature.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.writingstudio.AppContainer
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.EmptyState
import com.writingstudio.core.design.SectionHeader
import com.writingstudio.domain.model.TrashedBook
import com.writingstudio.domain.model.TrashedChapter
import com.writingstudio.domain.usecase.TrashUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrashViewModel(container: AppContainer) : ViewModel() {
    private val trash = container.trash
    private val appScope = container.appScope

    data class UiState(
        val loading: Boolean = true,
        val books: List<TrashedBook> = emptyList(),
        val chapters: List<TrashedChapter> = emptyList(),
    ) {
        val isEmpty: Boolean get() = books.isEmpty() && chapters.isEmpty()
        val count: Int get() = books.size + chapters.size
    }

    val state: StateFlow<UiState> =
        combine(container.bookRepository.observeTrash(), container.chapterRepository.observeTrash()) { books, chapters ->
            UiState(loading = false, books = books, chapters = chapters)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun restoreBook(item: TrashedBook) = viewModelScope.launch {
        trash.restoreBook(item.id)
        _messages.send("'${item.title}'을(를) 서재로 되살렸어요")
    }

    fun restoreChapter(item: TrashedChapter) = viewModelScope.launch {
        trash.restoreChapter(item.id)
        _messages.send("'${item.title}'을(를) '${item.bookTitle}'에 되살렸어요")
    }

    // 완전 삭제는 화면을 나가도 끝까지 진행되도록 앱 스코프에서
    fun purgeBook(item: TrashedBook) = appScope.launch {
        trash.purgeBook(item.id)
        _messages.send("완전히 삭제했어요")
    }

    fun purgeChapter(item: TrashedChapter) = appScope.launch {
        trash.purgeChapter(item.id)
        _messages.send("완전히 삭제했어요")
    }

    fun emptyTrash() = appScope.launch {
        val count = trash.emptyTrash()
        _messages.send("휴지통을 비웠어요 (${count}개)")
    }
}

private sealed interface PendingPurge {
    data class Book(val item: TrashedBook) : PendingPurge
    data class Chapter(val item: TrashedChapter) : PendingPurge
    data object All : PendingPurge
}

@Composable
fun TrashScreen(onBack: () -> Unit) {
    val vm = appViewModel { TrashViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pending by remember { mutableStateOf<PendingPurge?>(null) }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            AppTopBar(title = "휴지통", onBack = onBack) {
                TextButton(onClick = { pending = PendingPurge.All }, enabled = !state.isEmpty) {
                    Text("비우기", color = if (state.isEmpty) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error)
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.loading) return@Scaffold
        if (state.isEmpty) {
            EmptyState(
                icon = AppIcons.Delete,
                title = "휴지통이 비어 있어요",
                message = "지운 작품과 챕터는 ${TrashUseCase.RETENTION_DAYS}일 동안 여기에 보관돼요.",
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item(key = "info") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        "휴지통에 들어간 지 ${TrashUseCase.RETENTION_DAYS}일이 지나면 자동으로 완전히 삭제돼요. " +
                            "완전히 삭제하면 그 글에만 쓰인 이미지도 함께 지워집니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            if (state.books.isNotEmpty()) {
                item(key = "books-title") { SectionHeader("작품 ${state.books.size}") }
                items(state.books, key = { "b-" + it.id }) { book ->
                    TrashRow(
                        title = book.title,
                        subtitle = "챕터 ${book.chapterCount}개 · ${Formatters.relative(book.deletedAt)} 삭제",
                        onRestore = { vm.restoreBook(book) },
                        onPurge = { pending = PendingPurge.Book(book) },
                    )
                }
            }
            if (state.chapters.isNotEmpty()) {
                item(key = "chapters-title") { SectionHeader("챕터 ${state.chapters.size}") }
                items(state.chapters, key = { "c-" + it.id }) { chapter ->
                    TrashRow(
                        title = chapter.title,
                        subtitle = "${chapter.bookTitle} · ${Formatters.chars(chapter.wordCount)} · ${Formatters.relative(chapter.deletedAt)} 삭제",
                        onRestore = { vm.restoreChapter(chapter) },
                        onPurge = { pending = PendingPurge.Chapter(chapter) },
                    )
                }
            }
        }
    }

    pending?.let { target ->
        val (title, message) = when (target) {
            is PendingPurge.Book -> "작품 완전히 삭제" to
                "'${target.item.title}'과(와) 챕터 ${target.item.chapterCount}개를 완전히 삭제해요. 되돌릴 수 없어요."
            is PendingPurge.Chapter -> "챕터 완전히 삭제" to
                "'${target.item.title}'을(를) 완전히 삭제해요. 되돌릴 수 없어요."
            PendingPurge.All -> "휴지통 비우기" to
                "휴지통에 있는 ${state.count}개를 모두 완전히 삭제해요. 되돌릴 수 없어요."
        }
        ConfirmDialog(
            title = title,
            message = message,
            confirmText = "완전히 삭제",
            destructive = true,
            onConfirm = {
                pending = null
                when (target) {
                    is PendingPurge.Book -> vm.purgeBook(target.item)
                    is PendingPurge.Chapter -> vm.purgeChapter(target.item)
                    PendingPurge.All -> vm.emptyTrash()
                }
            },
            onDismiss = { pending = null },
        )
    }
}

@Composable
private fun TrashRow(title: String, subtitle: String, onRestore: () -> Unit, onPurge: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = onRestore) { Text("되살리기") }
        IconButton(onClick = onPurge) {
            Icon(
                AppIcons.DeleteForever,
                contentDescription = "$title 완전히 삭제",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
