import { useEffect, useRef, useState } from 'react'
import { Formatters } from '../lib/format'
import { search } from '../lib/repo'
import type { BookSummary, SearchHit } from '../lib/types'
import { goBack, navigate, replace, useRoute } from '../router'
import { Empty, ScrollArea, SectionHeader } from '../ui/controls'
import { Cover } from '../ui/Cover'
import { Icon, IconButton } from '../ui/Icon'

export function SearchScreen() {
  const route = useRoute()
  const [query, setQuery] = useState(() => route.query.get('q') ?? '')
  const [result, setResult] = useState<{ q: string; books: BookSummary[]; chapters: SearchHit[] } | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (!route.query.get('q')) inputRef.current?.focus()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    const q = query.trim()
    // 주소에도 남겨 뒤로 왔을 때 검색어가 유지되도록
    replace(q ? `/search?q=${encodeURIComponent(q)}` : '/search')
    if (!q) {
      setResult(null)
      return
    }
    let alive = true
    const t = window.setTimeout(async () => {
      const r = await search(q)
      if (alive) setResult({ q, ...r })
    }, 220)
    return () => {
      alive = false
      window.clearTimeout(t)
    }
  }, [query])

  const q = result?.q ?? ''
  return (
    <div className="screen">
      <header className="topbar">
        <IconButton icon="ArrowBack" label="뒤로" onClick={() => goBack('/')} />
        <input
          ref={inputRef}
          className="input"
          style={{ flex: 1, height: 42, border: 0, background: 'var(--container-highest)' }}
          value={query}
          placeholder="작품·태그·본문 검색"
          enterKeyHint="search"
          type="search"
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && (e.target as HTMLInputElement).blur()}
        />
        {query && <IconButton icon="Close" label="지우기" onClick={() => setQuery('')} />}
      </header>
      {!query.trim() ? (
        <Empty icon={<Icon name="Search" size={56} />} title="무엇을 찾을까요?">
          작품 제목·장르·태그(#태그)와 챕터 제목·본문을 한 번에 찾아요.
        </Empty>
      ) : result && result.books.length + result.chapters.length === 0 ? (
        <Empty title="찾는 내용이 없어요">'{q}'와(과) 맞는 작품이나 본문이 없어요.</Empty>
      ) : (
        <ScrollArea>
          <div className="content-width" style={{ paddingBottom: 40 }}>
            {!!result?.books.length && <SectionHeader>작품 {result.books.length}</SectionHeader>}
            {result?.books.map((s) => (
              <button key={s.book.id} type="button" className="row" onClick={() => navigate(`/book/${s.book.id}`)}>
                <Cover path={s.book.coverImagePath} title="" className="list-cover" />
                <div className="row-main">
                  <div className="row-title ellipsis">
                    <Highlight text={s.book.title} q={q} />
                  </div>
                  <div className="row-sub ellipsis">
                    {[s.book.genre, ...s.book.tags.map((t) => `#${t.name}`)].filter(Boolean).join(' ') || `챕터 ${s.chapterCount} · ${Formatters.chars(s.totalWordCount)}`}
                  </div>
                </div>
              </button>
            ))}
            {!!result?.chapters.length && (
              <SectionHeader>
                본문 {result.chapters.length}
                {result.chapters.length >= 100 ? '+' : ''}
              </SectionHeader>
            )}
            {result?.chapters.map((h) => (
              <button
                key={h.chapterId}
                type="button"
                className="row"
                style={{ alignItems: 'flex-start' }}
                onClick={() => navigate(h.kind === 'content' ? `/write/${h.chapterId}?at=${h.offset}&q=${encodeURIComponent(q)}` : `/write/${h.chapterId}`)}
              >
                <div className="row-main">
                  <div className="row-title ellipsis" style={{ fontWeight: 600 }}>
                    <Highlight text={h.chapterTitle ?? ''} q={q} />
                    <span className="muted" style={{ fontWeight: 400, fontSize: 13 }}>
                      {' · '}
                      {h.bookTitle}
                    </span>
                  </div>
                  {h.snippet && (
                    <div className="row-sub clamp-2" style={{ lineHeight: 1.5, marginTop: 4 }}>
                      <Highlight text={h.snippet} q={q} />
                    </div>
                  )}
                </div>
              </button>
            ))}
          </div>
        </ScrollArea>
      )}
    </div>
  )
}

function Highlight({ text, q }: { text: string; q: string }) {
  const needle = q.replace(/^#/, '')
  if (!needle) return <>{text}</>
  const ignoreCase = /[a-zA-Z]/.test(needle)
  const hay = ignoreCase ? text.toLowerCase() : text
  const n = ignoreCase ? needle.toLowerCase() : needle
  const out: React.ReactNode[] = []
  let last = 0
  let i = hay.indexOf(n)
  while (i >= 0) {
    out.push(text.slice(last, i))
    out.push(
      <b key={i} style={{ color: 'var(--primary)' }}>
        {text.slice(i, i + n.length)}
      </b>,
    )
    last = i + n.length
    i = hay.indexOf(n, last)
  }
  out.push(text.slice(last))
  return <>{out}</>
}
