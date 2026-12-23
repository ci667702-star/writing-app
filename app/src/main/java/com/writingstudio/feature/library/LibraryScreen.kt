package com.writingstudio.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.BookCover
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.EmptyState
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.model.LibraryLayout
import com.writingstudio.domain.model.LibrarySort
import com.writingstudio.domain.model.RecentChapter
import com.writingstudio.domain.usecase.TrashUseCase
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun LibraryScreen(
    modifier: Modifier,
    onOpenBook: (String) -> Unit,
    onCreateBook: () -> Unit,
    onEditBook: (String) -> Unit,
    onOpenChapter: (String) -> Unit,
    onSearch: () -> Unit,
    onHelp: () -> Unit,
    onOpenDrawer: () -> Unit,
) {
    val vm = appViewModel { LibraryViewModel(it.bookRepository, it.chapterRepository, it.settingsRepository, it.trash) }
    val state by vm.state.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<BookSummary?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier,
        topBar = {
            LibraryTopBar(
                layout = state.layout,
                sort = state.sort,
                recent = state.recent,
                onSearch = onSearch,
                onToggleLayout = { vm.toggleLayout() },
                onSortChange = { vm.setSort(it) },
                onHelp = onHelp,
                onOpenRecent = onOpenChapter,
                onOpenDrawer = onOpenDrawer,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateBook,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(AppIcons.Add, contentDescription = "새 작품")
            }
        },
    ) { padding ->
        val contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 12.dp,
            bottom = padding.calculateBottomPadding() + 96.dp,
        )
        val helpTip: @Composable () -> Unit = {
            HelpTip(
                onOpenHelp = {
                    vm.dismissHelpTip()
                    onHelp()
                },
                onDismiss = { vm.dismissHelpTip() },
            )
        }
        when {
            state.loading -> Box(Modifier.fillMaxSize())
            state.books.isEmpty() -> Column(Modifier.fillMaxSize().padding(padding)) {
                if (state.showHelpTip) Box(Modifier.padding(16.dp)) { helpTip() }
                EmptyState(
                    icon = AppIcons.HistoryEdu,
                    title = "아직 작품이 없어요",
                    message = "오른쪽 아래 + 버튼으로 첫 작품을 만들어 보세요.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    action = { Button(onClick = onCreateBook) { Text("새 작품 만들기") } },
                )
            }
            state.layout == LibraryLayout.GRID -> BookGrid(
                books = state.books,
                contentPadding = contentPadding,
                header = if (state.showHelpTip) helpTip else null,
                onOpen = onOpenBook,
                onEdit = onEditBook,
                onDelete = { pendingDelete = it },
            )
            else -> BookList(
                books = state.books,
                manualOrder = state.sort == LibrarySort.MANUAL,
                contentPadding = contentPadding,
                header = if (state.showHelpTip) helpTip else null,
                onOpen = onOpenBook,
                onEdit = onEditBook,
                onDelete = { pendingDelete = it },
                onReordered = { vm.saveManualOrder(it) },
            )
        }
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = "작품 삭제",
            message = "'${target.book.title}'과(와) 챕터 ${target.chapterCount}개를 휴지통으로 옮겨요. " +
                "${TrashUseCase.RETENTION_DAYS}일 동안 서랍 메뉴의 휴지통에서 되살릴 수 있어요.",
            confirmText = "휴지통으로",
            destructive = true,
            onConfirm = {
                pendingDelete = null
                scope.launch {
                    vm.deleteBook(target.book.id).join()
                    val result = snackbar.showSnackbar("휴지통으로 옮겼어요", actionLabel = "되돌리기", duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) vm.restoreBook(target.book.id)
                }
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun LibraryTopBar(
    layout: LibraryLayout,
    sort: LibrarySort,
    recent: RecentChapter?,
    onSearch: () -> Unit,
    onToggleLayout: () -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    onHelp: () -> Unit,
    onOpenRecent: (String) -> Unit,
    onOpenDrawer: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(60.dp).padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(AppIcons.Menu, contentDescription = "서랍 메뉴 (기록·휴지통·백업)")
                }
                Surface(
                    onClick = onSearch,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.weight(1f).height(40.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            AppIcons.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "작품·본문 검색",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onToggleLayout) {
                    if (layout == LibraryLayout.GRID) {
                        Icon(AppIcons.ViewList, contentDescription = "목록으로 보기")
                    } else {
                        Icon(AppIcons.GridView, contentDescription = "표지로 보기")
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(AppIcons.MoreVert, contentDescription = "메뉴")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        Text(
                            "정렬",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        LibrarySort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    onSortChange(option)
                                    menuOpen = false
                                },
                                trailingIcon = { if (option == sort) Icon(AppIcons.Check, contentDescription = "선택됨") },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("도움말") },
                            onClick = {
                                menuOpen = false
                                onHelp()
                            },
                        )
                    }
                }
            }
            if (recent != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRecent(recent.chapterId) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("최근 편집:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${recent.chapterTitle} · ${recent.bookTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(AppIcons.KeyboardArrowRight, contentDescription = "이어 쓰기")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun HelpTip(onOpenHelp: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "처음이신가요? 작품 → 챕터 → 글쓰기 순서와 Markdown 사용법을 도움말에서 확인하세요.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenHelp) { Text("도움말") }
            IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "닫기", modifier = Modifier.size(18.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGrid(
    books: List<BookSummary>,
    contentPadding: PaddingValues,
    header: (@Composable () -> Unit)?,
    onOpen: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (BookSummary) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 100.dp),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(books, key = { it.book.id }) { summary ->
            var menuOpen by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .combinedClickable(onClick = { onOpen(summary.book.id) }, onLongClick = { menuOpen = true }),
            ) {
                Box {
                    BookCover(summary.book.coverImagePath, Modifier.fillMaxWidth().aspectRatio(0.75f))
                    BookMenu(
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        onEdit = { onEdit(summary.book.id) },
                        onDelete = { onDelete(summary) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    summary.book.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "챕터 ${summary.chapterCount} · ${Formatters.chars(summary.totalWordCount)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookList(
    books: List<BookSummary>,
    manualOrder: Boolean,
    contentPadding: PaddingValues,
    header: (@Composable () -> Unit)?,
    onOpen: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (BookSummary) -> Unit,
    onReordered: (List<String>) -> Unit,
) {
    var items by remember(books) { mutableStateOf(books) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = items.indexOfFirst { it.book.id == from.key }
        val toIndex = items.indexOfFirst { it.book.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            items = items.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }
    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) item(key = "help-tip") { Box(Modifier.padding(bottom = 8.dp)) { header() } }
        items(items, key = { it.book.id }) { summary ->
            ReorderableItem(reorderState, key = summary.book.id, enabled = manualOrder) { isDragging ->
                var menuOpen by remember { mutableStateOf(false) }
                Surface(
                    color = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                    shadowElevation = if (isDragging) 4.dp else 0.dp,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(onClick = { onOpen(summary.book.id) }, onLongClick = { menuOpen = true })
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            BookCover(summary.book.coverImagePath, Modifier.width(56.dp).aspectRatio(0.75f))
                            BookMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                onEdit = { onEdit(summary.book.id) },
                                onDelete = { onDelete(summary) },
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    summary.book.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            if (summary.book.description.isNotBlank()) {
                                Text(
                                    summary.book.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                "챕터 ${summary.chapterCount} · ${Formatters.chars(summary.totalWordCount)} · ${Formatters.relative(summary.book.updatedAt)} 수정",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (manualOrder) {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(onDragStopped = { onReordered(items.map { it.book.id }) }),
                            ) {
                                Icon(AppIcons.DragHandle, contentDescription = "끌어서 순서 바꾸기")
                            }
                        }
                    }
                }
            }
        }
        if (manualOrder) {
            item(key = "manual-hint") {
                Text(
                    "오른쪽 손잡이를 끌어서 작품 순서를 바꿀 수 있어요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun BookMenu(expanded: Boolean, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("작품 정보 수정") }, onClick = { onDismiss(); onEdit() })
        DropdownMenuItem(
            text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete() },
        )
    }
}
