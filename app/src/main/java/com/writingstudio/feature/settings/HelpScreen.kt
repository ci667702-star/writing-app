package com.writingstudio.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.toFontFamily
import com.writingstudio.core.markdown.MarkdownParser
import com.writingstudio.core.markdown.MarkdownStyle
import com.writingstudio.core.markdown.MdBlock
import com.writingstudio.core.markdown.markdownItems
import com.writingstudio.domain.model.FontChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 앱 안의 사용 설명서. assets/help.md 를 앱의 Markdown 렌더러로 그대로 보여준다. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val blocks by produceState<List<MdBlock>?>(null) {
        value = withContext(Dispatchers.IO) {
            val text = context.assets.open("help.md").bufferedReader().use { it.readText() }
            MarkdownParser.parse(text)
        }
    }
    val style = uiMarkdownStyle()

    Scaffold(topBar = { AppTopBar(title = "도움말", onBack = onBack) }) { padding ->
        val content = blocks ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 40.dp),
        ) {
            markdownItems(
                blocks = content,
                style = style,
                itemModifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp),
            )
        }
    }
}

/** 앱 화면(도움말, 기록 미리보기)에서 Markdown 을 보여 줄 때 쓰는 기본 스타일 */
@Composable
fun uiMarkdownStyle(): MarkdownStyle {
    val colors = MaterialTheme.colorScheme
    return MarkdownStyle(
        fontFamily = FontChoice.SANS.toFontFamily(),
        fontSizeSp = 16f,
        lineSpacing = 1.6f,
        textColor = colors.onSurface,
        secondaryColor = colors.onSurfaceVariant,
        linkColor = colors.primary,
        codeBackground = colors.surfaceContainerHighest,
        ruleColor = colors.outlineVariant,
        blockSpacing = 12.dp,
    )
}
