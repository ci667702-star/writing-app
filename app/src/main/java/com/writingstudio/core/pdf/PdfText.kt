package com.writingstudio.core.pdf

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import com.writingstudio.core.markdown.InlineStyle
import com.writingstudio.core.markdown.MdInline
import com.writingstudio.domain.model.FontChoice
import java.util.Locale
import kotlin.math.roundToInt

/**
 * PDF 좌표 단위. 1pt 를 [UNIT] 로 쪼개서 레이아웃하면 정수 기반인 글꼴 메트릭에서도
 * 줄 간격을 0.25pt 단위로 맞출 수 있다. 그릴 때 캔버스를 1/UNIT 로 축소한다.
 */
internal const val UNIT = 4f

internal fun mmToPt(mm: Float): Float = mm * 72f / 25.4f

internal fun FontChoice.pdfTypeface(): Typeface = when (this) {
    FontChoice.SANS -> Typeface.SANS_SERIF
    FontChoice.SERIF -> Typeface.SERIF
    FontChoice.MONO -> Typeface.MONOSPACE
}

internal object PdfColors {
    const val TEXT = 0xFF1A1A1A.toInt()
    const val SECONDARY = 0xFF666666.toInt()
    const val FAINT = 0xFF9A9A9A.toInt()
    const val CODE_BG = 0xFFF0F0F0.toInt()
    const val BAR = 0xFFC8C8C8.toInt()
}

internal fun textPaint(typeface: Typeface, sizeUnits: Float, color: Int = PdfColors.TEXT, bold: Boolean = false): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
        textSize = sizeUnits
        this.color = color
        // 한글이 기기의 한국어용 CJK 글꼴로 대체되도록
        textLocale = Locale.KOREAN
    }

/**
 * 줄 높이를 글꼴과 상관없이 정확히 [height] 로 맞춘다 (API 29 의 LineHeightSpan.Standard 와 같은 방식).
 * 한글 대체 글꼴은 기본 줄 높이가 커서, 배수 방식으로는 줄 간격이 들쭉날쭉해진다.
 */
private class ExactLineHeightSpan(private val height: Int) : LineHeightSpan {
    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        fm: Paint.FontMetricsInt,
    ) {
        val original = fm.descent - fm.ascent
        if (original <= 0) return
        val ratio = height.toFloat() / original
        fm.descent = (fm.descent * ratio).roundToInt()
        fm.ascent = fm.descent - height
        fm.top = fm.ascent
        fm.bottom = fm.descent
    }
}

internal fun MdInline.toSpannable(): SpannableStringBuilder {
    val sb = SpannableStringBuilder(text)
    for (span in spans) {
        val start = span.start.coerceIn(0, text.length)
        val end = span.end.coerceIn(start, text.length)
        if (start == end) continue
        when (span.style) {
            InlineStyle.BOLD -> sb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            InlineStyle.ITALIC -> sb.setSpan(StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            InlineStyle.STRIKE -> sb.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            InlineStyle.CODE -> {
                sb.setSpan(TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(RelativeSizeSpan(0.9f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(BackgroundColorSpan(PdfColors.CODE_BG), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            // 종이 책에서는 링크를 일반 글자로 둔다 (PdfDocument 는 링크 주석을 지원하지 않음)
            InlineStyle.LINK -> Unit
        }
    }
    return sb
}

internal fun buildLayout(
    text: CharSequence,
    paint: TextPaint,
    width: Float,
    lineHeight: Float,
    align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    justify: Boolean = false,
    firstLineIndent: Float = 0f,
): StaticLayout {
    val sb = if (text is SpannableStringBuilder) text else SpannableStringBuilder(text)
    sb.setSpan(ExactLineHeightSpan(lineHeight.roundToInt()), 0, sb.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    if (firstLineIndent > 0f) {
        sb.setSpan(LeadingMarginSpan.Standard(firstLineIndent.roundToInt(), 0), 0, sb.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
    val builder = StaticLayout.Builder.obtain(sb, 0, sb.length, paint, width.toInt().coerceAtLeast(1))
        .setAlignment(align)
        .setIncludePad(false)
        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
    if (justify) {
        builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
    }
    return builder.build()
}
