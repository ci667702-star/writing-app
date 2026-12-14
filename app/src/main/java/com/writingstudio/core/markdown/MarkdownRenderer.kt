package com.writingstudio.core.markdown

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.writingstudio.core.design.LocalImageResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class MarkdownStyle(
    val fontFamily: FontFamily,
    val fontSizeSp: Float,
    val lineSpacing: Float,
    val textColor: Color,
    val secondaryColor: Color,
    val linkColor: Color,
    val codeBackground: Color,
    val ruleColor: Color,
    val blockSpacing: Dp = 14.dp,
) {
    val body: TextStyle
        get() = TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * lineSpacing).sp,
            color = textColor,
        )

    fun heading(level: Int): TextStyle {
        val scale = when (level) {
            1 -> 1.55f
            2 -> 1.32f
            3 -> 1.15f
            else -> 1.0f
        }
        val size = fontSizeSp * scale
        return TextStyle(
            fontFamily = fontFamily,
            fontSize = size.sp,
            lineHeight = (size * 1.35f).sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
        )
    }
}

fun MdInline.toAnnotatedString(style: MarkdownStyle): AnnotatedString = buildAnnotatedString {
    append(text)
    for (span in spans) {
        when (span.style) {
            InlineStyle.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), span.start, span.end)
            InlineStyle.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
            InlineStyle.STRIKE -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), span.start, span.end)
            InlineStyle.CODE -> addStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = style.codeBackground, fontSize = 0.9.em),
                span.start,
                span.end,
            )
            InlineStyle.LINK -> {
                val url = span.url
                val linkStyle = SpanStyle(color = style.linkColor, textDecoration = TextDecoration.Underline)
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    addLink(LinkAnnotation.Url(url, TextLinkStyles(style = linkStyle)), span.start, span.end)
                } else {
                    addStyle(linkStyle, span.start, span.end)
                }
            }
        }
    }
}

/** 긴 문서를 위해 블록 단위로 LazyColumn 아이템을 만든다. */
fun LazyListScope.markdownItems(
    blocks: List<MdBlock>,
    style: MarkdownStyle,
    itemModifier: Modifier = Modifier,
) {
    itemsIndexed(blocks, contentType = { _, block -> block::class }) { index, block ->
        MarkdownBlock(
            block = block,
            style = style,
            modifier = itemModifier.padding(top = if (index == 0) 0.dp else style.blockSpacing),
        )
    }
}

/** 짧은 문서용 (스크롤 컨테이너 안에서 사용) */
@Composable
fun MarkdownColumn(blocks: List<MdBlock>, style: MarkdownStyle, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(style.blockSpacing)) {
        blocks.forEach { MarkdownBlock(it, style) }
    }
}

@Composable
fun MarkdownBlock(block: MdBlock, style: MarkdownStyle, modifier: Modifier = Modifier) {
    when (block) {
        is MdBlock.Heading -> Text(
            text = block.text.toAnnotatedString(style),
            style = style.heading(block.level),
            modifier = modifier.padding(top = if (block.level <= 2) 8.dp else 4.dp),
        )

        is MdBlock.Paragraph -> Text(
            text = block.text.toAnnotatedString(style),
            style = style.body,
            modifier = modifier,
        )

        is MdBlock.Quote -> {
            val barColor = style.ruleColor
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .drawBehind { drawRect(barColor, size = Size(3.dp.toPx(), size.height)) }
                    .padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(style.blockSpacing / 2),
            ) {
                val quoteStyle = style.copy(textColor = style.secondaryColor)
                block.blocks.forEach { MarkdownBlock(it, quoteStyle) }
            }
        }

        is MdBlock.ListBlock -> Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEachIndexed { index, item ->
                Row {
                    val marker = if (block.ordered) "${block.start + index}." else "•"
                    Text(
                        text = marker,
                        style = style.body,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 24.dp).padding(end = 8.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item.forEach { MarkdownBlock(it, style) }
                    }
                }
            }
        }

        is MdBlock.CodeBlock -> Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(style.codeBackground)
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Text(
                text = block.code,
                style = style.body.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = (style.fontSizeSp * 0.85f).sp,
                    lineHeight = (style.fontSizeSp * 0.85f * 1.45f).sp,
                ),
                softWrap = false,
            )
        }

        is MdBlock.Image -> MarkdownImage(block, style, modifier)

        MdBlock.Rule -> Box(modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text("＊　＊　＊", color = style.secondaryColor, style = style.body)
        }
    }
}

@Composable
private fun MarkdownImage(block: MdBlock.Image, style: MarkdownStyle, modifier: Modifier) {
    val resolver = LocalImageResolver.current
    val file = remember(block.source) { resolver(block.source) }
    // 레이아웃이 튀지 않도록 이미지 비율을 먼저 읽는다
    val aspect by produceState<Float?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            if (file == null || !file.exists()) return@withContext -1f
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            if (options.outWidth > 0 && options.outHeight > 0) options.outWidth.toFloat() / options.outHeight else -1f
        }
    }
    when (val ratio = aspect) {
        null -> Box(modifier.fillMaxWidth().heightIn(min = 120.dp))
        -1f -> Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(style.codeBackground)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val reason = if (block.source.startsWith("http")) "외부 이미지는 표시하지 않습니다 (오프라인 전용)" else "이미지를 찾을 수 없습니다"
            Text("$reason\n${block.source}", color = style.secondaryColor, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        else -> AsyncImage(
            model = file,
            contentDescription = block.alt.ifBlank { "이미지" },
            contentScale = ContentScale.Fit,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(4.dp)),
        )
    }
}
