package com.writingstudio.feature.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.TextInputDialog
import com.writingstudio.core.design.toFontFamily
import com.writingstudio.core.markdown.MarkdownStyle
import com.writingstudio.core.markdown.MdBlock
import com.writingstudio.core.markdown.TextStats
import com.writingstudio.core.markdown.markdownItems
import com.writingstudio.domain.model.AppSettings
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    chapterId: String,
    initialQuery: String?,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenHistory: (String) -> Unit,
    /** 이전 버전 화면에서 '되돌리기'를 고른 버전 id (처리하면 [onRestoreHandled]) */
    restoreVersionId: String?,
    onRestoreHandled: () -> Unit,
) {
    val vm = appViewModel(key = "editor-$chapterId") {
        EditorViewModel(
            chapterId = chapterId,
            chapters = it.chapterRepository,
            books = it.bookRepository,
            images = it.imageRepository,
            settingsRepository = it.settingsRepository,
            saveChapterContent = it.saveChapterContent,
            appScope = it.appScope,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val controller = remember(vm) { MarkdownEditorController(vm.history) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var menuOpen by remember { mutableStateOf(false) }
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var showToolbarSettings by rememberSaveable { mutableStateOf(false) }
    // 보기 모드에서도 맨 위로·맨 아래로를 쓸 수 있도록 여기서 들고 있는다
    val previewListState = rememberLazyListState()
    var findOpen by rememberSaveable { mutableStateOf(initialQuery != null) }
    var query by rememberSaveable { mutableStateOf(initialQuery.orEmpty()) }
    var matches by remember { mutableStateOf(emptyList<Int>()) }
    var matchIndex by remember { mutableIntStateOf(0) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importImage(it) }
    }

    // 앱이 백그라운드로 가면 바로 저장
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.save() }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is EditorViewModel.Event.InsertImage -> controller.insertBlock(event.markdown)
                is EditorViewModel.Event.Message -> snackbar.showSnackbar(event.text)
                is EditorViewModel.Event.ReplaceAll -> {
                    // 이전 화면에서 돌아온 직후라 편집기가 아직 붙지 않았을 수 있다
                    var applied = controller.replaceAll(event.markdown)
                    repeat(10) { if (!applied) { withFrameNanos { }; applied = controller.replaceAll(event.markdown) } }
                    if (applied) {
                        vm.save()
                        val result = snackbar.showSnackbar(event.message, actionLabel = "실행 취소", duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) controller.undo()
                    } else {
                        snackbar.showSnackbar("되돌리지 못했어요. 다시 시도해 주세요.")
                    }
                }
            }
        }
    }

    LaunchedEffect(restoreVersionId, state.loading) {
        val id = restoreVersionId ?: return@LaunchedEffect
        if (state.loading) return@LaunchedEffect
        onRestoreHandled()
        vm.restoreVersion(id)
    }

    val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f).toArgb()
    fun showMatch(index: Int) {
        if (matches.isEmpty()) {
            controller.clearHighlight()
            return
        }
        matchIndex = Math.floorMod(index, matches.size)
        val start = matches[matchIndex]
        controller.highlight(start, start + query.length, highlightColor)
    }
    LaunchedEffect(findOpen, query, state.loading, state.isPreview) {
        if (!findOpen || state.loading || state.isPreview) {
            controller.clearHighlight()
            return@LaunchedEffect
        }
        matches = findAll(vm.text, query)
        val cursor = vm.selection.first
        showMatch(matches.indexOfFirst { it >= cursor }.coerceAtLeast(0))
    }

    fun closeFind() {
        controller.clearHighlight()
        if (matches.isNotEmpty()) {
            val start = matches[matchIndex.coerceIn(0, matches.lastIndex)]
            controller.select(start, start + query.length)
        }
        findOpen = false
    }

    fun leave() {
        vm.save()
        onBack()
    }

    /** 맨 위로·맨 아래로: 작성 모드에서는 커서도 함께 옮긴다 */
    fun jump(top: Boolean) {
        if (state.isPreview) {
            scope.launch {
                val last = (previewListState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                previewListState.animateScrollToItem(if (top) 0 else last)
            }
        } else if (top) {
            controller.jumpToStart()
        } else {
            controller.jumpToEnd()
        }
    }

    BackHandler {
        if (findOpen) closeFind() else leave()
    }

    LaunchedEffect(state.missing) {
        if (state.missing) onBack()
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            EditorTopBar(
                chapterTitle = state.chapterTitle,
                bookTitle = state.bookTitle,
                canUndo = state.canUndo && !state.isPreview,
                canRedo = state.canRedo && !state.isPreview,
                isPreview = state.isPreview,
                onDone = { leave() },
                onUndo = { controller.undo() },
                onRedo = { controller.redo() },
                onTogglePreview = {
                    if (!state.isPreview) controller.hideKeyboard()
                    vm.togglePreview()
                },
                onTitleClick = { showRename = true },
                menu = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.MoreVert, contentDescription = "메뉴") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("찾기") },
                                enabled = !state.isPreview,
                                onClick = {
                                    menuOpen = false
                                    findOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("읽기 모드로 보기") },
                                onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        vm.save().join()
                                        onOpenReader(chapterId)
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("이전 버전") },
                                onClick = {
                                    menuOpen = false
                                    // 저장해야 이번 편집의 '편집 전' 버전이 목록에 나온다
                                    scope.launch {
                                        vm.save().join()
                                        onOpenHistory(chapterId)
                                    }
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("맨 위로") },
                                onClick = { menuOpen = false; jump(top = true) },
                            )
                            DropdownMenuItem(
                                text = { Text("맨 아래로") },
                                onClick = { menuOpen = false; jump(top = false) },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("챕터 이름 변경") }, onClick = { menuOpen = false; showRename = true })
                            DropdownMenuItem(text = { Text("글자 수 정보") }, onClick = { menuOpen = false; showStats = true })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("지금 저장") }, onClick = { menuOpen = false; vm.save() })
                            DropdownMenuItem(text = { Text("도구 막대 설정") }, onClick = { menuOpen = false; showToolbarSettings = true })
                        }
                    }
                },
            )

            if (findOpen && !state.isPreview) {
                FindBar(
                    query = query,
                    onQueryChange = { query = it },
                    position = if (matches.isEmpty()) 0 else matchIndex + 1,
                    total = matches.size,
                    onPrevious = { showMatch(matchIndex - 1) },
                    onNext = { showMatch(matchIndex + 1) },
                    onClose = { closeFind() },
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    val colors = MaterialTheme.colorScheme
                    MarkdownEditor(
                        controller = controller,
                        initialText = vm.text,
                        initialSelection = vm.selection,
                        config = EditorConfig(
                            font = settings.editorFont,
                            fontSizeSp = settings.editorFontSize,
                            lineSpacing = settings.editorLineSpacing,
                            textColor = colors.onSurface.toArgb(),
                            hintColor = colors.outline.toArgb(),
                            highlightColor = colors.primary.copy(alpha = 0.3f).toArgb(),
                        ),
                        visible = !state.isPreview,
                        onTextChanged = vm::onTextChanged,
                        onSelectionChanged = vm::onSelectionChanged,
                        modifier = Modifier.fillMaxSize(),
                    )
                    state.previewBlocks?.let { blocks ->
                        EditorPreview(blocks = blocks, settings = settings, listState = previewListState)
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }

            StatusRow(
                stats = state.stats,
                saveState = state.saveState,
                importingImage = state.importingImage,
                onClick = { showStats = true },
            )
            if (!state.isPreview) {
                EditorToolbar(
                    controller = controller,
                    hidden = settings.editorToolbarHidden.toSet(),
                    onPickImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
            } else {
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }

    if (showRename) {
        TextInputDialog(
            title = "챕터 이름 변경",
            initialValue = state.chapterTitle,
            label = "챕터 제목",
            confirmText = "변경",
            onConfirm = {
                vm.renameChapter(it)
                showRename = false
            },
            onDismiss = { showRename = false },
        )
    }
    if (showStats) {
        StatsDialog(stats = state.stats, onDismiss = { showStats = false })
    }
    if (showToolbarSettings) {
        EditorToolbarSettingsSheet(
            hidden = settings.editorToolbarHidden.toSet(),
            onChange = vm::updateToolbarHidden,
            onDismiss = { showToolbarSettings = false },
        )
    }
}

private fun findAll(text: String, query: String): List<Int> {
    if (query.isEmpty()) return emptyList()
    val result = mutableListOf<Int>()
    var index = text.indexOf(query, 0, ignoreCase = true)
    while (index >= 0 && result.size < 5_000) {
        result += index
        index = text.indexOf(query, index + query.length, ignoreCase = true)
    }
    return result
}

@Composable
private fun EditorTopBar(
    chapterTitle: String,
    bookTitle: String,
    canUndo: Boolean,
    canRedo: Boolean,
    isPreview: Boolean,
    onDone: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePreview: () -> Unit,
    onTitleClick: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDone) { Icon(AppIcons.Check, contentDescription = "저장하고 나가기") }
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onTitleClick)
                        .padding(vertical = 4.dp),
                ) {
                    Text(chapterTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        bookTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onUndo, enabled = canUndo) {
                    Icon(AppIcons.Undo, contentDescription = "실행 취소")
                }
                IconButton(onClick = onRedo, enabled = canRedo) {
                    Icon(AppIcons.Redo, contentDescription = "다시 실행")
                }
                IconButton(onClick = onTogglePreview) {
                    if (isPreview) {
                        Icon(AppIcons.EditNote, contentDescription = "작성 모드")
                    } else {
                        Icon(AppIcons.Visibility, contentDescription = "보기 모드")
                    }
                }
                menu()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun FindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    position: Int,
    total: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (query.isEmpty()) Text("본문에서 찾기", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            Text(
                if (query.isEmpty()) "" else "$position/$total",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            IconButton(onClick = onPrevious, enabled = total > 0) { Icon(AppIcons.KeyboardArrowUp, contentDescription = "이전") }
            IconButton(onClick = onNext, enabled = total > 0) { Icon(AppIcons.KeyboardArrowDown, contentDescription = "다음") }
            IconButton(onClick = onClose) { Icon(AppIcons.Close, contentDescription = "찾기 닫기") }
        }
    }
}

@Composable
private fun EditorPreview(blocks: List<MdBlock>, settings: AppSettings, listState: LazyListState) {
    val colors = MaterialTheme.colorScheme
    val style = MarkdownStyle(
        fontFamily = settings.editorFont.toFontFamily(),
        fontSizeSp = settings.editorFontSize.toFloat(),
        lineSpacing = settings.editorLineSpacing,
        textColor = colors.onSurface,
        secondaryColor = colors.onSurfaceVariant,
        linkColor = colors.primary,
        codeBackground = colors.surfaceContainerHighest,
        ruleColor = colors.outline,
    )
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(colors.surface),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 48.dp),
    ) {
        if (blocks.isEmpty()) {
            item { Text("아직 내용이 없어요.", color = colors.outline) }
        }
        markdownItems(blocks, style)
    }
}

@Composable
private fun StatusRow(
    stats: TextStats,
    saveState: EditorViewModel.SaveState,
    importingImage: Boolean,
    onClick: () -> Unit,
) {
    val saveText = when (saveState) {
        is EditorViewModel.SaveState.Saved -> saveState.at?.let { "저장됨 ${Formatters.time(it)}" } ?: "저장됨"
        EditorViewModel.SaveState.Dirty -> "수정됨"
        EditorViewModel.SaveState.Saving -> "저장 중…"
        is EditorViewModel.SaveState.Failed -> "저장 실패: ${saveState.reason}"
    }
    val failed = saveState is EditorViewModel.SaveState.Failed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "${Formatters.chars(stats.characters)}${if (importingImage) " · 이미지 가져오는 중…" else ""}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            saveText,
            style = MaterialTheme.typography.labelSmall,
            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatsDialog(stats: TextStats, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("글자 수") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatLine("본문 (공백 포함)", Formatters.chars(stats.characters))
                StatLine("본문 (공백 제외)", Formatters.chars(stats.charactersNoSpaces))
                StatLine("단어", "${Formatters.count(stats.words)}개")
                StatLine("문단", "${Formatters.count(stats.paragraphs)}개")
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                StatLine("Markdown 원본 길이", Formatters.chars(stats.markdownLength))
                Text(
                    "본문 글자 수에는 #, ** 같은 Markdown 기호와 링크 주소·이미지 경로가 포함되지 않아요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
