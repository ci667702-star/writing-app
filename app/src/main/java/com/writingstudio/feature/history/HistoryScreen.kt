package com.writingstudio.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.writingstudio.core.markdown.MarkdownParser
import com.writingstudio.core.markdown.MdBlock
import com.writingstudio.core.markdown.markdownItems
import com.writingstudio.data.repository.ChapterRepositoryImpl
import com.writingstudio.domain.model.ChapterVersionMeta
import com.writingstudio.feature.settings.uiMarkdownStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 챕터의 이전 버전 기록.
 * @param chapterId null 이면 모든 챕터의 기록 (서랍 메뉴), 아니면 그 챕터만 (편집 화면 메뉴)
 */
class HistoryViewModel(private val chapterId: String?, container: AppContainer) : ViewModel() {
    private val chapters = container.chapterRepository
    private val restoreVersion = container.restoreVersion

    val versions: StateFlow<List<ChapterVersionMeta>?> = chapters.observeVersions(chapterId)
        .map<List<ChapterVersionMeta>, List<ChapterVersionMeta>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    data class Preview(val meta: ChapterVersionMeta, val blocks: List<MdBlock>?)

    private val _preview = MutableStateFlow<Preview?>(null)
    val preview: StateFlow<Preview?> = _preview.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun openPreview(meta: ChapterVersionMeta) {
        _preview.value = Preview(meta, null)
        viewModelScope.launch {
            val version = chapters.getVersion(meta.id)
            val blocks = withContext(Dispatchers.Default) { MarkdownParser.parse(version?.markdownContent.orEmpty()) }
            if (_preview.value?.meta?.id == meta.id) _preview.value = Preview(meta, blocks)
        }
    }

    fun closePreview() {
        _preview.value = null
    }

    /** 편집 화면 밖에서 되돌리기: DB 의 본문을 바꾼다 (지금 본문은 '되돌리기 전' 버전으로 남음) */
    fun restore(meta: ChapterVersionMeta) = viewModelScope.launch {
        _preview.value = null
        val ok = restoreVersion(meta.id)
        _messages.send(if (ok) "'${meta.chapterTitle}'을(를) 이 버전으로 되돌렸어요" else "되돌리지 못했어요")
    }
}

@Composable
fun HistoryScreen(
    chapterId: String?,
    onBack: () -> Unit,
    /** 편집 화면에서 열었을 때: 되돌리기는 편집 화면이 맡는다 (실행 취소 가능) */
    onRestoreInEditor: ((String) -> Unit)?,
) {
    val vm = appViewModel(key = "history-${chapterId ?: "all"}") { HistoryViewModel(chapterId, it) }
    val versions by vm.versions.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmTarget by remember { mutableStateOf<ChapterVersionMeta?>(null) }

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val list = versions
    val title = if (chapterId == null) {
        "기록"
    } else {
        list?.firstOrNull()?.let { "'${it.chapterTitle}' 이전 버전" } ?: "이전 버전"
    }
    Scaffold(
        topBar = { AppTopBar(title = title, onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding))
            list.isEmpty() -> EmptyState(
                icon = AppIcons.History,
                title = "아직 기록이 없어요",
                message = "챕터를 편집하고 나오면 편집하기 전 내용이 여기에 남아요. " +
                    "챕터마다 최근 ${ChapterRepositoryImpl.MAX_VERSIONS}개까지 보관해요.",
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> LazyColumn(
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
                            "편집 화면에 들어갔다 나올 때마다 편집하기 전 내용이 하나씩 남아요. " +
                                "챕터마다 최근 ${ChapterRepositoryImpl.MAX_VERSIONS}개까지, 최신순으로 보관해요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
                items(list, key = { it.id }) { meta ->
                    VersionRow(meta = meta, showChapter = chapterId == null, onClick = { vm.openPreview(meta) })
                }
            }
        }
    }

    preview?.let { current ->
        VersionPreviewDialog(
            preview = current,
            onDismiss = { vm.closePreview() },
            onRestore = { confirmTarget = current.meta },
        )
    }

    confirmTarget?.let { meta ->
        ConfirmDialog(
            title = "이 버전으로 되돌릴까요?",
            message = "'${meta.chapterTitle}'의 본문을 ${Formatters.dateTime(meta.savedAt)}에 저장된 내용으로 바꿔요. " +
                "지금 내용은 기록에 '되돌리기 전'으로 남겨 둘게요.",
            confirmText = "되돌리기",
            onConfirm = {
                confirmTarget = null
                if (onRestoreInEditor != null) {
                    vm.closePreview()
                    onRestoreInEditor(meta.id)
                } else {
                    vm.restore(meta)
                }
            },
            onDismiss = { confirmTarget = null },
        )
    }
}

@Composable
private fun VersionRow(meta: ChapterVersionMeta, showChapter: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (showChapter) meta.chapterTitle else Formatters.dateTime(meta.savedAt),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val parts = buildList {
                if (showChapter) {
                    add(meta.bookTitle)
                    add(Formatters.dateTime(meta.savedAt))
                }
                add(Formatters.chars(meta.wordCount))
                add(meta.reason.label)
                if (meta.versionTitle != meta.chapterTitle) add("당시 제목 '${meta.versionTitle}'")
            }
            Text(
                parts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VersionPreviewDialog(
    preview: HistoryViewModel.Preview,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    AppTopBar(title = Formatters.dateTime(preview.meta.savedAt) + " 버전", onBack = onDismiss)
                },
                bottomBar = {
                    Column(Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Button(
                            onClick = onRestore,
                            enabled = preview.blocks != null,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        ) { Text("이 버전으로 되돌리기") }
                    }
                },
            ) { padding ->
                val blocks = preview.blocks
                if (blocks == null) {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    return@Scaffold
                }
                val style = uiMarkdownStyle()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
                ) {
                    item(key = "meta") {
                        Text(
                            "${preview.meta.versionTitle} · ${Formatters.chars(preview.meta.wordCount)} · ${preview.meta.reason.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    if (blocks.isEmpty()) {
                        item(key = "empty") { Text("(빈 본문)", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    markdownItems(
                        blocks = blocks,
                        style = style,
                        itemModifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }
}
