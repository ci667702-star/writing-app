package com.writingstudio.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 키보드 바로 위의 한 줄짜리 도구 막대.
 * 왼쪽 버튼으로 '서식'(Markdown 버튼)과 '기호'(따옴표·말줄임표 등) 줄을 바꾸고,
 * 오른쪽 끝에는 맨 위로·맨 아래로 버튼이 붙어 있다. 설정에서 숨긴 버튼([hidden])은 보이지 않는다.
 */
@Composable
fun EditorToolbar(
    controller: MarkdownEditorController,
    hidden: Set<String>,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var symbolsMode by rememberSaveable { mutableStateOf(false) }
    val formatTools = ToolbarTools.format.filter { it.id !in hidden }
    val symbolTools = ToolbarTools.symbols.filter { it.id !in hidden }
    val moveTools = ToolbarTools.move.filter { it.id !in hidden }
    val showSymbols = symbolTools.isNotEmpty() && (symbolsMode || formatTools.isEmpty())

    fun runFormat(id: String) {
        when (id) {
            "heading" -> controller.cycleHeading()
            "bold" -> controller.wrap("**", "**", "굵은 글씨")
            "italic" -> controller.wrap("*", "*", "기울임")
            "strike" -> controller.wrap("~~", "~~", "취소선")
            "quote" -> controller.toggleLinePrefix(LinePrefix.QUOTE)
            "bullet" -> controller.toggleLinePrefix(LinePrefix.BULLET)
            "numbered" -> controller.toggleLinePrefix(LinePrefix.NUMBERED)
            "code" -> controller.insertCode()
            "link" -> controller.insertLink()
            "image" -> onPickImage()
            "rule" -> controller.insertBlock("---")
        }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        // 배경이 내비게이션 바 아래까지 이어지도록 여백은 Surface 안쪽에 둔다
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val hasAny = formatTools.isNotEmpty() || symbolTools.isNotEmpty() || moveTools.isNotEmpty()
            if (hasAny) Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (formatTools.isNotEmpty() && symbolTools.isNotEmpty()) {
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
                }
                if (showSymbols) {
                    LazyRow(Modifier.weight(1f)) {
                        items(symbolTools, key = { it.id }) { symbol ->
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 48.dp)
                                    .height(48.dp)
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
                        items(formatTools, key = { it.id }) { tool ->
                            IconButton(onClick = { runFormat(tool.id) }) {
                                Icon(tool.icon!!, contentDescription = tool.label, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                if (moveTools.isNotEmpty()) {
                    VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    moveTools.forEach { tool ->
                        IconButton(
                            onClick = { if (tool.id == ToolbarTools.TOP) controller.jumpToStart() else controller.jumpToEnd() },
                            modifier = Modifier.width(48.dp),
                        ) {
                            Icon(
                                tool.icon!!,
                                contentDescription = tool.label,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
