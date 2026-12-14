import { useEffect, useRef, type ReactNode } from 'react'
import { goBack, rememberScroll, savedScroll } from '../router'
import { IconButton } from './Icon'

export function TopBar({
  title,
  back,
  onBack,
  actions,
  children,
}: {
  title?: ReactNode
  /** 뒤로 가기 대상 (기록이 없을 때) */
  back?: string
  onBack?: () => void
  actions?: ReactNode
  children?: ReactNode
}) {
  return (
    <header className="topbar">
      {(back != null || onBack) && <IconButton icon="ArrowBack" label="뒤로" onClick={onBack ?? (() => goBack(back))} />}
      {children ?? <h1 className="topbar-title" style={{ margin: 0 }}>{title}</h1>}
      {actions}
    </header>
  )
}

export function Switch({ checked, onChange, label }: { checked: boolean; onChange: (v: boolean) => void; label: string }) {
  return <button type="button" role="switch" aria-checked={checked} aria-label={label} className="switch" onClick={() => onChange(!checked)} />
}

export function Segmented<T extends string>({
  value,
  options,
  onChange,
}: {
  value: T
  options: { value: T; label: string }[]
  onChange: (v: T) => void
}) {
  return (
    <div className="segmented" role="group">
      {options.map((o) => (
        <button key={o.value} type="button" aria-pressed={o.value === value} onClick={() => onChange(o.value)}>
          {o.label}
        </button>
      ))}
    </div>
  )
}

export function Stepper({
  value,
  min,
  max,
  step,
  format,
  onChange,
  label,
}: {
  value: number
  min: number
  max: number
  step: number
  format?: (v: number) => string
  onChange: (v: number) => void
  label: string
}) {
  const round = (v: number) => Math.round(v * 100) / 100
  return (
    <div className="stepper" role="group" aria-label={label}>
      <IconButton icon="KeyboardArrowLeft" label={`${label} 줄이기`} small disabled={value <= min} onClick={() => onChange(round(Math.max(min, value - step)))} />
      <span className="stepper-value">{format ? format(value) : value}</span>
      <IconButton icon="KeyboardArrowRight" label={`${label} 늘리기`} small disabled={value >= max} onClick={() => onChange(round(Math.min(max, value + step)))} />
    </div>
  )
}

export function OptionRow({ label, sub, children }: { label: ReactNode; sub?: ReactNode; children: ReactNode }) {
  return (
    <div className="option-row">
      <div style={{ minWidth: 0 }}>
        <div>{label}</div>
        {sub && <div className="row-sub">{sub}</div>}
      </div>
      {children}
    </div>
  )
}

export function SectionHeader({ children }: { children: ReactNode }) {
  return <div className="section-header">{children}</div>
}

export function Empty({ icon, title, children }: { icon?: ReactNode; title: string; children?: ReactNode }) {
  return (
    <div className="empty">
      {icon}
      <div className="empty-title">{title}</div>
      {children && <div style={{ lineHeight: 1.5 }}>{children}</div>}
    </div>
  )
}

/** 스크롤 영역: 화면을 떠났다 돌아와도 위치를 기억한다 */
export function ScrollArea({ id, children, className, style }: { id?: string; children: ReactNode; className?: string; style?: React.CSSProperties }) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const el = ref.current
    if (!el || !id) return
    const top = savedScroll(id)
    if (top) {
      el.scrollTop = top
      // 내용이 늦게 그려지는 경우 한 번 더
      requestAnimationFrame(() => {
        if (el.scrollTop !== top) el.scrollTop = top
      })
    }
    const onScroll = () => rememberScroll(id, el.scrollTop)
    el.addEventListener('scroll', onScroll, { passive: true })
    return () => el.removeEventListener('scroll', onScroll)
  }, [id])
  return (
    <div ref={ref} className={`scroll${className ? ' ' + className : ''}`} style={style}>
      {children}
    </div>
  )
}

/**
 * 길게 누르기 (터치) + 오른쪽 클릭 (마우스).
 * 길게 누른 뒤에는 이어지는 click 을 무시한다.
 */
export function useLongPress(onLongPress: (pos: { x: number; y: number }) => void, onClick?: () => void, delay = 480) {
  const timer = useRef<number | null>(null)
  const start = useRef<{ x: number; y: number } | null>(null)
  const fired = useRef(false)
  const clear = () => {
    if (timer.current != null) window.clearTimeout(timer.current)
    timer.current = null
  }
  return {
    onPointerDown(e: React.PointerEvent) {
      if (e.pointerType === 'mouse' && e.button !== 0) return
      fired.current = false
      start.current = { x: e.clientX, y: e.clientY }
      clear()
      if (e.pointerType !== 'mouse') {
        timer.current = window.setTimeout(() => {
          fired.current = true
          navigator.vibrate?.(10)
          onLongPress(start.current!)
        }, delay)
      }
    },
    onPointerMove(e: React.PointerEvent) {
      if (!start.current) return
      if (Math.hypot(e.clientX - start.current.x, e.clientY - start.current.y) > 10) clear()
    },
    onPointerUp: clear,
    onPointerCancel: clear,
    onPointerLeave: clear,
    onContextMenu(e: React.MouseEvent) {
      e.preventDefault()
      if (fired.current) return
      clear()
      fired.current = true
      onLongPress({ x: e.clientX, y: e.clientY })
    },
    onClick() {
      if (fired.current) {
        fired.current = false
        return
      }
      onClick?.()
    },
  }
}
