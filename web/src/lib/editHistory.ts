/**
 * 실행 취소/다시 실행 기록 (안드로이드 앱의 EditHistory 와 같은 규칙).
 * 짧은 시간 안에 이어지는 입력(연속 타이핑, 한글 조합 중 글자 교체, 연속 백스페이스)은
 * 하나로 묶어서 글자 단위가 아닌 '입력 덩어리' 단위로 되돌린다.
 */
export interface Edit {
  start: number
  removed: string
  inserted: string
  timestamp: number
}

/** 적용할 변경: 텍스트의 [start, start + oldLength) 를 newText 로 바꾸고 커서를 cursor 로 */
export interface Change {
  start: number
  oldLength: number
  newText: string
  cursor: number
}

export class EditHistory {
  private undoStack: Edit[] = []
  private redoStack: Edit[] = []
  private sealed = false
  onChanged: (() => void) | null = null

  constructor(
    private readonly maxSteps = 500,
    private readonly mergeWindowMs = 1200,
    private readonly clock: () => number = () => Date.now(),
  ) {}

  get canUndo(): boolean {
    return this.undoStack.length > 0
  }

  get canRedo(): boolean {
    return this.redoStack.length > 0
  }

  record(start: number, removed: string, inserted: string): void {
    if (removed === inserted) return
    this.redoStack = []
    const now = this.clock()
    const last = this.undoStack[this.undoStack.length - 1]
    const merged = last && !this.sealed && now - last.timestamp <= this.mergeWindowMs ? this.merge(last, start, removed, inserted, now) : null
    if (merged) {
      this.undoStack[this.undoStack.length - 1] = merged
    } else {
      this.undoStack.push({ start, removed, inserted, timestamp: now })
      while (this.undoStack.length > this.maxSteps) this.undoStack.shift()
    }
    // 줄바꿈을 입력하면 다음 입력부터는 새 덩어리
    this.sealed = inserted.endsWith('\n')
    this.onChanged?.()
  }

  private merge(last: Edit, start: number, removed: string, inserted: string, now: number): Edit | null {
    const lastEnd = last.start + last.inserted.length
    if (start >= last.start && start + removed.length <= lastEnd) {
      const rel = start - last.start
      const combined = last.inserted.slice(0, rel) + inserted + last.inserted.slice(rel + removed.length)
      return { start: last.start, removed: last.removed, inserted: combined, timestamp: now }
    }
    if (inserted === '' && last.inserted === '') {
      if (start + removed.length === last.start) return { start, removed: removed + last.removed, inserted: '', timestamp: now }
      if (start === last.start) return { start, removed: last.removed + removed, inserted: '', timestamp: now }
    }
    return null
  }

  undo(): Change | null {
    const edit = this.undoStack.pop()
    if (!edit) return null
    this.redoStack.push(edit)
    this.sealed = true
    this.onChanged?.()
    return { start: edit.start, oldLength: edit.inserted.length, newText: edit.removed, cursor: edit.start + edit.removed.length }
  }

  redo(): Change | null {
    const edit = this.redoStack.pop()
    if (!edit) return null
    this.undoStack.push(edit)
    this.sealed = true
    this.onChanged?.()
    return { start: edit.start, oldLength: edit.removed.length, newText: edit.inserted, cursor: edit.start + edit.inserted.length }
  }

  /** 다음 기록은 이전 기록과 합치지 않는다 (툴바 서식 등 의미 단위 구분용) */
  seal(): void {
    this.sealed = true
  }

  clear(): void {
    this.undoStack = []
    this.redoStack = []
    this.sealed = false
    this.onChanged?.()
  }
}

/** 두 텍스트의 차이를 (시작, 지워진 글자, 들어온 글자) 하나로 구한다. 커서 위치를 힌트로 쓴다. */
export function diffText(before: string, after: string, cursorAfter?: number): { start: number; removed: string; inserted: string } | null {
  if (before === after) return null
  let start = 0
  const minLen = Math.min(before.length, after.length)
  const limit = cursorAfter != null ? Math.min(minLen, cursorAfter) : minLen
  while (start < limit && before.charCodeAt(start) === after.charCodeAt(start)) start++
  let endB = before.length
  let endA = after.length
  while (endB > start && endA > start && before.charCodeAt(endB - 1) === after.charCodeAt(endA - 1)) {
    endB--
    endA--
  }
  return { start, removed: before.slice(start, endB), inserted: after.slice(start, endA) }
}
