package com.writingstudio.feature.book

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.EmptyState
import com.writingstudio.core.design.LocalImageResolver
import com.writingstudio.core.markdown.ImageReferences
import com.writingstudio.domain.model.BookImage
import com.writingstudio.domain.model.ImageUsage
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ImageRepository
import com.writingstudio.domain.usecase.CleanupUnusedImagesUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookImagesViewModel(
    private val bookId: String,
    private val images: ImageRepository,
    private val books: BookRepository,
    private val cleanupUnused: CleanupUnusedImagesUseCase,
) : ViewModel() {

    data class Item(val image: BookImage, val usage: ImageUsage, val sizeBytes: Long)
    data class UiState(val loading: Boolean = true, val items: List<Item> = emptyList(), val coverPath: String? = null) {
        val unusedCount: Int get() = items.count { !it.usage.isUsed }
    }

    private val refresh = MutableStateFlow(0)
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState> = combine(images.observeImages(bookId), books.observeBook(bookId), refresh) { list, book, _ ->
        list to book?.coverImagePath
    }.mapLatest { (list, cover) ->
        val items = list.map { image ->
            val size = withContext(Dispatchers.IO) { images.resolve(image.relativePath)?.takeIf { it.exists() }?.length() ?: 0L }
            Item(image, images.usageOf(image.relativePath), size)
        }
        UiState(loading = false, items = items, coverPath = cover)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun setAsCover(item: Item) = viewModelScope.launch {
        books.setCover(bookId, item.image.relativePath)
        refresh.value++
        _messages.send("표지로 설정했어요")
    }

    fun delete(item: Item) = viewModelScope.launch {
        // 표지로 쓰는 작품이 있으면 표지를 먼저 비운다
        item.usage.coverOf.forEach { books.setCover(it.id, null) }
        images.delete(item.image.relativePath)
        refresh.value++
        _messages.send("이미지를 삭제했어요")
    }

    fun cleanup() = viewModelScope.launch {
        val removed = cleanupUnused(bookId)
        refresh.value++
        _messages.send(if (removed > 0) "쓰이지 않는 이미지 ${removed}개를 정리했어요" else "정리할 이미지가 없어요")
    }
}

@Composable
fun BookImagesScreen(bookId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "images-$bookId") {
        BookImagesViewModel(bookId, it.imageRepository, it.bookRepository, it.cleanupUnusedImages)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var selected by remember { mutableStateOf<BookImagesViewModel.Item?>(null) }
    var deleteTarget by remember { mutableStateOf<BookImagesViewModel.Item?>(null) }
    var confirmCleanup by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val resolver = LocalImageResolver.current

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            AppTopBar(title = "이미지 관리 (${state.items.size})", onBack = onBack) {
                TextButton(onClick = { confirmCleanup = true }, enabled = state.unusedCount > 0) {
                    Text("미사용 정리")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!state.loading && state.items.isEmpty()) {
            EmptyState(
                icon = AppIcons.PhotoLibrary,
                title = "이미지가 없어요",
                message = "에디터의 이미지 버튼이나 작품 정보의 표지 선택으로 추가할 수 있어요.",
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.items, key = { it.image.id }) { item ->
                Column(Modifier.clip(RoundedCornerShape(6.dp)).clickable { selected = item }) {
                    AsyncImage(
                        model = resolver(item.image.relativePath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.height(4.dp))
                    val label = when {
                        item.image.relativePath == state.coverPath -> "표지"
                        item.usage.isUsed -> "사용 중 ${item.usage.count}"
                        else -> "미사용"
                    }
                    Text(
                        "$label · ${Formatters.fileSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.usage.isUsed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    selected?.let { item ->
        ImageDetailDialog(
            item = item,
            isCover = item.image.relativePath == state.coverPath,
            onDismiss = { selected = null },
            onSetCover = {
                vm.setAsCover(item)
                selected = null
            },
            onCopyMarkdown = {
                copyToClipboard(context, ImageReferences.markdownFor(item.image.relativePath))
                selected = null
            },
            onDelete = {
                selected = null
                deleteTarget = item
            },
        )
    }
    deleteTarget?.let { item ->
        val warning = if (item.usage.isUsed) {
            "이 이미지는 ${item.usage.count}곳에서 쓰이고 있어요. 삭제하면 그 자리에 '이미지를 찾을 수 없습니다'가 표시됩니다."
        } else {
            "어디에서도 쓰이지 않는 이미지입니다."
        }
        ConfirmDialog(
            title = "이미지 삭제",
            message = "$warning 삭제한 이미지는 되돌릴 수 없어요.",
            confirmText = "삭제",
            destructive = true,
            onConfirm = {
                vm.delete(item)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
    if (confirmCleanup) {
        ConfirmDialog(
            title = "미사용 이미지 정리",
            message = "본문과 표지 어디에도 쓰이지 않는 이미지 ${state.unusedCount}개를 삭제합니다.",
            confirmText = "정리",
            destructive = true,
            onConfirm = {
                vm.cleanup()
                confirmCleanup = false
            },
            onDismiss = { confirmCleanup = false },
        )
    }
}

@Composable
private fun ImageDetailDialog(
    item: BookImagesViewModel.Item,
    isCover: Boolean,
    onDismiss: () -> Unit,
    onSetCover: () -> Unit,
    onCopyMarkdown: () -> Unit,
    onDelete: () -> Unit,
) {
    val resolver = LocalImageResolver.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이미지 정보") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().heightIn(max = 280.dp), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = resolver(item.image.relativePath),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                    )
                }
                Text("경로: ${item.image.relativePath}", style = MaterialTheme.typography.bodySmall)
                Text("크기: ${Formatters.fileSize(item.sizeBytes)} · 추가: ${Formatters.date(item.image.createdAt)}", style = MaterialTheme.typography.bodySmall)
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(6.dp)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("사용 위치", style = MaterialTheme.typography.labelMedium)
                        if (!item.usage.isUsed) {
                            Text("없음", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        item.usage.coverOf.forEach {
                            Text("· 표지: ${it.title}", style = MaterialTheme.typography.bodySmall)
                        }
                        item.usage.chapters.forEach {
                            Text("· 챕터: ${it.title}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (item.usage.versionCount > 0) {
                            Text("· 이전 버전 기록 ${item.usage.versionCount}개", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Column {
                    if (!isCover) TextButton(onClick = onSetCover) { Text("이 작품의 표지로 설정") }
                    TextButton(onClick = onCopyMarkdown) { Text("Markdown 코드 복사") }
                    TextButton(onClick = onDelete) { Text("삭제", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText("markdown", text))
}
