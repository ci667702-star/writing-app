package com.writingstudio.feature.book

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.writingstudio.appViewModel
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.BookCover
import com.writingstudio.core.design.ConfirmDialog
import com.writingstudio.core.design.SegmentedChoice
import com.writingstudio.domain.model.BookStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookEditScreen(
    bookId: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val vm = appViewModel(key = "edit-${bookId ?: "new"}") {
        BookEditViewModel(bookId, it.bookRepository, it.imageRepository, it.settingsRepository)
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.pickCover(it) }
    }

    val tryBack: () -> Unit = {
        if (vm.hasChanges()) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(onBack = tryBack)

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(title = if (vm.isNew) "새 작품" else "작품 정보", onBack = tryBack) {
                TextButton(onClick = { vm.save(onSaved) }, enabled = !vm.saving && !vm.loading) { Text("저장") }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (vm.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    BookCover(vm.coverPath, Modifier.width(90.dp).height(120.dp))
                    if (vm.importingCover) CircularProgressIndicator(Modifier.size(28.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    OutlinedButton(
                        onClick = { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !vm.importingCover,
                    ) { Text(if (vm.coverPath == null) "표지 선택" else "표지 바꾸기") }
                    if (vm.coverPath != null) {
                        TextButton(onClick = { vm.removeCover() }) { Text("표지 없애기") }
                    }
                    Text(
                        "이미지는 앱 안에 복사되어 보관돼요.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }

            OutlinedTextField(
                value = vm.title,
                onValueChange = vm::onTitleChange,
                label = { Text("제목 *") },
                isError = vm.titleError,
                supportingText = if (vm.titleError) ({ Text("제목을 입력해 주세요") }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = vm.author,
                onValueChange = { vm.author = it },
                label = { Text("작가명") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = vm.genre,
                onValueChange = { vm.genre = it },
                label = { Text("장르") },
                placeholder = { Text("예: 판타지, 로맨스, 에세이") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column {
                Text("상태", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                SegmentedChoice(
                    options = BookStatus.entries,
                    selected = vm.status,
                    label = { it.label },
                    onSelect = { vm.status = it },
                )
            }

            Column {
                OutlinedTextField(
                    value = vm.tagInput,
                    onValueChange = vm::onTagInputChange,
                    label = { Text("태그") },
                    placeholder = { Text("입력 후 추가 (쉼표로 여러 개)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { vm.commitTagInput() }),
                    trailingIcon = {
                        IconButton(onClick = { vm.commitTagInput() }, enabled = vm.tagInput.isNotBlank()) {
                            Icon(Icons.Filled.Add, contentDescription = "태그 추가")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (vm.tags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.tags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { vm.removeTag(tag) },
                                label = { Text("#$tag") },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "$tag 삭제", modifier = Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = vm.description,
                onValueChange = { vm.description = it },
                label = { Text("작품 소개") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = vm.authorNote,
                onValueChange = { vm.authorNote = it },
                label = { Text("작가의 말") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "저장하지 않고 나갈까요?",
            message = "입력한 내용이 저장되지 않습니다.",
            confirmText = "나가기",
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                onBack()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}
