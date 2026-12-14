import fontkit from '@pdf-lib/fontkit'
import {
  clip,
  degrees,
  endPath,
  PDFDocument,
  popGraphicsState,
  pushGraphicsState,
  rectangle,
  rgb,
  type PDFFont,
  type PDFImage,
  type PDFPage,
  type RGB,
} from 'pdf-lib'
import { parseMarkdown, trimInline, type MdBlock } from '../markdown'
import { PAGE_SIZES, type PdfOptions } from '../settings'
import { hardenFont, layoutText, lineRight, measure, type Align, type FontSet, type TextLayout } from './text'

/**
 * 작품을 책 형태의 PDF 로 만든다 (안드로이드 PdfBookExporter 와 같은 배치 규칙).
 * 1단계(레이아웃): 표지·제목·차례·본문을 페이지 단위로 배치하고 챕터 시작 쪽을 기록한다.
 * 2단계(그리기): 정해진 쪽 번호로 차례를 채우고 그린다.
 * 쪽 번호는 PDF 뷰어와 같도록 표지부터 세고, 본문 페이지에만 인쇄한다.
 */

export interface PdfFontBytes {
  serifRegular?: ArrayBuffer
  serifBold?: ArrayBuffer
  sansRegular: ArrayBuffer
  sansBold?: ArrayBuffer
}

export interface PdfImageSource {
  bytes: Uint8Array
  /** jpg 나 png 만 넣을 수 있다 (그 밖의 형식은 호출하는 쪽에서 바꾼다) */
  kind: 'jpg' | 'png'
}

export interface PdfInput {
  title: string
  author: string
  authorNote: string
  coverPath: string | null
  chapters: { title: string; markdown: string }[]
  options: PdfOptions
  fonts: PdfFontBytes
  loadImage: (path: string) => Promise<PdfImageSource | null>
  onProgress?: (fraction: number) => void
}

export interface PdfResult {
  bytes: Uint8Array
  pageCount: number
  missingImages: number
}

const C = {
  TEXT: rgb(0x1a / 255, 0x1a / 255, 0x1a / 255),
  SECONDARY: rgb(0x66 / 255, 0x66 / 255, 0x66 / 255),
  FAINT: rgb(0x9a / 255, 0x9a / 255, 0x9a / 255),
  CODE_BG: rgb(0xf0 / 255, 0xf0 / 255, 0xf0 / 255),
  BAR: rgb(0xc8 / 255, 0xc8 / 255, 0xc8 / 255),
  DOT: rgb(0xaa / 255, 0xaa / 255, 0xaa / 255),
  WHITE: rgb(1, 1, 1),
}

const mmToPt = (mm: number) => (mm * 72) / 25.4

// ---------------------------------------------------------------- 페이지 구성

class Geometry {
  width: number
  height: number
  left: number
  right: number
  top: number
  bottom: number
  contentWidth: number
  contentHeight: number
  constructor(o: PdfOptions) {
    const size = PAGE_SIZES[o.pageSize]
    this.width = Math.round(mmToPt(size.widthMm))
    this.height = Math.round(mmToPt(size.heightMm))
    const m = mmToPt(o.marginMm)
    this.left = m
    this.right = this.width - m
    this.top = m
    this.bottom = this.height - m
    this.contentWidth = this.right - this.left
    this.contentHeight = this.bottom - this.top
  }
}

interface Paint {
  fonts: FontSet
  size: number
  color: RGB
}

type Item =
  | { kind: 'text'; layout: TextLayout; paint: Paint; x: number; y: number; from: number; to: number; background?: RGB; pad?: number }
  | { kind: 'marker'; text: string; paint: Paint; rightX: number; baseline: number }
  | { kind: 'bar'; x: number; y: number; w: number; h: number }
  | { kind: 'image'; image: PDFImage; x: number; y: number; w: number; h: number }
  | { kind: 'cover'; image: PDFImage }
  | { kind: 'toc'; slice: Extract<Item, { kind: 'text' }>; target: number; numberPaint: Paint; rightX: number }

interface PageSpec {
  folio: boolean
  items: Item[]
}

const sliceHeight = (s: { layout: TextLayout; from: number; to: number }) => (s.to - s.from) * s.layout.lineHeight

class Paginator {
  pages: PageSpec[] = []
  private current: PageSpec | null = null
  y: number
  constructor(
    private geo: Geometry,
    private folio: boolean,
  ) {
    this.y = geo.top
  }
  get hasPage() {
    return this.current != null
  }
  get atTop() {
    return this.current == null || this.y <= this.geo.top + 0.5
  }
  get remaining() {
    return this.current == null ? this.geo.contentHeight : this.geo.bottom - this.y
  }
  get currentIndex() {
    return this.pages.length - 1
  }
  newPage() {
    this.current = { folio: this.folio, items: [] }
    this.pages.push(this.current)
    this.y = this.geo.top
  }
  ensurePage() {
    if (!this.current) this.newPage()
  }
  /** 페이지 맨 위에서는 위쪽 여백을 무시한다 */
  gap(amount: number) {
    if (!this.atTop) this.y += amount
  }
  add(item: Item) {
    this.ensurePage()
    this.current!.items.push(item)
  }
}

class Styles {
  fontSize: number
  lineHeight: number
  indentParagraphs: boolean
  body: Paint
  quote: Paint
  code: Paint
  codeLineHeight: number
  rule: Paint
  marker: Paint
  folio: Paint
  chapterTitle: Paint
  bookTitle: Paint
  author: Paint
  tocTitle: Paint
  tocEntry: Paint
  tocNumber: Paint
  paragraphGap: number
  blockGap: number
  quoteIndent: number
  listIndent: number
  barWidth: number
  codePad: number
  /** 원본 픽셀을 그대로 키우지 않도록 하는 기준 (96dpi) */
  pxToPt = 0.75
  sinkage: number
  constructor(
    o: PdfOptions,
    geo: Geometry,
    base: FontSet,
    private boldSet: FontSet,
    codeSet: FontSet,
  ) {
    this.fontSize = o.fontSizePt
    this.lineHeight = this.fontSize * o.lineSpacing
    this.indentParagraphs = o.indentParagraphs
    const p = (fonts: FontSet, size: number, color = C.TEXT): Paint => ({ fonts, size, color })
    this.body = p(base, this.fontSize)
    this.quote = p(base, this.fontSize, C.SECONDARY)
    this.code = p(codeSet, this.fontSize * 0.85)
    this.codeLineHeight = this.fontSize * 0.85 * 1.45
    this.rule = p(base, this.fontSize, C.FAINT)
    this.marker = p(base, this.fontSize)
    this.folio = p(base, this.fontSize * 0.8, C.SECONDARY)
    this.chapterTitle = p(boldSet, this.fontSize * 1.7)
    this.bookTitle = p(boldSet, this.fontSize * 2.2)
    this.author = p(base, this.fontSize * 1.15, C.SECONDARY)
    this.tocTitle = p(boldSet, this.fontSize * 1.45)
    this.tocEntry = p(base, this.fontSize)
    this.tocNumber = p(base, this.fontSize, C.SECONDARY)
    this.paragraphGap = o.indentParagraphs ? 0 : this.lineHeight * 0.45
    this.blockGap = this.lineHeight * 0.8
    this.quoteIndent = this.fontSize * 1.4
    this.listIndent = this.fontSize * 1.8
    this.barWidth = Math.max(1.2, this.fontSize * 0.12)
    this.codePad = this.fontSize * 0.5
    this.sinkage = geo.contentHeight * 0.16
  }
  heading(level: number): Paint {
    const scale = level === 1 ? 1.45 : level === 2 ? 1.28 : level === 3 ? 1.14 : 1.05
    return { fonts: this.boldSet, size: this.fontSize * scale, color: C.TEXT }
  }
}

function layout(text: Parameters<typeof layoutText>[0], paint: Paint, width: number, lineHeight: number, opts: { align?: Align; justify?: boolean; firstLineIndent?: number } = {}): TextLayout {
  return layoutText(text, { fonts: paint.fonts, size: paint.size, width, lineHeight, ...opts })
}

interface Ctx {
  indent: number
  quoteDepth: number
  marker: string | null
}

/** Markdown 블록을 페이지에 배치한다. 줄 단위로 나누며 외톨이/과부 줄을 피한다. */
class BlockFlow {
  missingImages = 0
  constructor(
    private pag: Paginator,
    private geo: Geometry,
    private st: Styles,
    private images: (path: string) => Promise<PDFImage | null>,
  ) {}

  async blocks(blocks: MdBlock[], ctx: Ctx = { indent: 0, quoteDepth: 0, marker: null }) {
    for (let i = 0; i < blocks.length; i++) {
      await this.block(blocks[i], i === 0 ? ctx : { ...ctx, marker: null }, blocks[i + 1] ?? null)
    }
  }

  private async block(block: MdBlock, ctx: Ctx, next: MdBlock | null) {
    const { st, pag, geo } = this
    const x = geo.left + ctx.indent
    const width = geo.contentWidth - ctx.indent
    switch (block.type) {
      case 'paragraph': {
        const inline = trimInline(block.text)
        if (!inline.text.trim()) return
        const paint = ctx.quoteDepth > 0 ? st.quote : st.body
        const l = layout(inline, paint, width, st.lineHeight, {
          justify: true,
          firstLineIndent: st.indentParagraphs && ctx.marker == null ? st.fontSize : 0,
        })
        pag.gap(st.paragraphGap)
        this.text(l, paint, x, ctx)
        return
      }
      case 'heading': {
        const inline = trimInline(block.text)
        if (!inline.text.trim()) return
        const paint = st.heading(block.level)
        const l = layout(inline, paint, width, paint.size * 1.35)
        pag.gap(st.lineHeight * 1.1)
        // 제목이 페이지 맨 아래에 혼자 남지 않도록 다음 두 줄과 함께 둔다
        const keepWith = next ? st.lineHeight * 2.5 : 0
        if (!pag.atTop && l.height + keepWith > pag.remaining) pag.newPage()
        this.text(l, paint, x, ctx, { keepTogether: true })
        pag.y += st.lineHeight * 0.4
        return
      }
      case 'quote':
        pag.gap(st.paragraphGap)
        await this.blocks(block.blocks, { ...ctx, indent: ctx.indent + st.quoteIndent, quoteDepth: ctx.quoteDepth + 1 })
        return
      case 'list':
        pag.gap(st.paragraphGap)
        for (let i = 0; i < block.items.length; i++) {
          const marker = block.ordered ? `${block.start + i}.` : '•'
          await this.blocks(block.items[i], { ...ctx, indent: ctx.indent + st.listIndent, marker })
        }
        return
      case 'code': {
        const code = block.code.replace(/\n+$/, '')
        if (!code) return
        const l = layout(code, st.code, width - st.codePad * 2, st.codeLineHeight)
        pag.gap(st.blockGap)
        this.text(l, st.code, x + st.codePad, ctx, { background: C.CODE_BG, pad: st.codePad })
        pag.y += st.codePad * 0.6
        return
      }
      case 'rule': {
        const l = layout('＊　＊　＊', st.rule, width, st.lineHeight, { align: 'center' })
        pag.gap(st.blockGap)
        this.text(l, st.rule, x, ctx, { keepTogether: true })
        pag.y += st.blockGap * 0.5
        return
      }
      case 'image':
        await this.image(block.source, x, width, ctx)
        return
    }
  }

  /** 한 문단(레이아웃)을 줄 단위로 페이지에 나눠 싣는다 */
  text(l: TextLayout, paint: Paint, x: number, ctx: Ctx, opt: { keepTogether?: boolean; background?: RGB; pad?: number } = {}) {
    const { pag, geo, st } = this
    const total = l.lines.length
    if (!total) return
    const lh = l.lineHeight
    let line = 0
    while (line < total) {
      pag.ensurePage()
      const avail = pag.remaining
      let fit = 0
      while (line + fit < total && (fit + 1) * lh <= avail + 0.01) fit++
      const rest = total - line - fit
      if (rest > 0) {
        const whole = (total - line) * lh
        if (opt.keepTogether && !pag.atTop && whole <= geo.contentHeight) {
          pag.newPage()
          continue
        }
        // 외톨이 줄: 문단 첫 줄만 페이지 끝에 남기지 않는다
        if (line === 0 && fit < Math.min(2, total) && !pag.atTop) {
          pag.newPage()
          continue
        }
        // 과부 줄: 문단 마지막 한 줄만 다음 페이지로 넘기지 않는다
        if (rest === 1) {
          if (fit >= 3 || (line > 0 && fit >= 2)) fit -= 1
          else if (line === 0 && !pag.atTop) {
            pag.newPage()
            continue
          }
        }
        if (fit === 0) {
          if (pag.atTop) fit = 1
          else {
            pag.newPage()
            continue
          }
        }
      }
      const slice: Extract<Item, { kind: 'text' }> = { kind: 'text', layout: l, paint, x, y: pag.y, from: line, to: line + fit, background: opt.background, pad: opt.pad }
      pag.add(slice)
      const h = sliceHeight(slice)
      if (ctx.quoteDepth > 0) this.quoteBars(ctx, pag.y, pag.y + h)
      if (line === 0 && ctx.marker != null) {
        pag.add({ kind: 'marker', text: ctx.marker, paint: st.marker, rightX: x - st.fontSize * 0.45, baseline: pag.y + l.baseline })
      }
      pag.y += h
      line += fit
      if (line < total) pag.newPage()
    }
  }

  private quoteBars(ctx: Ctx, top: number, bottom: number) {
    const { st, geo } = this
    for (let depth = 1; depth <= ctx.quoteDepth; depth++) {
      const barX = geo.left + (depth - 1) * st.quoteIndent + st.fontSize * 0.35
      this.pag.add({ kind: 'bar', x: barX, y: top, w: st.barWidth, h: bottom - top })
    }
  }

  private async image(source: string, x: number, width: number, ctx: Ctx) {
    const { st, pag, geo } = this
    const img = await this.images(source)
    if (!img || img.width <= 0 || img.height <= 0) {
      this.missingImages++
      return
    }
    const aspect = img.height / img.width
    let w = Math.min(width, img.width * st.pxToPt)
    let h = w * aspect
    const maxH = geo.contentHeight * 0.85
    if (h > maxH) {
      h = maxH
      w = h / aspect
    }
    pag.gap(st.blockGap)
    if (h > pag.remaining) {
      // 남은 공간에 70% 이상 크기로 들어가면 줄여서 넣고, 아니면 다음 페이지로
      if (!pag.atTop && pag.remaining >= h * 0.7) {
        h = pag.remaining
        w = h / aspect
      } else pag.newPage()
    }
    const left = x + (width - w) / 2
    pag.add({ kind: 'image', image: img, x: left, y: pag.y, w, h })
    if (ctx.quoteDepth > 0) this.quoteBars(ctx, pag.y, pag.y + h)
    pag.y += h + st.blockGap * 0.5
  }

  /** 챕터(또는 작가의 말) 제목. 새 페이지에서 시작하면 위쪽을 조금 비운다. */
  chapterTitle(title: string, newPage: boolean) {
    const { st, pag, geo } = this
    const l = layout(title.trim() || '제목 없음', st.chapterTitle, geo.contentWidth, st.chapterTitle.size * 1.35, { align: 'center' })
    if (newPage || !pag.hasPage) {
      pag.newPage()
      pag.y += st.sinkage
    } else {
      pag.gap(st.lineHeight * 3)
      if (l.height + st.lineHeight * 4 > pag.remaining) {
        pag.newPage()
        pag.y += st.sinkage
      }
    }
    this.text(l, st.chapterTitle, geo.left, { indent: 0, quoteDepth: 0, marker: null }, { keepTogether: true })
    pag.y += st.lineHeight * 1.8
  }
}

// ---------------------------------------------------------------- 앞부분 (표지·속표지·차례)

function titlePage(geo: Geometry, st: Styles, title: string, author: string): PageSpec {
  const page: PageSpec = { folio: false, items: [] }
  const t = layout(title, st.bookTitle, geo.contentWidth, st.bookTitle.size * 1.3, { align: 'center' })
  let y = geo.top + geo.contentHeight * 0.28
  page.items.push({ kind: 'text', layout: t, paint: st.bookTitle, x: geo.left, y, from: 0, to: t.lines.length })
  y += t.height + st.lineHeight * 2
  if (author.trim()) {
    const a = layout(author, st.author, geo.contentWidth, st.author.size * 1.4, { align: 'center' })
    page.items.push({ kind: 'text', layout: a, paint: st.author, x: geo.left, y, from: 0, to: a.lines.length })
  }
  return page
}

/** 차례. 쪽 번호 자리를 미리 비워 두므로, 번호가 정해지기 전에 페이지 수를 알 수 있다. */
function tocPages(geo: Geometry, st: Styles, titles: string[]): PageSpec[] {
  const pag = new Paginator(geo, false)
  pag.newPage()
  pag.y += st.sinkage * 0.5
  const heading = layout('차례', st.tocTitle, geo.contentWidth, st.tocTitle.size * 1.35, { align: 'center' })
  pag.add({ kind: 'text', layout: heading, paint: st.tocTitle, x: geo.left, y: pag.y, from: 0, to: heading.lines.length })
  pag.y += heading.height + st.lineHeight * 1.5
  const reserve = measure(st.tocNumber.fonts.regular, '0000', st.tocNumber.size) + st.fontSize
  titles.forEach((title, index) => {
    const l = layout(title.trim() || '제목 없음', st.tocEntry, geo.contentWidth - reserve, st.lineHeight)
    if (index > 0) pag.gap(st.lineHeight * 0.3)
    if (l.height > pag.remaining && !pag.atTop) pag.newPage()
    const slice: Extract<Item, { kind: 'text' }> = { kind: 'text', layout: l, paint: st.tocEntry, x: geo.left, y: pag.y, from: 0, to: l.lines.length }
    pag.add({ kind: 'toc', slice, target: index, numberPaint: st.tocNumber, rightX: geo.right })
    pag.y += l.height
  })
  return pag.pages
}

// ---------------------------------------------------------------- 그리기

// 기울임: 위쪽이 오른쪽으로 밀리는 가로 기울임. pdf-lib 에서는 ySkew 가 그 방향이다 (xSkew 는 글자가 위로 올라간다)
const ITALIC = degrees(12)

function drawSlice(page: PDFPage, geo: Geometry, s: Extract<Item, { kind: 'text' }>) {
  const l = s.layout
  const H = geo.height
  const h = sliceHeight(s)
  if (s.background) {
    const pad = s.pad ?? 0
    page.drawRectangle({ x: s.x - pad, y: H - (s.y + h + pad * 0.6), width: l.width + pad * 2, height: h + pad * 1.2, color: s.background })
  }
  for (let i = s.from; i < s.to; i++) {
    const line = l.lines[i]
    const baseline = s.y + (i - s.from) * l.lineHeight + l.baseline
    let x = s.x + line.offsetX
    let run: { text: string; font: PDFFont; size: number; x: number; italic: boolean; strike: boolean; code: boolean; width: number } | null = null
    const flush = () => {
      if (!run) return
      if (run.code) {
        page.drawRectangle({ x: run.x - 1, y: H - baseline - run.size * 0.28, width: run.width + 2, height: run.size * 1.2, color: C.CODE_BG })
      }
      page.drawText(run.text, { x: run.x, y: H - baseline, size: run.size, font: run.font, color: s.paint.color, ySkew: run.italic ? ITALIC : undefined })
      if (run.strike) {
        page.drawLine({ start: { x: run.x, y: H - baseline + run.size * 0.3 }, end: { x: run.x + run.width, y: H - baseline + run.size * 0.3 }, thickness: Math.max(0.4, run.size * 0.06), color: s.paint.color })
      }
      run = null
    }
    for (const g of line.pieces) {
      if (g.space) {
        flush()
        x += g.width + line.spaceExtra
        continue
      }
      const italic = !!g.style.italic
      const strike = !!g.style.strike
      const code = !!g.style.code
      if (run && run.font === g.font && run.size === g.size && run.italic === italic && run.strike === strike && run.code === code) {
        run.text += g.text
        run.width += g.width
      } else {
        flush()
        run = { text: g.text, font: g.font, size: g.size, x, italic, strike, code, width: g.width }
      }
      x += g.width
    }
    flush()
  }
}

function drawPage(page: PDFPage, spec: PageSpec, pageNumber: number, geo: Geometry, st: Styles, pageNumberOf: (i: number) => number) {
  const H = geo.height
  for (const item of spec.items) {
    switch (item.kind) {
      case 'text':
        drawSlice(page, geo, item)
        break
      case 'marker': {
        const w = measure(item.paint.fonts.regular, item.text, item.paint.size)
        page.drawText(item.text, { x: item.rightX - w, y: H - item.baseline, size: item.paint.size, font: item.paint.fonts.regular, color: item.paint.color })
        break
      }
      case 'bar':
        page.drawRectangle({ x: item.x, y: H - item.y - item.h, width: item.w, height: item.h, color: C.BAR })
        break
      case 'image':
        page.drawImage(item.image, { x: item.x, y: H - item.y - item.h, width: item.w, height: item.h })
        break
      case 'cover':
        drawCover(page, geo, item.image)
        break
      case 'toc': {
        drawSlice(page, geo, item.slice)
        const l = item.slice.layout
        const last = l.lines.length - 1
        const baseline = item.slice.y + last * l.lineHeight + l.baseline
        const text = String(pageNumberOf(item.target))
        const font = item.numberPaint.fonts.regular
        const w = measure(font, text, item.numberPaint.size)
        page.drawText(text, { x: item.rightX - w, y: H - baseline, size: item.numberPaint.size, font, color: item.numberPaint.color })
        // 제목 끝과 쪽 번호 사이를 점선으로 잇는다
        const start = item.slice.x + lineRight(l, last) + st.fontSize * 0.6
        const end = item.rightX - w - st.fontSize * 0.6
        const step = st.fontSize * 0.5
        const r = Math.max(0.35, st.fontSize * 0.05)
        const dotY = baseline - st.fontSize * 0.28
        for (let x = start; x <= end; x += step) page.drawCircle({ x, y: H - dotY, size: r, color: C.DOT })
        break
      }
    }
  }
  if (spec.folio) {
    const text = String(pageNumber)
    const font = st.folio.fonts.regular
    const w = measure(font, text, st.folio.size)
    const baseline = geo.bottom + (geo.height - geo.bottom) / 2 + st.folio.size * 0.35
    page.drawText(text, { x: geo.width / 2 - w / 2, y: H - baseline, size: st.folio.size, font, color: st.folio.color })
  }
}

/** 표지: 페이지 비율에 맞춰 가운데를 잘라 가득 채운다 */
function drawCover(page: PDFPage, geo: Geometry, image: PDFImage) {
  page.drawRectangle({ x: 0, y: 0, width: geo.width, height: geo.height, color: C.WHITE })
  const scale = Math.max(geo.width / image.width, geo.height / image.height)
  const w = image.width * scale
  const h = image.height * scale
  page.pushOperators(pushGraphicsState(), rectangle(0, 0, geo.width, geo.height), clip(), endPath())
  page.drawImage(image, { x: (geo.width - w) / 2, y: (geo.height - h) / 2, width: w, height: h })
  page.pushOperators(popGraphicsState())
}

// ---------------------------------------------------------------- 내보내기

const tick = () => new Promise<void>((r) => setTimeout(r, 0))

export async function exportPdf(input: PdfInput): Promise<PdfResult> {
  const { options } = input
  const doc = await PDFDocument.create()
  doc.registerFontkit(fontkit)
  const embed = async (bytes: ArrayBuffer | undefined) => {
    if (!bytes) return null
    const font = await doc.embedFont(bytes, { subset: true })
    hardenFont(font)
    return font
  }
  const serif = options.font === 'SERIF'
  const gothic = (await embed(input.fonts.sansRegular))!
  const gothicBold = (await embed(input.fonts.sansBold)) ?? gothic
  let regular = gothic
  let bold = gothicBold
  if (serif) {
    regular = (await embed(input.fonts.serifRegular)) ?? gothic
    bold = (await embed(input.fonts.serifBold)) ?? regular
  }
  const fallbacks = [gothic, regular].filter((f, i, a) => a.indexOf(f) === i)
  const base: FontSet = { regular, bold, code: gothic, fallbacks }
  const boldSet: FontSet = { regular: bold, bold, code: gothic, fallbacks }
  const codeSet: FontSet = { regular: gothic, bold: gothicBold, code: gothic, fallbacks }

  const geo = new Geometry(options)
  const st = new Styles(options, geo, base, boldSet, codeSet)
  const progress = input.onProgress ?? (() => undefined)

  const imageCache = new Map<string, Promise<PDFImage | null>>()
  const loadImage = (path: string) => {
    let p = imageCache.get(path)
    if (!p) {
      p = input
        .loadImage(path)
        .then((src) => (src ? (src.kind === 'jpg' ? doc.embedJpg(src.bytes) : doc.embedPng(src.bytes)) : null))
        .catch(() => null)
      imageCache.set(path, p)
    }
    return p
  }

  // ---- 1단계: 레이아웃 ----
  const front: PageSpec[] = []
  if (options.includeCover && input.coverPath) {
    const cover = await loadImage(input.coverPath)
    if (cover) front.push({ folio: false, items: [{ kind: 'cover', image: cover }] })
  }
  front.push(titlePage(geo, st, input.title, input.author))
  const note = options.includeAuthorNote && input.authorNote.trim() ? input.authorNote : null
  const tocTitles = [...input.chapters.map((c) => c.title), ...(note ? ['작가의 말'] : [])]
  const toc = options.includeToc && tocTitles.length ? tocPages(geo, st, tocTitles) : []

  const body = new Paginator(geo, true)
  const flow = new BlockFlow(body, geo, st, loadImage)
  const starts: number[] = []
  for (let i = 0; i < input.chapters.length; i++) {
    const c = input.chapters[i]
    flow.chapterTitle(c.title, options.chapterStartsNewPage || i === 0)
    starts.push(body.currentIndex)
    await flow.blocks(parseMarkdown(c.markdown))
    progress((0.5 * (i + 1)) / Math.max(1, input.chapters.length))
    await tick()
  }
  if (note) {
    flow.chapterTitle('작가의 말', true)
    starts.push(body.currentIndex)
    await flow.blocks(parseMarkdown(note))
  }

  const offset = front.length + toc.length
  const all = [...front, ...toc, ...body.pages]
  const pageNumberOf = (section: number) => offset + starts[section] + 1

  // ---- 2단계: 그리기 ----
  for (let i = 0; i < all.length; i++) {
    const page = doc.addPage([geo.width, geo.height])
    drawPage(page, all[i], i + 1, geo, st, pageNumberOf)
    if (i % 10 === 9) {
      progress(0.5 + (0.4 * (i + 1)) / all.length)
      await tick()
    }
  }
  doc.setTitle(input.title)
  if (input.author.trim()) doc.setAuthor(input.author)
  doc.setLanguage('ko')
  doc.setCreator('Writing Studio')
  doc.setProducer('Writing Studio')
  progress(0.92)
  await tick()
  const bytes = await doc.save({ useObjectStreams: true })
  progress(1)
  return { bytes, pageCount: all.length, missingImages: flow.missingImages }
}
