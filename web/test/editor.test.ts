import { describe, expect, it } from 'vitest'
import { EditHistory, diffText } from '../src/lib/editHistory'
import { cycleHeading, findAll, insertBlock, insertCode, insertLink, toggleLinePrefix, wrap } from '../src/lib/editorOps'
import { jpegOrientation } from '../src/lib/images'

describe('editor ops', () => {
  it('wraps and unwraps', () => {
    const wrapped = wrap({ text: '안녕 세상', start: 3, end: 5 }, '**', '**', '굵은 글씨')
    expect(wrapped).toEqual({ text: '안녕 **세상**', start: 5, end: 7 })
    expect(wrap(wrapped, '**', '**', '')).toEqual({ text: '안녕 세상', start: 3, end: 5 })
    expect(wrap({ text: '', start: 0, end: 0 }, '*', '*', '기울임')).toEqual({ text: '*기울임*', start: 1, end: 4 })
  })

  it('cycles headings', () => {
    let s = { text: '제목', start: 1, end: 1 }
    s = cycleHeading(s)
    expect(s.text).toBe('# 제목')
    s = cycleHeading(cycleHeading(s))
    expect(s.text).toBe('### 제목')
    expect(cycleHeading(s).text).toBe('제목')
  })

  it('toggles list prefixes over lines', () => {
    const s = toggleLinePrefix({ text: '하나\n둘', start: 0, end: 4 }, 'NUMBERED')
    expect(s.text).toBe('1. 하나\n2. 둘')
    expect(toggleLinePrefix({ ...s, start: 0, end: s.text.length }, 'NUMBERED').text).toBe('하나\n둘')
    expect(toggleLinePrefix({ text: '- 항목', start: 0, end: 0 }, 'QUOTE').text).toBe('> 항목')
  })

  it('inserts blocks on their own lines', () => {
    expect(insertBlock({ text: '앞글', start: 2, end: 2 }, '---').text).toBe('앞글\n\n---\n')
    expect(insertCode({ text: '', start: 0, end: 0 })).toEqual({ text: '```\n코드\n```\n', start: 4, end: 6 })
    expect(insertLink({ text: '여기', start: 0, end: 2 }).text).toBe('[여기](https://)')
  })

  it('finds all matches ignoring case', () => {
    expect(findAll('PDF pdf Pdf', 'pdf')).toEqual([0, 4, 8])
  })
})

describe('edit history', () => {
  it('merges typing and undoes as one chunk', () => {
    let now = 0
    const h = new EditHistory(500, 1200, () => now)
    h.record(0, '', '가')
    now += 100
    h.record(1, '', '나')
    now += 100
    h.record(2, '', '다')
    expect(h.undo()).toEqual({ start: 0, oldLength: 3, newText: '', cursor: 0 })
    expect(h.canUndo).toBe(false)
    expect(h.redo()).toEqual({ start: 0, oldLength: 0, newText: '가나다', cursor: 3 })
  })

  it('diffs text changes', () => {
    expect(diffText('가나다', '가X나다', 2)).toEqual({ start: 1, removed: '', inserted: 'X' })
    expect(diffText('aaa', 'aa', 1)).toEqual({ start: 1, removed: 'a', inserted: '' })
  })
})

describe('사진 방향(EXIF)', () => {
  const jpeg = (tiff: number[]) => {
    const body = [0x45, 0x78, 0x69, 0x66, 0, 0, ...tiff]
    const len = body.length + 2
    return new Uint8Array([0xff, 0xd8, 0xff, 0xe1, len >> 8, len & 255, ...body, 0xff, 0xda, 0, 2, 0xff, 0xd9])
  }
  it('빅 엔디언·리틀 엔디언 모두 읽는다', () => {
    expect(jpegOrientation(jpeg([0x4d, 0x4d, 0, 0x2a, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0]))).toBe(6)
    expect(jpegOrientation(jpeg([0x49, 0x49, 0x2a, 0, 8, 0, 0, 0, 1, 0, 0x12, 0x01, 3, 0, 1, 0, 0, 0, 8, 0, 0, 0, 0, 0, 0, 0]))).toBe(8)
  })
  it('방향 정보가 없거나 JPEG 가 아니면 1', () => {
    expect(jpegOrientation(new Uint8Array([0xff, 0xd8, 0xff, 0xda, 0, 2]))).toBe(1)
    expect(jpegOrientation(new Uint8Array([0x89, 0x50, 0x4e, 0x47]))).toBe(1)
    expect(jpegOrientation(jpeg([0x4d, 0x4d, 0, 0x2a, 0, 0, 0, 8, 0, 0]))).toBe(1)
  })
  it('잘린 파일에서도 멈추지 않는다', () => {
    const j = jpeg([0x4d, 0x4d, 0, 0x2a, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0])
    for (let n = 0; n < j.length; n++) expect(() => jpegOrientation(j.subarray(0, n))).not.toThrow()
  })
})

describe('도구 막대 설정', () => {
  it('숨긴 버튼 목록을 읽고 이상한 값은 버린다', async () => {
    const { decodeSettings } = await import('../src/lib/settings')
    expect(decodeSettings({}).editorToolbarHidden).toEqual([])
    expect(decodeSettings({ editorToolbarHidden: ['bold', 'bold', 3, '', 'sym:…', 'future-tool'] }).editorToolbarHidden).toEqual(['bold', 'sym:…', 'future-tool'])
    expect(decodeSettings({ editorToolbarHidden: 'bold' }).editorToolbarHidden).toEqual([])
  })

  it('버튼 id 가 겹치지 않는다', async () => {
    const { FORMAT_TOOLS, SYMBOL_TOOLS, MOVE_TOOLS } = await import('../src/lib/toolbar')
    const ids = [...FORMAT_TOOLS, ...SYMBOL_TOOLS, ...MOVE_TOOLS].map((t) => t.id)
    expect(new Set(ids).size).toBe(ids.length)
  })

  it('저장된 목록을 차례로 고치면 앞의 변경이 남는다', async () => {
    const { toggleTool, showTools } = await import('../src/lib/toolbar')
    const hidden = showTools(toggleTool(['future-tool'], 'strike'), ['top', 'bottom'], false)
    expect(hidden).toEqual(['future-tool', 'strike', 'top', 'bottom'])
    expect(toggleTool(toggleTool(hidden, 'bold'), 'bold')).toEqual(hidden)
    expect(showTools(hidden, ['top', 'bottom', 'strike'], true)).toEqual(['future-tool'])
    expect(showTools(hidden, ['top'], false).filter((x) => x === 'top')).toHaveLength(1)
  })
})
