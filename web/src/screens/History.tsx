import { useLiveQuery } from 'dexie-react-hooks'
import { useState } from 'react'
import { Formatters } from '../lib/format'
import { getChapterMeta, MAX_VERSIONS, restoreVersion, versionList } from '../lib/repo'
import { VERSION_REASON_LABEL, type ChapterVersionMeta } from '../lib/types'
import { navigate } from '../router'
import { Empty, ScrollArea, TopBar } from '../ui/controls'
import { Icon } from '../ui/Icon'
import { confirm, showSnackbar } from '../ui/overlay'
import { VersionPreviewSheet } from '../ui/VersionSheet'

export function HistoryScreen({ chapterId }: { chapterId: string | null }) {
  const versions = useLiveQuery(() => versionList(chapterId), [chapterId])
  const chapter = useLiveQuery(() => (chapterId ? getChapterMeta(chapterId) : Promise.resolve(undefined)), [chapterId])
  const [preview, setPreview] = useState<ChapterVersionMeta | null>(null)

  const restore = async (meta: ChapterVersionMeta) => {
    const ok = await confirm({
      title: '이 버전으로 되돌릴까요?',
      message: `'${meta.chapterTitle}'의 본문을 ${Formatters.dateTime(meta.savedAt)}에 저장된 내용으로 바꿔요. 지금 내용은 기록에 '되돌리기 전'으로 남겨 둘게요.`,
      confirmText: '되돌리기',
    })
    if (!ok) return
    setPreview(null)
    if (await restoreVersion(meta.id).catch(() => false)) {
      showSnackbar(`'${meta.chapterTitle}'을(를) 이 버전으로 되돌렸어요`, { action: '열기', onAction: () => navigate(`/write/${meta.chapterId}`) })
    } else {
      showSnackbar('되돌리지 못했어요')
    }
  }

  // 챕터별로 묶어 보여 준다
  const groups: { chapterId: string; title: string; bookTitle: string; items: ChapterVersionMeta[] }[] = []
  for (const v of versions ?? []) {
    let g = groups.find((x) => x.chapterId === v.chapterId)
    if (!g) groups.push((g = { chapterId: v.chapterId, title: v.chapterTitle, bookTitle: v.bookTitle, items: [] }))
    g.items.push(v)
  }

  return (
    <div className="screen">
      <TopBar back="/" title={chapterId ? (chapter ? `'${chapter.title}' 이전 버전` : '이전 버전') : '기록'} />
      {versions && versions.length === 0 ? (
        <Empty icon={<Icon name="History" size={56} />} title="아직 기록이 없어요">
          챕터를 편집하고 나오면 편집하기 전 내용이 여기에 남아요. 챕터마다 최근 {MAX_VERSIONS}개까지 보관해요.
        </Empty>
      ) : (
        <ScrollArea id={`history-${chapterId ?? 'all'}`}>
          <div className="content-width" style={{ paddingBottom: 40 }}>
            <div className="info-box">
              편집 화면에 들어갔다 나올 때마다 편집하기 전 내용이 하나씩 남아요. 챕터마다 최근 {MAX_VERSIONS}개까지, 최신순으로 보관해요.
            </div>
            {groups.map((g) => (
              <div key={g.chapterId}>
                <div className="section-header">
                  {g.title}
                  <span className="muted" style={{ fontWeight: 400 }}>
                    {' · '}
                    {g.bookTitle}
                  </span>
                </div>
                {g.items.map((v) => (
                  <button key={v.id} type="button" className="row" onClick={() => setPreview(v)}>
                    <Icon name="History" size={22} className="faint" />
                    <div className="row-main">
                      <div className="row-title">{Formatters.dateTime(v.savedAt)} 버전</div>
                      <div className="row-sub">
                        {Formatters.chars(v.wordCount)} · {VERSION_REASON_LABEL[v.reason]}
                        {v.versionTitle !== v.chapterTitle && ` · 당시 제목 '${v.versionTitle}'`}
                      </div>
                    </div>
                    <Icon name="KeyboardArrowRight" size={22} className="faint" />
                  </button>
                ))}
              </div>
            ))}
          </div>
        </ScrollArea>
      )}
      {preview && <VersionPreviewSheet meta={preview} onClose={() => setPreview(null)} onRestore={() => void restore(preview)} />}
    </div>
  )
}
