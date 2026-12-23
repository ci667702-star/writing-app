import { useLiveQuery } from 'dexie-react-hooks'
import { useEffect, useRef, useState } from 'react'
import { trashContents } from '../lib/repo'
import { navigate, replace } from '../router'
import { Icon } from '../ui/Icon'
import type { IconName } from '../ui/iconPaths'
import { LibraryTab } from './Library'
import { SettingsTab } from './Settings'
import { StatsTab } from './Stats'

export type MainTab = 'library' | 'stats' | 'settings'

const TABS: { id: MainTab; label: string; icon: IconName }[] = [
  { id: 'library', label: '서재', icon: 'MenuBook' },
  { id: 'stats', label: '통계', icon: 'BarChart' },
  { id: 'settings', label: '설정', icon: 'Settings' },
]

const tabPath = (t: MainTab) => (t === 'library' ? '/' : `/${t}`)

export function MainScreen({ tab }: { tab: MainTab }) {
  const [drawerOpen, setDrawerOpen] = useState(false)
  const trashCount = useLiveQuery(async () => {
    const t = await trashContents()
    return t.books.length + t.chapters.length
  }, []) ?? 0

  // 서재에서 오른쪽으로 밀면 서랍이 열린다
  const swipe = useDrawerSwipe(tab === 'library' && !drawerOpen, () => setDrawerOpen(true))

  const go = (path: string) => {
    setDrawerOpen(false)
    navigate(path)
  }

  return (
    <div className="screen" {...swipe.handlers}>
      <div style={{ position: 'relative', flex: 1, minHeight: 0, display: 'flex', flexDirection: 'column' }}>
        {tab === 'library' && <LibraryTab onOpenDrawer={() => setDrawerOpen(true)} />}
        {tab === 'stats' && <StatsTab />}
        {tab === 'settings' && <SettingsTab />}
      </div>
      <nav className="bottom-tabs" role="tablist">
        {TABS.map((t) => (
          <button key={t.id} type="button" role="tab" className="bottom-tab" aria-selected={t.id === tab} onClick={() => replace(tabPath(t.id))}>
            <span className="tab-icon">
              <Icon name={t.icon} size={24} />
            </span>
            {t.label}
          </button>
        ))}
      </nav>
      {(drawerOpen || swipe.offset != null) && (
        <Drawer
          tab={tab}
          trashCount={trashCount}
          dragOffset={swipe.offset}
          onClose={() => setDrawerOpen(false)}
          onTab={(t) => {
            setDrawerOpen(false)
            replace(tabPath(t))
          }}
          onGo={go}
        />
      )}
    </div>
  )
}

const DRAWER_WIDTH = () => Math.min(320, window.innerWidth * 0.85)

/** 화면을 오른쪽으로 밀어 서랍 열기 (손가락을 따라 움직인다) */
function useDrawerSwipe(enabled: boolean, onOpen: () => void) {
  const start = useRef<{ x: number; y: number; id: number; t: number } | null>(null)
  const active = useRef(false)
  const [offset, setOffset] = useState<number | null>(null)
  const reset = () => {
    start.current = null
    active.current = false
    setOffset(null)
  }
  return {
    offset,
    handlers: enabled
      ? {
          onPointerDown(e: React.PointerEvent) {
            if (e.pointerType === 'mouse') return
            start.current = { x: e.clientX, y: e.clientY, id: e.pointerId, t: performance.now() }
            active.current = false
          },
          onPointerMove(e: React.PointerEvent) {
            const s = start.current
            if (!s || s.id !== e.pointerId) return
            const dx = e.clientX - s.x
            const dy = e.clientY - s.y
            if (!active.current) {
              if (Math.abs(dy) > 12 && Math.abs(dy) > Math.abs(dx)) {
                start.current = null
                return
              }
              if (dx > 14 && dx > Math.abs(dy) * 1.4) active.current = true
              else return
            }
            setOffset(Math.max(0, Math.min(DRAWER_WIDTH(), dx)))
          },
          onPointerUp(e: React.PointerEvent) {
            const s = start.current
            if (s && active.current) {
              const dx = e.clientX - s.x
              const speed = dx / Math.max(1, performance.now() - s.t)
              if (dx > DRAWER_WIDTH() / 3 || speed > 0.5) onOpen()
            }
            reset()
          },
          onPointerCancel: reset,
        }
      : {},
  }
}

function Drawer({
  tab,
  trashCount,
  dragOffset,
  onClose,
  onTab,
  onGo,
}: {
  tab: MainTab
  trashCount: number
  dragOffset: number | null
  onClose: () => void
  onTab: (t: MainTab) => void
  onGo: (path: string) => void
}) {
  const width = DRAWER_WIDTH()
  const [closing, setClosing] = useState<number | null>(null)
  const startX = useRef<number | null>(null)
  // 손으로 끌어 연 경우에는 열리는 동작을 다시 보여 주지 않는다
  const openedByDrag = useRef(dragOffset != null)
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])
  const shown = dragOffset != null ? dragOffset : closing != null ? width - closing : width
  const progress = Math.max(0, Math.min(1, shown / width))
  const animate = dragOffset == null && closing == null
  return (
    <>
      <div className="drawer-scrim" style={{ opacity: progress }} onClick={onClose} />
      <nav
        className="drawer"
        aria-label="서랍 메뉴"
        style={{
          transform: `translateX(${shown - width}px)`,
          transition: animate ? 'transform 0.2s ease-out' : 'none',
          animation: openedByDrag.current ? 'none' : 'drawer-in 0.2s ease-out',
        }}
        onPointerDown={(e) => {
          if (e.pointerType !== 'mouse') startX.current = e.clientX
        }}
        onPointerMove={(e) => {
          if (startX.current == null) return
          const dx = startX.current - e.clientX
          if (dx > 8) setClosing(Math.min(width, dx))
        }}
        onPointerUp={() => {
          if (closing != null && closing > width / 4) onClose()
          setClosing(null)
          startX.current = null
        }}
        onPointerCancel={() => {
          setClosing(null)
          startX.current = null
        }}
      >
        <div style={{ padding: '0 16px' }}>
          <div style={{ fontSize: 22, fontWeight: 600 }}>Writing Studio</div>
          <div className="muted small" style={{ margin: '4px 0 16px' }}>
            나만의 오프라인 글 작업실
          </div>
        </div>
        {TABS.map((t) => (
          <button key={t.id} type="button" className="drawer-item" aria-current={t.id === tab} onClick={() => onTab(t.id)}>
            <Icon name={t.icon} size={22} />
            {t.label}
          </button>
        ))}
        <hr className="divider" style={{ margin: '10px 16px' }} />
        <button type="button" className="drawer-item" onClick={() => onGo('/history')}>
          <Icon name="History" size={22} />
          <span>
            기록
            <div className="muted small">챕터별 이전 버전</div>
          </span>
        </button>
        <button type="button" className="drawer-item" onClick={() => onGo('/trash')}>
          <Icon name="Delete" size={22} />
          휴지통
          {trashCount > 0 && <span className="badge">{trashCount}</span>}
        </button>
        <button type="button" className="drawer-item" onClick={() => onGo('/backup')}>
          <Icon name="Backup" size={22} />
          백업 및 복원
        </button>
        <hr className="divider" style={{ margin: '10px 16px' }} />
        <button type="button" className="drawer-item" onClick={() => onGo('/help')}>
          <Icon name="HelpOutline" size={22} />
          도움말
        </button>
      </nav>
    </>
  )
}
