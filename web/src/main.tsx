import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { registerSW } from 'virtual:pwa-register'
import { App } from './App'
import { cleanupOrphanImageData, getSettings, purgeExpiredTrash } from './lib/repo'
import { SettingsProvider } from './state'
import './styles.css'

// 글꼴 파일은 앱 주소 기준으로 찾는다 (하위 경로에 올려도 동작하도록)
const fontBase = `${import.meta.env.BASE_URL}fonts/`
const fontStyle = document.createElement('style')
fontStyle.textContent = [400, 700]
  .map(
    (w) =>
      `@font-face{font-family:'Nanum Myeongjo';src:url('${fontBase}NanumMyeongjo-${w === 400 ? 'Regular' : 'Bold'}.ttf') format('truetype');font-weight:${w};font-display:swap}`,
  )
  .join('')
document.head.appendChild(fontStyle)

registerSW({ immediate: true })

// 브라우저가 저장 공간을 정리할 때 이 앱 데이터는 지우지 않도록 요청
navigator.storage?.persist?.().catch(() => undefined)

async function start() {
  const settings = await getSettings().catch(() => null)
  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      {settings ? (
        <SettingsProvider initial={settings}>
          <App />
        </SettingsProvider>
      ) : (
        <StorageError />
      )}
    </StrictMode>,
  )
  // 시작할 때 조용히 정리
  setTimeout(() => {
    purgeExpiredTrash().catch(() => undefined)
    cleanupOrphanImageData().catch(() => undefined)
  }, 1500)
}

function StorageError() {
  return (
    <div className="empty" style={{ height: '100%' }}>
      <div className="empty-title">저장소를 열 수 없어요</div>
      <div>
        이 브라우저에서 앱 저장소(IndexedDB)를 쓸 수 없어요.
        <br />
        개인 정보 보호(시크릿) 모드라면 일반 모드에서 열어 주세요.
      </div>
    </div>
  )
}

start()
