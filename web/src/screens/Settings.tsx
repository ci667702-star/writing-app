import { useEffect, useState } from 'react'
import { resetAllData } from '../lib/backup'
import { Formatters } from '../lib/format'
import { APP_VERSION_NAME, cloudName, isIOS, isStandalone } from '../lib/platform'
import {
  EDITOR_FONT_RANGE,
  FONT_LABEL,
  READER_FONT_RANGE,
  READER_THEME_LABEL,
  THEME_LABEL,
  type FontChoice,
  type ReaderTheme,
  type ThemeMode,
} from '../lib/settings'
import { navigate } from '../router'
import { setSettings, useSettings } from '../state'
import { OptionRow, ScrollArea, SectionHeader, Segmented, Stepper, Switch, TopBar } from '../ui/controls'
import { Icon } from '../ui/Icon'
import { alert, confirm, prompt, showSnackbar, withBusy } from '../ui/overlay'
import { ToolbarSettingsSheet } from '../ui/ToolbarSettingsSheet'
import { FORMAT_TOOLS, MOVE_TOOLS, SYMBOL_TOOLS } from '../lib/toolbar'

const options = <T extends string>(labels: Record<T, string>) => (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }))

export function SettingsTab() {
  const s = useSettings()
  const storage = useStorageInfo()
  const [toolbarOpen, setToolbarOpen] = useState(false)
  const toolCount = [...FORMAT_TOOLS, ...SYMBOL_TOOLS, ...MOVE_TOOLS].length
  const shownTools = toolCount - [...FORMAT_TOOLS, ...SYMBOL_TOOLS, ...MOVE_TOOLS].filter((t) => s.editorToolbarHidden.includes(t.id)).length

  const editAuthor = async () => {
    const name = await prompt({ title: '작가명', label: 'PDF 속표지에 들어갑니다', value: s.defaultAuthor, confirmText: '저장', allowEmpty: true, maxLength: 60 })
    if (name != null) await setSettings({ defaultAuthor: name })
  }

  const resetAll = async () => {
    const first = await confirm({
      title: '모든 데이터를 삭제할까요?',
      message:
        "모든 작품, 챕터, 이미지가 삭제됩니다. 삭제 직전 상태는 앱 안의 '안전 백업'으로 한 번 보관되지만, 브라우저 데이터를 지우면 함께 사라집니다. 필요하다면 먼저 백업 파일을 저장해 두세요.",
      confirmText: '계속',
      danger: true,
    })
    if (!first) return
    const second = await confirm({ title: '정말 삭제할까요?', message: '이 작업은 되돌리기 어렵습니다.', confirmText: '모두 삭제', danger: true })
    if (!second) return
    try {
      await withBusy('삭제하는 중…', resetAllData)
      showSnackbar("모든 작품을 삭제했어요. 직전 상태는 백업·복원 화면의 '안전 백업'에 남아 있어요.", { duration: 6000 })
    } catch (e) {
      showSnackbar(`삭제하지 못했어요: ${(e as Error).message}`)
    }
  }

  return (
    <>
      <TopBar title="설정" />
      <ScrollArea id="settings">
        <div className="content-width" style={{ paddingBottom: 40 }}>
          <button type="button" className="card" style={{ display: 'flex', gap: 12, margin: '8px 20px', width: 'calc(100% - 40px)', textAlign: 'left' }} onClick={() => navigate('/backup')}>
            <span style={{ color: 'var(--primary)' }}>
              <Icon name="WarningAmber" />
            </span>
            <span style={{ flex: 1 }}>
              <div style={{ fontWeight: 600 }}>글은 이 기기에만 저장돼요</div>
              <div className="small muted" style={{ marginTop: 4, lineHeight: 1.45 }}>
                브라우저 데이터를 지우거나 기기를 잃어버리면 글도 함께 사라집니다. 가끔 백업 파일을 {cloudName()} 등 다른 곳에 저장해 두세요.
              </div>
              <div className="small" style={{ marginTop: 6, color: 'var(--primary)' }}>
                {s.lastBackupAt ? `마지막 백업: ${Formatters.dateTime(s.lastBackupAt)}` : '아직 백업한 적이 없어요'}
              </div>
            </span>
          </button>
          {!isStandalone() && (
            <div className="info-box">
              <b>홈 화면에 추가해서 쓰세요.</b>{' '}
              {isIOS()
                ? 'Safari에서 공유 버튼 → "홈 화면에 추가"를 누르면 앱처럼 열리고, 오래 열지 않아도 글이 지워지지 않아요.'
                : '브라우저 메뉴의 "앱 설치" 또는 "홈 화면에 추가"를 누르면 앱처럼 열려요.'}
            </div>
          )}

          <SectionHeader>화면</SectionHeader>
          <div className="pad" style={{ paddingTop: 4 }}>
            <div className="field-label">테마</div>
            <Segmented<ThemeMode> value={s.themeMode} options={options(THEME_LABEL)} onChange={(v) => void setSettings({ themeMode: v })} />
          </div>

          <SectionHeader>글쓰기</SectionHeader>
          <div className="pad stack" style={{ paddingTop: 4 }}>
            <div>
              <div className="field-label">에디터 글꼴</div>
              <Segmented<FontChoice> value={s.editorFont} options={options(FONT_LABEL)} onChange={(v) => void setSettings({ editorFont: v })} />
            </div>
            <OptionRow label="글자 크기">
              <Stepper label="글자 크기" value={s.editorFontSize} min={EDITOR_FONT_RANGE[0]} max={EDITOR_FONT_RANGE[1]} step={1} onChange={(v) => void setSettings({ editorFontSize: v })} />
            </OptionRow>
            <OptionRow label="줄 간격">
              <Stepper label="줄 간격" value={s.editorLineSpacing} min={1.2} max={2.4} step={0.1} format={(v) => v.toFixed(1)} onChange={(v) => void setSettings({ editorLineSpacing: v })} />
            </OptionRow>
            <OptionRow label="자동 저장" sub="입력을 멈추면 잠시 뒤 저장합니다. 끄더라도 화면을 나가거나 앱이 백그라운드로 갈 때는 항상 저장돼요.">
              <Switch label="자동 저장" checked={s.autosaveEnabled} onChange={(v) => void setSettings({ autosaveEnabled: v })} />
            </OptionRow>
            {s.autosaveEnabled && (
              <OptionRow label="자동 저장 대기 시간">
                <Stepper label="대기 시간" value={s.autosaveDelaySeconds} min={1} max={10} step={1} format={(v) => `${v}초`} onChange={(v) => void setSettings({ autosaveDelaySeconds: v })} />
              </OptionRow>
            )}
          </div>
          <button type="button" className="row" onClick={() => setToolbarOpen(true)}>
            <div className="row-main">
              <div className="row-title">편집 도구 막대</div>
              <div className="row-sub">키보드 위에 보일 버튼 고르기 · {shownTools === toolCount ? '모두 보임' : `${toolCount}개 중 ${shownTools}개 보임`}</div>
            </div>
            <Icon name="KeyboardArrowRight" size={22} className="faint" />
          </button>

          <SectionHeader>읽기 모드</SectionHeader>
          <div className="pad stack" style={{ paddingTop: 4 }}>
            <div>
              <div className="field-label">글꼴</div>
              <Segmented<FontChoice> value={s.readerFont} options={options(FONT_LABEL)} onChange={(v) => void setSettings({ readerFont: v })} />
            </div>
            <div>
              <div className="field-label">배경</div>
              <Segmented<ReaderTheme> value={s.readerTheme} options={options(READER_THEME_LABEL)} onChange={(v) => void setSettings({ readerTheme: v })} />
            </div>
            <OptionRow label="글자 크기">
              <Stepper label="글자 크기" value={s.readerFontSize} min={READER_FONT_RANGE[0]} max={READER_FONT_RANGE[1]} step={1} onChange={(v) => void setSettings({ readerFontSize: v })} />
            </OptionRow>
            <OptionRow label="줄 간격">
              <Stepper label="줄 간격" value={s.readerLineSpacing} min={1.2} max={2.6} step={0.1} format={(v) => v.toFixed(1)} onChange={(v) => void setSettings({ readerLineSpacing: v })} />
            </OptionRow>
            <OptionRow label="좌우 여백">
              <Stepper label="좌우 여백" value={s.readerMarginDp} min={8} max={64} step={4} onChange={(v) => void setSettings({ readerMarginDp: v })} />
            </OptionRow>
            <OptionRow label="최대 읽기 너비" sub="넓은 화면에서 한 줄이 너무 길어지지 않게 합니다.">
              <Stepper label="최대 읽기 너비" value={s.readerMaxWidthDp} min={400} max={1000} step={40} onChange={(v) => void setSettings({ readerMaxWidthDp: v })} />
            </OptionRow>
          </div>

          <SectionHeader>작품</SectionHeader>
          <button type="button" className="row" onClick={editAuthor}>
            <div className="row-main">
              <div className="row-title">작가명</div>
              <div className="row-sub">{s.defaultAuthor ? `${s.defaultAuthor} · PDF 속표지에 들어갑니다` : '설정 안 함 · PDF 속표지에 들어갑니다'}</div>
            </div>
          </button>

          <SectionHeader>데이터</SectionHeader>
          <button type="button" className="row" onClick={() => navigate('/backup')}>
            <div className="row-main">
              <div className="row-title">백업 및 복원</div>
              <div className="row-sub">ZIP 파일로 저장하거나 불러오기 (안드로이드 앱과 호환)</div>
            </div>
          </button>
          <div className="row">
            <div className="row-main">
              <div className="row-title">저장 공간</div>
              <div className="row-sub">
                {storage ? `${Formatters.fileSize(storage.usage)} 사용 중` : '확인하는 중…'}
                {storage?.persisted === true && ' · 자동 삭제 보호됨'}
                {storage?.persisted === false && ' · 브라우저가 공간이 부족하면 지울 수 있어요'}
              </div>
            </div>
          </div>
          <button type="button" className="row" onClick={resetAll}>
            <div className="row-main">
              <div className="row-title" style={{ color: 'var(--error)' }}>
                모든 데이터 삭제
              </div>
              <div className="row-sub">작품·챕터·이미지를 모두 지웁니다</div>
            </div>
          </button>

          <SectionHeader>정보</SectionHeader>
          <button type="button" className="row" onClick={() => navigate('/help')}>
            <div className="row-main">
              <div className="row-title">도움말</div>
              <div className="row-sub">사용법, Markdown 문법, 백업 안내, 아이폰 설치</div>
            </div>
          </button>
          <button type="button" className="row" onClick={() => void alert('오픈소스 라이선스', <Licenses />)}>
            <div className="row-main">
              <div className="row-title">오픈소스 라이선스</div>
            </div>
          </button>
          <div className="pad small muted" style={{ lineHeight: 1.6 }}>
            Writing Studio 웹앱 {APP_VERSION_NAME}
            <br />
            모든 글은 이 기기(브라우저) 안에만 저장됩니다. 서버로 보내지 않아요.
          </div>
        </div>
      </ScrollArea>
      {toolbarOpen && <ToolbarSettingsSheet onClose={() => setToolbarOpen(false)} />}
    </>
  )
}

const LICENSES: [string, string][] = [
  ['React', 'MIT License'],
  ['Dexie.js', 'Apache License 2.0'],
  ['markdown-it', 'MIT License'],
  ['fflate', 'MIT License'],
  ['pdf-lib, @pdf-lib/fontkit', 'MIT License'],
  ['dnd kit', 'MIT License'],
  ['Workbox, vite-plugin-pwa', 'MIT License'],
  ['Material Icons', 'Apache License 2.0'],
  ['나눔명조, 나눔고딕 (NAVER)', 'SIL Open Font License 1.1'],
]

function Licenses() {
  return (
    <div style={{ whiteSpace: 'normal' }}>
      {LICENSES.map(([name, license]) => (
        <div key={name} style={{ marginBottom: 10 }}>
          <div style={{ color: 'var(--on-bg)' }}>{name}</div>
          <div className="small">{license}</div>
        </div>
      ))}
    </div>
  )
}

function useStorageInfo() {
  const [info, setInfo] = useState<{ usage: number; persisted: boolean | null } | null>(null)
  useEffect(() => {
    let alive = true
    ;(async () => {
      const estimate = await navigator.storage?.estimate?.().catch(() => null)
      const persisted = (await navigator.storage?.persisted?.().catch(() => null)) ?? null
      if (alive) setInfo({ usage: estimate?.usage ?? 0, persisted })
    })()
    return () => {
      alive = false
    }
  }, [])
  return info
}
