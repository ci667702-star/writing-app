package com.writingstudio.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.writingstudio.AppContainer
import com.writingstudio.LocalAppContainer
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.SectionHeader
import com.writingstudio.data.backup.BackupException
import com.writingstudio.data.backup.BackupManager
import com.writingstudio.data.backup.BackupPreview
import com.writingstudio.data.backup.RestoreMode
import com.writingstudio.data.backup.SafetyBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class BackupViewModel(private val container: AppContainer) : ViewModel() {
    private val manager = container.backupManager

    data class UiState(
        val busy: String? = null,
        val safetyBackups: List<SafetyBackup> = emptyList(),
        val preview: BackupPreview? = null,
        val currentBookCount: Int = 0,
    )

    sealed interface Event {
        data class Message(val text: String) : Event
        data class Share(val file: File) : Event
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    val lastBackupAt = container.settingsRepository.settings.map { it.lastBackupAt }

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        refreshSafety()
    }

    private fun refreshSafety() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { manager.listSafetyBackups() }
            _state.update { it.copy(safetyBackups = list) }
        }
    }

    /** 화면을 나가도 끝까지 진행되도록 앱 범위에서 실행한다. */
    private fun runTask(label: String, block: suspend () -> Unit) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = label) }
        container.appScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                _events.send(Event.Message(e.message ?: "백업 파일에 문제가 있어요"))
            } catch (e: Exception) {
                _events.send(Event.Message("실패했어요: ${e.message ?: e.javaClass.simpleName}"))
            } finally {
                _state.update { it.copy(busy = null) }
            }
        }
    }

    private suspend fun createBackupFile(): File {
        val now = System.currentTimeMillis()
        val file = File(container.exportFiles.exportsDir, BackupManager.defaultFileName(now))
        manager.writeBackup(file)
        return file
    }

    private suspend fun markBackedUp() {
        container.settingsRepository.update { it.copy(lastBackupAt = System.currentTimeMillis()) }
    }

    fun saveTo(uri: Uri) = runTask("백업 파일을 만드는 중…") {
        val file = createBackupFile()
        try {
            container.exportFiles.copyTo(file, uri)
        } finally {
            file.delete()
        }
        markBackedUp()
        _events.send(Event.Message("백업 파일을 저장했어요"))
    }

    fun share() = runTask("백업 파일을 만드는 중…") {
        val file = createBackupFile()
        markBackedUp()
        _events.send(Event.Share(file))
    }

    fun prepareRestore(uri: Uri) = runTask("백업 파일을 확인하는 중…") {
        val incoming = manager.incomingFile()
        container.exportFiles.copyFrom(uri, incoming)
        showPreview(incoming)
    }

    fun prepareRestore(safety: SafetyBackup) = runTask("백업 파일을 확인하는 중…") {
        showPreview(safety.file)
    }

    private suspend fun showPreview(file: File) {
        val preview = manager.inspect(file)
        val count = container.bookRepository.getAllBooks().size
        _state.update { it.copy(preview = preview, currentBookCount = count) }
    }

    fun dismissPreview() {
        _state.update { it.copy(preview = null) }
    }

    fun restore(mode: RestoreMode) {
        val preview = _state.value.preview ?: return
        _state.update { it.copy(preview = null) }
        runTask("복원하는 중… 앱을 닫지 마세요") {
            val result = manager.restore(preview.file, mode)
            if (mode == RestoreMode.OVERWRITE) {
                // 새 데이터에서 쓰지 않는 이전 이미지 파일 정리
                runCatching { container.imageRepository.cleanupOrphanFiles(graceMillis = 0) }
            }
            if (preview.file == manager.incomingFile()) preview.file.delete()
            _events.send(
                Event.Message(
                    "복원했어요: 작품 ${result.bookCount}개, 챕터 ${result.chapterCount}개, 이미지 ${result.imageCount}개" +
                        if (result.skippedItems > 0) " (건너뜀 ${result.skippedItems}개)" else "",
                ),
            )
            val list = manager.listSafetyBackups()
            _state.update { it.copy(safetyBackups = list) }
        }
    }
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val vm = appViewModel { BackupViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val lastBackupAt by vm.lastBackupAt.collectAsStateWithLifecycle(initialValue = null)
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is BackupViewModel.Event.Message -> snackbar.showSnackbar(event.text)
                is BackupViewModel.Event.Share -> context.startActivity(
                    container.exportFiles.shareIntent(event.file, "application/zip", "백업 파일 보내기"),
                )
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.saveTo(uri)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareRestore(uri)
    }

    Scaffold(
        topBar = { AppTopBar(title = "백업 및 복원", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "백업 파일(ZIP)에는 모든 작품, 챕터 원문(Markdown), 이미지, 설정이 들어갑니다.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            lastBackupAt?.let { "마지막 백업: ${Formatters.dateTime(it)}" } ?: "아직 백업한 적이 없어요",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                SectionHeader("백업")
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { saveLauncher.launch(BackupManager.defaultFileName(System.currentTimeMillis())) },
                        enabled = state.busy == null,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("백업 파일 저장") }
                    OutlinedButton(
                        onClick = vm::share,
                        enabled = state.busy == null,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("공유로 보내기") }
                    Text(
                        "저장 위치를 고르는 창에서 Google Drive를 선택하면 드라이브에 바로 저장됩니다. " +
                            "(기기에 Google Drive 앱이 있어야 해요) 앱이 계정에 직접 접근하지 않으므로 별도 로그인이나 권한이 필요 없습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionHeader("복원")
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { openLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                        enabled = state.busy == null,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("백업 파일에서 복원") }
                    Text(
                        "복원하기 전에 내용을 먼저 보여 드려요. 복원 직전 상태는 아래 '안전 백업'에 자동으로 보관됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionHeader("안전 백업")
                if (state.safetyBackups.isEmpty()) {
                    Text(
                        "복원이나 전체 삭제를 하면 그 직전 상태가 여기에 최대 ${BackupManager.KEEP_SAFETY}개까지 보관됩니다. " +
                            "앱을 지우면 함께 사라져요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                } else {
                    state.safetyBackups.forEach { backup ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = state.busy == null) { vm.prepareRestore(backup) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(Formatters.dateTime(backup.createdAt), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${reasonLabel(backup.reason)} · ${Formatters.fileSize(backup.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("복원", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            state.busy?.let { label ->
                Surface(
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
                    modifier = Modifier.fillMaxSize().clickable(enabled = true, onClick = {}),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(horizontal = 24.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                                Spacer(Modifier.width(16.dp))
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    state.preview?.let { preview ->
        RestoreDialog(
            preview = preview,
            currentBookCount = state.currentBookCount,
            onRestore = vm::restore,
            onDismiss = vm::dismissPreview,
        )
    }
}

private fun reasonLabel(reason: String): String = when (reason) {
    "restore" -> "복원 직전"
    "merge" -> "합치기 직전"
    "reset" -> "전체 삭제 직전"
    else -> "자동 보관"
}

@Composable
private fun RestoreDialog(
    preview: BackupPreview,
    currentBookCount: Int,
    onRestore: (RestoreMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(RestoreMode.OVERWRITE) }
    var confirmOverwrite by rememberSaveable { mutableStateOf(false) }
    val m = preview.manifest

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이 백업을 복원할까요?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                InfoLine("만든 날짜", Formatters.dateTime(m.createdAt))
                InfoLine("앱 버전", m.appVersion)
                InfoLine("작품", "${m.bookCount}개")
                InfoLine("챕터", "${m.chapterCount}개")
                InfoLine("이미지", "${m.imageCount}개")
                if (preview.bookTitles.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        preview.bookTitles.take(5).joinToString(", ") + if (preview.bookTitles.size > 5) " 외 ${preview.bookTitles.size - 5}개" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (preview.missingImages > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "이미지 ${preview.missingImages}개는 백업에 파일이 없어 빠집니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(12.dp))
                ModeOption(
                    selected = mode == RestoreMode.OVERWRITE,
                    title = "모두 바꾸기",
                    subtitle = "지금 있는 작품 ${currentBookCount}개를 지우고 백업 내용으로 바꿉니다. 설정도 백업 값으로 바뀝니다.",
                    onClick = { mode = RestoreMode.OVERWRITE },
                )
                ModeOption(
                    selected = mode == RestoreMode.MERGE,
                    title = "합치기",
                    subtitle = "백업에 있는 작품만 백업 내용으로 덮어쓰고, 나머지 작품과 설정은 그대로 둡니다.",
                    onClick = { mode = RestoreMode.MERGE },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (mode == RestoreMode.OVERWRITE && currentBookCount > 0) confirmOverwrite = true else onRestore(mode)
            }) { Text("복원") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )

    if (confirmOverwrite) {
        ConfirmDialog(
            title = "지금 데이터를 바꿀까요?",
            message = "현재 작품 ${currentBookCount}개가 백업 내용으로 바뀝니다. 바뀌기 직전 상태는 '안전 백업'에 보관됩니다.",
            confirmText = "모두 바꾸기",
            destructive = true,
            onConfirm = {
                confirmOverwrite = false
                onRestore(RestoreMode.OVERWRITE)
            },
            onDismiss = { confirmOverwrite = false },
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(80.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ModeOption(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
