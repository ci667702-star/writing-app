import { useLiveQuery } from 'dexie-react-hooks'
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { getSettings, updateSettings } from './lib/repo'
import { DEFAULT_SETTINGS, type AppSettings, type FontChoice, type ReaderTheme } from './lib/settings'

const SettingsContext = createContext<AppSettings>(DEFAULT_SETTINGS)
const DarkContext = createContext(false)

function useSystemDark(): boolean {
  const query = '(prefers-color-scheme: dark)'
  const [dark, setDark] = useState(() => window.matchMedia(query).matches)
  useEffect(() => {
    const mq = window.matchMedia(query)
    const on = () => setDark(mq.matches)
    mq.addEventListener('change', on)
    return () => mq.removeEventListener('change', on)
  }, [])
  return dark
}

export function SettingsProvider({ initial, children }: { initial: AppSettings; children: ReactNode }) {
  const settings = useLiveQuery(getSettings, [], initial) ?? initial
  const systemDark = useSystemDark()
  const dark = settings.themeMode === 'DARK' || (settings.themeMode === 'SYSTEM' && systemDark)
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light'
    document.querySelectorAll('meta[name="theme-color"]').forEach((m) => m.remove())
    const meta = document.createElement('meta')
    meta.name = 'theme-color'
    meta.content = dark ? '#121212' : '#F7F7F7'
    document.head.appendChild(meta)
  }, [dark])
  return (
    <SettingsContext.Provider value={settings}>
      <DarkContext.Provider value={dark}>{children}</DarkContext.Provider>
    </SettingsContext.Provider>
  )
}

export const useSettings = () => useContext(SettingsContext)
export const useDark = () => useContext(DarkContext)

export function setSettings(patch: Partial<AppSettings> | ((s: AppSettings) => AppSettings)): Promise<AppSettings> {
  return updateSettings((s) => (typeof patch === 'function' ? patch(s) : { ...s, ...patch }))
}

export function fontFamily(font: FontChoice): string {
  return font === 'SERIF' ? 'var(--font-serif)' : font === 'MONO' ? 'var(--font-mono)' : 'var(--font-sans)'
}

export function resolveReaderTheme(theme: ReaderTheme, dark: boolean): Exclude<ReaderTheme, 'SYSTEM'> {
  return theme === 'SYSTEM' ? (dark ? 'DARK' : 'PAPER') : theme
}
