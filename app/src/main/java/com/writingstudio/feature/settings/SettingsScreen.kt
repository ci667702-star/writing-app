package com.writingstudio.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.writingstudio.AppContainer
import com.writingstudio.BuildConfig
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.LabeledSlider
import com.writingstudio.core.design.SectionHeader
import com.writingstudio.core.design.SegmentedChoice
import com.writingstudio.core.design.TextInputDialog
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.model.FontChoice
import com.writingstudio.domain.model.ReaderTheme
import com.writingstudio.domain.model.ThemeMode
import com.writingstudio.feature.editor.EditorToolbarSettingsSheet
import com.writingstudio.feature.editor.ToolbarTools
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.settingsRepository

    val settings: StateFlow<AppSettings?> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    var resetting by mutableStateOf(false)
        private set

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repo.update(transform) }
    }

    fun resetAllData() {
        if (resetting) return
        resetting = true
        // 화면을 벗어나도 끝까지 진행되도록 앱 범위에서 실행
        container.appScope.launch {
            val result = runCatching { container.resetData() }
            resetting = false
            _messages.send(
                if (result.isSuccess) {
                    "모든 작품을 삭제했어요. 직전 상태는 백업·복원 화면의 '안전 백업'에 남아 있어요."
                } else {
                    "삭제하지 못했어요: ${result.exceptionOrNull()?.message ?: "알 수 없는 오류"}"
                },
            )
        }
    }
}

@Composable
fun SettingsScreen(
    modifier: Modifier,
    onBackup: () -> Unit,
    onHelp: () -> Unit,
) {
    val vm = appViewModel { SettingsViewModel(it) }
    val settings = vm.settings.collectAsStateWithLifecycle().value
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var authorDialog by rememberSaveable { mutableStateOf(false) }
    var resetStep by rememberSaveable { mutableStateOf(0) }
    var licenses by rememberSaveable { mutableStateOf(false) }
    var toolbarSheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = "설정", onBack = null) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (settings == null) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 32.dp),
        ) {
            item { BackupWarningCard(settings.lastBackupAt, onBackup) }

            item { SectionHeader("화면") }
            item {
                SettingBlock("테마") {
                    SegmentedChoice(ThemeMode.entries, settings.themeMode, { it.label }, { mode -> vm.update { it.copy(themeMode = mode) } })
                }
            }

            item { SectionHeader("글쓰기") }
            item {
                SettingBlock("에디터 글꼴") {
                    SegmentedChoice(FontChoice.entries, settings.editorFont, { it.label }, { f -> vm.update { it.copy(editorFont = f) } })
                }
            }
            item {
                CommitSlider(
                    label = "글자 크기",
                    value = settings.editorFontSize.toFloat(),
                    range = AppSettings.MIN_EDITOR_FONT.toFloat()..AppSettings.MAX_EDITOR_FONT.toFloat(),
                    steps = AppSettings.MAX_EDITOR_FONT - AppSettings.MIN_EDITOR_FONT - 1,
                    format = { "${it.roundToInt()}" },
                    onCommit = { v -> vm.update { it.copy(editorFontSize = v.roundToInt()) } },
                )
            }
            item {
                CommitSlider(
                    label = "줄 간격",
                    value = settings.editorLineSpacing,
                    range = 1.2f..2.4f,
                    steps = 11,
                    format = { "%.1f".format(it) },
                    onCommit = { v -> vm.update { it.copy(editorLineSpacing = (v * 10).roundToInt() / 10f) } },
                )
            }
            item {
                SwitchRow(
                    title = "자동 저장",
                    subtitle = "입력을 멈추면 잠시 뒤 저장합니다. 끄더라도 화면을 나가거나 앱이 백그라운드로 갈 때는 항상 저장돼요.",
                    checked = settings.autosaveEnabled,
                    onCheckedChange = { on -> vm.update { it.copy(autosaveEnabled = on) } },
                )
            }
            if (settings.autosaveEnabled) {
                item {
                    SettingBlock("자동 저장 대기 시간") {
                        SegmentedChoice(
                            listOf(1, 2, 5),
                            settings.autosaveDelaySeconds,
                            { "${it}초" },
                            { s -> vm.update { it.copy(autosaveDelaySeconds = s) } },
                        )
                    }
                }
            }

            item {
                val total = ToolbarTools.allIds.size
                val shown = total - ToolbarTools.allIds.count { it in settings.editorToolbarHidden }
                NavRow(
                    title = "편집 도구 막대",
                    subtitle = "키보드 위에 보일 버튼 고르기 · " + if (shown == total) "모두 보임" else "${total}개 중 ${shown}개 보임",
                    onClick = { toolbarSheet = true },
                )
            }

            item { SectionHeader("읽기 모드") }
            item {
                SettingBlock("글꼴") {
                    SegmentedChoice(FontChoice.entries, settings.readerFont, { it.label }, { f -> vm.update { it.copy(readerFont = f) } })
                }
            }
            item {
                SettingBlock("배경") {
                    SegmentedChoice(ReaderTheme.entries, settings.readerTheme, { it.label }, { t -> vm.update { it.copy(readerTheme = t) } })
                }
            }
            item {
                CommitSlider(
                    label = "글자 크기",
                    value = settings.readerFontSize.toFloat(),
                    range = AppSettings.MIN_READER_FONT.toFloat()..AppSettings.MAX_READER_FONT.toFloat(),
                    steps = AppSettings.MAX_READER_FONT - AppSettings.MIN_READER_FONT - 1,
                    format = { "${it.roundToInt()}" },
                    onCommit = { v -> vm.update { it.copy(readerFontSize = v.roundToInt()) } },
                )
            }
            item {
                CommitSlider(
                    label = "줄 간격",
                    value = settings.readerLineSpacing,
                    range = 1.2f..2.4f,
                    steps = 11,
                    format = { "%.1f".format(it) },
                    onCommit = { v -> vm.update { it.copy(readerLineSpacing = (v * 10).roundToInt() / 10f) } },
                )
            }
            item {
                CommitSlider(
                    label = "좌우 여백",
                    value = settings.readerMarginDp.toFloat(),
                    range = 8f..56f,
                    steps = 11,
                    format = { "${it.roundToInt()}dp" },
                    onCommit = { v -> vm.update { it.copy(readerMarginDp = v.roundToInt()) } },
                )
            }
            item {
                CommitSlider(
                    label = "최대 읽기 너비",
                    value = settings.readerMaxWidthDp.toFloat(),
                    range = 400f..1000f,
                    steps = 14,
                    format = { "${it.roundToInt()}dp" },
                    onCommit = { v -> vm.update { it.copy(readerMaxWidthDp = v.roundToInt()) } },
                    note = "태블릿처럼 넓은 화면에서 한 줄이 너무 길어지지 않게 합니다.",
                )
            }

            item { SectionHeader("작품") }
            item {
                NavRow(
                    title = "작가명",
                    subtitle = settings.defaultAuthor.ifBlank { "설정 안 함 · PDF 속표지에 들어갑니다" },
                    onClick = { authorDialog = true },
                )
            }

            item { SectionHeader("데이터") }
            item { NavRow("백업 및 복원", "ZIP 파일로 저장하거나 불러오기 (Google Drive 포함)", onBackup) }
            item {
                NavRow(
                    title = "모든 데이터 삭제",
                    subtitle = if (vm.resetting) "삭제하는 중…" else "작품·챕터·이미지를 모두 지웁니다",
                    onClick = { if (!vm.resetting) resetStep = 1 },
                    destructive = true,
                )
            }

            item { SectionHeader("정보") }
            item { NavRow("도움말", "사용법, Markdown 문법, 백업 안내", onHelp, icon = true) }
            item { NavRow("오픈소스 라이선스", null, { licenses = true }) }
            item {
                Text(
                    "Writing Studio ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                        "모든 글은 이 기기 안에만 저장됩니다. 인터넷 권한을 쓰지 않습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }
    }

    if (authorDialog && settings != null) {
        TextInputDialog(
            title = "작가명",
            initialValue = settings.defaultAuthor,
            label = "PDF 속표지에 들어갑니다",
            confirmText = "저장",
            allowEmpty = true,
            onConfirm = { name ->
                vm.update { it.copy(defaultAuthor = name.trim()) }
                authorDialog = false
            },
            onDismiss = { authorDialog = false },
        )
    }
    when (resetStep) {
        1 -> ConfirmDialog(
            title = "모든 데이터를 삭제할까요?",
            message = "모든 작품, 챕터, 이미지가 삭제됩니다. 삭제 직전 상태는 앱 안의 '안전 백업'으로 한 번 보관되지만, " +
                "앱을 지우면 함께 사라집니다. 필요하다면 먼저 백업 파일을 저장해 두세요.",
            confirmText = "계속",
            destructive = true,
            onConfirm = { resetStep = 2 },
            onDismiss = { resetStep = 0 },
        )
        2 -> ConfirmDialog(
            title = "정말 삭제할까요?",
            message = "이 작업은 되돌리기 어렵습니다.",
            confirmText = "모두 삭제",
            destructive = true,
            onConfirm = {
                resetStep = 0
                vm.resetAllData()
            },
            onDismiss = { resetStep = 0 },
        )
    }
    if (licenses) LicensesDialog(onDismiss = { licenses = false })
    if (toolbarSheet && settings != null) {
        EditorToolbarSettingsSheet(
            hidden = settings.editorToolbarHidden.toSet(),
            onChange = { change -> vm.update { it.copy(editorToolbarHidden = change(it.editorToolbarHidden.toSet()).toList()) } },
            onDismiss = { toolbarSheet = false },
        )
    }
}

@Composable
private fun BackupWarningCard(lastBackupAt: Long?, onBackup: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.clickable(onClick = onBackup).padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(AppIcons.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("글은 이 기기에만 저장돼요", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "앱을 삭제하거나 기기를 잃어버리면 글도 함께 사라집니다. 가끔 백업 파일을 Google Drive 등 다른 곳에 저장해 두세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    lastBackupAt?.let { "마지막 백업: ${Formatters.dateTime(it)}" } ?: "아직 백업한 적이 없어요",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SettingBlock(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** 드래그 중에는 화면 값만 바꾸고, 손을 뗄 때 저장한다(저장 횟수 최소화). */
@Composable
private fun CommitSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    format: (Float) -> String,
    onCommit: (Float) -> Unit,
    note: String? = null,
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        LabeledSlider(
            label = label,
            valueText = format(draft),
            value = draft,
            range = range,
            steps = steps,
            onValueChange = { draft = it },
            onValueChangeFinished = { onCommit(draft) },
        )
        if (note != null) {
            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun NavRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    destructive: Boolean = false,
    icon: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon) {
            Icon(AppIcons.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

private val LICENSES = listOf(
    "AndroidX (Compose, Room, DataStore, Navigation, Lifecycle)" to "Apache License 2.0",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache License 2.0",
    "commonmark-java" to "BSD 2-Clause License",
    "Coil" to "Apache License 2.0",
    "Reorderable (Calvin Liang)" to "Apache License 2.0",
    "Material Icons" to "Apache License 2.0",
)

@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("오픈소스 라이선스") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LICENSES.forEachIndexed { index, (name, license) ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}
