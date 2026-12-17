package com.writingstudio.feature.editor

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.core.widget.NestedScrollView
import com.writingstudio.core.design.toTypeface
import com.writingstudio.domain.model.FontChoice
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 에디터 표시 설정. 값이 바뀔 때만 EditText 에 적용한다.
 */
data class EditorConfig(
    val font: FontChoice,
    val fontSizeSp: Int,
    val lineSpacing: Float,
    val textColor: Int,
    val hintColor: Int,
    val highlightColor: Int,
)

/**
 * Markdown 원본 편집기.
 *
 * 긴 글과 한글 IME 에서 가장 안정적인 플랫폼 EditText 를 사용한다.
 * - 텍스트의 주인은 EditText 다. Compose 상태로 매 입력마다 되돌려 넣지 않으므로
 *   커서 위치가 초기화되거나 화면이 불필요하게 다시 그려지지 않는다.
 * - 변경은 TextWatcher → ViewModel 로 한 방향으로만 흐른다.
 * - 화면 회전 등으로 View 가 다시 만들어지면 ViewModel 의 최신 텍스트/커서로 복원한다.
 */
@Composable
fun MarkdownEditor(
    controller: MarkdownEditorController,
    initialText: String,
    initialSelection: Pair<Int, Int>,
    config: EditorConfig,
    visible: Boolean,
    onTextChanged: (String) -> Unit,
    onSelectionChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val horizontalPadding = with(density) { 20.dp.roundToPx() }
    val topPadding = with(density) { 12.dp.roundToPx() }
    val bottomPadding = with(density) { 160.dp.roundToPx() }
    val textChanged by rememberUpdatedState(onTextChanged)
    val selectionChanged by rememberUpdatedState(onSelectionChanged)

    AndroidView(
        // View 는 Compose 캔버스에 직접 그려지므로 영역 밖(내비게이션 바 등)으로 글이 새지 않게 자른다
        modifier = modifier.clipToBounds(),
        factory = { context ->
            val editText = WritingEditText(context).apply {
                isSaveEnabled = false // 상태는 ViewModel 이 관리
                background = null
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
                setHorizontallyScrolling(false)
                isVerticalScrollBarEnabled = false
                hint = "여기에 글을 쓰세요…"
                setPadding(horizontalPadding, topPadding, horizontalPadding, bottomPadding)
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                applyConfig(config)
                setText(initialText)
                val length = text?.length ?: 0
                setSelection(initialSelection.first.coerceIn(0, length), initialSelection.second.coerceIn(0, length))
                addTextChangedListener(HistoryWatcher(controller) { textChanged(it) })
                onSelectionChange = { start, end -> selectionChanged(start, end) }
            }
            NestedScrollView(context).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = true
                addView(editText)
                // 키보드가 올라와 화면이 줄어들면 커서가 가려지지 않게
                addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                    if (bottom - top != oldBottom - oldTop && editText.hasFocus()) {
                        editText.post { editText.bringPointIntoView(editText.selectionEnd) }
                    }
                }
                controller.attach(editText)
                if (initialSelection.first > 0) controller.scrollToOffset(initialSelection.first)
            }
        },
        update = { scrollView ->
            controller.editText?.applyConfig(config)
            scrollView.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        },
        onRelease = { controller.detach() },
    )
}

private fun EditText.applyConfig(config: EditorConfig) {
    if (tag == config) return
    tag = config
    typeface = config.font.toTypeface()
    setTextSize(TypedValue.COMPLEX_UNIT_SP, config.fontSizeSp.toFloat())
    // 한글 대체 글꼴은 기본 줄 높이가 커서 배수 방식이면 줄 간격이 과하게 벌어진다.
    // 읽기 모드·PDF 와 같게 '글자 크기 × 줄 간격' 으로 정확히 맞춘다.
    isFallbackLineSpacing = false
    val lineHeightPx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        config.fontSizeSp * config.lineSpacing,
        resources.displayMetrics,
    )
    setLineHeight(lineHeightPx.roundToInt())
    setTextColor(config.textColor)
    setHintTextColor(config.hintColor)
    highlightColor = config.highlightColor
}

internal class WritingEditText(context: Context) : EditText(context) {
    var onSelectionChange: ((Int, Int) -> Unit)? = null

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onSelectionChange?.invoke(selStart, selEnd)
    }
}

/** 모든 텍스트 변경을 실행 취소 기록에 남기고 ViewModel 에 알린다. */
private class HistoryWatcher(
    private val controller: MarkdownEditorController,
    private val onChanged: (String) -> Unit,
) : TextWatcher {
    private var removed = ""

    override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
        removed = if (controller.suppressRecording) "" else s.subSequence(start, start + count).toString()
    }

    override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
        if (!controller.suppressRecording) {
            controller.history.record(start, removed, s.subSequence(start, start + count).toString())
        }
        removed = ""
    }

    override fun afterTextChanged(s: Editable) {
        onChanged(s.toString())
    }
}

/**
 * 툴바, 실행 취소, 찾기 등이 EditText 를 조작하는 창구.
 * 툴바 편집도 일반 입력과 똑같이 TextWatcher 를 거치므로 실행 취소 기록과 저장에 그대로 반영된다.
 */
class MarkdownEditorController(val history: EditHistory) {
    internal var editText: EditText? = null
        private set
    internal var suppressRecording = false
        private set
    private var findSpan: BackgroundColorSpan? = null

    internal fun attach(view: EditText) {
        editText = view
    }

    internal fun detach() {
        editText = null
        findSpan = null
    }

    fun undo() {
        history.undo()?.let(::applyHistoryChange)
    }

    fun redo() {
        history.redo()?.let(::applyHistoryChange)
    }

    private fun applyHistoryChange(change: EditHistory.Change) {
        val et = editText ?: return
        val text = et.text ?: return
        et.clearComposingText()
        val start = change.start.coerceIn(0, text.length)
        val end = (change.start + change.oldLength).coerceIn(start, text.length)
        suppressRecording = true
        try {
            text.replace(start, end, change.newText)
        } finally {
            suppressRecording = false
        }
        et.setSelection(change.cursor.coerceIn(0, text.length))
        restartInput(et)
        et.bringPointIntoView(et.selectionStart)
    }

    private inline fun edit(block: (EditText, Editable, Int, Int) -> Unit) {
        val et = editText ?: return
        val text = et.text ?: return
        et.clearComposingText()
        val a = min(et.selectionStart, et.selectionEnd).coerceIn(0, text.length)
        val b = max(et.selectionStart, et.selectionEnd).coerceIn(0, text.length)
        history.seal()
        block(et, text, a, b)
        history.seal()
        restartInput(et)
        if (!et.hasFocus()) et.requestFocus()
        et.bringPointIntoView(et.selectionEnd)
    }

    /** 본문 전체를 바꾼다 (이전 버전 되돌리기). 실행 취소할 수 있다. @return 적용했는지 */
    fun replaceAll(value: String): Boolean {
        if (editText?.text == null) return false
        edit { et, text, _, _ ->
            text.replace(0, text.length, value)
            et.setSelection(0)
        }
        return true
    }

    /** 커서 위치에 텍스트 삽입 (선택 영역은 대체) */
    fun insert(value: String, cursorOffset: Int = value.length) = edit { et, text, a, b ->
        text.replace(a, b, value)
        et.setSelection((a + cursorOffset).coerceIn(0, text.length))
    }

    /** 선택 영역을 prefix/suffix 로 감싸거나, 이미 감싸져 있으면 해제 */
    fun wrap(prefix: String, suffix: String, placeholder: String) = edit { et, text, a, b ->
        val selected = text.substring(a, b)
        val alreadyWrapped = a >= prefix.length && b + suffix.length <= text.length &&
            text.substring(a - prefix.length, a) == prefix && text.substring(b, b + suffix.length) == suffix
        when {
            alreadyWrapped -> {
                text.replace(a - prefix.length, b + suffix.length, selected)
                et.setSelection(a - prefix.length, b - prefix.length)
            }
            selected.isEmpty() -> {
                text.replace(a, b, prefix + placeholder + suffix)
                et.setSelection(a + prefix.length, a + prefix.length + placeholder.length)
            }
            else -> {
                text.replace(a, b, prefix + selected + suffix)
                et.setSelection(a + prefix.length, a + prefix.length + selected.length)
            }
        }
    }

    /** 선택한 줄들의 머리 기호(인용, 목록)를 넣거나 뺀다 */
    fun toggleLinePrefix(kind: LinePrefix) = edit { et, text, a, b ->
        val lineStart = if (a == 0) 0 else text.lastIndexOf('\n', a - 1) + 1
        val lineEnd = text.indexOf('\n', b).let { if (it < 0) text.length else it }
        val lines = text.substring(lineStart, lineEnd).split('\n')
        val contentLines = lines.filter { it.isNotBlank() }
        val removing = contentLines.isNotEmpty() && contentLines.all { kind.regex.containsMatchIn(it) }
        var number = 0
        val replaced = lines.joinToString("\n") { line ->
            when {
                removing -> line.replaceFirst(kind.regex, "")
                line.isBlank() && lines.size > 1 -> line
                else -> {
                    number++
                    kind.prefix(number) + LinePrefix.stripAny(line)
                }
            }
        }
        text.replace(lineStart, lineEnd, replaced)
        et.setSelection((lineStart + replaced.length).coerceIn(0, text.length))
    }

    /** 현재 줄 제목 단계 순환: 없음 → # → ## → ### → 없음 */
    fun cycleHeading() = edit { et, text, a, _ ->
        val lineStart = if (a == 0) 0 else text.lastIndexOf('\n', a - 1) + 1
        val lineEnd = text.indexOf('\n', a).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val level = Regex("^(#{1,6}) ").find(line)?.groupValues?.get(1)?.length ?: 0
        val body = line.replaceFirst(Regex("^#{1,6} "), "")
        val next = if (level >= 3) body else "#".repeat(level + 1) + " " + body
        text.replace(lineStart, lineEnd, next)
        et.setSelection((lineStart + next.length).coerceIn(0, text.length))
    }

    /** 구분선·이미지·코드 블록처럼 독립된 줄이 필요한 내용 삽입 */
    fun insertBlock(block: String, selectInBlock: IntRange? = null) = edit { et, text, a, b ->
        val before = when {
            a == 0 -> ""
            a >= 2 && text[a - 1] == '\n' && text[a - 2] == '\n' -> ""
            text[a - 1] == '\n' -> "\n"
            else -> "\n\n"
        }
        val after = when {
            b >= text.length -> "\n"
            text[b] == '\n' -> "\n"
            else -> "\n\n"
        }
        val value = before + block + after
        text.replace(a, b, value)
        if (selectInBlock != null) {
            val base = a + before.length
            et.setSelection(base + selectInBlock.first, base + selectInBlock.last + 1)
        } else {
            et.setSelection((a + value.length).coerceIn(0, text.length))
        }
    }

    fun insertCode() {
        val et = editText ?: return
        val a = min(et.selectionStart, et.selectionEnd)
        val b = max(et.selectionStart, et.selectionEnd)
        val selected = et.text?.substring(a, b).orEmpty()
        if (selected.isEmpty() || selected.contains('\n')) {
            val body = selected.ifEmpty { "코드" }
            insertBlock("```\n$body\n```", if (selected.isEmpty()) 4 until 4 + body.length else null)
        } else {
            wrap("`", "`", "코드")
        }
    }

    fun insertLink() = edit { et, text, a, b ->
        val selected = text.substring(a, b)
        if (selected.isEmpty()) {
            val label = "링크 텍스트"
            text.replace(a, b, "[$label](https://)")
            et.setSelection(a + 1, a + 1 + label.length)
        } else {
            val value = "[$selected](https://)"
            text.replace(a, b, value)
            et.setSelection(a + value.length - 1)
        }
    }

    // ---- 찾기 ----

    fun highlight(start: Int, end: Int, color: Int) {
        val et = editText ?: return
        val text = et.text ?: return
        clearHighlight()
        if (start < 0 || end > text.length || start >= end) return
        val span = BackgroundColorSpan(color)
        text.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        findSpan = span
        scrollToOffset(start)
    }

    /**
     * [offset] 위치가 화면 위쪽 1/3 쯤 오도록 바깥 스크롤을 옮긴다.
     * (EditText.bringPointIntoView 는 EditText 에 포커스가 있을 때만 바깥 스크롤을 움직인다)
     */
    fun scrollToOffset(offset: Int) {
        val et = editText ?: return
        et.doOnLayout {
            val layout = et.layout ?: return@doOnLayout
            val scroll = et.parent as? NestedScrollView ?: return@doOnLayout
            val line = layout.getLineForOffset(offset.coerceIn(0, et.length()))
            val y = et.top + et.totalPaddingTop + layout.getLineTop(line)
            scroll.post { scroll.smoothScrollTo(0, (y - scroll.height / 3).coerceAtLeast(0)) }
        }
    }

    /** 맨 위로: 커서를 글 처음으로 옮기고 화면도 맨 위로 */
    fun jumpToStart() = jumpTo(top = true)

    /** 맨 아래로: 커서를 글 끝으로 옮기고 화면도 맨 아래로 (이어 쓰기 편하도록) */
    fun jumpToEnd() = jumpTo(top = false)

    private fun jumpTo(top: Boolean) {
        val et = editText ?: return
        val length = et.text?.length ?: 0
        et.setSelection(if (top) 0 else length)
        val scroll = et.parent as? NestedScrollView ?: return
        scroll.post { scroll.smoothScrollTo(0, if (top) 0 else et.height) }
    }

    fun clearHighlight() {
        val span = findSpan ?: return
        editText?.text?.removeSpan(span)
        findSpan = null
    }

    fun select(start: Int, end: Int) {
        val et = editText ?: return
        val length = et.text?.length ?: 0
        et.requestFocus()
        et.setSelection(start.coerceIn(0, length), end.coerceIn(0, length))
        scrollToOffset(start)
    }

    fun hideKeyboard() {
        val et = editText ?: return
        et.clearFocus()
        et.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(et.windowToken, 0)
    }

    private fun restartInput(et: EditText) {
        et.context.getSystemService(InputMethodManager::class.java)?.restartInput(et)
    }
}

enum class LinePrefix(val regex: Regex, val prefix: (Int) -> String) {
    QUOTE(Regex("^> ?"), { "> " }),
    BULLET(Regex("^[-*+] "), { "- " }),
    NUMBERED(Regex("^\\d+\\. "), { n -> "$n. " }),
    ;

    companion object {
        /** 다른 종류의 머리 기호는 떼고 새 기호를 붙인다 */
        fun stripAny(line: String): String {
            var result = line
            entries.forEach { result = result.replaceFirst(it.regex, "") }
            return result
        }
    }
}
