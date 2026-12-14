import { useLiveQuery } from 'dexie-react-hooks'
import { useMemo } from 'react'
import { Formatters } from '../lib/format'
import { bookSummaries, recentChapter, reorderBooks, restoreBook, trashBook, TRASH_RETENTION_DAYS } from '../lib/repo'
import { SORT_LABEL, type LibrarySort } from '../lib/settings'
import type { BookSummary } from '../lib/types'
import { navigate } from '../router'
import { setSettings, useSettings } from '../state'
import { Empty, ScrollArea, useLongPress } from '../ui/controls'
import { Cover } from '../ui/Cover'
import { Icon, IconButton } from '../ui/Icon'
import { confirm, openMenu, showSnackbar, type MenuEntry } from '../ui/overlay'
import { SortableList } from '../ui/SortableList'

function sortBooks(list: BookSummary[], sort: LibrarySort): BookSummary[] {
  const copy = [...list]
  switch (sort) {
    case 'UPDATED':
      return copy.sort((a, b) => b.book.updatedAt - a.book.updatedAt)
    case 'CREATED':
      return copy.sort((a, b) => b.book.createdAt - a.book.createdAt)
    case 'TITLE':
      return copy.sort((a, b) => a.book.title.localeCompare(b.book.title, 'ko'))
    case 'MANUAL':
      return copy.sort((a, b) => a.book.sortOrder - b.book.sortOrder || b.book.createdAt - a.book.createdAt)
  }
}

export async function moveBookToTrash(summary: BookSummary): Promise<boolean> {
  const ok = await confirm({
    title: '작품 삭제',
    message: `'${summary.book.title}'과(와) 챕터 ${summary.chapterCount}개를 휴지통으로 옮겨요. ${TRASH_RETENTION_DAYS}일 동안 서랍 메뉴의 휴지통에서 되살릴 수 있어요.`,
    confirmText: '휴지통으로',
    danger: true,
  })
  if (!ok) return false
  await trashBook(summary.book.id)
  showSnackbar('휴지통으로 옮겼어요', { action: '되돌리기', onAction: () => void restoreBook(summary.book.id) })
  return true
}

function bookMenu(summary: BookSummary): MenuEntry[] {
  return [
    { label: '작품 정보 수정', icon: 'Edit', onSelect: () => navigate(`/book/${summary.book.id}/edit`) },
    { label: '삭제', icon: 'Delete', danger: true, onSelect: () => void moveBookToTrash(summary) },
  ]
}

export function LibraryTab({ onOpenDrawer }: { onOpenDrawer: () => void }) {
  const settings = useSettings()
  const summaries = useLiveQuery(bookSummaries, [])
  const recent = useLiveQuery(() => recentChapter(settings.lastEditedChapterId), [settings.lastEditedChapterId])
  const books = useMemo(() => sortBooks(summaries ?? [], settings.librarySort), [summaries, settings.librarySort])
  const grid = settings.libraryLayout === 'GRID'
  const manual = settings.librarySort === 'MANUAL'

  const sortMenu = (e: React.MouseEvent<HTMLButtonElement>) =>
    openMenu(e.currentTarget, [
      { section: '정렬' },
      ...(Object.keys(SORT_LABEL) as LibrarySort[]).map((s) => ({
        label: SORT_LABEL[s],
        checked: s === settings.librarySort,
        onSelect: () => void setSettings({ librarySort: s }),
      })),
      'divider',
      { label: '도움말', onSelect: () => navigate('/help') },
    ])

  const helpTip = !settings.helpSeen && (
    <div className="help-tip">
      <span style={{ flex: 1, lineHeight: 1.45 }}>처음이신가요? 작품 → 챕터 → 글쓰기 순서와 Markdown 사용법을 도움말에서 확인하세요.</span>
      <button type="button" className="text-btn" onClick={() => navigate('/help')}>
        도움말
      </button>
      <IconButton icon="Close" label="닫기" small size={20} onClick={() => void setSettings({ helpSeen: true })} />
    </div>
  )

  return (
    <>
      <header className="topbar" style={{ gap: 4 }}>
        <IconButton icon="Menu" label="서랍 메뉴 (기록·휴지통·백업)" onClick={onOpenDrawer} />
        <button type="button" className="search-pill" onClick={() => navigate('/search')}>
          <Icon name="Search" size={20} />
          작품·본문 검색
        </button>
        <IconButton
          icon={grid ? 'ViewList' : 'GridView'}
          label={grid ? '목록으로 보기' : '표지로 보기'}
          onClick={() => void setSettings({ libraryLayout: grid ? 'LIST' : 'GRID' })}
        />
        <IconButton icon="MoreVert" label="메뉴" onClick={sortMenu} />
      </header>
      {recent && (
        <button type="button" className="recent-row" onClick={() => navigate(`/write/${recent.chapterId}`)} aria-label="이어 쓰기">
          <span className="label" style={{ flex: 'none' }}>
            최근 편집:
          </span>
          <span className="ellipsis" style={{ flex: 1, fontSize: 14 }}>
            {recent.chapterTitle} · {recent.bookTitle}
          </span>
          <Icon name="KeyboardArrowRight" size={22} />
        </button>
      )}
      {summaries && books.length === 0 ? (
        <>
          {helpTip}
          <Empty icon={<Icon name="MenuBook" size={56} />} title="아직 작품이 없어요">
            오른쪽 아래 + 버튼으로 첫 작품을 만들어 보세요.
          </Empty>
        </>
      ) : (
        <ScrollArea id="library">
          {helpTip}
          {grid ? (
            <>
              {manual && books.length > 1 && <div className="info-box">목록 보기(☰)에서 손잡이를 끌어 작품 순서를 바꿀 수 있어요.</div>}
              <div className="book-grid">
                {books.map((s) => (
                  <GridCard key={s.book.id} summary={s} />
                ))}
              </div>
            </>
          ) : (
            <div style={{ paddingBottom: 120 }}>
              {manual && books.length > 1 && <div className="info-box">오른쪽 손잡이를 끌어서 작품 순서를 바꿀 수 있어요.</div>}
              {manual ? (
                <SortableList
                  items={books}
                  getId={(s) => s.book.id}
                  onReorder={(ids) => void reorderBooks(ids)}
                  renderItem={(s, handle, dragging) => <ListRow summary={s} handle={handle} dragging={dragging} />}
                />
              ) : (
                books.map((s) => <ListRow key={s.book.id} summary={s} />)
              )}
            </div>
          )}
        </ScrollArea>
      )}
      <button type="button" className="fab" onClick={() => navigate('/book/new')} aria-label="새 작품 만들기">
        <Icon name="Add" />
        새 작품
      </button>
    </>
  )
}

function GridCard({ summary }: { summary: BookSummary }) {
  const press = useLongPress(
    (pos) => openMenu(pos, bookMenu(summary)),
    () => navigate(`/book/${summary.book.id}`),
  )
  return (
    <button type="button" className="book-card" {...press}>
      <Cover path={summary.book.coverImagePath} title={summary.book.title} />
      <div className="book-title ellipsis">{summary.book.title}</div>
      <div className="book-sub">
        챕터 {summary.chapterCount} · {Formatters.chars(summary.totalWordCount)}
      </div>
    </button>
  )
}

function ListRow({ summary, handle, dragging }: { summary: BookSummary; handle?: Record<string, unknown>; dragging?: boolean }) {
  const press = useLongPress(
    (pos) => openMenu(pos, bookMenu(summary)),
    () => navigate(`/book/${summary.book.id}`),
  )
  return (
    <div className={`chapter-row${dragging ? ' dragging' : ''}`} style={{ paddingLeft: 16 }}>
      <button type="button" className="row clickable" style={{ padding: '8px 4px', flex: 1, minWidth: 0, userSelect: 'none' }} {...press}>
        <Cover path={summary.book.coverImagePath} title="" className="list-cover" />
        <div className="row-main">
          <div className="row-title ellipsis" style={{ fontWeight: 600 }}>
            {summary.book.title}
          </div>
          <div className="row-sub">
            챕터 {summary.chapterCount} · {Formatters.chars(summary.totalWordCount)} · {Formatters.relative(summary.book.updatedAt)} 수정
          </div>
        </div>
      </button>
      {handle ? (
        <button type="button" className="icon-btn drag-handle" aria-label="끌어서 순서 바꾸기" {...handle}>
          <Icon name="DragHandle" />
        </button>
      ) : (
        <IconButton icon="MoreVert" label="메뉴" onClick={(e) => openMenu(e.currentTarget, bookMenu(summary))} />
      )}
    </div>
  )
}
