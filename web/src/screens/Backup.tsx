import { useLiveQuery } from 'dexie-react-hooks'
import { useRef, useState } from 'react'
import {
  BackupError,
  backupFileName,
  createBackup,
  previewBackup,
  restoreBackup,
  safetyBackupBytes,
  safetyBackups,
  type BackupPreview,
  type RestoreMode,
} from '../lib/backup'
import { Formatters } from '../lib/format'
import { cloudName, isIOS } from '../lib/platform'
import { bookSummaries } from '../lib/repo'
import { setSettings, useSettings } from '../state'
import { ScrollArea, SectionHeader, TopBar } from '../ui/controls'
import { FileResultSheet } from '../ui/FileResult'
import { Icon } from '../ui/Icon'
import { alert, confirm, Sheet, showSnackbar, withBusy } from '../ui/overlay'

const SAFETY_LABEL: Record<string, string> = { restore: '복원 직전', merge: '합치기 직전', reset: '전체 삭제 직전' }

export function BackupScreen() {
  const settings = useSettings()
  const safety = useLiveQuery(safetyBackups, [])
  const currentBooks = useLiveQuery(async () => (await bookSummaries()).length, []) ?? 0
  const [file, setFile] = useState<File | null>(null)
  const [pending, setPending] = useState<{ bytes: Uint8Array; preview: BackupPreview } | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  const fail = (e: unknown) => {
    if (e instanceof BackupError) void alert('백업 파일에 문제가 있어요', e.message)
    else showSnackbar(`실패했어요: ${(e as Error)?.message ?? e}`)
  }

  const make = async () => {
    try {
      const { bytes, manifest } = await withBusy('백업 파일을 만드는 중…', createBackup)
      await setSettings({ lastBackupAt: manifest.createdAt })
      setFile(new File([bytes as BlobPart], backupFileName(manifest.createdAt), { type: 'application/zip' }))
    } catch (e) {
      fail(e)
    }
  }

  const check = async (bytes: Uint8Array) => {
    try {
      const preview = await withBusy('백업 파일을 확인하는 중…', async () => previewBackup(bytes))
      setPending({ bytes, preview })
    } catch (e) {
      fail(e)
    }
  }

  const pick = async (f: File | undefined) => {
    if (!f) return
    await check(new Uint8Array(await f.arrayBuffer()))
  }

  const restore = async (mode: RestoreMode) => {
    if (!pending) return
    if (mode === 'OVERWRITE' && currentBooks > 0) {
      const ok = await confirm({
        title: '지금 데이터를 바꿀까요?',
        message: `현재 작품 ${currentBooks}개가 백업 내용으로 바뀝니다. 바뀌기 직전 상태는 '안전 백업'에 보관됩니다.`,
        confirmText: '모두 바꾸기',
        danger: true,
      })
      if (!ok) return
    }
    const bytes = pending.bytes
    setPending(null)
    try {
      const r = await withBusy('복원하는 중… 앱을 닫지 마세요', () => restoreBackup(bytes, mode))
      showSnackbar(
        `복원했어요: 작품 ${r.bookCount}개, 챕터 ${r.chapterCount}개, 이미지 ${r.imageCount}개${r.skippedItems ? ` (건너뜀 ${r.skippedItems}개)` : ''}`,
        { duration: 6000 },
      )
    } catch (e) {
      fail(e)
    }
  }

  return (
    <div className="screen">
      <TopBar back="/" title="백업 및 복원" />
      <ScrollArea>
        <div className="content-width" style={{ paddingBottom: 40 }}>
          <div className="info-box">
            백업 파일(ZIP)에는 모든 작품, 챕터 원문(Markdown), 이미지, 설정이 들어갑니다. 안드로이드 앱과 같은 형식이라 서로 주고받을 수 있어요.
            <div style={{ marginTop: 6, color: 'var(--primary)' }}>
              {settings.lastBackupAt ? `마지막 백업: ${Formatters.dateTime(settings.lastBackupAt)}` : '아직 백업한 적이 없어요'}
            </div>
          </div>

          <SectionHeader>백업</SectionHeader>
          <div className="pad stack" style={{ paddingTop: 4 }}>
            <button type="button" className="btn block" onClick={make}>
              <Icon name="Backup" size={20} />
              백업 파일 만들기
            </button>
            <div className="small muted" style={{ lineHeight: 1.5 }}>
              {isIOS() ? (
                <>
                  만든 뒤 <b>공유 → 파일에 저장</b>을 누르면 iCloud Drive 등에 둘 수 있어요.
                </>
              ) : (
                <>
                  만든 뒤 <b>파일로 저장</b>하거나 <b>공유</b>로 Google Drive 등에 보낼 수 있어요.
                </>
              )}{' '}
              앱이 계정에 직접 접근하지 않으므로 로그인이나 권한이 필요 없습니다.
            </div>
          </div>

          <SectionHeader>복원</SectionHeader>
          <div className="pad stack" style={{ paddingTop: 4 }}>
            <button type="button" className="btn block tonal" onClick={() => inputRef.current?.click()}>
              <Icon name="RestorePage" size={20} />
              백업 파일에서 복원
            </button>
            <div className="small muted" style={{ lineHeight: 1.5 }}>
              복원하기 전에 내용을 먼저 보여 드려요. 복원 직전 상태는 아래 '안전 백업'에 자동으로 보관됩니다.
            </div>
            <input
              ref={inputRef}
              type="file"
              // 아이폰 파일 선택 창은 형식 제한이 있으면 백업 파일이 흐리게 나와 고를 수 없는 경우가 있어, 제한 없이 열고 내용으로 확인한다
              accept={isIOS() ? undefined : '.zip,application/zip,application/x-zip-compressed'}
              hidden
              onChange={(e) => {
                void pick(e.target.files?.[0])
                e.target.value = ''
              }}
            />
          </div>

          <SectionHeader>안전 백업</SectionHeader>
          <div className="small muted" style={{ padding: '0 20px 8px', lineHeight: 1.5 }}>
            복원이나 전체 삭제를 하면 그 직전 상태가 여기에 최대 3개까지 보관됩니다. 브라우저 데이터를 지우면 함께 사라져요.
          </div>
          {safety?.length === 0 && <div className="small muted" style={{ padding: '4px 20px' }}>아직 없어요</div>}
          {safety?.map((s) => (
            <div key={s.id} className="row" style={{ paddingRight: 8 }}>
              <Icon name="History" size={22} className="faint" />
              <div className="row-main">
                <div className="row-title">{Formatters.dateTime(s.createdAt)}</div>
                <div className="row-sub">
                  {SAFETY_LABEL[s.reason] ?? '자동 보관'} · {Formatters.fileSize(s.size)}
                </div>
              </div>
              <button
                type="button"
                className="text-btn"
                onClick={async () => {
                  const bytes = await safetyBackupBytes(s.id)
                  if (bytes) await check(bytes)
                }}
              >
                복원
              </button>
              <button
                type="button"
                className="text-btn"
                onClick={async () => {
                  const bytes = await safetyBackupBytes(s.id)
                  if (bytes) setFile(new File([bytes as BlobPart], `WritingStudio_Safety_${Formatters.fileStamp(s.createdAt)}.zip`, { type: 'application/zip' }))
                }}
              >
                내보내기
              </button>
            </div>
          ))}
        </div>
      </ScrollArea>
      {file && <FileResultSheet file={file} title="백업 파일을 만들었어요" message={`${isIOS() ? "공유 → '파일에 저장'으로" : '파일로 저장하거나 공유해서'} ${cloudName()} 등 기기 밖에 보관해 두세요.`} onClose={() => setFile(null)} />}
      {pending && <RestoreSheet preview={pending.preview} currentBooks={currentBooks} onClose={() => setPending(null)} onRestore={restore} />}
    </div>
  )
}

function RestoreSheet({ preview, currentBooks, onClose, onRestore }: { preview: BackupPreview; currentBooks: number; onClose: () => void; onRestore: (m: RestoreMode) => void }) {
  const [mode, setMode] = useState<RestoreMode>('OVERWRITE')
  const m = preview.manifest
  const titles = preview.bookTitles
  return (
    <Sheet onClose={onClose} label="백업 복원">
      <div style={{ fontSize: 20, fontWeight: 600, marginBottom: 12 }}>이 백업을 복원할까요?</div>
      <div className="card" style={{ display: 'grid', gap: 6, fontSize: 14 }}>
        <Line label="만든 날짜" value={Formatters.dateTime(m.createdAt)} />
        <Line label="앱 버전" value={m.appVersion} />
        <Line label="작품" value={`${m.bookCount}개`} />
        <Line label="챕터" value={`${m.chapterCount}개`} />
        <Line label="이미지" value={`${m.imageCount}개`} />
        {titles.length > 0 && (
          <div className="small muted" style={{ marginTop: 4 }}>
            {titles.slice(0, 5).join(', ')}
            {titles.length > 5 && ` 외 ${titles.length - 5}개`}
          </div>
        )}
      </div>
      {preview.missingImages > 0 && (
        <div className="small" style={{ color: 'var(--error)', marginTop: 10 }}>
          이미지 {preview.missingImages}개는 백업에 파일이 없어 빠집니다.
        </div>
      )}
      <div className="stack" style={{ marginTop: 16 }}>
        <ModeOption selected={mode === 'OVERWRITE'} onClick={() => setMode('OVERWRITE')} title="모두 바꾸기">
          지금 있는 작품 {currentBooks}개를 지우고 백업 내용으로 바꿉니다. 설정도 백업 값으로 바뀝니다.
        </ModeOption>
        <ModeOption selected={mode === 'MERGE'} onClick={() => setMode('MERGE')} title="합치기">
          백업에 있는 작품만 백업 내용으로 덮어쓰고, 나머지 작품과 설정은 그대로 둡니다.
        </ModeOption>
      </div>
      <div className="dialog-actions">
        <button type="button" className="text-btn" onClick={onClose}>
          취소
        </button>
        <button type="button" className="btn" onClick={() => onRestore(mode)}>
          복원
        </button>
      </div>
    </Sheet>
  )
}

function ModeOption({ selected, onClick, title, children }: { selected: boolean; onClick: () => void; title: string; children: React.ReactNode }) {
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      onClick={onClick}
      className="card"
      style={{
        display: 'flex',
        gap: 12,
        width: '100%',
        textAlign: 'left',
        border: `2px solid ${selected ? 'var(--primary)' : 'transparent'}`,
        background: selected ? 'var(--primary-container)' : 'var(--container-high)',
        color: selected ? 'var(--on-primary-container)' : undefined,
      }}
    >
      <span
        style={{
          flex: 'none',
          width: 20,
          height: 20,
          marginTop: 2,
          borderRadius: '50%',
          border: `2px solid ${selected ? 'var(--primary)' : 'var(--outline)'}`,
          boxShadow: selected ? 'inset 0 0 0 3px var(--primary-container), inset 0 0 0 10px var(--primary)' : undefined,
        }}
      />
      <span>
        <div style={{ fontWeight: 600 }}>{title}</div>
        <div className="small" style={{ marginTop: 2, lineHeight: 1.45, opacity: 0.85 }}>
          {children}
        </div>
      </span>
    </button>
  )
}

function Line({ label, value }: { label: string; value: string }) {
  return (
    <div style={{ display: 'flex', gap: 8 }}>
      <span className="muted" style={{ width: 72 }}>
        {label}
      </span>
      <span>{value}</span>
    </div>
  )
}
