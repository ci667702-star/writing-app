package com.writingstudio.core.pdf

import android.graphics.BitmapFactory
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.writingstudio.core.markdown.MdBlock
import com.writingstudio.core.storage.ImageStorage
import com.writingstudio.domain.model.PdfOptions
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 페이지 크기와 본문 영역 (모두 [UNIT] 단위) */
internal class PageGeometry(options: PdfOptions) {
    val widthPt: Int = mmToPt(options.pageSize.widthMm).roundToInt()
    val heightPt: Int = mmToPt(options.pageSize.heightMm).roundToInt()
    val width = widthPt * UNIT
    val height = heightPt * UNIT
    val margin = mmToPt(options.marginMm) * UNIT
    val left = margin
    val right = width - margin
    val top = margin
    val bottom = height - margin
    val contentWidth = right - left
    val contentHeight = bottom - top
}

/** 한 페이지에 그릴 것들. 레이아웃 단계에서 만들고, 쪽 번호가 정해진 뒤 그린다. */
internal sealed interface PageItem {
    /** [layout] 의 [fromLine] ~ [toLine]-1 줄을 (x, y) 에 그린다. */
    class TextSlice(
        val layout: StaticLayout,
        val x: Float,
        val y: Float,
        val fromLine: Int,
        val toLine: Int,
        val background: Int? = null,
        val backgroundPad: Float = 0f,
    ) : PageItem {
        val height: Float get() = (layout.getLineTop(toLine) - layout.getLineTop(fromLine)).toFloat()
    }

    class Marker(val text: String, val paint: TextPaint, val rightX: Float, val baseline: Float) : PageItem
    class Bar(val rect: RectF, val color: Int) : PageItem
    class Image(val file: File, val rect: RectF) : PageItem
    class CoverImage(val file: File) : PageItem

    /** 차례 항목. 쪽 번호는 본문 배치가 끝난 뒤 [targetIndex] 로 찾는다. */
    class TocEntry(val slice: TextSlice, val targetIndex: Int, val numberPaint: TextPaint, val rightX: Float) : PageItem
}

internal class PageSpec(val showFolio: Boolean) {
    val items = mutableListOf<PageItem>()
}

/** 위에서 아래로 내용을 채우며 넘치면 새 페이지를 만든다. */
internal class Paginator(private val geo: PageGeometry, private val folio: Boolean) {
    val pages = mutableListOf<PageSpec>()
    private var current: PageSpec? = null
    var y = geo.top

    val hasPage: Boolean get() = current != null
    val atTop: Boolean get() = current == null || y <= geo.top + 0.5f
    val remaining: Float get() = if (current == null) geo.contentHeight else geo.bottom - y

    fun newPage() {
        current = PageSpec(folio).also { pages += it }
        y = geo.top
    }

    fun ensurePage() {
        if (current == null) newPage()
    }

    /** 페이지 맨 위에서는 위쪽 여백을 무시한다. */
    fun gap(amount: Float) {
        if (!atTop) y += amount
    }

    fun add(item: PageItem) {
        ensurePage()
        current!!.items += item
    }

    val currentIndex: Int get() = pages.lastIndex
}

/** 블록 배치에 쓰는 글꼴/간격 묶음 */
internal class PdfStyles(options: PdfOptions, geo: PageGeometry) {
    private val base = options.font.pdfTypeface()
    val fontSize = options.fontSizePt * UNIT
    val lineHeight = fontSize * options.lineSpacing
    val indentParagraphs = options.indentParagraphs

    val body = textPaint(base, fontSize)
    val quote = textPaint(base, fontSize, PdfColors.SECONDARY)
    val code = textPaint(android.graphics.Typeface.MONOSPACE, fontSize * 0.85f)
    val codeLineHeight = fontSize * 0.85f * 1.45f
    val rule = textPaint(base, fontSize, PdfColors.FAINT)
    val marker = textPaint(base, fontSize).apply { textAlign = android.graphics.Paint.Align.RIGHT }
    val folio = textPaint(base, fontSize * 0.8f, PdfColors.SECONDARY).apply { textAlign = android.graphics.Paint.Align.CENTER }

    fun heading(level: Int): TextPaint {
        val scale = when (level) {
            1 -> 1.45f
            2 -> 1.28f
            3 -> 1.14f
            else -> 1.05f
        }
        return textPaint(base, fontSize * scale, bold = true)
    }

    val chapterTitle = textPaint(base, fontSize * 1.7f, bold = true)
    val bookTitle = textPaint(base, fontSize * 2.2f, bold = true)
    val author = textPaint(base, fontSize * 1.15f, PdfColors.SECONDARY)
    val tocTitle = textPaint(base, fontSize * 1.45f, bold = true)
    val tocEntry = textPaint(base, fontSize)
    val tocNumber = textPaint(base, fontSize, PdfColors.SECONDARY).apply { textAlign = android.graphics.Paint.Align.RIGHT }

    val paragraphGap = if (options.indentParagraphs) 0f else lineHeight * 0.45f
    val blockGap = lineHeight * 0.8f
    val quoteIndent = fontSize * 1.4f
    val listIndent = fontSize * 1.8f
    val barWidth = max(UNIT * 1.2f, fontSize * 0.12f)
    val codePad = fontSize * 0.5f

    /** 화면에서 원본 픽셀을 그대로 키우지 않도록 하는 기준 (96dpi) */
    val pxToUnits = 0.75f * UNIT

    val sinkage = geo.contentHeight * 0.16f
}

/** Markdown 블록을 페이지에 배치한다. 줄 단위로 나누며 외톨이/과부 줄을 피한다. */
internal class BlockFlow(
    private val pag: Paginator,
    private val geo: PageGeometry,
    private val st: PdfStyles,
    private val imageStorage: ImageStorage,
) {
    var missingImages = 0
        private set

    private data class Ctx(val indent: Float = 0f, val quoteDepth: Int = 0, val marker: String? = null)

    fun blocks(blocks: List<MdBlock>) = blocks(blocks, Ctx())

    private fun blocks(blocks: List<MdBlock>, ctx: Ctx) {
        blocks.forEachIndexed { i, block ->
            val next = blocks.getOrNull(i + 1)
            block(block, if (i == 0) ctx else ctx.copy(marker = null), next)
        }
    }

    private fun block(block: MdBlock, ctx: Ctx, next: MdBlock?) {
        val x = geo.left + ctx.indent
        val width = geo.contentWidth - ctx.indent
        when (block) {
            is MdBlock.Paragraph -> {
                val inline = block.text.trimmed()
                if (inline.text.isBlank()) return
                val paint = if (ctx.quoteDepth > 0) st.quote else st.body
                val layout = buildLayout(
                    inline.toSpannable(),
                    paint,
                    width,
                    st.lineHeight,
                    justify = true,
                    firstLineIndent = if (st.indentParagraphs && ctx.marker == null) st.fontSize else 0f,
                )
                pag.gap(st.paragraphGap)
                text(layout, x, ctx)
            }
            is MdBlock.Heading -> {
                val inline = block.text.trimmed()
                if (inline.text.isBlank()) return
                val paint = st.heading(block.level)
                val layout = buildLayout(inline.toSpannable(), paint, width, paint.textSize * 1.35f)
                pag.gap(st.lineHeight * 1.1f)
                // 제목이 페이지 맨 아래에 혼자 남지 않도록 다음 두 줄과 함께 둔다
                val keepWith = if (next != null) st.lineHeight * 2 + st.lineHeight * 0.5f else 0f
                if (!pag.atTop && layout.height + keepWith > pag.remaining) pag.newPage()
                text(layout, x, ctx, keepTogether = true)
                pag.y += st.lineHeight * 0.4f
            }
            is MdBlock.Quote -> {
                pag.gap(st.paragraphGap)
                blocks(block.blocks, ctx.copy(indent = ctx.indent + st.quoteIndent, quoteDepth = ctx.quoteDepth + 1))
            }
            is MdBlock.ListBlock -> {
                pag.gap(st.paragraphGap)
                block.items.forEachIndexed { index, item ->
                    val marker = if (block.ordered) "${block.start + index}." else "•"
                    blocks(item, ctx.copy(indent = ctx.indent + st.listIndent, marker = marker))
                }
            }
            is MdBlock.CodeBlock -> {
                val code = block.code.trimEnd('\n')
                if (code.isEmpty()) return
                val layout = buildLayout(code, st.code, width - st.codePad * 2, st.codeLineHeight)
                pag.gap(st.blockGap)
                text(layout, x + st.codePad, ctx, background = PdfColors.CODE_BG, backgroundPad = st.codePad)
                pag.y += st.codePad * 0.6f
            }
            is MdBlock.Rule -> {
                val layout = buildLayout("＊　＊　＊", st.rule, width, st.lineHeight, align = Layout.Alignment.ALIGN_CENTER)
                pag.gap(st.blockGap)
                text(layout, x, ctx, keepTogether = true)
                pag.y += st.blockGap * 0.5f
            }
            is MdBlock.Image -> image(block, x, width, ctx)
        }
    }

    /** 한 문단(레이아웃)을 줄 단위로 페이지에 나눠 싣는다. */
    private fun text(
        layout: StaticLayout,
        x: Float,
        ctx: Ctx,
        keepTogether: Boolean = false,
        background: Int? = null,
        backgroundPad: Float = 0f,
    ) {
        val total = layout.lineCount
        if (total == 0) return
        var line = 0
        while (line < total) {
            pag.ensurePage()
            val avail = pag.remaining
            val top = layout.getLineTop(line)
            var fit = 0
            while (line + fit < total && layout.getLineBottom(line + fit) - top <= avail) fit++
            val rest = total - line - fit
            if (rest > 0) {
                val wholeHeight = layout.getLineTop(total) - top
                if (keepTogether && !pag.atTop && wholeHeight <= geo.contentHeight) {
                    pag.newPage(); continue
                }
                // 외톨이 줄: 문단 첫 줄만 페이지 끝에 남기지 않는다
                if (line == 0 && fit < min(2, total) && !pag.atTop) {
                    pag.newPage(); continue
                }
                // 과부 줄: 문단 마지막 한 줄만 다음 페이지로 넘기지 않는다
                if (rest == 1) {
                    if (fit >= 3 || (line > 0 && fit >= 2)) {
                        fit -= 1
                    } else if (line == 0 && !pag.atTop) {
                        pag.newPage(); continue
                    }
                }
                if (fit == 0) {
                    if (pag.atTop) fit = 1 else { pag.newPage(); continue }
                }
            }
            val slice = PageItem.TextSlice(layout, x, pag.y, line, line + fit, background, backgroundPad)
            pag.add(slice)
            if (ctx.quoteDepth > 0) addQuoteBars(ctx, pag.y, pag.y + slice.height)
            if (line == 0 && ctx.marker != null) {
                val baseline = pag.y + layout.getLineBaseline(0) - top
                pag.add(PageItem.Marker(ctx.marker, st.marker, x - st.fontSize * 0.45f, baseline))
            }
            pag.y += slice.height
            line += fit
            if (line < total) pag.newPage()
        }
    }

    private fun addQuoteBars(ctx: Ctx, top: Float, bottom: Float) {
        // 인용 안 목록 등으로 indent 가 더해졌을 수 있으므로 인용 깊이 기준으로 막대 위치를 정한다
        for (depth in 1..ctx.quoteDepth) {
            val barX = geo.left + (depth - 1) * st.quoteIndent + st.fontSize * 0.35f
            pag.add(PageItem.Bar(RectF(barX, top, barX + st.barWidth, bottom), PdfColors.BAR))
        }
    }

    private fun image(block: MdBlock.Image, x: Float, width: Float, ctx: Ctx) {
        val file = imageStorage.resolve(block.source)?.takeIf { it.isFile }
        if (file == null) {
            missingImages++
            return
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            missingImages++
            return
        }
        val aspect = bounds.outHeight.toFloat() / bounds.outWidth
        var w = min(width, bounds.outWidth * st.pxToUnits)
        var h = w * aspect
        val maxH = geo.contentHeight * 0.85f
        if (h > maxH) {
            h = maxH
            w = h / aspect
        }
        pag.gap(st.blockGap)
        if (h > pag.remaining) {
            // 남은 공간에 70% 이상 크기로 들어가면 줄여서 넣고, 아니면 다음 페이지로
            if (!pag.atTop && pag.remaining >= h * 0.7f) {
                h = pag.remaining
                w = h / aspect
            } else {
                pag.newPage()
            }
        }
        val left = x + (width - w) / 2
        pag.add(PageItem.Image(file, RectF(left, pag.y, left + w, pag.y + h)))
        if (ctx.quoteDepth > 0) addQuoteBars(ctx, pag.y, pag.y + h)
        pag.y += h
        pag.y += st.blockGap * 0.5f
    }

    /** 챕터(또는 작가의 말) 제목. 새 페이지에서 시작하면 위쪽을 조금 비운다. */
    fun chapterTitle(title: String, newPage: Boolean) {
        val layout = buildLayout(
            title.ifBlank { "제목 없음" },
            st.chapterTitle,
            geo.contentWidth,
            st.chapterTitle.textSize * 1.35f,
            align = Layout.Alignment.ALIGN_CENTER,
        )
        if (newPage || !pag.hasPage) {
            pag.newPage()
            pag.y += st.sinkage
        } else {
            pag.gap(st.lineHeight * 3)
            if (layout.height + st.lineHeight * 4 > pag.remaining) {
                pag.newPage()
                pag.y += st.sinkage
            }
        }
        text(layout, geo.left, Ctx(), keepTogether = true)
        pag.y += st.lineHeight * 1.8f
    }
}

/** 표지/제목/차례 같은 앞부분 페이지 */
internal class FrontMatter(private val geo: PageGeometry, private val st: PdfStyles) {

    fun titlePage(title: String, author: String): PageSpec {
        val page = PageSpec(showFolio = false)
        val titleLayout = buildLayout(title, st.bookTitle, geo.contentWidth, st.bookTitle.textSize * 1.3f, Layout.Alignment.ALIGN_CENTER)
        var y = geo.top + geo.contentHeight * 0.28f
        page.items += PageItem.TextSlice(titleLayout, geo.left, y, 0, titleLayout.lineCount)
        y += titleLayout.height + st.lineHeight * 2
        if (author.isNotBlank()) {
            val authorLayout = buildLayout(author, st.author, geo.contentWidth, st.author.textSize * 1.4f, Layout.Alignment.ALIGN_CENTER)
            page.items += PageItem.TextSlice(authorLayout, geo.left, y, 0, authorLayout.lineCount)
        }
        return page
    }

    fun coverPage(file: File): PageSpec = PageSpec(showFolio = false).apply { items += PageItem.CoverImage(file) }

    /** 차례. 쪽 번호 자리를 미리 비워 두므로, 번호가 정해지기 전에 페이지 수를 알 수 있다. */
    fun toc(titles: List<String>): List<PageSpec> {
        val pag = Paginator(geo, folio = false)
        pag.newPage()
        pag.y += st.sinkage * 0.5f
        val heading = buildLayout("차례", st.tocTitle, geo.contentWidth, st.tocTitle.textSize * 1.35f, Layout.Alignment.ALIGN_CENTER)
        pag.add(PageItem.TextSlice(heading, geo.left, pag.y, 0, heading.lineCount))
        pag.y += heading.height + st.lineHeight * 1.5f

        val numberReserve = st.tocNumber.measureText("0000") + st.fontSize
        titles.forEachIndexed { index, title ->
            val layout = buildLayout(title.ifBlank { "제목 없음" }, st.tocEntry, geo.contentWidth - numberReserve, st.lineHeight)
            if (index > 0) pag.gap(st.lineHeight * 0.3f)
            if (layout.height > pag.remaining && !pag.atTop) pag.newPage()
            val slice = PageItem.TextSlice(layout, geo.left, pag.y, 0, layout.lineCount)
            pag.add(PageItem.TocEntry(slice, index, st.tocNumber, geo.right))
            pag.y += layout.height
        }
        return pag.pages
    }
}
