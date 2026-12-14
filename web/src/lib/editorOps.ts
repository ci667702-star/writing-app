/**
 * 편집기 서식 도구 (안드로이드 앱의 MarkdownEditorController 와 같은 동작).
 * 텍스트와 선택 영역을 받아 바뀐 텍스트와 새 선택 영역을 돌려주는 순수 함수라 따로 시험할 수 있다.
 */
export interface EditState {
  text: string
  start: number
  end: number
}

function sel(s: EditState): [number, number] {
  const a = Math.max(0, Math.min(s.start, s.end, s.text.length))
  const b = Math.max(0, Math.min(Math.max(s.start, s.end), s.text.length))
  return [a, b]
}

function replace(text: string, a: number, b: number, value: string): string {
  return text.slice(0, a) + value + text.slice(b)
}

/** 커서 위치에 텍스트 삽입 (선택 영역은 대체) */
export function insert(s: EditState, value: string, cursorOffset = value.length): EditState {
  const [a, b] = sel(s)
  const text = replace(s.text, a, b, value)
  const c = Math.min(a + cursorOffset, text.length)
  return { text, start: c, end: c }
}

/** 선택 영역을 prefix/suffix 로 감싸거나, 이미 감싸져 있으면 푼다 */
export function wrap(s: EditState, prefix: string, suffix: string, placeholder: string): EditState {
  const [a, b] = sel(s)
  const t = s.text
  const selected = t.slice(a, b)
  const alreadyWrapped =
    a >= prefix.length && b + suffix.length <= t.length && t.slice(a - prefix.length, a) === prefix && t.slice(b, b + suffix.length) === suffix
  if (alreadyWrapped) {
    return { text: replace(t, a - prefix.length, b + suffix.length, selected), start: a - prefix.length, end: b - prefix.length }
  }
  if (!selected) {
    return { text: replace(t, a, b, prefix + placeholder + suffix), start: a + prefix.length, end: a + prefix.length + placeholder.length }
  }
  return { text: replace(t, a, b, prefix + selected + suffix), start: a + prefix.length, end: a + prefix.length + selected.length }
}

export type LinePrefix = 'QUOTE' | 'BULLET' | 'NUMBERED'

const PREFIX: Record<LinePrefix, { regex: RegExp; make: (n: number) => string }> = {
  QUOTE: { regex: /^> ?/, make: () => '> ' },
  BULLET: { regex: /^[-*+] /, make: () => '- ' },
  NUMBERED: { regex: /^\d+\. /, make: (n) => `${n}. ` },
}

function stripAny(line: string): string {
  let result = line
  for (const p of Object.values(PREFIX)) result = result.replace(p.regex, '')
  return result
}

function lineRange(t: string, a: number, b: number): [number, number] {
  const lineStart = a === 0 ? 0 : t.lastIndexOf('\n', a - 1) + 1
  const nl = t.indexOf('\n', b)
  return [lineStart, nl < 0 ? t.length : nl]
}

/** 선택한 줄들의 머리 기호(인용, 목록)를 넣거나 뺀다 */
export function toggleLinePrefix(s: EditState, kind: LinePrefix): EditState {
  const [a, b] = sel(s)
  const t = s.text
  const [ls, le] = lineRange(t, a, b)
  const lines = t.slice(ls, le).split('\n')
  const content = lines.filter((l) => l.trim())
  const p = PREFIX[kind]
  const removing = content.length > 0 && content.every((l) => p.regex.test(l))
  let n = 0
  const replaced = lines
    .map((line) => {
      if (removing) return line.replace(p.regex, '')
      if (!line.trim() && lines.length > 1) return line
      n++
      return p.make(n) + stripAny(line)
    })
    .join('\n')
  const text = replace(t, ls, le, replaced)
  const c = ls + replaced.length
  return { text, start: c, end: c }
}

/** 현재 줄 제목 단계 순환: 없음 → # → ## → ### → 없음 */
export function cycleHeading(s: EditState): EditState {
  const [a] = sel(s)
  const t = s.text
  const [ls, le] = lineRange(t, a, a)
  const line = t.slice(ls, le)
  const level = /^(#{1,6}) /.exec(line)?.[1].length ?? 0
  const body = line.replace(/^#{1,6} /, '')
  const next = level >= 3 ? body : '#'.repeat(level + 1) + ' ' + body
  const c = ls + next.length
  return { text: replace(t, ls, le, next), start: c, end: c }
}

/** 구분선·이미지·코드 블록처럼 독립된 줄이 필요한 내용 삽입 */
export function insertBlock(s: EditState, block: string, selectInBlock?: [number, number]): EditState {
  const [a, b] = sel(s)
  const t = s.text
  const before = a === 0 ? '' : a >= 2 && t[a - 1] === '\n' && t[a - 2] === '\n' ? '' : t[a - 1] === '\n' ? '\n' : '\n\n'
  const after = b >= t.length ? '\n' : t[b] === '\n' ? '\n' : '\n\n'
  const value = before + block + after
  const text = replace(t, a, b, value)
  if (selectInBlock) {
    const base = a + before.length
    return { text, start: base + selectInBlock[0], end: base + selectInBlock[1] }
  }
  const c = a + value.length
  return { text, start: c, end: c }
}

export function insertCode(s: EditState): EditState {
  const [a, b] = sel(s)
  const selected = s.text.slice(a, b)
  if (!selected || selected.includes('\n')) {
    const body = selected || '코드'
    return insertBlock(s, '```\n' + body + '\n```', selected ? undefined : [4, 4 + body.length])
  }
  return wrap(s, '`', '`', '코드')
}

export function insertLink(s: EditState): EditState {
  const [a, b] = sel(s)
  const selected = s.text.slice(a, b)
  if (!selected) {
    const label = '링크 텍스트'
    return { text: replace(s.text, a, b, `[${label}](https://)`), start: a + 1, end: a + 1 + label.length }
  }
  const value = `[${selected}](https://)`
  const c = a + value.length - 1
  return { text: replace(s.text, a, b, value), start: c, end: c }
}

/** 한 번에 넣는 기호. close 가 있으면 선택 영역을 감싼다. */
export const SYMBOLS: { label: string; open: string; close?: string }[] = [
  { label: '“ ”', open: '“', close: '”' },
  { label: '‘ ’', open: '‘', close: '’' },
  { label: '…', open: '…' },
  { label: '—', open: '—' },
  { label: '·', open: '·' },
  { label: '「 」', open: '「', close: '」' },
  { label: '『 』', open: '『', close: '』' },
  { label: '#', open: '#' },
  { label: '*', open: '*' },
  { label: '>', open: '>' },
  { label: '-', open: '-' },
  { label: '!', open: '!' },
  { label: '~', open: '~' },
  { label: '[ ]', open: '[', close: ']' },
  { label: '( )', open: '(', close: ')' },
]

/** 찾기: 대소문자 구분 없이 모든 위치 */
export function findAll(text: string, query: string): number[] {
  if (!query) return []
  const hay = text.toLowerCase()
  const needle = query.toLowerCase()
  const out: number[] = []
  let i = hay.indexOf(needle)
  while (i >= 0 && out.length < 5000) {
    out.push(i)
    i = hay.indexOf(needle, i + Math.max(1, needle.length))
  }
  return out
}
