import { canShareFile, downloadFile, openFile, shareFile } from '../lib/share'
import { Formatters } from '../lib/format'
import { isIOS, isStandalone } from '../lib/platform'
import { Icon } from './Icon'
import { Sheet, showSnackbar } from './overlay'

/** 만든 파일(백업·PDF)을 공유·저장·열기 */
export function FileResultSheet({ file, title, message, onClose, canOpen }: { file: File; title: string; message?: string; onClose: () => void; canOpen?: boolean }) {
  const share = canShareFile(file)
  // 아이폰은 공유 시트에 '파일에 저장'과 미리 보기가 다 있다. 홈 화면 앱에서 파일을 직접 열거나 내려받으면
  // 앱 화면이 파일 보기로 바뀌어 돌아오기 어려울 수 있으므로, 공유를 쓸 수 있으면 공유만 보여 준다.
  const ios = isIOS()
  const showDownload = !(ios && share && isStandalone())
  const showOpen = canOpen && !ios
  return (
    <Sheet onClose={onClose} label={title}>
      <div style={{ display: 'flex', gap: 12, alignItems: 'center', marginBottom: 14 }}>
        <span style={{ color: 'var(--primary)' }}>
          <Icon name="CheckCircle" size={32} />
        </span>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 18, fontWeight: 600 }}>{title}</div>
          <div className="small muted ellipsis">
            {file.name} · {Formatters.fileSize(file.size)}
          </div>
        </div>
      </div>
      {message && <div className="small muted" style={{ marginBottom: 14, lineHeight: 1.5 }}>{message}</div>}
      <div className="stack">
        {share && (
          <button
            type="button"
            className="btn block"
            onClick={async () => {
              try {
                await shareFile(file, file.name)
              } catch (e) {
                showSnackbar(`공유하지 못했어요: ${(e as Error).message}`)
              }
            }}
          >
            <Icon name="IosShare" size={20} />
            공유 (파일에 저장·메일·메신저)
          </button>
        )}
        {showDownload && (
          <button type="button" className={`btn block${share ? ' tonal' : ''}`} onClick={() => downloadFile(file)}>
            <Icon name="Download" size={20} />
            파일로 저장
          </button>
        )}
        {showOpen && (
          <button
            type="button"
            className="btn block tonal"
            onClick={() => {
              if (!openFile(file)) showSnackbar('브라우저가 새 창을 막았어요. 파일로 저장한 뒤 열어 주세요.')
            }}
          >
            <Icon name="OpenInNew" size={20} />
            열기
          </button>
        )}
        <button type="button" className="btn block outline" onClick={onClose}>
          닫기
        </button>
      </div>
    </Sheet>
  )
}
