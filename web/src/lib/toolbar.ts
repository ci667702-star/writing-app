import type { IconName } from '../ui/iconPaths'
import { SYMBOLS } from './editorOps'

/**
 * 에디터 도구 막대에 놓을 수 있는 버튼 목록.
 * id 는 설정(editorToolbarHidden)과 백업 파일에 그대로 저장되며 안드로이드 앱(ToolbarTools.kt)과 같다.
 */
export interface ToolDef {
  id: string
  label: string
  icon?: IconName
}

export const FORMAT_TOOLS: ToolDef[] = [
  { id: 'heading', label: '제목', icon: 'Title' },
  { id: 'bold', label: '굵게', icon: 'FormatBold' },
  { id: 'italic', label: '기울임', icon: 'FormatItalic' },
  { id: 'strike', label: '취소선', icon: 'FormatStrikethrough' },
  { id: 'quote', label: '인용', icon: 'FormatQuote' },
  { id: 'bullet', label: '목록', icon: 'FormatListBulleted' },
  { id: 'numbered', label: '번호 목록', icon: 'FormatListNumbered' },
  { id: 'code', label: '코드', icon: 'Code' },
  { id: 'link', label: '링크', icon: 'Link' },
  { id: 'image', label: '이미지', icon: 'Image' },
  { id: 'rule', label: '구분선', icon: 'HorizontalRule' },
]

export const SYMBOL_TOOLS: (ToolDef & { open: string; close?: string })[] = SYMBOLS.map((s) => ({ id: `sym:${s.open}`, ...s }))

/** 도구 막대 오른쪽 끝에 늘 붙어 있는 이동 버튼 */
export const MOVE_TOOLS: ToolDef[] = [
  { id: 'top', label: '맨 위로', icon: 'VerticalAlignTop' },
  { id: 'bottom', label: '맨 아래로', icon: 'VerticalAlignBottom' },
]

/** 버튼 하나를 숨기거나 다시 보인다 */
export function toggleTool(hidden: string[], id: string): string[] {
  return hidden.includes(id) ? hidden.filter((x) => x !== id) : [...hidden, id]
}

/** 버튼 묶음을 한꺼번에 보이거나 숨긴다 */
export function showTools(hidden: string[], ids: string[], show: boolean): string[] {
  const rest = hidden.filter((x) => !ids.includes(x))
  return show ? rest : [...rest, ...ids]
}

/** 설정에 저장된 '숨긴 버튼' 목록을 정리한다 (모르는 id 는 다음 버전을 위해 남겨 둔다) */
export function decodeHiddenTools(raw: unknown): string[] {
  if (!Array.isArray(raw)) return []
  return [...new Set(raw.filter((v): v is string => typeof v === 'string' && v.length > 0 && v.length <= 32))].slice(0, 200)
}
