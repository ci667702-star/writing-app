import { useLiveQuery } from 'dexie-react-hooks'
import { Formatters } from '../lib/format'
import { emptyTrash, purgeBook, purgeChapter, restoreBook, restoreChapter, trashContents, TRASH_RETENTION_DAYS, type TrashedBook, type TrashedChapter } from '../lib/repo'
import { Empty, ScrollArea, SectionHeader, TopBar } from '../ui/controls'
import { Cover } from '../ui/Cover'
import { Icon, IconButton } from '../ui/Icon'
import { confirm, showSnackbar, withBusy } from '../ui/overlay'

export function TrashScreen() {
  const trash = useLiveQuery(trashContents, [])
  const count = (trash?.books.length ?? 0) + (trash?.chapters.length ?? 0)

  const empty = async () => {
    const ok = await confirm({ title: '휴지통 비우기', message: `휴지통에 있는 ${count}개를 모두 완전히 삭제해요. 되돌릴 수 없어요.`, confirmText: '완전히 삭제', danger: true })
    if (!ok) return
    const n = await withBusy('삭제하는 중…', emptyTrash)
    showSnackbar(`휴지통을 비웠어요 (${n}개)`)
  }

  const purgeB = async (b: TrashedBook) => {
    const ok = await confirm({ title: '작품 완전히 삭제', message: `'${b.title}'과(와) 챕터 ${b.chapterCount}개를 완전히 삭제해요. 되돌릴 수 없어요.`, confirmText: '완전히 삭제', danger: true })
    if (!ok) return
    await withBusy('삭제하는 중…', () => purgeBook(b.id))
    showSnackbar('완전히 삭제했어요')
  }

  const purgeC = async (c: TrashedChapter) => {
    const ok = await confirm({ title: '챕터 완전히 삭제', message: `'${c.title}'을(를) 완전히 삭제해요. 되돌릴 수 없어요.`, confirmText: '완전히 삭제', danger: true })
    if (!ok) return
    await withBusy('삭제하는 중…', () => purgeChapter(c.id))
    showSnackbar('완전히 삭제했어요')
  }

  return (
    <div className="screen">
      <TopBar
        back="/"
        title="휴지통"
        actions={
          count > 0 && (
            <button type="button" className="text-btn danger" onClick={empty}>
              비우기
            </button>
          )
        }
      />
      {trash && count === 0 ? (
        <Empty icon={<Icon name="Delete" size={56} />} title="휴지통이 비어 있어요">
          지운 작품과 챕터는 {TRASH_RETENTION_DAYS}일 동안 여기에 보관돼요.
        </Empty>
      ) : (
        <ScrollArea>
          <div className="content-width" style={{ paddingBottom: 40 }}>
            <div className="info-box">
              휴지통에 들어간 지 {TRASH_RETENTION_DAYS}일이 지나면 자동으로 완전히 삭제돼요. 완전히 삭제하면 그 글에만 쓰인 이미지도 함께 지워집니다.
            </div>
            {!!trash?.books.length && <SectionHeader>작품 {trash.books.length}</SectionHeader>}
            {trash?.books.map((b) => (
              <div key={b.id} className="row" style={{ paddingRight: 8 }}>
                <Cover path={b.coverImagePath} title="" className="list-cover" />
                <div className="row-main">
                  <div className="row-title ellipsis">{b.title}</div>
                  <div className="row-sub">
                    챕터 {b.chapterCount}개 · {Formatters.relative(b.deletedAt)} 삭제
                  </div>
                </div>
                <button
                  type="button"
                  className="text-btn"
                  onClick={async () => {
                    await restoreBook(b.id)
                    showSnackbar(`'${b.title}'을(를) 서재로 되살렸어요`)
                  }}
                >
                  되살리기
                </button>
                <IconButton icon="DeleteForever" label={`${b.title} 완전히 삭제`} onClick={() => void purgeB(b)} />
              </div>
            ))}
            {!!trash?.chapters.length && <SectionHeader>챕터 {trash.chapters.length}</SectionHeader>}
            {trash?.chapters.map((c) => (
              <div key={c.id} className="row" style={{ paddingRight: 8 }}>
                <div className="row-main">
                  <div className="row-title ellipsis">{c.title}</div>
                  <div className="row-sub ellipsis">
                    {c.bookTitle} · {Formatters.chars(c.wordCount)} · {Formatters.relative(c.deletedAt)} 삭제
                  </div>
                </div>
                <button
                  type="button"
                  className="text-btn"
                  onClick={async () => {
                    await restoreChapter(c.id)
                    showSnackbar(`'${c.title}'을(를) '${c.bookTitle}'에 되살렸어요`)
                  }}
                >
                  되살리기
                </button>
                <IconButton icon="DeleteForever" label={`${c.title} 완전히 삭제`} onClick={() => void purgeC(c)} />
              </div>
            ))}
          </div>
        </ScrollArea>
      )}
    </div>
  )
}
