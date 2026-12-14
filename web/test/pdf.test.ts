import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { decodePDFRawStream, PDFDocument, PDFRawStream } from 'pdf-lib'
import fontkit from '@pdf-lib/fontkit'
import { describe, expect, it } from 'vitest'
import { exportPdf } from '../src/lib/pdf/engine'
import { hardenFont, layoutText, measure, type FontSet } from '../src/lib/pdf/text'
import { DEFAULT_PDF_OPTIONS } from '../src/lib/settings'

const font = (name: string) => {
  const b = readFileSync(join(__dirname, '..', 'public', 'fonts', name))
  return b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength) as ArrayBuffer
}

const fonts = {
  serifRegular: font('NanumMyeongjo-Regular.ttf'),
  serifBold: font('NanumMyeongjo-Bold.ttf'),
  sansRegular: font('NanumGothic-Regular.ttf'),
  sansBold: font('NanumGothic-Bold.ttf'),
}

async function fontSet(): Promise<FontSet> {
  const doc = await PDFDocument.create()
  doc.registerFontkit(fontkit)
  const regular = await doc.embedFont(fonts.sansRegular, { subset: true })
  return { regular, bold: regular, code: regular, fallbacks: [regular] }
}

const sample = `첫 문단입니다. "여기서 뭐 해?" 그녀가 물었다. **굵은 글씨**와 *기울임*, ~~취소선~~, \`코드\`도 있다.

> 인용문은 이렇게 보인다.

- 하나
- 둘

---

## 소제목

${'긴 문단을 만들기 위한 문장입니다. '.repeat(120)}`

describe('pdf text layout', () => {
  it('breaks Korean by syllable and keeps closing marks off line starts', async () => {
    const f = await fontSet()
    const l = layoutText('가나다라마바사 아자차카타파하. "안녕하세요." 마지막', { fonts: f, size: 10, width: 60, lineHeight: 16 })
    expect(l.lines.length).toBeGreaterThan(2)
    for (const line of l.lines) {
      const text = line.pieces.map((p) => p.text).join('')
      expect(text).not.toMatch(/^[.,!?”’」』)]/)
      expect(line.naturalWidth).toBeLessThanOrEqual(60.01)
    }
    expect(l.height).toBe(l.lines.length * 16)
  })

  it('keeps hard line breaks', async () => {
    const f = await fontSet()
    const l = layoutText('첫 줄\n둘째 줄', { fonts: f, size: 10, width: 500, lineHeight: 16 })
    expect(l.lines.map((x) => x.pieces.map((p) => p.text).join(''))).toEqual(['첫 줄', '둘째 줄'])
  })
})

describe('pdf export', () => {
  it('makes a book with cover page, toc and numbered body pages', async () => {
    const progress: number[] = []
    const r = await exportPdf({
      title: '가을 서점의 기록',
      author: '테스트 작가',
      authorNote: '읽어 주셔서 고맙습니다.',
      coverPath: null,
      chapters: [
        { title: '1화 첫눈', markdown: sample },
        { title: '2화', markdown: sample + '\n\n![없는 그림](images/none.png)' },
      ],
      options: { ...DEFAULT_PDF_OPTIONS },
      fonts,
      loadImage: async () => null,
      onProgress: (p) => progress.push(p),
    })
    expect(new TextDecoder().decode(r.bytes.slice(0, 5))).toBe('%PDF-')
    // 속표지 1 + 차례 1 + 본문 여러 쪽
    expect(r.pageCount).toBeGreaterThan(4)
    expect(r.missingImages).toBe(1)
    expect(progress[progress.length - 1]).toBe(1)
    // 글꼴은 쓴 글자만 넣으므로 수 MB 짜리 글꼴을 통째로 넣지 않는다
    expect(r.bytes.byteLength).toBeLessThan(1_500_000)
    const loaded = await PDFDocument.load(r.bytes)
    expect(loaded.getPageCount()).toBe(r.pageCount)
    expect(loaded.getTitle()).toBe('가을 서점의 기록')
  }, 60_000)
})

describe('글꼴 보정', () => {
  /** PDF 안에 들어간 TrueType 부분 글꼴들을 꺼낸다 */
  async function embeddedFonts(bytes: Uint8Array) {
    const doc = await PDFDocument.load(bytes)
    const out: ReturnType<typeof fontkit.create>[] = []
    for (const [, obj] of doc.context.enumerateIndirectObjects()) {
      if (!(obj instanceof PDFRawStream)) continue
      const data = decodePDFRawStream(obj).decode()
      const tag = String.fromCharCode(...data.slice(0, 4))
      if (tag === 'true' || (data[0] === 0 && data[1] === 1 && data[2] === 0 && data[3] === 0)) out.push(fontkit.create(Buffer.from(data)))
    }
    return out
  }

  it('공백 폭을 제대로 잰다', async () => {
    const doc = await PDFDocument.create()
    doc.registerFontkit(fontkit)
    const f = await doc.embedFont(fonts.serifBold, { subset: true })
    hardenFont(f)
    expect(measure(f, ' ', 10)).toBeGreaterThan(1)
  })

  it('길이가 홀수인 글리프가 있어도 부분 글꼴의 모든 글자가 온전하다', async () => {
    const doc = await PDFDocument.create()
    doc.registerFontkit(fontkit)
    const f = await doc.embedFont(fonts.serifBold, { subset: true })
    hardenFont(f)
    const page = doc.addPage()
    // '기'(209바이트)처럼 홀수 길이 글리프 뒤에 오는 글자들이 깨지던 문제
    const text = '가을 서점의 기록 1화. 서점의 오후 첫 번째 계절'
    page.drawText(text, { x: 10, y: 500, size: 12, font: f })
    const [sub] = await embeddedFonts(await doc.save())
    expect(sub).toBeTruthy()
    const offsets = (sub as unknown as { loca: { offsets: number[] } }).loca.offsets
    let drawn = 0
    for (let i = 1; i < sub.numGlyphs; i++) {
      expect(offsets[i] % 2).toBe(0)
      const g = sub.getGlyph(i)
      if (offsets[i + 1] > offsets[i]) {
        expect((g.path as unknown as { commands: unknown[] }).commands.length).toBeGreaterThan(0)
        drawn++
      }
    }
    expect(drawn).toBe(new Set(text.replace(/ /g, '')).size)
  })
})
