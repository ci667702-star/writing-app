/**
 * textarea 안 특정 글자의 세로 위치를 잰다.
 * 같은 모양의 보이지 않는 div 에 글을 넣고 표시 요소의 위치를 읽는 방식.
 */
const COPY = [
  'boxSizing',
  'width',
  'paddingTop',
  'paddingRight',
  'paddingBottom',
  'paddingLeft',
  'borderTopWidth',
  'borderRightWidth',
  'borderBottomWidth',
  'borderLeftWidth',
  'fontFamily',
  'fontSize',
  'fontWeight',
  'fontStyle',
  'letterSpacing',
  'lineHeight',
  'tabSize',
  'textTransform',
  'wordSpacing',
  'whiteSpace',
  'wordBreak',
  'overflowWrap',
  'scrollbarGutter',
] as const

export function offsetTopInTextarea(ta: HTMLTextAreaElement, offset: number): number {
  const style = getComputedStyle(ta)
  const div = document.createElement('div')
  for (const k of COPY) (div.style as unknown as Record<string, string>)[k] = style[k as keyof CSSStyleDeclaration] as string
  div.style.position = 'absolute'
  div.style.visibility = 'hidden'
  div.style.top = '0'
  div.style.left = '-9999px'
  div.style.height = 'auto'
  div.style.overflow = 'hidden'
  div.style.width = `${ta.clientWidth}px`
  div.style.boxSizing = 'border-box'
  div.textContent = ta.value.slice(0, offset)
  const marker = document.createElement('span')
  marker.textContent = '​'
  div.appendChild(marker)
  document.body.appendChild(div)
  const top = marker.offsetTop
  document.body.removeChild(div)
  return top
}

/** 글자 위치가 화면 위쪽 1/3 쯤 오도록 스크롤 */
export function scrollTextareaTo(ta: HTMLTextAreaElement, offset: number): void {
  const top = offsetTopInTextarea(ta, offset)
  ta.scrollTop = Math.max(0, top - ta.clientHeight / 3)
}
