import MarkdownIt from 'markdown-it'

/**
 * 화면과 PDF 가 함께 쓰는 Markdown 중간 표현 (안드로이드 앱의 MdModel 과 같다).
 * 원본 Markdown 은 그대로 두고 표시할 때마다 이 모델로 바꾼다.
 */
export type InlineStyle = 'BOLD' | 'ITALIC' | 'STRIKE' | 'CODE' | 'LINK'

export interface MdSpan {
  start: number
  end: number
  style: InlineStyle
  url?: string
}

export interface MdInline {
  text: string
  spans: MdSpan[]
}

export type MdBlock =
  | { type: 'heading'; level: number; text: MdInline }
  | { type: 'paragraph'; text: MdInline }
  | { type: 'quote'; blocks: MdBlock[] }
  | { type: 'list'; ordered: boolean; start: number; items: MdBlock[][] }
  | { type: 'code'; code: string; info: string | null }
  | { type: 'image'; source: string; alt: string; title: string | null }
  | { type: 'rule' }

/**
 * CommonMark(+취소선). 글쓰기 앱이라 엔터 한 번(soft line break)도 줄바꿈으로 본다.
 * 표는 쓰지 않고(일반 글로 보임), HTML 은 글자 그대로 보여 준다.
 */
const md = new MarkdownIt('default', { html: false, linkify: false, typographer: false, breaks: true })
md.disable(['table'])

type Token = ReturnType<typeof md.parse>[number]

function attr(token: Token, name: string): string | null {
  const v = token.attrGet(name)
  return v == null ? null : String(v)
}

export function trimInline(inline: MdInline): MdInline {
  const { text } = inline
  let start = 0
  let end = text.length
  while (start < end && /\s/.test(text[start])) start++
  while (end > start && /\s/.test(text[end - 1])) end--
  if (start === 0 && end === text.length) return inline
  const spans: MdSpan[] = []
  for (const s of inline.spans) {
    const ns = Math.min(Math.max(s.start - start, 0), end - start)
    const ne = Math.min(Math.max(s.end - start, 0), end - start)
    if (ne > ns) spans.push({ ...s, start: ns, end: ne })
  }
  return { text: text.slice(start, end), spans }
}

function altText(token: Token): string {
  return (token.children ?? []).map((c) => c.content).join('')
}

// ---------------------------------------------------------------- 주소 자동 링크

/**
 * 본문에 그냥 적은 주소(https://…, www.…)도 누를 수 있게 한다. 안드로이드 앱의 AutoLink 와 같은 규칙.
 * - 도메인에는 영문·숫자만 받는다: "https://a.com에서" 는 a.com 까지만 링크.
 * - 경로(/ 뒤)에는 한글도 받는다: https://namu.wiki/w/고양이
 * - 끝에 붙은 문장 부호(. , ) 」 등)는 뺀다. 괄호는 짝이 맞으면 남긴다.
 */
const AUTO_LINK =
  /(?:https?:\/\/|www\.)[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*(?::[0-9]{1,5})?(?:[/?#][^\t\n\u000B\f\r <>"\u00A0\u1680\u2000-\u200B\u2028\u2029\u202F\u205F\u3000\uFEFF]*)?/gi
const TRAILING_PUNCT = '.,;:!?\'"’”」』…·'
const CLOSERS: Record<string, string> = { ')': '(', ']': '[', '}': '{' }

function count(s: string, ch: string): number {
  let n = 0
  for (const c of s) if (c === ch) n++
  return n
}

function trimUrl(s: string): string {
  let end = s.length
  while (end > 0) {
    const c = s[end - 1]
    const opener = CLOSERS[c]
    if (opener) {
      const head = s.slice(0, end)
      if (count(head, opener) >= count(head, c)) break
      end--
    } else if (TRAILING_PUNCT.includes(c)) end--
    else break
  }
  return s.slice(0, end)
}

/** 링크·코드 밖에 있는 주소에 LINK 구간을 더한다 */
export function linkify(inline: MdInline): MdInline {
  const { text } = inline
  if (!/https?:\/\/|www\./i.test(text)) return inline
  const blocked = inline.spans.filter((s) => s.style === 'LINK' || s.style === 'CODE')
  const added: MdSpan[] = []
  for (const m of text.matchAll(AUTO_LINK)) {
    const start = m.index ?? 0
    const prev = start > 0 ? text[start - 1] : ''
    if (/[A-Za-z0-9@._/-]/.test(prev)) continue
    const raw = trimUrl(m[0])
    const www = /^www\./i.test(raw)
    if (www && !/^www\.[A-Za-z0-9-]+\.[A-Za-z0-9]/i.test(raw)) continue
    if (!www && !/^https?:\/\/[A-Za-z0-9]/i.test(raw)) continue
    const end = start + raw.length
    if (blocked.some((s) => s.start < end && s.end > start)) continue
    added.push({ start, end, style: 'LINK', url: www ? `https://${raw}` : raw })
  }
  return added.length ? { text, spans: [...inline.spans, ...added] } : inline
}

/** 인라인 토큰을 글자 + 스타일 구간으로 바꾼다. 서식 밖의 이미지는 [onImage] 로 따로 꺼낸다. */
function buildInline(children: Token[], onImage?: (image: Token, before: MdInline) => void): MdInline {
  let text = ''
  let spans: MdSpan[] = []
  const stack: { style: InlineStyle; start: number; url?: string }[] = []
  const open = (style: InlineStyle, url?: string) => stack.push({ style, start: text.length, url })
  const close = (style: InlineStyle) => {
    for (let i = stack.length - 1; i >= 0; i--) {
      if (stack[i].style === style) {
        const s = stack.splice(i, 1)[0]
        if (text.length > s.start) spans.push({ start: s.start, end: text.length, style, url: s.url })
        return
      }
    }
  }
  for (const t of children) {
    switch (t.type) {
      case 'text':
        text += t.content
        break
      case 'softbreak':
      case 'hardbreak':
        text += '\n'
        break
      case 'code_inline':
        if (t.content) {
          spans.push({ start: text.length, end: text.length + t.content.length, style: 'CODE' })
          text += t.content
        }
        break
      case 'em_open': open('ITALIC'); break
      case 'em_close': close('ITALIC'); break
      case 'strong_open': open('BOLD'); break
      case 'strong_close': close('BOLD'); break
      case 's_open': open('STRIKE'); break
      case 's_close': close('STRIKE'); break
      case 'link_open': open('LINK', attr(t, 'href') ?? undefined); break
      case 'link_close': close('LINK'); break
      case 'image':
        if (onImage && stack.length === 0) {
          onImage(t, linkify({ text, spans }))
          text = ''
          spans = []
        } else {
          text += altText(t)
        }
        break
      case 'html_inline':
        text += t.content
        break
      default:
        text += t.content ?? ''
    }
  }
  return linkify({ text, spans })
}

function convert(tokens: Token[], from: number, to: number): MdBlock[] {
  const out: MdBlock[] = []
  let i = from
  while (i < to) {
    const t = tokens[i]
    switch (t.type) {
      case 'heading_open': {
        const inline = tokens[i + 1]
        out.push({ type: 'heading', level: Number(t.tag.slice(1)) || 1, text: trimInline(buildInline(inline.children ?? [])) })
        i = findClose(tokens, i) + 1
        continue
      }
      case 'paragraph_open': {
        const inline = tokens[i + 1]
        // 문단 안의 이미지는 독립된 블록으로 꺼내고 앞뒤 글은 따로 문단으로 나눈다
        const rest = buildInline(inline.children ?? [], (image, before) => {
          const b = trimInline(before)
          if (b.text) out.push({ type: 'paragraph', text: b })
          out.push({
            type: 'image',
            source: attr(image, 'src') ?? '',
            alt: altText(image),
            title: attr(image, 'title') || null,
          })
        })
        const r = trimInline(rest)
        if (r.text) out.push({ type: 'paragraph', text: r })
        i = findClose(tokens, i) + 1
        continue
      }
      case 'blockquote_open': {
        const end = findClose(tokens, i)
        out.push({ type: 'quote', blocks: convert(tokens, i + 1, end) })
        i = end + 1
        continue
      }
      case 'bullet_list_open':
      case 'ordered_list_open': {
        const end = findClose(tokens, i)
        const items: MdBlock[][] = []
        let j = i + 1
        while (j < end) {
          if (tokens[j].type === 'list_item_open') {
            const itemEnd = findClose(tokens, j)
            items.push(convert(tokens, j + 1, itemEnd))
            j = itemEnd + 1
          } else j++
        }
        const ordered = t.type === 'ordered_list_open'
        out.push({ type: 'list', ordered, start: ordered ? Number(t.attrGet('start') ?? 1) || 1 : 1, items })
        i = end + 1
        continue
      }
      case 'fence':
        out.push({ type: 'code', code: t.content.replace(/\n+$/, ''), info: t.info.trim() || null })
        break
      case 'code_block':
        out.push({ type: 'code', code: t.content.replace(/\n+$/, ''), info: null })
        break
      case 'hr':
        out.push({ type: 'rule' })
        break
      case 'html_block':
        out.push({ type: 'paragraph', text: { text: t.content.replace(/\n+$/, ''), spans: [] } })
        break
      case 'inline':
        // 느슨한 목록 등에서 문단 없이 나오는 경우
        if (t.content.trim()) out.push({ type: 'paragraph', text: trimInline(buildInline(t.children ?? [])) })
        break
    }
    i++
  }
  return out
}

/** 같은 깊이의 닫는 토큰 위치 */
function findClose(tokens: Token[], openIndex: number): number {
  const open = tokens[openIndex]
  const closeType = open.type.replace(/_open$/, '_close')
  let depth = 0
  for (let k = openIndex; k < tokens.length; k++) {
    const t = tokens[k]
    if (t.type === open.type) depth++
    else if (t.type === closeType) {
      depth--
      if (depth === 0) return k
    }
  }
  return tokens.length - 1
}

export function parseMarkdown(markdown: string): MdBlock[] {
  if (!markdown.trim()) return []
  const tokens = md.parse(markdown, {})
  return convert(tokens, 0, tokens.length)
}

// ---------------------------------------------------------------- 글자 수

export interface TextStats {
  /** 본문 글자 수(공백 포함, 줄바꿈 제외). Markdown 기호·링크 주소·이미지 경로는 세지 않는다. */
  characters: number
  charactersNoSpaces: number
  words: number
  paragraphs: number
  /** Markdown 원본 길이 (기호 포함) */
  markdownLength: number
}

export const EMPTY_STATS: TextStats = { characters: 0, charactersNoSpaces: 0, words: 0, paragraphs: 0, markdownLength: 0 }

const SPACE = /\s/u

export function countText(markdown: string): TextStats {
  if (!markdown.trim()) return { ...EMPTY_STATS, markdownLength: markdown.length }
  const acc = { characters: 0, noSpaces: 0, words: 0, paragraphs: 0 }
  const text = (value: string) => {
    if (!value.trim()) return
    acc.paragraphs++
    let inWord = false
    for (const ch of value) {
      if (ch === '\n' || ch === '\r') {
        inWord = false
        continue
      }
      acc.characters++
      if (SPACE.test(ch)) {
        inWord = false
      } else {
        acc.noSpaces++
        if (!inWord) {
          acc.words++
          inWord = true
        }
      }
    }
  }
  const visit = (blocks: MdBlock[]) => {
    for (const b of blocks) {
      switch (b.type) {
        case 'heading':
        case 'paragraph':
          text(b.text.text)
          break
        case 'quote':
          visit(b.blocks)
          break
        case 'list':
          b.items.forEach(visit)
          break
        case 'code':
          text(b.code)
          break
      }
    }
  }
  visit(parseMarkdown(markdown))
  return {
    characters: acc.characters,
    charactersNoSpaces: acc.noSpaces,
    words: acc.words,
    paragraphs: acc.paragraphs,
    markdownLength: markdown.length,
  }
}

// ---------------------------------------------------------------- 이미지 참조

export const IMAGE_DIRECTORY = 'images'
const IMAGE_PATTERN = /images\/[A-Za-z0-9][A-Za-z0-9._-]*/g
const IMAGE_PATTERN_EXACT = /^images\/[A-Za-z0-9][A-Za-z0-9._-]*$/

/** 본문에서 앱 내부 이미지 경로(images/파일명)를 찾는다. */
export function extractImageRefs(markdown: string): Set<string> {
  return new Set(markdown.match(IMAGE_PATTERN) ?? [])
}

export function isSafeImagePath(path: string): boolean {
  return IMAGE_PATTERN_EXACT.test(path) && !path.includes('..')
}

export function imageMarkdown(relativePath: string, alt = '이미지'): string {
  return `![${alt}](${relativePath})`
}

/** 검색 결과 미리보기에서 Markdown 기호를 걷어 낸다 */
export function cleanSnippet(raw: string): string {
  return raw
    .replace(/!\[[^\]]*\]\([^)]*\)/g, ' ')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/^\s{0,3}(#{1,6}\s+|>\s?|[-*+]\s+|\d+[.)]\s+)/gm, ' ')
    .replace(/(\*\*|__|~~|`)/g, '')
    .replace(/(^|[^*])\*(?!\s)([^*]+)\*/g, '$1$2')
    .replace(/\s+/g, ' ')
    .trim()
}
