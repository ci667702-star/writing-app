import { FORMAT_TOOLS, MOVE_TOOLS, SYMBOL_TOOLS, type ToolDef } from '../lib/toolbar'
import { setSettings, useSettings } from '../state'
import { Icon } from './Icon'
import { Sheet } from './overlay'

/** 에디터 도구 막대에 보일 버튼 고르기 (설정 화면과 에디터 메뉴에서 연다) */
export function ToolbarSettingsSheet({ onClose }: { onClose: () => void }) {
  const s = useSettings()
  const hidden = new Set(s.editorToolbarHidden)
  const save = (next: Set<string>) => void setSettings({ editorToolbarHidden: [...next] })
  const toggle = (id: string) => {
    const next = new Set(hidden)
    if (next.has(id)) next.delete(id)
    else next.add(id)
    save(next)
  }
  const setGroup = (tools: ToolDef[], show: boolean) => {
    const next = new Set(hidden)
    for (const t of tools) {
      if (show) next.delete(t.id)
      else next.add(t.id)
    }
    save(next)
  }

  const group = (title: string, tools: ToolDef[], note?: string) => {
    const allShown = tools.every((t) => !hidden.has(t.id))
    return (
      <section style={{ marginTop: 18 }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 8 }}>
          <div className="field-label" style={{ margin: 0 }}>
            {title}
          </div>
          <button type="button" className="text-btn" onClick={() => setGroup(tools, !allShown)}>
            {allShown ? '모두 끄기' : '모두 켜기'}
          </button>
        </div>
        {note && (
          <div className="small muted" style={{ marginTop: -4, marginBottom: 8 }}>
            {note}
          </div>
        )}
        <div className="tool-grid">
          {tools.map((t) => {
            const on = !hidden.has(t.id)
            return (
              <button key={t.id} type="button" className={`chip tool-chip${on ? ' selected' : ''}`} aria-pressed={on} onClick={() => toggle(t.id)}>
                {t.icon ? <Icon name={t.icon} size={18} /> : <span className="tool-chip-symbol">{t.label}</span>}
                {t.icon && <span>{t.label}</span>}
              </button>
            )
          })}
        </div>
      </section>
    )
  }

  return (
    <Sheet onClose={onClose} label="편집 도구 막대">
      <div style={{ fontSize: 18, fontWeight: 600 }}>편집 도구 막대</div>
      <div className="small muted" style={{ marginTop: 4 }}>
        키보드 위 도구 막대에 보일 버튼을 고르세요. 색이 칠해진 버튼만 보여요.
      </div>
      {group('서식', FORMAT_TOOLS)}
      {group('기호', SYMBOL_TOOLS, '하나도 고르지 않으면 서식/기호 전환 버튼이 사라져요.')}
      {group('이동', MOVE_TOOLS, '도구 막대 오른쪽 끝에 붙어 있어요.')}
      <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: 20 }}>
        <button type="button" className="text-btn" disabled={hidden.size === 0} onClick={() => save(new Set())}>
          처음 상태로
        </button>
        <button type="button" className="btn" onClick={onClose}>
          완료
        </button>
      </div>
    </Sheet>
  )
}
