package com.writingstudio.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.writingstudio.core.design.LabeledSlider
import com.writingstudio.core.design.SegmentedChoice
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.model.FontChoice
import com.writingstudio.domain.model.ReaderTheme
import java.util.Locale
import kotlin.math.roundToInt

/** 읽기 모드의 Aa 시트. 슬라이더는 움직이는 동안 바로 미리 보이고 손을 떼면 저장된다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    settings: AppSettings,
    onPreview: (AppSettings) -> Unit,
    onCommit: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("읽기 설정", style = MaterialTheme.typography.titleMedium)
            Text("글꼴", style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(
                options = FontChoice.entries,
                selected = settings.readerFont,
                label = { it.label },
                onSelect = { onCommit(settings.copy(readerFont = it)) },
            )
            Text("테마", style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(
                options = ReaderTheme.entries,
                selected = settings.readerTheme,
                label = { it.label },
                onSelect = { onCommit(settings.copy(readerTheme = it)) },
            )
            LabeledSlider(
                label = "글자 크기",
                valueText = "${settings.readerFontSize}",
                value = settings.readerFontSize.toFloat(),
                range = AppSettings.MIN_READER_FONT.toFloat()..AppSettings.MAX_READER_FONT.toFloat(),
                steps = AppSettings.MAX_READER_FONT - AppSettings.MIN_READER_FONT - 1,
                onValueChange = { onPreview(settings.copy(readerFontSize = it.roundToInt())) },
                onValueChangeFinished = { onCommit(settings) },
            )
            LabeledSlider(
                label = "줄 간격",
                valueText = String.format(Locale.KOREA, "%.1f", settings.readerLineSpacing),
                value = settings.readerLineSpacing,
                range = 1.2f..2.4f,
                steps = 11,
                onValueChange = { onPreview(settings.copy(readerLineSpacing = (it * 10).roundToInt() / 10f)) },
                onValueChangeFinished = { onCommit(settings) },
            )
            LabeledSlider(
                label = "좌우 여백",
                valueText = "${settings.readerMarginDp}dp",
                value = settings.readerMarginDp.toFloat(),
                range = 8f..56f,
                steps = 11,
                onValueChange = { onPreview(settings.copy(readerMarginDp = it.roundToInt())) },
                onValueChangeFinished = { onCommit(settings) },
            )
            LabeledSlider(
                label = "최대 읽기 너비",
                valueText = "${settings.readerMaxWidthDp}dp",
                value = settings.readerMaxWidthDp.toFloat(),
                range = 400f..1000f,
                steps = 14,
                onValueChange = { onPreview(settings.copy(readerMaxWidthDp = it.roundToInt())) },
                onValueChangeFinished = { onCommit(settings) },
            )
            Text(
                "최대 읽기 너비는 태블릿이나 가로 화면에서 한 줄이 너무 길어지지 않게 해요.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
