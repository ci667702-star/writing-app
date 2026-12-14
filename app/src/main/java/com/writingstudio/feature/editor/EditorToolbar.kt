package com.writingstudio.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class FormatAction(val icon: ImageVector, val label: String, val run: (MarkdownEditorController) -> Unit)

/** 한 번에 넣는 기호. pair 가 있으면 선택 영역을 감싼다. */
private data class SymbolAction(val label: String, val open: String, val close: String? = null)

private val symbolActions = listOf(
    SymbolAction("“ ”", "“", "”"),
    SymbolAction("‘ ’", "‘", "’"),
    SymbolAction("…", "…"),
    SymbolAction("—", "—"),
    SymbolAction("·", "·"),
    SymbolAction("「 」", "「", "」"),
    SymbolAction("『 』", "『", "』"),
    SymbolAction("#", "#"),
    SymbolAction("*", "*"),
    SymbolAction(">", ">"),
    SymbolAction("-", "-"),
    SymbolAction("!", "!"),
    SymbolAction("~", "~"),
    SymbolAction("[ ]", "[", "]"),
    SymbolAction("( )", "(", ")"),
)

/**
 * 키보드 바로 위의 한 줄짜리 도구 막대.
 * 왼쪽 버튼으로 '서식'(Markdown 버튼)과 '기호'(따옴표·말줄임표 등) 줄을 바꾼다.
 */
@Composable
fun EditorToolbar(
    controller: MarkdownEditorController,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var symbolsMode by rememberSaveable { mutableStateOf(false) }
    val formatActions = listOf(
        FormatAction(Icons.Filled.Title, "제목") { it.cycleHeading() },
        FormatAction(Icons.Filled.FormatBold, "굵게") { it.wrap("**", "**", "굵은 글씨") },
        FormatAction(Icons.Filled.FormatItalic, "기울임") { it.wrap("*", "*", "기울임") },
        FormatAction(Icons.Filled.FormatStrikethrough, "취소선") { it.wrap("~~", "~~", "취소선") },
        FormatAction(Icons.Filled.FormatQuote, "인용") { it.toggleLinePrefix(LinePrefix.QUOTE) },
        FormatAction(Icons.AutoMirrored.Filled.FormatListBulleted, "목록") { it.toggleLinePrefix(LinePrefix.BULLET) },
        FormatAction(Icons.Filled.FormatListNumbered, "번호 목록") { it.toggleLinePrefix(LinePrefix.NUMBERED) },
        FormatAction(Icons.Filled.Code, "코드") { it.insertCode() },
        FormatAction(Icons.Filled.Link, "링크") { it.insertLink() },
        FormatAction(Icons.Outlined.Image, "이미지") { onPickImage() },
        FormatAction(Icons.Filled.HorizontalRule, "구분선") { it.insertBlock("---") },
    )

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        // 배경이 내비게이션 바 아래까지 이어지도록 여백은 Surface 안쪽에 둔다
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { symbolsMode = !symbolsMode }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (symbolsMode) "기호" else "서식",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                if (symbolsMode) {
                    LazyRow(Modifier.weight(1f)) {
                        items(symbolActions) { symbol ->
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 44.dp)
                                    .height(46.dp)
                                    .clickable {
                                        val close = symbol.close
                                        if (close == null) controller.insert(symbol.open) else controller.wrap(symbol.open, close, "")
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(symbol.label, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 8.dp))
                            }
                        }
                    }
                } else {
                    LazyRow(Modifier.weight(1f)) {
                        items(formatActions) { action ->
                            IconButton(onClick = { action.run(controller) }) {
                                Icon(action.icon, contentDescription = action.label, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
