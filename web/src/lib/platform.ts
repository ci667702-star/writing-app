/** 홈 화면에 추가한 앱으로 열렸는지 */
export function isStandalone(): boolean {
  return (
    window.matchMedia?.('(display-mode: standalone)').matches === true ||
    (navigator as Navigator & { standalone?: boolean }).standalone === true
  )
}

export function isIOS(): boolean {
  return /iP(hone|od|ad)/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
}

/** 백업 파일을 둘 만한 클라우드 이름 (안내 문구용) */
export function cloudName(): string {
  return isIOS() ? 'iCloud Drive' : 'Google Drive'
}

export const APP_VERSION_NAME = '1.0.0'
