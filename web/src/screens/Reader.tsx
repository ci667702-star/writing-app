import { useEffect, useRef, useState } from 'react'
import { scrollBehavior } from '../lib/platform'
import { chapterMetas, getBook, getChapter } from '../lib/repo'
import { FONT_LABEL, READER_FONT_RANGE, READER_THEME_LABEL, type FontChoice, type ReaderTheme } from '../lib/settings'
import type { Chapter, ChapterMeta } from '../lib/types'
import { goBack, navigate, replace } from '../router'
import { fontFamily, resolveReaderTheme, setSettings, useDark, useSettings } from '../state'
import { OptionRow, Segmented, Stepper } from '../ui/controls'
import { Icon, IconButton } from '../ui/Icon'
import { MarkdownView } from '../ui/MarkdownView'
import { Sheet, showSnackbar } from '../ui/overlay'
import { rememberScroll, savedScroll } from '../router'

const options = <T extends string>(labels: Record<T, string>) => (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }))

export function ReaderScreen({ chapterId }: { chapterId: string }) {
  const settings = useSettings()
  const dark = useDark()
  const [chapter, setChapter] = useState<Chapter | null>(null)
  const [siblings, setSiblings] = useState<ChapterMeta[]>([])
  const [bookTitle, setBookTitle] = useState('')
  const [bars, setBars] = useState(true)
  const [sheet, setSheet] = useState(false)
  const [progress, setProgress] = useState(0)
  const [atTop, setAtTop] = useState(true)
  const scrollRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    let alive = true
    ;(async () => {
      const c = await getChapter(chapterId)
      if (!alive) return
      if (!c || c.deletedAt != null) {
        showSnackbar('챕터를 찾을 수 없어요')
        goBack('/')
        return
      }
      const [list, book] = await Promise.all([chapterMetas(c.bookId), getBook(c.bookId)])
      if (!alive) return
      setChapter(c)
      setSiblings(list)
      setBookTitle(book?.title ?? '')
    })()
    return () => {
      alive = false
    }
  }, [chapterId])

  // 읽던 위치 기억
  useEffect(() => {
    const el = scrollRef.current
    if (!el || !chapter) return
    const key = `read-${chapterId}`
    el.scrollTop = savedScroll(key)
    const onScroll = () => {
      rememberScroll(key, el.scrollTop)
      const max = el.scrollHeight - el.clientHeight
      setProgress(max > 0 ? Math.min(1, el.scrollTop / max) : 1)
      setAtTop(el.scrollTop < 2)
    }
    onScroll()
    el.addEventListener('scroll', onScroll, { passive: true })
    return () => el.removeEventListener('scroll', onScroll)
  }, [chapter, chapterId])

  const index = siblings.findIndex((c) => c.id === chapterId)
  const prev = index > 0 ? siblings[index - 1] : null
  const next = index >= 0 && index < siblings.length - 1 ? siblings[index + 1] : null
  const go = (c: ChapterMeta) => replace(`/read/${c.id}`)
  const jump = (edge: 'top' | 'bottom') => {
    const el = scrollRef.current
    el?.scrollTo({ top: edge === 'top' ? 0 : el.scrollHeight, behavior: scrollBehavior() })
  }
  const theme = resolveReaderTheme(settings.readerTheme, dark)

  return (
    <div className="screen reader" data-reader={theme}>
      <div className={`reader-bar top${bars ? '' : ' hidden'}`}>
        <IconButton icon="ArrowBack" label="뒤로" onClick={() => goBack(chapter ? `/book/${chapter.bookId}` : '/')} />
        <div style={{ flex: 1, minWidth: 0, padding: '0 4px' }}>
          <div className="ellipsis" style={{ fontSize: 15, fontWeight: 600 }}>
            {chapter?.title}
          </div>
          <div className="ellipsis" style={{ fontSize: 12, color: 'var(--r-secondary)' }}>
            {bookTitle}
          </div>
        </div>
        <button type="button" className="icon-btn" aria-label="글꼴·배경 설정" onClick={() => setSheet(true)} style={{ fontWeight: 600, fontSize: 17 }}>
          Aa
        </button>
        <IconButton icon="Edit" label="편집" onClick={() => navigate(`/write/${chapterId}`)} />
      </div>
      <div
        ref={scrollRef}
        className="scroll"
        onClick={(e) => {
          if ((e.target as HTMLElement).closest('a')) return
          setBars((b) => !b)
        }}
      >
        {chapter && (
          <article
            style={{
              maxWidth: settings.readerMaxWidthDp + settings.readerMarginDp * 2,
              margin: '0 auto',
              padding: `calc(80px + var(--safe-top)) ${settings.readerMarginDp}px calc(40px + var(--safe-bottom))`,
              fontFamily: fontFamily(settings.readerFont),
              fontSize: settings.readerFontSize,
              lineHeight: settings.readerLineSpacing,
              wordBreak: 'keep-all',
            }}
          >
            <div style={{ fontSize: '0.8em', color: 'var(--r-secondary)', marginBottom: 6 }}>{index >= 0 ? `${index + 1}장` : ''}</div>
            <h1 style={{ fontSize: '1.5em', margin: '0 0 1.6em', lineHeight: 1.35 }}>{chapter.title}</h1>
            {chapter.markdownContent.trim() ? <MarkdownView markdown={chapter.markdownContent} /> : <p style={{ color: 'var(--r-secondary)' }}>아직 내용이 없어요.</p>}
            <div className="reader-nav" onClick={(e) => e.stopPropagation()}>
              {prev && (
                <button type="button" className="btn outline" style={{ color: 'var(--r-accent)', borderColor: 'var(--r-rule)' }} onClick={() => go(prev)}>
                  <Icon name="KeyboardArrowLeft" size={20} />
                  이전 챕터
                </button>
              )}
              {next ? (
                <button type="button" className="btn" style={{ background: 'var(--r-accent)', color: 'var(--r-bg)' }} onClick={() => go(next)}>
                  다음 챕터
                  <Icon name="KeyboardArrowRight" size={20} />
                </button>
              ) : (
                <div style={{ color: 'var(--r-secondary)', fontSize: 14, padding: 10 }}>마지막 챕터예요</div>
              )}
            </div>
          </article>
        )}
      </div>
      <div className={`reader-bar bottom${bars ? '' : ' hidden'}`}>
        <IconButton icon="KeyboardArrowLeft" label="이전 챕터" disabled={!prev} onClick={() => prev && go(prev)} />
        <IconButton icon="VerticalAlignTop" label="맨 위로" disabled={atTop} onClick={() => jump('top')} />
        <div style={{ flex: 1, minWidth: 0, padding: '0 4px' }}>
          <div style={{ height: 3, borderRadius: 2, background: 'var(--r-rule)', overflow: 'hidden' }}>
            <div style={{ width: `${progress * 100}%`, height: '100%', background: 'var(--r-accent)' }} />
          </div>
          <div style={{ textAlign: 'center', fontSize: 12, color: 'var(--r-secondary)', marginTop: 4 }}>
            {index >= 0 ? `${index + 1} / ${siblings.length}` : ''} · {Math.round(progress * 100)}%
          </div>
        </div>
        <IconButton icon="VerticalAlignBottom" label="맨 아래로" disabled={progress >= 1} onClick={() => jump('bottom')} />
        <IconButton icon="KeyboardArrowRight" label="다음 챕터" disabled={!next} onClick={() => next && go(next)} />
      </div>
      {sheet && (
        <Sheet onClose={() => setSheet(false)} label="읽기 설정">
          <div className="stack">
            <div>
              <div className="field-label">글꼴</div>
              <Segmented<FontChoice> value={settings.readerFont} options={options(FONT_LABEL)} onChange={(v) => void setSettings({ readerFont: v })} />
            </div>
            <div>
              <div className="field-label">배경</div>
              <Segmented<ReaderTheme> value={settings.readerTheme} options={options(READER_THEME_LABEL)} onChange={(v) => void setSettings({ readerTheme: v })} />
            </div>
            <OptionRow label="글자 크기">
              <Stepper label="글자 크기" value={settings.readerFontSize} min={READER_FONT_RANGE[0]} max={READER_FONT_RANGE[1]} step={1} onChange={(v) => void setSettings({ readerFontSize: v })} />
            </OptionRow>
            <OptionRow label="줄 간격">
              <Stepper label="줄 간격" value={settings.readerLineSpacing} min={1.2} max={2.6} step={0.1} format={(v) => v.toFixed(1)} onChange={(v) => void setSettings({ readerLineSpacing: v })} />
            </OptionRow>
            <OptionRow label="좌우 여백">
              <Stepper label="좌우 여백" value={settings.readerMarginDp} min={8} max={64} step={4} onChange={(v) => void setSettings({ readerMarginDp: v })} />
            </OptionRow>
          </div>
        </Sheet>
      )}
    </div>
  )
}
