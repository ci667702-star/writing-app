import { useLiveQuery } from 'dexie-react-hooks'
import { useEffect, useState } from 'react'
import { Formatters } from '../lib/format'
import {
  chapterMetas,
  createChapter,
  getBook,
  renameChapter,
  reorderChapters,
  restoreChapter,
  trashChapter,
  TRASH_RETENTION_DAYS,
} from '../lib/repo'
import type { ChapterMeta } from '../lib/types'
import { goBack, navigate, replace } from '../router'
import { Empty, ScrollArea, TopBar, useLongPress } from '../ui/controls'
import { Cover } from '../ui/Cover'
import { Icon, IconButton } from '../ui/Icon'
import { confirm, openMenu, prompt, showSnackbar, type MenuEntry } from '../ui/overlay'
import { SortableList, type HandleProps } from '../ui/SortableList'
import { moveBookToTrash } from './Library'

export function BookDetailScreen({ bookId }: { bookId: string }) {
  const book = useLiveQuery(() => getBook(bookId), [bookId])
  const chapters = useLiveQuery(() => chapterMetas(bookId), [bookId])
  const [ready, setReady] = useState(false)
  useEffect(() => {
    if (book !== undefined) setReady(true)
  }, [book])
  // 작품이 없거나 휴지통으로 가면 서재로
  useEffect(() => {
    if (ready && (!book || book.deletedAt != null)) goBack('/')
  }, [ready, book])
  if (!book || !chapters) return <div className="screen"><TopBar back="/" /></div>

  const total = chapters.reduce((n, c) => n + c.wordCount, 0)

  const newChapter = async () => {
    const title = await prompt({ title: '새 챕터', label: '챕터 제목', placeholder: `챕터 ${chapters.length + 1}`, confirmText: '만들고 쓰기', allowEmpty: true, maxLength: 120 })
    if (title == null) return
    const id = await createChapter(bookId, title)
    navigate(`/write/${id}`)
  }

  const rename = async (c: ChapterMeta) => {
    const title = await prompt({ title: '챕터 이름 변경', label: '챕터 제목', value: c.title, confirmText: '변경', maxLength: 120 })
    if (title) await renameChapter(c.id, title)
  }

  const remove = async (c: ChapterMeta) => {
    const ok = await confirm({
      title: '챕터 삭제',
      message: `'${c.title}' (${Formatters.chars(c.wordCount)})을(를) 휴지통으로 옮겨요. ${TRASH_RETENTION_DAYS}일 동안 서재 서랍 메뉴의 휴지통에서 되살릴 수 있어요.`,
      confirmText: '휴지통으로',
      danger: true,
    })
    if (!ok) return
    await trashChapter(c.id)
    showSnackbar('휴지통으로 옮겼어요', { action: '되돌리기', onAction: () => void restoreChapter(c.id) })
  }

  const move = (c: ChapterMeta, delta: number) => {
    const ids = chapters.map((x) => x.id)
    const i = ids.indexOf(c.id)
    const j = i + delta
    if (j < 0 || j >= ids.length) return
    ;[ids[i], ids[j]] = [ids[j], ids[i]]
    void reorderChapters(bookId, ids)
  }

  const chapterMenu = (c: ChapterMeta, index: number): MenuEntry[] => [
    { label: '읽기 모드로 보기', icon: 'MenuBook', onSelect: () => navigate(`/read/${c.id}`) },
    { label: '이름 변경', icon: 'Edit', onSelect: () => void rename(c) },
    { label: '이전 버전', icon: 'History', onSelect: () => navigate(`/history?chapter=${c.id}`) },
    { label: '위로 이동', icon: 'KeyboardArrowUp', disabled: index === 0, onSelect: () => move(c, -1) },
    { label: '아래로 이동', icon: 'KeyboardArrowDown', disabled: index === chapters.length - 1, onSelect: () => move(c, 1) },
    { label: '삭제', icon: 'Delete', danger: true, onSelect: () => void remove(c) },
  ]

  const bookMenu = (e: React.MouseEvent<HTMLButtonElement>) =>
    openMenu(e.currentTarget, [
      { label: '이미지 관리', icon: 'PhotoLibrary', onSelect: () => navigate(`/book/${bookId}/images`) },
      { label: 'PDF로 출판', icon: 'PictureAsPdf', disabled: chapters.length === 0, onSelect: () => navigate(`/book/${bookId}/pdf`) },
      'divider',
      {
        label: '작품 삭제',
        icon: 'Delete',
        danger: true,
        onSelect: async () => {
          if (await moveBookToTrash({ book, chapterCount: chapters.length, totalWordCount: total })) replace('/')
        },
      },
    ])

  return (
    <div className="screen">
      <TopBar
        back="/"
        title=""
        actions={
          <>
            <IconButton icon="Edit" label="작품 정보 수정" onClick={() => navigate(`/book/${bookId}/edit`)} />
            <IconButton icon="MoreVert" label="메뉴" onClick={bookMenu} />
          </>
        }
      />
      <ScrollArea id={`book-${bookId}`}>
        <div className="content-width" style={{ paddingBottom: 120 }}>
          <div className="book-head">
            <Cover path={book.coverImagePath} title={book.title} />
            <div style={{ minWidth: 0, flex: 1, paddingTop: 4 }}>
              <div className="book-head-title">{book.title}</div>
              {book.genre && <div className="muted small" style={{ marginTop: 6 }}>{book.genre}</div>}
              <div className="muted small" style={{ marginTop: 6 }}>
                챕터 {chapters.length} · {Formatters.chars(total)}
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', gap: 8, padding: '16px 20px 0' }}>
            <button type="button" className="btn" style={{ flex: 1 }} disabled={!chapters.length} onClick={() => chapters[0] && navigate(`/read/${chapters[0].id}`)}>
              <Icon name="MenuBook" size={18} />
              처음부터 읽기
            </button>
            <button type="button" className="btn outline" style={{ flex: 1 }} disabled={!chapters.length} onClick={() => navigate(`/book/${bookId}/pdf`)}>
              <Icon name="PictureAsPdf" size={18} />
              PDF 출판
            </button>
          </div>
          {book.description && <Expandable text={book.description} lines={4} />}
          <div className="card" style={{ margin: '16px 20px 0', display: 'grid', gap: 8, fontSize: 14 }}>
            <Meta label="장르">{book.genre || '—'}</Meta>
            <Meta label="태그">
              {book.tags.length ? (
                <span style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                  {book.tags.map((t) => (
                    <button key={t.id} type="button" className="chip" style={{ padding: '2px 6px', background: 'var(--container-highest)' }} onClick={() => navigate(`/search?q=${encodeURIComponent('#' + t.name)}`)}>
                      #{t.name}
                    </button>
                  ))}
                </span>
              ) : (
                '—'
              )}
            </Meta>
            <Meta label="글자 수">{Formatters.chars(total)}</Meta>
            <Meta label="챕터">{chapters.length}개</Meta>
            <Meta label="만든 날">{Formatters.date(book.createdAt)}</Meta>
            <Meta label="수정한 날">{Formatters.dateTime(book.updatedAt)}</Meta>
          </div>
          {book.authorNote && (
            <div style={{ marginTop: 16 }}>
              <div className="section-header" style={{ paddingTop: 0 }}>
                작가의 말
              </div>
              <Expandable text={book.authorNote} lines={3} noMargin />
            </div>
          )}
          <div style={{ display: 'flex', alignItems: 'center', padding: '20px 12px 4px 20px' }}>
            <span style={{ flex: 1, fontWeight: 600 }}>챕터 {chapters.length}</span>
            <button type="button" className="text-btn" onClick={newChapter}>
              + 추가
            </button>
          </div>
          {chapters.length === 0 ? (
            <Empty title="아직 챕터가 없어요">
              <button type="button" className="btn" style={{ marginTop: 8 }} onClick={newChapter}>
                첫 챕터 쓰기
              </button>
            </Empty>
          ) : (
            <SortableList
              items={chapters}
              getId={(c) => c.id}
              onReorder={(ids) => void reorderChapters(bookId, ids)}
              renderItem={(c, handle, dragging) => (
                <ChapterRow chapter={c} index={chapters.indexOf(c)} handle={handle} dragging={dragging} menu={chapterMenu(c, chapters.indexOf(c))} />
              )}
            />
          )}
        </div>
      </ScrollArea>
      <button type="button" className="fab round" aria-label="새 챕터" onClick={newChapter}>
        <Icon name="Add" size={28} />
      </button>
    </div>
  )
}

function ChapterRow({ chapter, index, handle, dragging, menu }: { chapter: ChapterMeta; index: number; handle: HandleProps; dragging: boolean; menu: MenuEntry[] }) {
  const press = useLongPress((pos) => openMenu(pos, menu), () => navigate(`/write/${chapter.id}`))
  return (
    <div className={`chapter-row${dragging ? ' dragging' : ''}`}>
      <button type="button" className="icon-btn drag-handle" aria-label="끌어서 순서 바꾸기" {...handle}>
        <Icon name="DragHandle" />
      </button>
      <button type="button" className="chapter-main" style={{ userSelect: 'none' }} {...press}>
        <div className="ellipsis" style={{ fontSize: 16 }}>
          <span className="faint" style={{ marginRight: 8, fontVariantNumeric: 'tabular-nums' }}>
            {index + 1}
          </span>
          {chapter.title}
        </div>
        <div className="row-sub">
          {Formatters.chars(chapter.wordCount)} · {Formatters.relative(chapter.updatedAt)} 수정
        </div>
      </button>
      <IconButton icon="MoreVert" label="챕터 메뉴" onClick={(e) => openMenu(e.currentTarget, menu)} />
    </div>
  )
}

function Meta({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div style={{ display: 'flex', gap: 8 }}>
      <span className="muted" style={{ width: 76, flex: 'none' }}>
        {label}
      </span>
      <span style={{ flex: 1, minWidth: 0 }}>{children}</span>
    </div>
  )
}

function Expandable({ text, lines, noMargin }: { text: string; lines: number; noMargin?: boolean }) {
  const [open, setOpen] = useState(false)
  const long = text.split('\n').length > lines || text.length > lines * 40
  return (
    <div style={{ padding: noMargin ? '0 20px' : '16px 20px 0' }}>
      <div
        style={{
          whiteSpace: 'pre-wrap',
          lineHeight: 1.6,
          fontSize: 15,
          ...(open || !long ? {} : { display: '-webkit-box', WebkitLineClamp: lines, WebkitBoxOrient: 'vertical', overflow: 'hidden' }),
        }}
      >
        {text}
      </div>
      {long && (
        <button type="button" className="text-btn" style={{ padding: '6px 0' }} onClick={() => setOpen(!open)}>
          {open ? '접기' : '더보기'}
        </button>
      )}
    </div>
  )
}
