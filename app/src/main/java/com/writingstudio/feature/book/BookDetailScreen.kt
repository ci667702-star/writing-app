package com.writingstudio.feature.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.BookCover
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.StatusBadge
import com.writingstudio.core.design.TextInputDialog
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.ChapterMeta
import com.writingstudio.feature.chapter.ChapterRow
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun BookDetailScreen(
    bookId: String,
    onBack: () -> Unit,
    onEditInfo: () -> Unit,
    onOpenChapter: (String) -> Unit,
    onRead: (String) -> Unit,
    onManageImages: () -> Unit,
    onExport: () -> Unit,
) {
    val vm = appViewModel(key = "book-$bookId") {
        BookDetailViewModel(bookId, it.bookRepository, it.chapterRepository, it.deleteChapter, it.deleteBook)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ChapterMeta?>(null) }
    var deleteTarget by remember { mutableStateOf<ChapterMeta?>(null) }
    var confirmDeleteBook by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is BookDetailViewModel.Event.OpenChapter -> onOpenChapter(event.chapterId)
                BookDetailViewModel.Event.Closed -> onBack()
            }
        }
    }
    // 다른 화면에서 작품이 지워졌거나 잘못된 id 인 경우
    LaunchedEffect(state.loading, state.book) {
        if (!state.loading && state.book == null) onBack()
    }

    val book = state.book
    Scaffold(
        topBar = {
            AppTopBar(title = book?.title.orEmpty(), onBack = onBack) {
                IconButton(onClick = onEditInfo) { Icon(Icons.Filled.Edit, contentDescription = "작품 정보 수정") }
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "메뉴") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("이미지 관리") }, onClick = { menuOpen = false; onManageImages() })
                        DropdownMenuItem(text = { Text("PDF로 출판") }, onClick = { menuOpen = false; onExport() })
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("작품 삭제", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; confirmDeleteBook = true },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (book != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("챕터") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        if (book == null) return@Scaffold

        var items by remember(state.chapters) { mutableStateOf(state.chapters) }
        val listState = rememberLazyListState()
        val reorderState = rememberReorderableLazyListState(listState) { from, to ->
            val fromIndex = items.indexOfFirst { it.id == from.key }
            val toIndex = items.indexOfFirst { it.id == to.key }
            if (fromIndex >= 0 && toIndex >= 0) {
                items = items.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
        ) {
            item(key = "header") {
                BookHeader(
                    book = book,
                    chapterCount = state.chapters.size,
                    totalChars = state.totalChars,
                    onReadFromStart = { state.chapters.firstOrNull()?.let { onRead(it.id) } },
                    onExport = onExport,
                )
            }
            item(key = "chapters-title") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("챕터 ${state.chapters.size}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showAddDialog = true }) { Text("+ 추가") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (items.isEmpty()) {
                item(key = "no-chapters") {
                    Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("아직 챕터가 없어요", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { showAddDialog = true }) { Text("첫 챕터 쓰기") }
                    }
                }
            }
            itemsIndexed(items, key = { _, chapter -> chapter.id }) { index, chapter ->
                ReorderableItem(reorderState, key = chapter.id) { isDragging ->
                    ChapterRow(
                        number = index + 1,
                        chapter = chapter,
                        isDragging = isDragging,
                        dragHandleModifier = Modifier.draggableHandle(onDragStopped = { vm.saveOrder(items.map { it.id }) }),
                        isFirst = index == 0,
                        isLast = index == items.lastIndex,
                        onOpen = { onOpenChapter(chapter.id) },
                        onRead = { onRead(chapter.id) },
                        onRename = { renameTarget = chapter },
                        onMoveUp = { vm.moveChapter(chapter.id, -1) },
                        onMoveDown = { vm.moveChapter(chapter.id, 1) },
                        onDelete = { deleteTarget = chapter },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        TextInputDialog(
            title = "새 챕터",
            initialValue = vm.suggestedChapterTitle(),
            label = "챕터 제목",
            confirmText = "만들고 쓰기",
            onConfirm = {
                showAddDialog = false
                vm.addChapter(it)
            },
            onDismiss = { showAddDialog = false },
        )
    }
    renameTarget?.let { target ->
        TextInputDialog(
            title = "챕터 이름 변경",
            initialValue = target.title,
            label = "챕터 제목",
            confirmText = "변경",
            onConfirm = {
                vm.renameChapter(target.id, it)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }
    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "챕터 삭제",
            message = "'${target.title}' (${Formatters.chars(target.wordCount)})을(를) 삭제합니다. 이 챕터에만 쓰인 이미지도 함께 지워지며 되돌릴 수 없어요.",
            confirmText = "삭제",
            destructive = true,
            onConfirm = {
                vm.deleteChapter(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
    if (confirmDeleteBook && book != null) {
        ConfirmDialog(
            title = "작품 삭제",
            message = "'${book.title}'과(와) 챕터 ${state.chapters.size}개가 모두 삭제됩니다. 되돌릴 수 없어요.",
            confirmText = "삭제",
            destructive = true,
            onConfirm = {
                confirmDeleteBook = false
                vm.deleteBook()
            },
            onDismiss = { confirmDeleteBook = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookHeader(
    book: Book,
    chapterCount: Int,
    totalChars: Int,
    onReadFromStart: () -> Unit,
    onExport: () -> Unit,
) {
    var descriptionExpanded by rememberSaveable { mutableStateOf(false) }
    var noteExpanded by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 8.dp)) {
            BookCover(book.coverImagePath, Modifier.width(96.dp).height(128.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    book.author.ifBlank { "작가 미정" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(book.status)
                    book.genre?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onReadFromStart, enabled = chapterCount > 0, modifier = Modifier.weight(1f)) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("처음부터 읽기")
            }
            OutlinedButton(onClick = onExport, enabled = chapterCount > 0, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("PDF 출판")
            }
        }

        if (book.description.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(
                book.description,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (descriptionExpanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.description.lines().size > 4 || book.description.length > 160) {
                TextButton(onClick = { descriptionExpanded = !descriptionExpanded }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (descriptionExpanded) "접기" else "더보기")
                }
            }
        }

        // AO3 의 작품 정보 블록을 모바일에 맞게 재해석한 영역
        Spacer(Modifier.height(16.dp))
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(10.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetaRow("장르", book.genre ?: "—")
                Row {
                    MetaLabel("태그")
                    if (book.tags.isEmpty()) {
                        Text("—", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            book.tags.forEach { tag ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = RoundedCornerShape(4.dp),
                                ) {
                                    Text(
                                        "#$tag",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                MetaRow("상태", book.status.label)
                MetaRow("글자 수", Formatters.chars(totalChars))
                MetaRow("챕터", "${chapterCount}개")
                MetaRow("만든 날", Formatters.date(book.createdAt))
                MetaRow("수정한 날", Formatters.dateTime(book.updatedAt))
            }
        }

        if (book.authorNote.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text("작가의 말", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                book.authorNote,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (noteExpanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.authorNote.lines().size > 3 || book.authorNote.length > 120) {
                TextButton(onClick = { noteExpanded = !noteExpanded }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (noteExpanded) "접기" else "더보기")
                }
            }
        }
    }
}

@Composable
private fun MetaLabel(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(76.dp),
    )
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row {
        MetaLabel(label)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
