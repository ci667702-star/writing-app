import type { PDFFont } from 'pdf-lib'
import type { MdInline } from '../markdown'

/**
 * PDF 용 줄 나누기 (안드로이드 StaticLayout 대신).
 * - 한글·한자는 글자 단위로, 영문은 단어 단위로 줄을 나눈다.
 * - 닫는 문장 부호는 줄 머리에, 여는 부호는 줄 끝에 오지 않게 붙인다 (금칙 처리).
 * - 줄 높이는 글꼴과 상관없이 정확히 lineHeight 로 맞춘다.
 * - justify 이면 마지막 줄이 아닌 줄의 띄어쓰기를 늘려 양쪽을 맞춘다.
 */

export interface FontSet {
  regular: PDFFont
  bold: PDFFont
  /** 코드·대체용 고딕 */
  code: PDFFont
  /** 글자가 없을 때 차례로 찾아볼 글꼴 */
  fallbacks: PDFFont[]
}

export interface RunStyle {
  bold?: boolean
  italic?: boolean
  strike?: boolean
  code?: boolean
}

interface Glyphs {
  text: string
  font: PDFFont
  size: number
  width: number
  style: RunStyle
  space: boolean
}

export interface Line {
  pieces: Glyphs[]
  /** 왼쪽 정렬·가운데 정렬 위치 등으로 정해진 시작 x (레이아웃 안 좌표) */
  offsetX: number
  /** 띄어쓰기 하나에 더할 너비 (양쪽 맞춤) */
  spaceExtra: number
  naturalWidth: number
}

export interface TextLayout {
  lines: Line[]
  width: number
  lineHeight: number
  /** 줄 위에서 기준선까지 */
  baseline: number
  height: number
}

export type Align = 'left' | 'center'

// ---------------------------------------------------------------- 글꼴 보정

interface FkGlyphProto {
  _getCBox(this: FkGlyph, internal?: boolean): unknown
  __emptySafe?: boolean
}
interface FkGlyph {
  id: number
  _font: { loca?: { offsets: number[] } }
}
interface FkFont {
  getGlyph(id: number): object
  createSubset(): object
  bbox: object
}
interface FkBytes extends Uint8Array {
  constructor: { alloc?: (size: number) => Uint8Array }
}
interface FkSubsetProto {
  _addGlyph(this: FkSubset, gid: number): number
  __aligned?: boolean
}
interface FkSubset {
  glyf: FkBytes[]
  offset: number
}

/**
 * PDF 에 넣기 전에 fontkit 의 두 가지 문제를 고친다 (나눔 글꼴 배포판에서 실제로 생긴다).
 *
 * 1. 윤곽이 없는 글리프(공백 등)가 glyf 표의 맨 끝에 있으면 그 범위를 넘어 읽다가 오류를 낸다.
 *    → 공백 폭이 0 이 된다. 윤곽이 없는 글리프는 빈 상자로 답하게 한다 (fontkit 의 _decode 와 같은 규칙).
 * 2. 부분 글꼴(subset)을 만들 때 글리프 데이터를 짝수 길이로 맞추지 않은 채, 크기가 작으면 짧은
 *    loca 형식(오프셋 ÷ 2)을 고른다. 길이가 홀수인 글리프가 하나라도 있으면 그 뒤 글자들이 전부 깨진다.
 *    → 글리프마다 4바이트 단위로 0 을 채운다 (OpenType 권장 정렬, 두 형식 모두에서 안전).
 */
export function hardenFont(font: PDFFont): void {
  const fk = (font as unknown as { embedder?: { font?: FkFont } }).embedder?.font
  if (!fk) return

  const glyphProto = Object.getPrototypeOf(fk.getGlyph(0)) as FkGlyphProto | null
  if (glyphProto && !glyphProto.__emptySafe && typeof glyphProto._getCBox === 'function') {
    const BBox = (fk.bbox as { constructor: new (a: number, b: number, c: number, d: number) => object }).constructor
    const original = glyphProto._getCBox
    glyphProto._getCBox = function (this: FkGlyph, internal?: boolean) {
      const offsets = this._font.loca?.offsets
      if (offsets && offsets[this.id] === offsets[this.id + 1]) return Object.freeze(new BBox(0, 0, 0, 0))
      return original.call(this, internal)
    }
    glyphProto.__emptySafe = true
  }

  const subsetProto = Object.getPrototypeOf(fk.createSubset()) as FkSubsetProto | null
  if (subsetProto && !subsetProto.__aligned && typeof subsetProto._addGlyph === 'function') {
    const original = subsetProto._addGlyph
    subsetProto._addGlyph = function (this: FkSubset, gid: number) {
      const index = original.call(this, gid)
      const data = this.glyf[index]
      const pad = (4 - (data.length % 4)) % 4
      if (pad) {
        const size = data.length + pad
        const alloc = data.constructor.alloc
        const padded = alloc ? alloc(size) : new Uint8Array(size)
        padded.set(data)
        this.glyf[index] = padded as FkBytes
        this.offset += pad
      }
      return index
    }
    subsetProto.__aligned = true
  }
}

// ---------------------------------------------------------------- 글자 폭

const widthCache = new WeakMap<PDFFont, Map<string, number>>()

function advance(font: PDFFont, ch: string): number {
  let m = widthCache.get(font)
  if (!m) widthCache.set(font, (m = new Map()))
  let w = m.get(ch)
  if (w == null) {
    try {
      w = font.widthOfTextAtSize(ch, 1000)
    } catch {
      w = 0
    }
    m.set(ch, w)
  }
  return w
}

const glyphCache = new WeakMap<PDFFont, Map<number, boolean>>()

function hasGlyph(font: PDFFont, cp: number): boolean {
  let m = glyphCache.get(font)
  if (!m) glyphCache.set(font, (m = new Map()))
  let has = m.get(cp)
  if (has == null) {
    const fk = (font as unknown as { embedder?: { font?: { hasGlyphForCodePoint?: (c: number) => boolean } } }).embedder?.font
    has = fk?.hasGlyphForCodePoint ? fk.hasGlyphForCodePoint(cp) : true
    m.set(cp, has)
  }
  return has
}

function pickFont(primary: PDFFont, fonts: FontSet, ch: string): { font: PDFFont; ch: string } | null {
  const cp = ch.codePointAt(0)!
  if (hasGlyph(primary, cp)) return { font: primary, ch }
  for (const f of fonts.fallbacks) if (hasGlyph(f, cp)) return { font: f, ch }
  // 글꼴에 없는 글자(이모지 등)는 네모로 대신한다
  for (const f of [primary, ...fonts.fallbacks]) if (hasGlyph(f, 0x25a1)) return { font: f, ch: '□' }
  return null
}

// ---------------------------------------------------------------- 글자 분류

const CJK = /[ᄀ-ᇿ⺀-⿟　-〿぀-ヿ㄰-㆏ㇰ-ㇿ㐀-䶿一-鿿가-힯豈-﫿＀-￯]/
/** 줄 머리에 오면 안 되는 글자 */
const NO_START = new Set([...')]}〉》」』】〕〗〙〛”’.,!?:;…‥·、。，．！？：；%‰°℃〜~ー々ゝゞー〟']) 
/** 줄 끝에 오면 안 되는 글자 */
const NO_END = new Set([...'([{〈《「『【〔〖〘〚“‘〝'])

const isSpace = (ch: string) => ch === ' ' || ch === '\t' || ch === ' ' || ch === '　'

interface StyledChar {
  ch: string
  style: RunStyle
}

function toChars(inline: MdInline): StyledChar[] {
  const out: StyledChar[] = []
  const { text, spans } = inline
  let i = 0
  for (const ch of text) {
    const at = i
    i += ch.length
    if (ch === '\r' || (ch < ' ' && ch !== '\n' && ch !== '\t') || ch === '​' || ch === '﻿') continue
    const style: RunStyle = {}
    for (const s of spans) {
      if (s.start <= at && at < s.end) {
        if (s.style === 'BOLD') style.bold = true
        else if (s.style === 'ITALIC') style.italic = true
        else if (s.style === 'STRIKE') style.strike = true
        else if (s.style === 'CODE') style.code = true
      }
    }
    out.push({ ch: ch === '\t' ? '    ' : ch, style })
  }
  return out
}

type Atom = { kind: 'break' } | { kind: 'space'; chars: StyledChar[] } | { kind: 'word'; chars: StyledChar[] }

function isOpening(chars: StyledChar[], i: number): boolean {
  const ch = chars[i].ch
  if (NO_END.has(ch)) return true
  // 곧은 따옴표: 앞이 비었거나 띄어쓰기면 여는 따옴표로 본다
  if (ch === '"' || ch === "'") return i === 0 || isSpace(chars[i - 1].ch) || chars[i - 1].ch === '\n' || NO_END.has(chars[i - 1].ch)
  return false
}

function isClosing(chars: StyledChar[], i: number): boolean {
  const ch = chars[i].ch
  if (NO_START.has(ch)) return true
  if (ch === '"' || ch === "'") return i > 0 && !isSpace(chars[i - 1].ch) && chars[i - 1].ch !== '\n'
  return false
}

function atoms(chars: StyledChar[]): Atom[] {
  const out: Atom[] = []
  let i = 0
  const n = chars.length
  while (i < n) {
    const ch = chars[i].ch
    if (ch === '\n') {
      out.push({ kind: 'break' })
      i++
      continue
    }
    if (isSpace(ch)) {
      const start = i
      while (i < n && isSpace(chars[i].ch)) i++
      out.push({ kind: 'space', chars: chars.slice(start, i) })
      continue
    }
    const start = i
    while (i < n && !isSpace(chars[i].ch) && chars[i].ch !== '\n' && isOpening(chars, i)) i++
    if (i < n && !isSpace(chars[i].ch) && chars[i].ch !== '\n') {
      if (CJK.test(chars[i].ch)) i++
      else {
        while (i < n && !isSpace(chars[i].ch) && chars[i].ch !== '\n' && !CJK.test(chars[i].ch)) i++
      }
    }
    while (i < n && !isSpace(chars[i].ch) && chars[i].ch !== '\n' && isClosing(chars, i)) i++
    if (i === start) i++
    out.push({ kind: 'word', chars: chars.slice(start, i) })
  }
  return out
}

// ---------------------------------------------------------------- 배치

function shape(chars: StyledChar[], fonts: FontSet, size: number, space: boolean): Glyphs[] {
  const out: Glyphs[] = []
  for (const c of chars) {
    const primary = c.style.code ? fonts.code : c.style.bold ? fonts.bold : fonts.regular
    const s = c.style.code ? size * 0.9 : size
    const picked = pickFont(primary, fonts, c.ch)
    if (!picked) continue
    const w = (advance(picked.font, picked.ch) * s) / 1000
    const last = out[out.length - 1]
    if (last && last.font === picked.font && last.size === s && sameStyle(last.style, c.style)) {
      last.text += picked.ch
      last.width += w
    } else {
      out.push({ text: picked.ch, font: picked.font, size: s, width: w, style: c.style, space })
    }
  }
  return out
}

function sameStyle(a: RunStyle, b: RunStyle): boolean {
  return !!a.bold === !!b.bold && !!a.italic === !!b.italic && !!a.strike === !!b.strike && !!a.code === !!b.code
}

const width = (g: Glyphs[]) => g.reduce((n, x) => n + x.width, 0)

export interface LayoutOptions {
  fonts: FontSet
  size: number
  width: number
  lineHeight: number
  align?: Align
  justify?: boolean
  firstLineIndent?: number
}

export function layoutText(inline: MdInline | string, o: LayoutOptions): TextLayout {
  const src: MdInline = typeof inline === 'string' ? { text: inline, spans: [] } : inline
  const maxW = Math.max(1, o.width)
  const lines: Line[] = []
  let cur: Glyphs[] = []
  let curW = o.firstLineIndent ?? 0
  let first = true

  const finish = (hard: boolean) => {
    // 줄 끝 띄어쓰기는 버린다
    while (cur.length && cur[cur.length - 1].space) cur.pop()
    const indent = first ? (o.firstLineIndent ?? 0) : 0
    const natural = width(cur)
    let offsetX = indent
    let spaceExtra = 0
    if (o.align === 'center') offsetX = Math.max(0, (maxW - natural) / 2)
    else if (o.justify && !hard) {
      const spaces = cur.filter((g) => g.space).length
      const slack = maxW - indent - natural
      if (spaces > 0 && slack > 0 && slack < maxW * 0.35) spaceExtra = slack / spaces
    }
    lines.push({ pieces: cur, offsetX, spaceExtra, naturalWidth: natural })
    cur = []
    curW = 0
    first = false
  }

  for (const atom of atoms(toChars(src))) {
    if (atom.kind === 'break') {
      finish(true)
      continue
    }
    const glyphs = shape(atom.chars, o.fonts, o.size, atom.kind === 'space')
    if (atom.kind === 'space') {
      if (cur.length) {
        cur.push(...glyphs)
        curW += width(glyphs)
      }
      continue
    }
    const w = width(glyphs)
    const hasContent = cur.some((g) => !g.space)
    if (curW + w <= maxW + 0.01 || !hasContent) {
      if (!hasContent && curW + w > maxW + 0.01) {
        // 한 줄보다 긴 단어(주소 등)는 글자 단위로 나눈다
        for (const g of splitGlyphs(glyphs)) {
          if (curW + g.width > maxW + 0.01 && cur.some((x) => !x.space)) finish(false)
          cur.push(g)
          curW += g.width
        }
      } else {
        cur.push(...glyphs)
        curW += w
      }
    } else {
      finish(false)
      if (w > maxW + 0.01) {
        for (const g of splitGlyphs(glyphs)) {
          if (curW + g.width > maxW + 0.01 && cur.length) finish(false)
          cur.push(g)
          curW += g.width
        }
      } else {
        cur.push(...glyphs)
        curW = w
      }
    }
  }
  finish(true)

  // 기준선: 글꼴의 위·아래 비율대로 줄 높이를 나눈다
  const asc = o.fonts.regular.heightAtSize(o.size, { descender: false })
  const all = o.fonts.regular.heightAtSize(o.size)
  const baseline = all > 0 ? (o.lineHeight * asc) / all : o.lineHeight * 0.8
  return { lines, width: maxW, lineHeight: o.lineHeight, baseline, height: lines.length * o.lineHeight }
}

function splitGlyphs(glyphs: Glyphs[]): Glyphs[] {
  const out: Glyphs[] = []
  for (const g of glyphs) {
    for (const ch of g.text) {
      out.push({ ...g, text: ch, width: (advance(g.font, ch) * g.size) / 1000 })
    }
  }
  return out
}

/** 줄의 오른쪽 끝 (차례 점선 시작 위치) */
export function lineRight(layout: TextLayout, i: number): number {
  const l = layout.lines[i]
  const spaces = l.pieces.filter((g) => g.space).length
  return l.offsetX + l.naturalWidth + spaces * l.spaceExtra
}

export function measure(font: PDFFont, text: string, size: number): number {
  let w = 0
  for (const ch of text) w += advance(font, ch)
  return (w * size) / 1000
}
