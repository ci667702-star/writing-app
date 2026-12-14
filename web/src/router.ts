import { useSyncExternalStore } from 'react'

/**
 * 주소 뒤 # 을 쓰는 간단한 라우터 (정적 호스팅에서도 새로고침이 된다).
 * 예: #/book/<id>, #/editor/<chapterId>?at=120
 */
export interface Route {
  path: string
  parts: string[]
  query: URLSearchParams
}

function parse(): Route {
  const raw = location.hash.replace(/^#/, '') || '/'
  const [path, search = ''] = raw.split('?')
  return { path, parts: path.split('/').filter(Boolean).map(decodeURIComponent), query: new URLSearchParams(search) }
}

let current = parse()
const listeners = new Set<() => void>()

window.addEventListener('hashchange', () => {
  current = parse()
  listeners.forEach((l) => l())
})

function depth(): number {
  return (history.state as { depth?: number } | null)?.depth ?? 0
}

// 처음 열었을 때 깊이 0 으로 표시
if (history.state?.depth == null) history.replaceState({ depth: 0 }, '')

export function useRoute(): Route {
  return useSyncExternalStore(
    (cb) => {
      listeners.add(cb)
      return () => listeners.delete(cb)
    },
    () => current,
  )
}

export function navigate(to: string): void {
  const target = '#' + to
  if (location.hash === target) return
  history.pushState({ depth: depth() + 1 }, '', target)
  current = parse()
  listeners.forEach((l) => l())
}

export function replace(to: string): void {
  history.replaceState({ depth: depth() }, '', '#' + to)
  current = parse()
  listeners.forEach((l) => l())
}

/** 뒤로 가기. 앱 안에서 들어온 기록이 없으면 fallback 으로 바꾼다. */
export function goBack(fallback = '/'): void {
  if (depth() > 0) history.back()
  else replace(fallback)
}

// ---------------------------------------------------------------- 화면 사이 결과 전달

const results = new Map<string, unknown>()

export function setResult(key: string, value: unknown): void {
  results.set(key, value)
}

export function takeResult<T>(key: string): T | undefined {
  const v = results.get(key) as T | undefined
  results.delete(key)
  return v
}

// ---------------------------------------------------------------- 스크롤 위치 기억

const scrollPositions = new Map<string, number>()

export function rememberScroll(key: string, top: number): void {
  scrollPositions.set(key, top)
}

export function savedScroll(key: string): number {
  return scrollPositions.get(key) ?? 0
}
