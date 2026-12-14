package com.writingstudio.feature.editor

/**
 * 실행 취소/다시 실행 기록.
 *
 * 텍스트 변경을 (위치, 지워진 글자, 들어온 글자)로 기록한다. 짧은 시간 안에 이어지는 입력
 * (연속 타이핑, 한글 조합 중 글자 교체, 연속 백스페이스)은 하나로 묶어서 글자 단위가 아닌
 * '입력 덩어리' 단위로 되돌린다. View 를 참조하지 않으므로 ViewModel 에 두어 화면 회전에도 유지된다.
 */
class EditHistory(
    private val maxSteps: Int = 500,
    private val mergeWindowMillis: Long = 1_200,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Edit(val start: Int, val removed: String, val inserted: String, val timestamp: Long)

    /** 적용할 변경: 텍스트의 [start, start + oldLength) 를 [newText] 로 바꾸고 커서를 [cursor] 로 */
    data class Change(val start: Int, val oldLength: Int, val newText: String, val cursor: Int)

    private val undoStack = ArrayDeque<Edit>()
    private val redoStack = ArrayDeque<Edit>()
    private var sealed = false

    var onChanged: (() -> Unit)? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(start: Int, removed: String, inserted: String) {
        if (removed == inserted) return
        redoStack.clear()
        val now = clock()
        val last = undoStack.lastOrNull()
        val merged = if (last != null && !sealed && now - last.timestamp <= mergeWindowMillis) {
            merge(last, start, removed, inserted, now)
        } else {
            null
        }
        if (merged != null) {
            undoStack.removeLastOrNull()
            undoStack.addLast(merged)
        } else {
            undoStack.addLast(Edit(start, removed, inserted, now))
            while (undoStack.size > maxSteps) undoStack.removeFirstOrNull()
        }
        // 줄바꿈을 입력하면 다음 입력부터는 새 덩어리
        sealed = inserted.endsWith("\n")
        onChanged?.invoke()
    }

    private fun merge(last: Edit, start: Int, removed: String, inserted: String, now: Long): Edit? {
        val lastEnd = last.start + last.inserted.length
        // 직전에 입력한 구간 안(또는 끝)에서 일어난 변경: 이어서 타이핑, 한글 조합 교체, 방금 친 글자 지우기
        if (start >= last.start && start + removed.length <= lastEnd) {
            val rel = start - last.start
            val combined = last.inserted.substring(0, rel) + inserted + last.inserted.substring(rel + removed.length)
            return Edit(last.start, last.removed, combined, now)
        }
        if (inserted.isEmpty() && last.inserted.isEmpty()) {
            // 연속 백스페이스
            if (start + removed.length == last.start) return Edit(start, removed + last.removed, "", now)
            // 연속 Delete
            if (start == last.start) return Edit(start, last.removed + removed, "", now)
        }
        return null
    }

    fun undo(): Change? {
        val edit = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(edit)
        sealed = true
        onChanged?.invoke()
        return Change(edit.start, edit.inserted.length, edit.removed, edit.start + edit.removed.length)
    }

    fun redo(): Change? {
        val edit = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(edit)
        sealed = true
        onChanged?.invoke()
        return Change(edit.start, edit.removed.length, edit.inserted, edit.start + edit.inserted.length)
    }

    /** 다음 기록은 이전 기록과 합치지 않는다 (툴바 서식 적용 등 의미 단위 구분용) */
    fun seal() {
        sealed = true
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        sealed = false
        onChanged?.invoke()
    }
}
