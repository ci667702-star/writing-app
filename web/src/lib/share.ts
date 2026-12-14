/**
 * 만든 파일을 내보내기. 아이폰에서는 공유 시트(파일에 저장·메일·메신저),
 * 그 밖에는 다운로드.
 * 공유 시트는 사용자가 막 누른 순간에만 열 수 있어서, 파일을 먼저 만들어 두고 버튼을 한 번 더 누르게 한다.
 */
export function canShareFile(file: File): boolean {
  try {
    return typeof navigator.canShare === 'function' && navigator.canShare({ files: [file] })
  } catch {
    return false
  }
}

/** @return 공유했으면 true, 사용자가 닫았으면 false */
export async function shareFile(file: File, title: string): Promise<boolean> {
  try {
    await navigator.share({ files: [file], title })
    return true
  } catch (e) {
    if ((e as Error).name === 'AbortError') return false
    throw e
  }
}

export function downloadFile(file: File): void {
  const url = URL.createObjectURL(file)
  const a = document.createElement('a')
  a.href = url
  a.download = file.name
  a.rel = 'noopener'
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 60_000)
}

/**
 * 새 창(탭)에서 열기. PDF 는 브라우저의 보기 화면이 열린다.
 * 앱 화면 자체를 파일로 바꾸지는 않는다 (홈 화면 앱에서는 돌아올 방법이 없어진다).
 * @return 열었으면 true, 브라우저가 막았으면 false
 */
export function openFile(file: File): boolean {
  const url = URL.createObjectURL(file)
  const w = window.open(url, '_blank')
  setTimeout(() => URL.revokeObjectURL(url), 5 * 60_000)
  return w != null
}
