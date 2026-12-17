package com.writingstudio.feature.reader

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.writingstudio.appViewModel
import com.writingstudio.core.design.AppIcons
import com.writingstudio.core.design.LocalDarkTheme
import com.writingstudio.core.design.ReaderPalette
import com.writingstudio.core.design.readerPalette
import com.writingstudio.core.design.toFontFamily
import com.writingstudio.core.markdown.MarkdownStyle
import com.writingstudio.core.markdown.markdownItems
import com.writingstudio.domain.model.AppSettings
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(
    chapterId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val vm = appViewModel(key = "reader-$chapterId") {
        ReaderViewModel(chapterId, it.chapterRepository, it.bookRepository, it.settingsRepository)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val saved by vm.settings.collectAsStateWithLifecycle()
    // 설정 시트에서 슬라이더를 움직이는 동안 바로 보여 줄 임시 값
    var draft by remember { mutableStateOf<AppSettings?>(null) }
    val settings = draft ?: saved
    val palette = readerPalette(settings.readerTheme, LocalDarkTheme.current)
    var barsVisible by rememberSaveable { mutableStateOf(true) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.missing) { if (state.missing) onBack() }
    SystemBarAppearance(dark = palette.isDark)

    val style = MarkdownStyle(
        fontFamily = settings.readerFont.toFontFamily(),
        fontSizeSp = settings.readerFontSize.toFloat(),
        lineSpacing = settings.readerLineSpacing,
        textColor = palette.text,
        secondaryColor = palette.secondary,
        linkColor = palette.accent,
        codeBackground = palette.codeBackground,
        ruleColor = palette.rule,
        blockSpacing = (settings.readerFontSize * 0.9f).dp,
    )
    val columnModifier = Modifier
        .widthIn(max = settings.readerMaxWidthDp.dp)
        .fillMaxWidth()
        .padding(horizontal = settings.readerMarginDp.dp)
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(Unit) { detectTapGestures(onTap = { barsVisible = !barsVisible }) },
    ) {
        val listState = key(state.chapterId) { rememberLazyListState() }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = topInset + 72.dp, bottom = bottomInset + 120.dp),
        ) {
            item(key = "title") {
                Column(columnModifier.padding(bottom = 32.dp)) {
                    Text(state.bookTitle, color = palette.secondary, fontSize = 13.sp, fontFamily = style.fontFamily)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        state.chapterTitle,
                        color = palette.text,
                        fontFamily = style.fontFamily,
                        fontSize = (settings.readerFontSize * 1.45f).sp,
                        lineHeight = (settings.readerFontSize * 1.45f * 1.3f).sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (!state.loading && state.blocks.isEmpty()) {
                item(key = "empty") { Text("아직 내용이 없어요.", color = palette.secondary, modifier = columnModifier) }
            }
            markdownItems(state.blocks, style, columnModifier)
            item(key = "footer") {
                ChapterFooter(
                    palette = palette,
                    hasPrevious = state.previousId != null,
                    hasNext = state.nextId != null,
                    onPrevious = { state.previousId?.let(vm::goTo) },
                    onNext = { state.nextId?.let(vm::goTo) },
                    modifier = columnModifier.padding(top = 48.dp),
                )
            }
        }

        AnimatedVisibility(visible = barsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Surface(color = palette.background) {
                Column(Modifier.statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(AppIcons.ArrowBack, contentDescription = "뒤로", tint = palette.text)
                        }
                        Text(
                            state.chapterTitle,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onEdit(state.chapterId) }, enabled = state.chapterId.isNotEmpty()) {
                            Icon(AppIcons.Edit, contentDescription = "이 챕터 편집", tint = palette.text)
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(AppIcons.TextFields, contentDescription = "읽기 설정", tint = palette.text)
                        }
                    }
                    HorizontalDivider(color = palette.rule)
                }
            }
        }

        AnimatedVisibility(visible = barsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Surface(color = palette.background) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = palette.rule)
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { state.previousId?.let(vm::goTo) }, enabled = state.previousId != null) {
                            Icon(AppIcons.KeyboardArrowLeft, contentDescription = null, tint = palette.text)
                            Text("이전", color = if (state.previousId != null) palette.text else palette.secondary)
                        }
                        IconButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }, enabled = listState.canScrollBackward) {
                            Icon(
                                AppIcons.VerticalAlignTop,
                                contentDescription = "맨 위로",
                                tint = if (listState.canScrollBackward) palette.text else palette.secondary,
                            )
                        }
                        Text(
                            if (state.count > 0) "${state.index + 1} / ${state.count}" else "",
                            color = palette.secondary,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                scope.launch {
                                    listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                                }
                            },
                            enabled = listState.canScrollForward,
                        ) {
                            Icon(
                                AppIcons.VerticalAlignBottom,
                                contentDescription = "맨 아래로",
                                tint = if (listState.canScrollForward) palette.text else palette.secondary,
                            )
                        }
                        TextButton(onClick = { state.nextId?.let(vm::goTo) }, enabled = state.nextId != null) {
                            Text("다음", color = if (state.nextId != null) palette.text else palette.secondary)
                            Icon(AppIcons.KeyboardArrowRight, contentDescription = null, tint = palette.text)
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ReaderSettingsSheet(
            settings = settings,
            onPreview = { draft = it },
            onCommit = {
                vm.saveSettings(it)
                draft = null
            },
            onDismiss = {
                draft?.let(vm::saveSettings)
                draft = null
                showSettings = false
            },
        )
    }
}

@Composable
private fun ChapterFooter(
    palette: ReaderPalette,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("·  ·  ·", color = palette.secondary)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onPrevious, enabled = hasPrevious) {
                Text("← 이전 챕터", color = if (hasPrevious) palette.accent else palette.secondary)
            }
            TextButton(onClick = onNext, enabled = hasNext) {
                Text(if (hasNext) "다음 챕터 →" else "마지막 챕터", color = if (hasNext) palette.accent else palette.secondary)
            }
        }
    }
}

/** 읽기 테마(어둡게/밝게)에 맞춰 상태 표시줄 아이콘 색을 바꾸고, 나갈 때 되돌린다. */
@Composable
private fun SystemBarAppearance(dark: Boolean) {
    val view = LocalView.current
    DisposableEffect(dark) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousStatus = controller?.isAppearanceLightStatusBars
        val previousNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = !dark
        controller?.isAppearanceLightNavigationBars = !dark
        onDispose {
            if (previousStatus != null) controller.isAppearanceLightStatusBars = previousStatus
            if (previousNav != null) controller.isAppearanceLightNavigationBars = previousNav
        }
    }
}
