package com.writingstudio.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.writingstudio.core.markdown.MarkdownParser
import com.writingstudio.core.storage.ImageStorage
import com.writingstudio.domain.model.Book
import com.writingstudio.domain.model.Chapter
import com.writingstudio.domain.model.PdfOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

data class PdfExportResult(
    val file: File,
    val pageCount: Int,
    /** 파일이 없거나 읽을 수 없어 빠진 이미지 수 */
    val missingImages: Int,
)

/**
 * 작품을 책 형태의 PDF 로 만든다.
 *
 * 1단계(레이아웃): 표지·제목·차례·본문을 페이지 단위로 배치하고 챕터 시작 쪽을 기록한다.
 * 2단계(그리기): 정해진 쪽 번호로 차례를 채우고 [PdfDocument] 에 그린다.
 *
 * 쪽 번호는 PDF 뷰어의 쪽 번호와 같도록 표지부터 센다. 본문 페이지에만 인쇄한다.
 */
class PdfBookExporter(private val imageStorage: ImageStorage) {

    suspend fun export(
        book: Book,
        chapters: List<Chapter>,
        options: PdfOptions,
        output: File,
        onProgress: (Float) -> Unit = {},
    ): PdfExportResult = withContext(Dispatchers.Default) {
        val geo = PageGeometry(options)
        val st = PdfStyles(options, geo)
        val front = FrontMatter(geo, st)

        // ---- 1단계: 레이아웃 ----
        val frontPages = mutableListOf<PageSpec>()
        val coverFile = book.coverImagePath?.let(imageStorage::resolve)?.takeIf { options.includeCover && it.isFile }
        if (coverFile != null) frontPages += front.coverPage(coverFile)
        frontPages += front.titlePage(book.title, book.author)

        val authorNote = book.authorNote.takeIf { options.includeAuthorNote && it.isNotBlank() }
        val tocTitles = chapters.map { it.title } + listOfNotNull(authorNote?.let { "작가의 말" })
        val tocPages = if (options.includeToc && tocTitles.isNotEmpty()) front.toc(tocTitles) else emptyList()

        val body = Paginator(geo, folio = true)
        val flow = BlockFlow(body, geo, st, imageStorage)
        val sectionStarts = mutableListOf<Int>()
        chapters.forEachIndexed { index, chapter ->
            coroutineContext.ensureActive()
            flow.chapterTitle(chapter.title, newPage = options.chapterStartsNewPage || index == 0)
            sectionStarts += body.currentIndex
            flow.blocks(MarkdownParser.parse(chapter.markdownContent))
            onProgress(0.5f * (index + 1) / max(1, chapters.size))
        }
        if (authorNote != null) {
            flow.chapterTitle("작가의 말", newPage = true)
            sectionStarts += body.currentIndex
            flow.blocks(MarkdownParser.parse(authorNote))
        }

        val offset = frontPages.size + tocPages.size
        val allPages = frontPages + tocPages + body.pages
        val pageNumberOf = { sectionIndex: Int -> offset + sectionStarts[sectionIndex] + 1 }

        // ---- 2단계: 그리기 ----
        val document = PdfDocument()
        try {
            allPages.forEachIndexed { index, spec ->
                coroutineContext.ensureActive()
                val info = PdfDocument.PageInfo.Builder(geo.widthPt, geo.heightPt, index + 1).create()
                val page = document.startPage(info)
                drawPage(page.canvas, spec, index + 1, geo, st, pageNumberOf)
                document.finishPage(page)
                onProgress(0.5f + 0.45f * (index + 1) / allPages.size)
            }
            coroutineContext.ensureActive()
            withContext(Dispatchers.IO) {
                output.parentFile?.mkdirs()
                output.outputStream().use { document.writeTo(it) }
            }
        } catch (t: Throwable) {
            output.delete()
            throw t
        } finally {
            document.close()
        }
        onProgress(1f)
        PdfExportResult(output, allPages.size, flow.missingImages)
    }

    private fun drawPage(
        canvas: Canvas,
        spec: PageSpec,
        pageNumber: Int,
        geo: PageGeometry,
        st: PdfStyles,
        pageNumberOf: (Int) -> Int,
    ) {
        canvas.save()
        canvas.scale(1f / UNIT, 1f / UNIT)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        for (item in spec.items) {
            when (item) {
                is PageItem.TextSlice -> drawSlice(canvas, item, fill)
                is PageItem.Marker -> canvas.drawText(item.text, item.rightX, item.baseline, item.paint)
                is PageItem.Bar -> {
                    fill.color = item.color
                    canvas.drawRect(item.rect, fill)
                }
                is PageItem.Image -> drawImage(canvas, item.file, item.rect, crop = false)
                is PageItem.CoverImage -> drawImage(canvas, item.file, RectF(0f, 0f, geo.width, geo.height), crop = true)
                is PageItem.TocEntry -> drawTocEntry(canvas, item, pageNumberOf(item.targetIndex), st, fill)
            }
        }
        if (spec.showFolio) {
            val baseline = geo.bottom + (geo.height - geo.bottom) / 2 + st.folio.textSize * 0.35f
            canvas.drawText(pageNumber.toString(), geo.width / 2, baseline, st.folio)
        }
        canvas.restore()
    }

    private fun drawSlice(canvas: Canvas, slice: PageItem.TextSlice, fill: Paint) {
        val layout = slice.layout
        val top = layout.getLineTop(slice.fromLine).toFloat()
        val bottom = layout.getLineTop(slice.toLine).toFloat()
        if (slice.background != null) {
            fill.color = slice.background
            val pad = slice.backgroundPad
            canvas.drawRect(
                slice.x - pad,
                slice.y - pad * 0.6f,
                slice.x + layout.width + pad,
                slice.y + (bottom - top) + pad * 0.6f,
                fill,
            )
        }
        canvas.save()
        canvas.translate(slice.x, slice.y - top)
        // 기울임 글자가 잘리지 않도록 좌우는 넉넉히, 위아래는 줄 경계에서 자른다
        val slack = layout.paint.textSize
        canvas.clipRect(-slack, top, layout.width + slack, bottom)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawTocEntry(canvas: Canvas, entry: PageItem.TocEntry, number: Int, st: PdfStyles, fill: Paint) {
        val slice = entry.slice
        drawSlice(canvas, slice, fill)
        val layout = slice.layout
        val last = layout.lineCount - 1
        val baseline = slice.y + layout.getLineBaseline(last)
        val numberText = number.toString()
        canvas.drawText(numberText, entry.rightX, baseline, entry.numberPaint)

        // 제목 끝과 쪽 번호 사이를 점선으로 잇는다
        val dotsStart = slice.x + layout.getLineRight(last) + st.fontSize * 0.6f
        val dotsEnd = entry.rightX - entry.numberPaint.measureText(numberText) - st.fontSize * 0.6f
        val step = st.fontSize * 0.5f
        val radius = max(UNIT * 0.35f, st.fontSize * 0.05f)
        fill.color = 0xFFAAAAAA.toInt()
        var x = dotsStart
        val dotY = baseline - st.fontSize * 0.28f
        while (x <= dotsEnd) {
            canvas.drawCircle(x, dotY, radius, fill)
            x += step
        }
    }

    /**
     * 이미지는 그릴 때마다 필요한 해상도(약 150dpi)로만 읽는다.
     * PdfDocument 는 파일을 쓸 때까지 모든 페이지를 메모리에 들고 있으므로 원본 해상도로 읽지 않는다.
     */
    private fun drawImage(canvas: Canvas, file: File, rect: RectF, crop: Boolean) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        val targetPx = (max(rect.width(), rect.height()) / UNIT * 150f / 72f).roundToInt().coerceAtLeast(1)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
        val bitmap: Bitmap = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return
        // recycle() 하지 않는다: 페이지 기록(PdfDocument)이 파일을 쓸 때까지 픽셀을 참조한다
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (crop) {
            // 표지: 페이지 비율에 맞춰 가운데를 잘라 가득 채운다
            canvas.drawColor(Color.WHITE)
            val src = centerCrop(bitmap.width, bitmap.height, rect.width() / rect.height())
            canvas.drawBitmap(bitmap, src, rect, paint)
        } else {
            canvas.drawBitmap(bitmap, null, rect, paint)
        }
    }

    private fun centerCrop(width: Int, height: Int, targetAspect: Float): Rect {
        val aspect = width.toFloat() / height
        return if (aspect > targetAspect) {
            val w = (height * targetAspect).roundToInt()
            val left = (width - w) / 2
            Rect(left, 0, left + w, height)
        } else {
            val h = (width / targetAspect).roundToInt()
            val top = (height - h) / 2
            Rect(0, top, width, top + h)
        }
    }
}
