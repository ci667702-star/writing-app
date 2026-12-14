import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore, type ReactNode } from 'react'
import type { IconName } from './iconPaths'
import { Icon } from './Icon'

/**
 * 대화 상자·메뉴·스낵바를 어디서든 띄울 수 있는 작은 저장소.
 * 예) if (await confirm({ title: '삭제', message: '…' })) …
 */
type Listener = () => void

function store<T>(initial: T) {
  let value = initial
  const listeners = new Set<Listener>()
  return {
    get: () => value,
    set(next: T) {
      value = next
      listeners.forEach((l) => l())
    },
    subscribe(l: Listener) {
      listeners.add(l)
      return () => listeners.delete(l)
    },
  }
}

function useStore<T>(s: ReturnType<typeof store<T>>): T {
  return useSyncExternalStore(s.subscribe, s.get)
}

// ---------------------------------------------------------------- 대화 상자

export interface DialogAction {
  label: string
  value: string
  danger?: boolean
  primary?: boolean
}

interface DialogState {
  title: string
  message?: ReactNode
  actions: DialogAction[]
  input?: { value: string; placeholder?: string; label?: string; maxLength?: number }
  resolve: (r: { action: string | null; input: string }) => void
}

const dialogStore = store<DialogState | null>(null)

export function showDialog(d: Omit<DialogState, 'resolve'>): Promise<{ action: string | null; input: string }> {
  return new Promise((resolve) => {
    dialogStore.get()?.resolve({ action: null, input: '' })
    dialogStore.set({ ...d, resolve })
  })
}

export async function confirm(opts: {
  title: string
  message?: ReactNode
  confirmText?: string
  cancelText?: string
  danger?: boolean
}): Promise<boolean> {
  const r = await showDialog({
    title: opts.title,
    message: opts.message,
    actions: [
      { label: opts.cancelText ?? '취소', value: 'cancel' },
      { label: opts.confirmText ?? '확인', value: 'ok', danger: opts.danger, primary: true },
    ],
  })
  return r.action === 'ok'
}

export async function alert(title: string, message?: ReactNode): Promise<void> {
  await showDialog({ title, message, actions: [{ label: '확인', value: 'ok', primary: true }] })
}

export async function prompt(opts: {
  title: string
  value?: string
  placeholder?: string
  label?: string
  confirmText?: string
  maxLength?: number
  allowEmpty?: boolean
}): Promise<string | null> {
  const r = await showDialog({
    title: opts.title,
    actions: [
      { label: '취소', value: 'cancel' },
      { label: opts.confirmText ?? '확인', value: 'ok', primary: true },
    ],
    input: { value: opts.value ?? '', placeholder: opts.placeholder, label: opts.label, maxLength: opts.maxLength },
  })
  if (r.action !== 'ok') return null
  const v = r.input.trim()
  return v || opts.allowEmpty ? v : null
}

function DialogHost() {
  const d = useStore(dialogStore)
  const [input, setInput] = useState('')
  const inputRef = useRef<HTMLInputElement>(null)
  useEffect(() => {
    if (d?.input) {
      setInput(d.input.value)
      requestAnimationFrame(() => {
        inputRef.current?.focus()
        inputRef.current?.select()
      })
    }
  }, [d])
  useEffect(() => {
    if (!d) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') close(null)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  })
  if (!d) return null
  const close = (action: string | null) => {
    dialogStore.set(null)
    d.resolve({ action, input })
  }
  const primary = d.actions.find((a) => a.primary)
  return (
    <div className="scrim" onClick={(e) => e.target === e.currentTarget && close(null)}>
      <div className="dialog" role="dialog" aria-modal="true" aria-label={d.title}>
        <h2 className="dialog-title">{d.title}</h2>
        {d.message != null && <div className="dialog-body">{d.message}</div>}
        {d.input && (
          <form
            onSubmit={(e) => {
              e.preventDefault()
              if (primary) close(primary.value)
            }}
          >
            {d.input.label && <label className="field-label">{d.input.label}</label>}
            <input
              ref={inputRef}
              className="input"
              value={input}
              placeholder={d.input.placeholder}
              maxLength={d.input.maxLength}
              onChange={(e) => setInput(e.target.value)}
              enterKeyHint="done"
            />
          </form>
        )}
        <div className="dialog-actions">
          {d.actions.map((a) => (
            <button key={a.value} type="button" className={`text-btn${a.danger ? ' danger' : ''}`} onClick={() => close(a.value)}>
              {a.label}
            </button>
          ))}
        </div>
      </div>
    </div>
  )
}

// ---------------------------------------------------------------- 메뉴

export interface MenuItem {
  label: string
  icon?: IconName
  danger?: boolean
  disabled?: boolean
  checked?: boolean
  onSelect: () => void
}

export type MenuEntry = MenuItem | { section: string } | 'divider'

interface MenuState {
  x: number
  y: number
  alignRight: boolean
  items: MenuEntry[]
}

const menuStore = store<MenuState | null>(null)

/** 누른 요소(또는 좌표) 옆에 메뉴를 띄운다 */
export function openMenu(anchor: Element | { x: number; y: number }, items: MenuEntry[]): void {
  if (anchor instanceof Element) {
    const r = anchor.getBoundingClientRect()
    const alignRight = r.left + r.width / 2 > window.innerWidth / 2
    menuStore.set({ x: alignRight ? r.right : r.left, y: r.bottom - 4, alignRight, items })
  } else {
    menuStore.set({ x: anchor.x, y: anchor.y, alignRight: anchor.x > window.innerWidth / 2, items })
  }
}

export function closeMenu(): void {
  menuStore.set(null)
}

function MenuHost() {
  const m = useStore(menuStore)
  const ref = useRef<HTMLDivElement>(null)
  const [pos, setPos] = useState<{ left: number; top: number } | null>(null)
  useLayoutEffect(() => {
    if (!m || !ref.current) {
      setPos(null)
      return
    }
    const w = ref.current.offsetWidth
    const h = ref.current.offsetHeight
    const vw = window.innerWidth
    const vh = window.visualViewport?.height ?? window.innerHeight
    let left = m.alignRight ? m.x - w : m.x
    left = Math.max(8, Math.min(left, vw - w - 8))
    let top = m.y
    if (top + h > vh - 8) top = Math.max(8, vh - h - 8)
    setPos({ left, top })
  }, [m])
  useEffect(() => {
    if (!m) return
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && closeMenu()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [m])
  if (!m) return null
  return (
    <div className="menu-layer" onPointerDown={(e) => e.target === e.currentTarget && closeMenu()} onContextMenu={(e) => e.preventDefault()}>
      <div ref={ref} className="menu" role="menu" style={pos ? { left: pos.left, top: pos.top } : { left: -9999, top: 0 }}>
        {m.items.map((item, i) => {
          if (item === 'divider') return <div key={i} className="divider" />
          if ('section' in item) return <div key={i} className="menu-label">{item.section}</div>
          return (
            <button
              key={i}
              type="button"
              role="menuitem"
              className={`menu-item${item.danger ? ' danger' : ''}`}
              disabled={item.disabled}
              onClick={() => {
                closeMenu()
                item.onSelect()
              }}
            >
              {item.icon && <Icon name={item.icon} size={22} />}
              <span style={{ flex: 1 }}>{item.label}</span>
              {item.checked && <Icon name="Check" size={20} />}
            </button>
          )
        })}
      </div>
    </div>
  )
}

// ---------------------------------------------------------------- 스낵바

interface SnackState {
  id: number
  message: string
  action?: string
  onAction?: () => void
  duration: number
}

const snackStore = store<SnackState | null>(null)
let snackId = 0

export function showSnackbar(message: string, opts: { action?: string; onAction?: () => void; duration?: number } = {}): void {
  snackStore.set({ id: ++snackId, message, action: opts.action, onAction: opts.onAction, duration: opts.duration ?? (opts.action ? 6000 : 3000) })
}

function SnackbarHost() {
  const s = useStore(snackStore)
  useEffect(() => {
    if (!s) return
    const t = window.setTimeout(() => snackStore.get()?.id === s.id && snackStore.set(null), s.duration)
    return () => window.clearTimeout(t)
  }, [s])
  // 알림이 떠 있는 동안 + 버튼을 그만큼 올려 가리지 않게 한다
  const ref = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const root = document.documentElement.style
    const el = ref.current
    if (!el) {
      root.removeProperty('--snack-lift')
      return
    }
    const apply = () => root.setProperty('--snack-lift', `${el.offsetHeight + 4}px`)
    apply()
    const ro = new ResizeObserver(apply)
    ro.observe(el)
    return () => {
      ro.disconnect()
      root.removeProperty('--snack-lift')
    }
  }, [s])
  if (!s) return null
  return (
    <div className="snackbar" role="status" ref={ref}>
      <span style={{ flex: 1 }}>{s.message}</span>
      {s.action && (
        <button
          type="button"
          className="text-btn"
          onClick={() => {
            snackStore.set(null)
            s.onAction?.()
          }}
        >
          {s.action}
        </button>
      )}
    </div>
  )
}

// ---------------------------------------------------------------- 아래에서 올라오는 시트

export function Sheet({ onClose, children, label }: { onClose: () => void; children: ReactNode; label: string }) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])
  return (
    <div className="scrim sheet-scrim" onClick={(e) => e.target === e.currentTarget && onClose()}>
      <div className="sheet" role="dialog" aria-modal="true" aria-label={label}>
        <div className="sheet-handle" />
        {children}
      </div>
    </div>
  )
}

/** 오래 걸리는 작업 중 화면을 막는 표시 */
const busyStore = store<string | null>(null)

export async function withBusy<T>(message: string, task: () => Promise<T>): Promise<T> {
  busyStore.set(message)
  try {
    return await task()
  } finally {
    busyStore.set(null)
  }
}

function BusyHost() {
  const message = useStore(busyStore)
  if (!message) return null
  return (
    <div className="scrim" style={{ zIndex: 80 }}>
      <div className="dialog" style={{ display: 'flex', alignItems: 'center', gap: 16, padding: 24 }}>
        <div className="spinner" />
        <div>{message}</div>
      </div>
    </div>
  )
}

export function OverlayHost() {
  return (
    <>
      <MenuHost />
      <DialogHost />
      <SnackbarHost />
      <BusyHost />
    </>
  )
}
