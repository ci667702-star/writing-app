package com.writingstudio.feature.chapter

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.writingstudio.core.common.Formatters
import com.writingstudio.domain.model.ChapterMeta

/** 작품 상세의 챕터 한 줄: [손잡이] 번호. 제목 / 글자 수 · 수정일 [메뉴] */
@Composable
fun ChapterRow(
    number: Int,
    chapter: ChapterMeta,
    isDragging: Boolean,
    dragHandleModifier: Modifier,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: () -> Unit,
    onRead: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        color = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDragging) 4.dp else 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {}, modifier = dragHandleModifier) {
                    Icon(
                        Icons.Filled.DragHandle,
                        contentDescription = "끌어서 순서 바꾸기",
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(
                        "$number. ${chapter.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${Formatters.chars(chapter.wordCount)} · ${Formatters.relative(chapter.updatedAt)} 수정",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "챕터 메뉴")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("읽기 모드로 보기") }, onClick = { menuOpen = false; onRead() })
                        DropdownMenuItem(text = { Text("이름 변경") }, onClick = { menuOpen = false; onRename() })
                        DropdownMenuItem(
                            text = { Text("위로 이동") },
                            enabled = !isFirst,
                            onClick = { menuOpen = false; onMoveUp() },
                        )
                        DropdownMenuItem(
                            text = { Text("아래로 이동") },
                            enabled = !isLast,
                            onClick = { menuOpen = false; onMoveDown() },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 48.dp))
        }
    }
}
