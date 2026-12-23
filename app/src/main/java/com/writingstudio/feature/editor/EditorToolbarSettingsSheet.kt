package com.writingstudio.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 에디터 도구 막대에 보일 버튼 고르기. 설정 화면과 에디터 메뉴에서 연다.
 * [hidden] 은 숨긴 버튼 id, 바꿀 때마다 [onChange] 로 바로 저장한다.
 * 빠르게 이어 눌러도 앞의 변경이 사라지지 않도록, 새 목록이 아니라 '저장된 목록을 고치는 방법'을 넘긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorToolbarSettingsSheet(
    hidden: Set<String>,
    onChange: ((Set<String>) -> Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Text("편집 도구 막대", style = MaterialTheme.typography.titleLarge)
            Text(
                "키보드 위 도구 막대에 보일 버튼을 고르세요. 선택된 버튼만 보여요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            ToolGroup("서식", ToolbarTools.format, hidden, onChange)
            ToolGroup("기호", ToolbarTools.symbols, hidden, onChange, note = "하나도 고르지 않으면 서식/기호 전환 버튼이 사라져요.")
            ToolGroup("이동", ToolbarTools.move, hidden, onChange, note = "도구 막대 오른쪽 끝에 붙어 있어요.")
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onChange { emptySet() } }, enabled = hidden.isNotEmpty()) { Text("처음 상태로") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss) { Text("완료") }
            }
        }
    }
}

@Composable
private fun ToolGroup(
    title: String,
    tools: List<ToolDef>,
    hidden: Set<String>,
    onChange: ((Set<String>) -> Set<String>) -> Unit,
    note: String? = null,
) {
    val allShown = tools.none { it.id in hidden }
    val ids = tools.map { it.id }.toSet()
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        TextButton(onClick = { onChange { if (allShown) it + ids else it - ids } }) {
            Text(if (allShown) "모두 끄기" else "모두 켜기")
        }
    }
    if (note != null) {
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.forEach { tool ->
            val on = tool.id !in hidden
            FilterChip(
                selected = on,
                onClick = { onChange { if (tool.id in it) it - tool.id else it + tool.id } },
                label = {
                    if (tool.icon != null) Text(tool.label) else Text(tool.label, fontSize = 16.sp)
                },
                leadingIcon = tool.icon?.let { icon -> { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) } },
            )
        }
    }
}
