/** 홈 화면에 추가한 앱으로 열렸는지 */
export function isStandalone(): boolean {
  return (
    window.matchMedia?.('(display-mode: standalone)').matches === true ||
    (navigator as Navigator & { standalone?: boolean }).standalone === true
  )
}

/** 맨 위로·맨 아래로 이동 방식 ('동작 줄이기'를 켰으면 바로 이동) */
export function scrollBehavior(): ScrollBehavior {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'
}

export function isIOS(): boolean {
  return /iP(hone|od|ad)/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
}

/** 백업 파일을 둘 만한 클라우드 이름 (안내 문구용) */
export function cloudName(): string {
  return isIOS() ? 'iCloud Drive' : 'Google Drive'
}

export const APP_VERSION_NAME = '1.0.0'
