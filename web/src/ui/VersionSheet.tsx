import { useEffect, useState } from 'react'
import { Formatters } from '../lib/format'
import { getVersion } from '../lib/repo'
import { VERSION_REASON_LABEL, type ChapterVersion, type ChapterVersionMeta } from '../lib/types'
import { MarkdownView } from './MarkdownView'
import { Sheet } from './overlay'

/** 이전 버전 미리보기. 본문을 그대로 보여 주고 되돌리기 버튼을 둔다. */
export function VersionPreviewSheet({
  meta,
  onClose,
  onRestore,
}: {
  meta: Pick<ChapterVersionMeta, 'id' | 'versionTitle' | 'wordCount' | 'reason' | 'savedAt'>
  onClose: () => void
  onRestore: (v: ChapterVersion) => void
}) {
  const [version, setVersion] = useState<ChapterVersion | null | undefined>(undefined)
  useEffect(() => {
    getVersion(meta.id).then((v) => setVersion(v ?? null))
  }, [meta.id])
  return (
    <Sheet onClose={onClose} label="이전 버전 미리보기">
      <div style={{ fontSize: 18, fontWeight: 600 }}>{Formatters.dateTime(meta.savedAt)} 버전</div>
      <div className="small muted" style={{ margin: '4px 0 12px' }}>
        {meta.versionTitle} · {Formatters.chars(meta.wordCount)} · {VERSION_REASON_LABEL[meta.reason]}
      </div>
      <button type="button" className="btn block" disabled={!version} onClick={() => version && onRestore(version)}>
        이 버전으로 되돌리기
      </button>
      <div className="card" style={{ marginTop: 14, maxHeight: '50vh', overflowY: 'auto', background: 'var(--container)', lineHeight: 1.7 }}>
        {version === undefined ? (
          <div className="spinner" style={{ margin: '20px auto' }} />
        ) : version === null ? (
          <div className="muted">버전을 찾지 못했어요</div>
        ) : version.markdownContent.trim() ? (
          <MarkdownView markdown={version.markdownContent} />
        ) : (
          <div className="muted">(빈 본문)</div>
        )}
      </div>
    </Sheet>
  )
}
