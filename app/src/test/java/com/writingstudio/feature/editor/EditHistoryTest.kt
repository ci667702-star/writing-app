package com.writingstudio.feature.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {
    private var now = 0L
    private val history = EditHistory(maxSteps = 5, mergeWindowMillis = 1_000, clock = { now })

    @Test
    fun `continuous typing is undone as one chunk`() {
        history.record(0, "", "a")
        now += 100
        history.record(1, "", "b")
        now += 100
        history.record(2, "", "c")

        assertEquals(EditHistory.Change(0, 3, "", 0), history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun `typing after a pause starts a new chunk`() {
        history.record(0, "", "a")
        now += 5_000
        history.record(1, "", "b")

        assertEquals(EditHistory.Change(1, 1, "", 1), history.undo())
        assertEquals(EditHistory.Change(0, 1, "", 0), history.undo())
    }

    @Test
    fun `newline seals the chunk`() {
        history.record(0, "", "첫 줄\n")
        now += 10
        history.record(4, "", "둘")

        assertEquals(EditHistory.Change(4, 1, "", 4), history.undo())
        assertEquals(EditHistory.Change(0, 4, "", 0), history.undo())
    }

    @Test
    fun `hangul composition replacement merges into one edit`() {
        // IME 가 조합 중인 글자를 계속 교체한다: ㄱ → 가 → 각
        history.record(0, "", "ㄱ")
        now += 50
        history.record(0, "ㄱ", "가")
        now += 50
        history.record(0, "가", "각")

        assertEquals(EditHistory.Change(0, 1, "", 0), history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun `consecutive backspaces merge and restore the deleted text`() {
        // "abcd" 에서 d, c 를 차례로 지움
        history.seal()
        history.record(3, "d", "")
        now += 100
        history.record(2, "c", "")

        assertEquals(EditHistory.Change(2, 0, "cd", 4), history.undo())
    }

    @Test
    fun `redo reapplies and new input clears redo`() {
        history.record(0, "", "hello")
        val undo = history.undo()
        assertEquals(EditHistory.Change(0, 5, "", 0), undo)
        assertTrue(history.canRedo)

        assertEquals(EditHistory.Change(0, 0, "hello", 5), history.redo())
        history.undo()
        history.record(0, "", "x")
        assertFalse(history.canRedo)
        assertNull(history.redo())
    }

    @Test
    fun `history is capped at maxSteps`() {
        repeat(8) { i ->
            history.seal()
            history.record(i, "", "x")
        }
        var count = 0
        while (history.undo() != null) count++
        assertEquals(5, count)
    }

    @Test
    fun `identical replacement is ignored`() {
        history.record(0, "a", "a")
        assertFalse(history.canUndo)
    }
}
