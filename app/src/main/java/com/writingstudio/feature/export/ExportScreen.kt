package com.writingstudio.feature.export

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.writingstudio.AppContainer
import com.writingstudio.LocalAppContainer
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.LabeledSlider
import com.writingstudio.core.design.SectionHeader
import com.writingstudio.core.design.SegmentedChoice
import com.writingstudio.core.pdf.PdfExportResult
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.FontChoice
import com.writingstudio.domain.model.PdfOptions
import com.writingstudio.domain.model.PdfPageSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class ExportViewModel(private val container: AppContainer, private val bookId: String) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val book: Book? = null,
        val chapterCount: Int = 0,
        val totalChars: Int = 0,
        val options: PdfOptions = PdfOptions(),
        val progress: Float? = null,
        val result: PdfExportResult? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            val book = container.bookRepository.getBook(bookId)
            val metas = container.chapterRepository.getChapterMetas(bookId)
            val options = container.settingsRepository.settings.first().pdfOptions
            _state.value = UiState(
                loading = false,
                book = book,
                chapterCount = metas.size,
                totalChars = metas.sumOf { it.wordCount },
                options = options,
            )
        }
    }

    fun updateOptions(transform: (PdfOptions) -> PdfOptions) {
        if (job?.isActive == true) return
        val next = transform(_state.value.options)
        // 옵션이 바뀌면 이전 결과는 더 이상 맞지 않으므로 지운다
        _state.update { it.copy(options = next, result = null) }
        viewModelScope.launch { container.settingsRepository.update { it.copy(pdfOptions = next) } }
    }

    fun export() {
        val current = _state.value
        val book = current.book ?: return
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _state.update { it.copy(progress = 0f, result = null) }
            try {
                val chapters = container.chapterRepository.getChapters(bookId)
                val file = container.exportFiles.newFile(book.title, "pdf")
                // 작가명은 설정에서 관리한다 (예전에 작품별로 넣어 둔 값은 설정이 비어 있을 때만 사용)
                val author = container.settingsRepository.current().defaultAuthor.ifBlank { book.author }
                val result = container.pdfExporter.export(book.copy(author = author), chapters, current.options, file) { p ->
                    _state.update { it.copy(progress = p) }
                }
                _state.update { it.copy(progress = null, result = result) }
            } catch (e: CancellationException) {
                _state.update { it.copy(progress = null) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(progress = null) }
                _messages.send("PDF를 만들지 못했어요: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(progress = null) }
    }

    fun saveTo(uri: Uri) {
        val file = _state.value.result?.file ?: return
        viewModelScope.launch {
            val ok = runCatching { container.exportFiles.copyTo(file, uri) }.isSuccess
            _messages.send(if (ok) "PDF를 저장했어요" else "저장하지 못했어요")
        }
    }
}

@Composable
fun ExportScreen(bookId: String, onBack: () -> Unit) {
    val vm = appViewModel("export-$bookId") { ExportViewModel(it, bookId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.saveTo(uri)
    }

    Scaffold(
        topBar = { AppTopBar(title = "PDF 출판", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.navigationBarsPadding().padding(16.dp)) {
                    val progress = state.progress
                    val result = state.result
                    when {
                        progress != null -> {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "만드는 중… ${(progress * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = vm::cancel) { Text("취소") }
                            }
                        }
                        result != null -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            context.startActivity(container.exportFiles.viewIntent(result.file, "application/pdf"))
                                        } catch (_: ActivityNotFoundException) {
                                            scope.launch { snackbar.showSnackbar("PDF를 열 수 있는 앱이 없어요") }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) { Text("열기") }
                                OutlinedButton(
                                    onClick = {
                                        context.startActivity(container.exportFiles.shareIntent(result.file, "application/pdf", "PDF 공유"))
                                    },
                                    modifier = Modifier.weight(1f),
                                ) { Text("공유") }
                                Button(onClick = { saveLauncher.launch(result.file.name) }, modifier = Modifier.weight(1f)) {
                                    Text("파일로 저장")
                                }
                            }
                        }
                        else -> {
                            Button(
                                onClick = vm::export,
                                enabled = !state.loading && state.book != null && state.chapterCount > 0,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) { Text("PDF 만들기") }
                        }
                    }
                }
            }
        },
    ) { padding ->
        val book = state.book
        if (state.loading) return@Scaffold
        if (book == null) {
            Text("작품을 찾을 수 없어요.", modifier = Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        val options = state.options
        val editable = state.progress == null
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "챕터 ${state.chapterCount}개 · ${Formatters.chars(state.totalChars)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.chapterCount == 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("챕터가 없어서 PDF를 만들 수 없어요.", color = MaterialTheme.colorScheme.error)
                }
            }

            state.result?.let { ResultCard(it) }

            SectionHeader("판형")
            Column(Modifier.padding(horizontal = 20.dp)) {
                SegmentedChoice(PdfPageSize.entries, options.pageSize, { it.label }, { s -> if (editable) vm.updateOptions { it.copy(pageSize = s) } })
                Spacer(Modifier.height(4.dp))
                Text(
                    "${options.pageSize.widthMm.roundToInt()} × ${options.pageSize.heightMm.roundToInt()} mm",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionHeader("본문")
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("글꼴", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                SegmentedChoice(FontChoice.entries, options.font, { it.label }, { f -> if (editable) vm.updateOptions { it.copy(font = f) } })
                Spacer(Modifier.height(12.dp))
                CommitSlider("글자 크기", options.fontSizePt, 8f..14f, 11, { "%.1fpt".format(it) }) { v ->
                    vm.updateOptions { it.copy(fontSizePt = (v * 2).roundToInt() / 2f) }
                }
                CommitSlider("줄 간격", options.lineSpacing, 1.2f..2.2f, 9, { "%.1f".format(it) }) { v ->
                    vm.updateOptions { it.copy(lineSpacing = (v * 10).roundToInt() / 10f) }
                }
                CommitSlider("여백", options.marginMm, 10f..30f, 19, { "${it.roundToInt()}mm" }) { v ->
                    vm.updateOptions { it.copy(marginMm = v.roundToInt().toFloat()) }
                }
            }

            SectionHeader("구성")
            OptionSwitch(
                "표지 이미지",
                if (book.coverImagePath == null) "표지 이미지가 없어요. 제목 페이지가 첫 장이 됩니다." else "첫 장에 표지 이미지를 가득 채웁니다",
                options.includeCover && book.coverImagePath != null,
                enabled = editable && book.coverImagePath != null,
            ) { on -> vm.updateOptions { it.copy(includeCover = on) } }
            OptionSwitch("차례", "챕터 제목과 쪽 번호", options.includeToc, editable) { on ->
                vm.updateOptions { it.copy(includeToc = on) }
            }
            OptionSwitch(
                "작가의 말",
                if (book.authorNote.isBlank()) "작품 정보에 작가의 말이 없어요" else "책 끝에 넣습니다",
                options.includeAuthorNote && book.authorNote.isNotBlank(),
                enabled = editable && book.authorNote.isNotBlank(),
            ) { on -> vm.updateOptions { it.copy(includeAuthorNote = on) } }
            OptionSwitch("챕터마다 새 페이지", "끄면 챕터를 이어서 싣습니다", options.chapterStartsNewPage, editable) { on ->
                vm.updateOptions { it.copy(chapterStartsNewPage = on) }
            }
            OptionSwitch("문단 첫 줄 들여쓰기", "켜면 문단 사이 여백 대신 들여쓰기를 씁니다", options.indentParagraphs, editable) { on ->
                vm.updateOptions { it.copy(indentParagraphs = on) }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "한글은 기기에 들어 있는 글꼴로 인쇄됩니다. 쪽 번호는 PDF 뷰어의 쪽 번호와 같게 표지부터 셉니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun ResultCard(result: PdfExportResult) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("PDF를 만들었어요", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${result.pageCount}쪽 · ${Formatters.fileSize(result.file.length())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (result.missingImages > 0) {
                    Text(
                        "이미지 ${result.missingImages}개를 찾을 수 없어 빠졌어요",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommitSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    format: (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    LabeledSlider(
        label = label,
        valueText = format(draft),
        value = draft,
        range = range,
        steps = steps,
        onValueChange = { draft = it },
        onValueChangeFinished = { onCommit(draft) },
    )
}

@Composable
private fun OptionSwitch(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
