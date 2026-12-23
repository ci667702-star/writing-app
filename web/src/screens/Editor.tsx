import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react'
import { EditHistory, diffText } from '../lib/editHistory'
import { cycleHeading, findAll, insert, insertBlock, insertCode, insertLink, toggleLinePrefix, wrap, type EditState } from '../lib/editorOps'
import { Formatters } from '../lib/format'
import { importImageFile } from '../lib/images'
import { countText, EMPTY_STATS, imageMarkdown, type TextStats } from '../lib/markdown'
import { scrollBehavior } from '../lib/platform'
import { addVersion, getBook, getChapter, registerImage, renameChapter, saveContent } from '../lib/repo'
import { FORMAT_TOOLS, MOVE_TOOLS, SYMBOL_TOOLS } from '../lib/toolbar'
import type { ChapterVersion, ChapterVersionMeta } from '../lib/types'
import { goBack, navigate } from '../router'
import { fontFamily, setSettings, useSettings } from '../state'
import { useLiveQuery } from 'dexie-react-hooks'
import { versionList } from '../lib/repo'
import { VERSION_REASON_LABEL } from '../lib/types'
import { Icon, IconButton } from '../ui/Icon'
import { MarkdownView } from '../ui/MarkdownView'
import { alert, openMenu, prompt, Sheet, showSnackbar } from '../ui/overlay'
import { scrollTextareaTo } from '../ui/textMeasure'
import { ToolbarSettingsSheet } from '../ui/ToolbarSettingsSheet'
import { VersionPreviewSheet } from '../ui/VersionSheet'

type SaveState = { kind: 'saved'; at: number | null } | { kind: 'dirty' } | { kind: 'saving' } | { kind: 'failed'; reason: string }

interface Opened {
  title: string
  markdown: string
  wordCount: number
  savedAt: number
  bookId: string
}

/** 키보드가 올라와도 도구 막대가 키보드 바로 위에 오도록 보이는 영역을 따라간다 */
function useVisualViewport(root: React.RefObject<HTMLDivElement | null>) {
  useLayoutEffect(() => {
    const vv = window.visualViewport
    const el = root.current
    if (!vv || !el) return
    const update = () => {
      el.style.setProperty('--vv-top', `${vv.offsetTop}px`)
      el.style.setProperty('--vv-height', `${vv.height}px`)
      // 키보드가 떠 있으면 아래 안전 영역은 키보드가 가린다
      const keyboard = window.innerHeight - vv.height > 120
      el.style.setProperty('--editor-safe-bottom', keyboard ? '0px' : 'var(--safe-bottom)')
    }
    update()
    vv.addEventListener('resize', update)
    vv.addEventListener('scroll', update)
    return () => {
      vv.removeEventListener('resize', update)
      vv.removeEventListener('scroll', update)
    }
  }, [root])
}

export function EditorScreen({ chapterId, jumpTo, findQuery }: { chapterId: string; jumpTo: number | null; findQuery: string | null }) {
  const settings = useSettings()
  const rootRef = useRef<HTMLDivElement>(null)
  const taRef = useRef<HTMLTextAreaElement>(null)
  const backdropRef = useRef<HTMLDivElement>(null)
  const fileRef = useRef<HTMLInputElement>(null)
  const previewRef = useRef<HTMLDivElement>(null)
  useVisualViewport(rootRef)

  const [loaded, setLoaded] = useState<Opened | null | 'missing'>(null)
  const [title, setTitle] = useState('')
  const [bookTitle, setBookTitle] = useState('')
  const [preview, setPreview] = useState(false)
  const [symbols, setSymbols] = useState(false)
  const [saveState, setSaveState] = useState<SaveState>({ kind: 'saved', at: null })
  const [stats, setStats] = useState<TextStats>(EMPTY_STATS)
  const [previewText, setPreviewText] = useState('')
  const [importing, setImporting] = useState(false)
  const [history] = useState(() => new EditHistory())
  const [, setHistoryTick] = useState(0)
  const [versionsOpen, setVersionsOpen] = useState(false)
  const [toolbarSettingsOpen, setToolbarSettingsOpen] = useState(false)
  // 찾기
  const [findOpen, setFindOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [matchIndex, setMatchIndex] = useState(0)
  /** 본문이 바뀌어 찾은 위치를 다시 셀 때 */
  const [findTick, setFindTick] = useState(0)
  /** 사용자가 다음/이전으로 옮기거나 검색어를 바꿀 때 (이때만 선택·스크롤을 옮긴다) */
  const [navTick, setNavTick] = useState(0)

  const text = useRef('')
  const savedText = useRef('')
  const opened = useRef<Opened | null>(null)
  const sessionVersionRecorded = useRef(false)
  const saveChain = useRef<Promise<void>>(Promise.resolve())
  const saveTimer = useRef<number | null>(null)
  const statsTimer = useRef<number | null>(null)
  const settingsRef = useRef(settings)
  settingsRef.current = settings

  history.onChanged = () => setHistoryTick((t) => t + 1)

  // ---------------------------------------------------------------- 불러오기

  useEffect(() => {
    let alive = true
    ;(async () => {
      const chapter = await getChapter(chapterId)
      if (!alive) return
      if (!chapter || chapter.deletedAt != null) {
        setLoaded('missing')
        return
      }
      const book = await getBook(chapter.bookId)
      if (!alive) return
      if (!book || book.deletedAt != null) {
        setLoaded('missing')
        return
      }
      const o: Opened = { title: chapter.title, markdown: chapter.markdownContent, wordCount: chapter.wordCount, savedAt: chapter.updatedAt, bookId: chapter.bookId }
      opened.current = o
      text.current = o.markdown
      savedText.current = o.markdown
      setTitle(chapter.title)
      setBookTitle(book.title)
      setStats(countText(o.markdown))
      setLoaded(o)
      void setSettings({ lastEditedChapterId: chapterId })
    })()
    return () => {
      alive = false
    }
  }, [chapterId])

  useEffect(() => {
    if (loaded === 'missing') {
      showSnackbar('챕터가 삭제되었습니다')
      goBack('/')
    }
  }, [loaded])

  // 처음 열 때 본문 넣기 (textarea 는 직접 관리: 긴 글에서도 입력이 가볍도록)
  useLayoutEffect(() => {
    const ta = taRef.current
    if (!ta || !loaded || loaded === 'missing') return
    ta.value = loaded.markdown
    if (findQuery) {
      setQuery(findQuery)
      setFindOpen(true)
      const positions = findAll(loaded.markdown, findQuery)
      const i = jumpTo != null ? Math.max(0, positions.findIndex((p) => p >= jumpTo - 1)) : 0
      setMatchIndex(i)
      setNavTick((t) => t + 1)
    } else if (jumpTo != null) {
      ta.setSelectionRange(jumpTo, jumpTo)
      requestAnimationFrame(() => scrollTextareaTo(ta, jumpTo))
    } else if (!loaded.markdown) {
      ta.focus()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loaded])

  // ---------------------------------------------------------------- 저장

  const recordSessionVersion = async () => {
    if (sessionVersionRecorded.current) return
    const before = opened.current
    if (!before) return
    sessionVersionRecorded.current = true
    if (!before.markdown.trim()) return
    // 버전을 남기지 못해도 본문 저장은 막지 않는다
    await addVersion(chapterId, before.title, before.markdown, before.wordCount, before.savedAt, 'BEFORE_EDIT').catch(() => undefined)
  }

  const save = (): Promise<void> => {
    if (saveTimer.current != null) {
      window.clearTimeout(saveTimer.current)
      saveTimer.current = null
    }
    const run = async () => {
      const snapshot = text.current
      if (!opened.current) return
      if (snapshot === savedText.current) {
        setSaveState((s) => (s.kind === 'saved' ? s : { kind: 'saved', at: Date.now() }))
        return
      }
      setSaveState({ kind: 'saving' })
      await recordSessionVersion()
      try {
        const ok = await saveContent(chapterId, snapshot, countText(snapshot).characters)
        if (!ok) throw new Error('챕터가 삭제되었습니다')
        savedText.current = snapshot
        setSaveState(text.current === snapshot ? { kind: 'saved', at: Date.now() } : { kind: 'dirty' })
      } catch (e) {
        setSaveState({ kind: 'failed', reason: (e as Error).message || '알 수 없는 오류' })
      }
    }
    saveChain.current = saveChain.current.then(run, run)
    return saveChain.current
  }
  const saveRef = useRef(save)
  saveRef.current = save

  // 앱이 백그라운드로 가거나 화면을 나갈 때는 항상 저장
  useEffect(() => {
    const onHide = () => {
      if (document.visibilityState === 'hidden') void saveRef.current()
    }
    const onPageHide = () => void saveRef.current()
    document.addEventListener('visibilitychange', onHide)
    window.addEventListener('pagehide', onPageHide)
    return () => {
      document.removeEventListener('visibilitychange', onHide)
      window.removeEventListener('pagehide', onPageHide)
      void saveRef.current()
    }
  }, [])

  const onTextChanged = () => {
    setSaveState({ kind: 'dirty' })
    if (statsTimer.current != null) window.clearTimeout(statsTimer.current)
    statsTimer.current = window.setTimeout(() => setStats(countText(text.current)), 300)
    if (saveTimer.current != null) window.clearTimeout(saveTimer.current)
    if (settingsRef.current.autosaveEnabled) {
      saveTimer.current = window.setTimeout(() => void saveRef.current(), settingsRef.current.autosaveDelaySeconds * 1000)
    }
    if (findOpen) setFindTick((t) => t + 1)
  }

  // ---------------------------------------------------------------- 입력·실행 취소

  const onInput = () => {
    const ta = taRef.current!
    const next = ta.value
    const d = diffText(text.current, next, ta.selectionEnd)
    text.current = next
    if (d) history.record(d.start, d.removed, d.inserted)
    onTextChanged()
  }

  /** 프로그램으로 바꾸기: 바뀐 부분만 교체해 스크롤과 커서를 지킨다 */
  const applyText = (next: string, selStart: number, selEnd: number, focus = true) => {
    const ta = taRef.current
    if (!ta) return
    const d = diffText(text.current, next)
    if (d) {
      ta.setRangeText(d.inserted, d.start, d.start + d.removed.length, 'preserve')
      history.seal()
      history.record(d.start, d.removed, d.inserted)
      history.seal()
      text.current = ta.value
      onTextChanged()
    }
    ta.setSelectionRange(selStart, selEnd)
    if (focus) ta.focus({ preventScroll: true })
  }

  const runOp = (op: (s: EditState) => EditState) => {
    const ta = taRef.current
    if (!ta || preview) return
    const r = op({ text: text.current, start: ta.selectionStart, end: ta.selectionEnd })
    applyText(r.text, r.start, r.end)
  }

  const applyChange = (c: ReturnType<EditHistory['undo']>) => {
    const ta = taRef.current
    if (!c || !ta) return
    ta.setRangeText(c.newText, c.start, c.start + c.oldLength, 'preserve')
    ta.setSelectionRange(c.cursor, c.cursor)
    text.current = ta.value
    onTextChanged()
    if (document.activeElement !== ta) scrollTextareaTo(ta, c.cursor)
  }
  const undo = () => applyChange(history.undo())
  const redo = () => applyChange(history.redo())

  const onBeforeInput = (e: React.FormEvent<HTMLTextAreaElement>) => {
    const type = (e.nativeEvent as InputEvent).inputType
    if (type === 'historyUndo') {
      e.preventDefault()
      undo()
    } else if (type === 'historyRedo') {
      e.preventDefault()
      redo()
    }
  }

  const onKeyDown = (e: React.KeyboardEvent) => {
    const mod = e.ctrlKey || e.metaKey
    if (!mod) return
    const k = e.key.toLowerCase()
    if (k === 'z' && !e.shiftKey) {
      e.preventDefault()
      undo()
    } else if ((k === 'z' && e.shiftKey) || k === 'y') {
      e.preventDefault()
      redo()
    } else if (k === 's') {
      e.preventDefault()
      void save()
    } else if (k === 'f') {
      e.preventDefault()
      setFindOpen(true)
    } else if (k === 'b') {
      e.preventDefault()
      runOp((s) => wrap(s, '**', '**', '굵은 글씨'))
    } else if (k === 'i') {
      e.preventDefault()
      runOp((s) => wrap(s, '*', '*', '기울임'))
    }
  }

  // ---------------------------------------------------------------- 찾기

  const matches = useMemo(() => (findOpen && query ? findAll(text.current, query) : []), [findOpen, query, findTick])
  const current = matches.length ? Math.min(matchIndex, matches.length - 1) : -1

  useEffect(() => {
    const ta = taRef.current
    if (!ta || current < 0) return
    const start = matches[current]
    ta.setSelectionRange(start, start + query.length)
    scrollTextareaTo(ta, start)
    syncBackdrop()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [navTick])

  const moveMatch = (delta: number) => {
    if (!matches.length) return
    setMatchIndex((current + delta + matches.length) % matches.length)
    setNavTick((t) => t + 1)
  }

  const syncBackdrop = () => {
    const ta = taRef.current
    const bd = backdropRef.current
    if (ta && bd) bd.scrollTop = ta.scrollTop
  }

  /** 맨 위로·맨 아래로: 작성 모드에서는 커서도 함께 옮긴다 (이어 쓰기 편하도록) */
  const jumpToEdge = (edge: 'top' | 'bottom') => {
    if (preview) {
      const el = previewRef.current
      el?.scrollTo({ top: edge === 'top' ? 0 : el.scrollHeight, behavior: scrollBehavior() })
      return
    }
    const ta = taRef.current
    if (!ta) return
    const pos = edge === 'top' ? 0 : ta.value.length
    ta.setSelectionRange(pos, pos)
    ta.scrollTop = edge === 'top' ? 0 : ta.scrollHeight
    syncBackdrop()
  }

  const backdrop = useMemo(() => {
    if (!findOpen || !matches.length) return null
    const t = text.current
    const parts: React.ReactNode[] = []
    let last = 0
    matches.forEach((m, i) => {
      parts.push(t.slice(last, m))
      parts.push(
        <mark key={i} className={i === current ? 'current' : undefined}>
          {t.slice(m, m + query.length)}
        </mark>,
      )
      last = m + query.length
    })
    parts.push(t.slice(last) + '\n')
    return parts
  }, [findOpen, matches, current, query])

  // ---------------------------------------------------------------- 메뉴 동작

  const done = async () => {
    await save()
    goBack(opened.current ? `/book/${opened.current.bookId}` : '/')
  }

  const rename = async () => {
    const next = await prompt({ title: '챕터 이름 변경', label: '챕터 제목', value: title, confirmText: '변경', maxLength: 120 })
    if (!next) return
    await renameChapter(chapterId, next)
    setTitle(next)
  }

  const showStats = () => {
    const s = countText(text.current)
    setStats(s)
    void alert(
      '글자 수',
      <div style={{ whiteSpace: 'normal' }}>
        <StatLine label="본문 (공백 포함)" value={Formatters.chars(s.characters)} />
        <StatLine label="본문 (공백 제외)" value={Formatters.chars(s.charactersNoSpaces)} />
        <StatLine label="단어" value={`${Formatters.count(s.words)}개`} />
        <StatLine label="문단" value={`${Formatters.count(s.paragraphs)}개`} />
        <StatLine label="Markdown 원본 길이" value={Formatters.chars(s.markdownLength)} />
        <div className="small" style={{ marginTop: 12 }}>
          본문 글자 수에는 #, ** 같은 Markdown 기호와 링크 주소·이미지 경로가 포함되지 않아요.
        </div>
      </div>,
    )
  }

  const restoreVersion = async (v: ChapterVersion) => {
    setVersionsOpen(false)
    if (v.markdownContent === text.current) {
      showSnackbar('지금 내용과 같은 버전이에요')
      return
    }
    try {
      const now = text.current
      await addVersion(chapterId, title, now, countText(now).characters, Date.now(), 'BEFORE_RESTORE')
      setPreview(false)
      applyText(v.markdownContent, 0, 0, false)
      taRef.current!.scrollTop = 0
      await save()
      showSnackbar(`${Formatters.dateTime(v.savedAt)} 버전으로 되돌렸어요`, { action: '실행 취소', onAction: undo })
    } catch {
      showSnackbar('되돌리지 못했어요. 다시 시도해 주세요.')
    }
  }

  const menu = (e: React.MouseEvent<HTMLButtonElement>) =>
    openMenu(e.currentTarget, [
      { label: '찾기', icon: 'Search', onSelect: () => setFindOpen(true) },
      {
        label: '읽기 모드로 보기',
        icon: 'MenuBook',
        onSelect: async () => {
          await save()
          navigate(`/read/${chapterId}`)
        },
      },
      { label: '이전 버전', icon: 'History', onSelect: () => setVersionsOpen(true) },
      'divider',
      { label: '맨 위로', icon: 'VerticalAlignTop', onSelect: () => jumpToEdge('top') },
      { label: '맨 아래로', icon: 'VerticalAlignBottom', onSelect: () => jumpToEdge('bottom') },
      'divider',
      { label: '챕터 이름 변경', icon: 'Title', onSelect: () => void rename() },
      { label: '글자 수 정보', icon: 'BarChart', onSelect: showStats },
      { label: '지금 저장', icon: 'Check', onSelect: () => void save() },
      { label: '도구 막대 설정', icon: 'Settings', onSelect: () => setToolbarSettingsOpen(true) },
    ])

  const pickImage = async (file: File | undefined) => {
    if (!file || !opened.current) return
    const ta = taRef.current!
    const sel = { start: ta.selectionStart, end: ta.selectionEnd }
    setImporting(true)
    try {
      const path = await importImageFile(file)
      await registerImage(opened.current.bookId, chapterId, path)
      ta.setSelectionRange(sel.start, sel.end)
      runOp((s) => insertBlock(s, imageMarkdown(path)))
    } catch (e) {
      showSnackbar(`이미지를 가져오지 못했어요: ${(e as Error).message ?? ''}`)
    } finally {
      setImporting(false)
    }
  }

  const togglePreview = () => {
    if (!preview) {
      setPreviewText(text.current)
      taRef.current?.blur()
    }
    setPreview(!preview)
  }

  if (!loaded || loaded === 'missing') return <div className="editor-root" ref={rootRef} />

  const saveText =
    saveState.kind === 'saved'
      ? saveState.at
        ? `저장됨 ${Formatters.time(saveState.at)}`
        : '저장됨'
      : saveState.kind === 'dirty'
        ? '수정됨'
        : saveState.kind === 'saving'
          ? '저장 중…'
          : `저장 실패: ${saveState.reason}`

  const editorStyle: React.CSSProperties = {
    fontFamily: fontFamily(settings.editorFont),
    fontSize: settings.editorFontSize,
    lineHeight: settings.editorLineSpacing,
  }

  const formatRuns: Record<string, () => void> = {
    heading: () => runOp(cycleHeading),
    bold: () => runOp((s) => wrap(s, '**', '**', '굵은 글씨')),
    italic: () => runOp((s) => wrap(s, '*', '*', '기울임')),
    strike: () => runOp((s) => wrap(s, '~~', '~~', '취소선')),
    quote: () => runOp((s) => toggleLinePrefix(s, 'QUOTE')),
    bullet: () => runOp((s) => toggleLinePrefix(s, 'BULLET')),
    numbered: () => runOp((s) => toggleLinePrefix(s, 'NUMBERED')),
    code: () => runOp(insertCode),
    link: () => runOp(insertLink),
    image: () => fileRef.current?.click(),
    rule: () => runOp((s) => insertBlock(s, '---')),
  }
  // 설정에서 숨긴 버튼은 빼고 보여 준다
  const hidden = new Set(settings.editorToolbarHidden)
  const formatTools = FORMAT_TOOLS.filter((t) => !hidden.has(t.id))
  const symbolTools = SYMBOL_TOOLS.filter((t) => !hidden.has(t.id))
  const moveTools = MOVE_TOOLS.filter((t) => !hidden.has(t.id))
  const showSymbols = symbolTools.length > 0 && (symbols || formatTools.length === 0)
  const hasToolbar = formatTools.length > 0 || symbolTools.length > 0 || moveTools.length > 0

  // 도구 막대를 눌러도 글 입력 칸의 포커스(키보드)가 유지되도록
  const keepFocus = (e: React.PointerEvent | React.MouseEvent) => e.preventDefault()

  return (
    <div className="editor-root" ref={rootRef}>
      <header className="topbar" style={{ minHeight: 56 }}>
        <IconButton icon="Check" label="저장하고 나가기" onClick={() => void done()} />
        <button type="button" className="editor-title" onClick={() => void rename()}>
          <div className="t1 ellipsis">{title}</div>
          <div className="t2 ellipsis">{bookTitle}</div>
        </button>
        <IconButton icon="Undo" label="실행 취소" disabled={!history.canUndo || preview} onClick={undo} />
        <IconButton icon="Redo" label="다시 실행" disabled={!history.canRedo || preview} onClick={redo} />
        <IconButton icon={preview ? 'EditNote' : 'Visibility'} label={preview ? '작성 모드' : '보기 모드'} onClick={togglePreview} />
        <IconButton icon="MoreVert" label="메뉴" onClick={menu} />
      </header>
      {findOpen && !preview && (
        <div className="find-bar">
          <input
            autoFocus
            value={query}
            placeholder="본문에서 찾기"
            enterKeyHint="search"
            onChange={(e) => {
              setQuery(e.target.value)
              setMatchIndex(0)
              setNavTick((t) => t + 1)
            }}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                e.preventDefault()
                moveMatch(e.shiftKey ? -1 : 1)
              } else if (e.key === 'Escape') setFindOpen(false)
            }}
          />
          <span className="small muted" style={{ minWidth: 44, textAlign: 'center' }}>
            {query ? `${current + 1}/${matches.length}` : ''}
          </span>
          <IconButton icon="KeyboardArrowUp" label="이전" small disabled={!matches.length} onClick={() => moveMatch(-1)} />
          <IconButton icon="KeyboardArrowDown" label="다음" small disabled={!matches.length} onClick={() => moveMatch(1)} />
          <IconButton icon="Close" label="찾기 닫기" small onClick={() => setFindOpen(false)} />
        </div>
      )}
      <div className="editor-area">
        {backdrop && !preview && (
          <div ref={backdropRef} className="editor-backdrop" style={editorStyle} aria-hidden="true">
            {backdrop}
          </div>
        )}
        <textarea
          ref={taRef}
          className="editor-textarea"
          style={{ ...editorStyle, display: preview ? 'none' : undefined }}
          placeholder={'여기에 글을 쓰세요.\n\n# 제목, **굵게**, *기울임*, > 인용 같은 Markdown 을 쓸 수 있어요.'}
          spellCheck={false}
          autoCapitalize="sentences"
          autoCorrect="off"
          onInput={onInput}
          onBeforeInput={onBeforeInput}
          onKeyDown={onKeyDown}
          onScroll={syncBackdrop}
          aria-label="본문"
        />
        {preview && (
          <div ref={previewRef} className="scroll" style={{ position: 'absolute', inset: 0 }}>
            <div className="content-width" style={{ padding: '16px 20px 48px', ...editorStyle }}>
              {previewText.trim() ? <MarkdownView markdown={previewText} /> : <div className="muted">아직 내용이 없어요.</div>}
            </div>
          </div>
        )}
      </div>
      <div className="editor-bottom">
        {!preview && hasToolbar && (
          <div className="toolbar" onPointerDown={keepFocus} onMouseDown={keepFocus}>
            {formatTools.length > 0 && symbolTools.length > 0 && (
              <button type="button" className="toolbar-mode" onClick={() => setSymbols(!symbols)}>
                {symbols ? '기호' : '서식'}
              </button>
            )}
            <div className="toolbar-items">
              {showSymbols
                ? symbolTools.map((s) => (
                    <button key={s.id} type="button" onClick={() => runOp((st) => (s.close ? wrap(st, s.open, s.close, '') : insert(st, s.open)))}>
                      {s.label}
                    </button>
                  ))
                : formatTools.map((t) => (
                    <button key={t.id} type="button" aria-label={t.label} title={t.label} onClick={formatRuns[t.id]}>
                      <Icon name={t.icon!} size={22} />
                    </button>
                  ))}
            </div>
            {moveTools.length > 0 && (
              <div className="toolbar-fixed">
                {moveTools.map((t) => (
                  <button key={t.id} type="button" aria-label={t.label} title={t.label} onClick={() => jumpToEdge(t.id === 'top' ? 'top' : 'bottom')}>
                    <Icon name={t.icon!} size={22} />
                  </button>
                ))}
              </div>
            )}
          </div>
        )}
        <button type="button" className="status-line" style={{ width: '100%' }} onClick={showStats}>
          <span>
            {Formatters.chars(stats.characters)}
            {importing && ' · 이미지 가져오는 중…'}
          </span>
          <span style={saveState.kind === 'failed' ? { color: 'var(--error)' } : undefined}>{saveText}</span>
        </button>
      </div>
      <input
        ref={fileRef}
        type="file"
        accept="image/*"
        hidden
        onChange={(e) => {
          void pickImage(e.target.files?.[0])
          e.target.value = ''
        }}
      />
      {toolbarSettingsOpen && <ToolbarSettingsSheet onClose={() => setToolbarSettingsOpen(false)} />}
      {versionsOpen && <VersionsSheet chapterId={chapterId} onClose={() => setVersionsOpen(false)} onRestore={restoreVersion} />}
    </div>
  )
}

function StatLine({ label, value }: { label: string; value: string }) {
  return (
    <div style={{ display: 'flex', justifyContent: 'space-between', padding: '4px 0', color: 'var(--on-bg)' }}>
      <span className="muted">{label}</span>
      <span>{value}</span>
    </div>
  )
}

function VersionsSheet({ chapterId, onClose, onRestore }: { chapterId: string; onClose: () => void; onRestore: (v: ChapterVersion) => void }) {
  const versions = useLiveQuery(() => versionList(chapterId), [chapterId])
  const [picked, setPicked] = useState<ChapterVersionMeta | null>(null)
  if (picked) return <VersionPreviewSheet meta={picked} onClose={() => setPicked(null)} onRestore={onRestore} />
  return (
    <Sheet onClose={onClose} label="이전 버전">
      <div style={{ fontSize: 18, fontWeight: 600, marginBottom: 4 }}>이전 버전</div>
      <div className="small muted" style={{ marginBottom: 8 }}>
        편집 화면에 들어올 때마다 편집하기 전 내용이 하나씩 남아요. 최근 5개까지 보관해요.
      </div>
      {versions?.length === 0 && <div className="muted" style={{ padding: '16px 0' }}>아직 기록이 없어요</div>}
      {versions?.map((v) => (
        <button key={v.id} type="button" className="row" style={{ padding: '10px 0' }} onClick={() => setPicked(v)}>
          <Icon name="History" size={22} className="faint" />
          <div className="row-main">
            <div className="row-title">{Formatters.dateTime(v.savedAt)} 버전</div>
            <div className="row-sub">
              {Formatters.chars(v.wordCount)} · {VERSION_REASON_LABEL[v.reason]}
            </div>
          </div>
          <Icon name="KeyboardArrowRight" size={22} className="faint" />
        </button>
      ))}
    </Sheet>
  )
}
