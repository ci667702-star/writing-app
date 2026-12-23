import { useLiveQuery } from 'dexie-react-hooks'
import { useRef, useState } from 'react'
import { db } from '../lib/db'
import { Formatters } from '../lib/format'
import { exportPdf, type PdfFontBytes, type PdfImageSource } from '../lib/pdf/engine'
import { getBook, getChapters } from '../lib/repo'
import { FONT_LABEL, PAGE_SIZES, type FontChoice, type PdfOptions, type PdfPageSize } from '../lib/settings'
import { setSettings, useSettings } from '../state'
import { Empty, OptionRow, ScrollArea, SectionHeader, Segmented, Stepper, Switch, TopBar } from '../ui/controls'
import { FileResultSheet } from '../ui/FileResult'
import { Icon } from '../ui/Icon'
import { showSnackbar } from '../ui/overlay'

const fontCache = new Map<string, Promise<ArrayBuffer>>()

function loadFont(name: string): Promise<ArrayBuffer> {
  let p = fontCache.get(name)
  if (!p) {
    p = fetch(`${import.meta.env.BASE_URL}fonts/${name}`).then((r) => {
      if (!r.ok) throw new Error('글꼴 파일을 불러오지 못했어요. 인터넷에 연결된 상태로 앱을 한 번 열어 주세요.')
      return r.arrayBuffer()
    })
    p.catch(() => fontCache.delete(name))
    fontCache.set(name, p)
  }
  return p
}

async function fontsFor(font: FontChoice): Promise<PdfFontBytes> {
  const [sansRegular, sansBold] = await Promise.all([loadFont('NanumGothic-Regular.ttf'), loadFont('NanumGothic-Bold.ttf')])
  if (font !== 'SERIF') return { sansRegular, sansBold }
  const [serifRegular, serifBold] = await Promise.all([loadFont('NanumMyeongjo-Regular.ttf'), loadFont('NanumMyeongjo-Bold.ttf')])
  return { sansRegular, sansBold, serifRegular, serifBold }
}

/** PDF 에는 JPEG·PNG 만 넣을 수 있어서, 그 밖의 형식은 PNG 로 바꾼다 */
async function pdfImage(path: string): Promise<PdfImageSource | null> {
  const item = await db.imageData.get(path)
  if (!item) return null
  const bytes = new Uint8Array(item.data)
  if (bytes[0] === 0xff && bytes[1] === 0xd8) return { bytes, kind: 'jpg' }
  if (bytes[0] === 0x89 && bytes[1] === 0x50) return { bytes, kind: 'png' }
  try {
    const bmp = await createImageBitmap(new Blob([item.data], { type: item.type }))
    const canvas = document.createElement('canvas')
    canvas.width = bmp.width
    canvas.height = bmp.height
    canvas.getContext('2d')!.drawImage(bmp, 0, 0)
    bmp.close()
    const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/png'))
    return blob ? { bytes: new Uint8Array(await blob.arrayBuffer()), kind: 'png' } : null
  } catch {
    return null
  }
}

function safeFileName(title: string): string {
  return (title.replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_').trim() || 'book').slice(0, 80)
}

export function PdfExportScreen({ bookId }: { bookId: string }) {
  const settings = useSettings()
  const options = settings.pdfOptions
  const data = useLiveQuery(async () => {
    const book = await getBook(bookId)
    if (!book || book.deletedAt != null) return null
    const chapters = await getChapters(bookId)
    return { book, chapters }
  }, [bookId])
  const [progress, setProgress] = useState<number | null>(null)
  const [result, setResult] = useState<{ file: File; pages: number; missing: number } | null>(null)
  const cancelled = useRef(false)

  const update = (patch: Partial<PdfOptions>) => void setSettings((s) => ({ ...s, pdfOptions: { ...s.pdfOptions, ...patch } }))

  if (data === undefined) return <div className="screen"><TopBar back={`/book/${bookId}`} title="PDF 출판" /></div>
  if (data === null)
    return (
      <div className="screen">
        <TopBar back="/" title="PDF 출판" />
        <Empty title="작품을 찾을 수 없어요." />
      </div>
    )

  const { book, chapters } = data
  const total = chapters.reduce((n, c) => n + c.wordCount, 0)
  const author = settings.defaultAuthor.trim() || book.author

  const make = async () => {
    cancelled.current = false
    setProgress(0)
    try {
      const fonts = await fontsFor(options.font)
      const r = await exportPdf({
        title: book.title,
        author,
        authorNote: book.authorNote,
        coverPath: book.coverImagePath,
        chapters: chapters.map((c) => ({ title: c.title, markdown: c.markdownContent })),
        options,
        fonts,
        loadImage: pdfImage,
        onProgress: (p) => {
          if (cancelled.current) throw new Error('cancelled')
          setProgress(p)
        },
      })
      if (cancelled.current) return
      const file = new File([r.bytes as BlobPart], `${safeFileName(book.title)}.pdf`, { type: 'application/pdf' })
      setResult({ file, pages: r.pageCount, missing: r.missingImages })
    } catch (e) {
      if ((e as Error).message !== 'cancelled') showSnackbar(`PDF를 만들지 못했어요: ${(e as Error).message}`)
    } finally {
      setProgress(null)
    }
  }

  const size = PAGE_SIZES[options.pageSize]
  return (
    <div className="screen">
      <TopBar back={`/book/${bookId}`} title="PDF 출판" />
      <ScrollArea>
        <div className="content-width" style={{ paddingBottom: 120 }}>
          <div className="pad" style={{ paddingBottom: 4 }}>
            <div style={{ fontSize: 20, fontWeight: 700 }}>{book.title}</div>
            <div className="small muted" style={{ marginTop: 4 }}>
              챕터 {chapters.length}개 · {Formatters.chars(total)}
              {author && ` · ${author}`}
            </div>
          </div>
          {chapters.length === 0 && <div className="info-box">챕터가 없어서 PDF를 만들 수 없어요.</div>}

          <SectionHeader>판형</SectionHeader>
          <div className="pad" style={{ paddingTop: 4 }}>
            <Segmented<PdfPageSize>
              value={options.pageSize}
              options={(Object.keys(PAGE_SIZES) as PdfPageSize[]).map((k) => ({ value: k, label: PAGE_SIZES[k].label }))}
              onChange={(v) => update({ pageSize: v })}
            />
            <div className="small muted" style={{ marginTop: 6 }}>
              {size.widthMm} × {size.heightMm} mm
            </div>
          </div>

          <SectionHeader>본문</SectionHeader>
          <div className="pad stack" style={{ paddingTop: 4 }}>
            <div>
              <div className="field-label">글꼴</div>
              <Segmented<FontChoice>
                value={options.font === 'MONO' ? 'SANS' : options.font}
                options={[
                  { value: 'SERIF', label: `${FONT_LABEL.SERIF} (나눔명조)` },
                  { value: 'SANS', label: `${FONT_LABEL.SANS} (나눔고딕)` },
                ]}
                onChange={(v) => update({ font: v })}
              />
            </div>
            <OptionRow label="글자 크기">
              <Stepper label="글자 크기" value={options.fontSizePt} min={8} max={14} step={0.5} format={(v) => `${v.toFixed(1)}pt`} onChange={(v) => update({ fontSizePt: v })} />
            </OptionRow>
            <OptionRow label="줄 간격">
              <Stepper label="줄 간격" value={options.lineSpacing} min={1.2} max={2.2} step={0.1} format={(v) => v.toFixed(1)} onChange={(v) => update({ lineSpacing: v })} />
            </OptionRow>
            <OptionRow label="여백">
              <Stepper label="여백" value={options.marginMm} min={10} max={30} step={1} format={(v) => `${Math.round(v)}mm`} onChange={(v) => update({ marginMm: v })} />
            </OptionRow>
          </div>

          <SectionHeader>구성</SectionHeader>
          <div className="pad stack" style={{ paddingTop: 0 }}>
            <OptionRow label="표지 이미지" sub={book.coverImagePath ? '첫 장에 표지 이미지를 가득 채웁니다' : '표지 이미지가 없어요. 제목 페이지가 첫 장이 됩니다.'}>
              <Switch label="표지 이미지" checked={options.includeCover && !!book.coverImagePath} onChange={(v) => update({ includeCover: v })} />
            </OptionRow>
            <OptionRow label="차례" sub="챕터 제목과 쪽 번호">
              <Switch label="차례" checked={options.includeToc} onChange={(v) => update({ includeToc: v })} />
            </OptionRow>
            <OptionRow label="작가의 말" sub={book.authorNote.trim() ? '책 끝에 넣습니다' : '작품 정보에 작가의 말이 없어요'}>
              <Switch label="작가의 말" checked={options.includeAuthorNote && !!book.authorNote.trim()} onChange={(v) => update({ includeAuthorNote: v })} />
            </OptionRow>
            <OptionRow label="챕터마다 새 페이지" sub="끄면 챕터를 이어서 싣습니다">
              <Switch label="챕터마다 새 페이지" checked={options.chapterStartsNewPage} onChange={(v) => update({ chapterStartsNewPage: v })} />
            </OptionRow>
            <OptionRow label="문단 첫 줄 들여쓰기" sub="켜면 문단 사이 여백 대신 들여쓰기를 씁니다">
              <Switch label="문단 첫 줄 들여쓰기" checked={options.indentParagraphs} onChange={(v) => update({ indentParagraphs: v })} />
            </OptionRow>
          </div>
          <div className="small muted" style={{ padding: '0 20px', lineHeight: 1.5 }}>
            한글은 앱에 들어 있는 나눔 글꼴을 PDF 안에 넣어 어느 기기에서 열어도 같은 모양입니다. 쪽 번호는 PDF 뷰어의 쪽 번호와 같게 표지부터 셉니다.
          </div>
        </div>
      </ScrollArea>
      <div style={{ padding: '12px 20px calc(12px + var(--safe-bottom))', borderTop: '1px solid var(--outline-variant)' }}>
        {progress == null ? (
          <button type="button" className="btn block" disabled={!chapters.length} onClick={make}>
            <Icon name="PictureAsPdf" size={20} />
            PDF 만들기
          </button>
        ) : (
          <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <div style={{ flex: 1 }}>
              <div className="small" style={{ marginBottom: 6 }}>
                만드는 중… {Math.round(progress * 100)}%
              </div>
              <div className="progress">
                <div style={{ width: `${progress * 100}%` }} />
              </div>
            </div>
            <button type="button" className="text-btn" onClick={() => (cancelled.current = true)}>
              취소
            </button>
          </div>
        )}
      </div>
      {result && (
        <FileResultSheet
          file={result.file}
          title="PDF를 만들었어요"
          message={`${result.pages}쪽${result.missing ? ` · 이미지 ${result.missing}개를 찾을 수 없어 빠졌어요` : ''}`}
          canOpen
          onClose={() => setResult(null)}
        />
      )}
    </div>
  )
}
