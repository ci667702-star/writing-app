package com.writingstudio.core.markdown

/**
 * 화면(Compose)과 PDF 가 함께 쓰는 Markdown 중간 표현.
 * 원본 Markdown 은 그대로 두고, 표시할 때마다 이 모델로 변환한다.
 */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: MdInline) : MdBlock
    data class Paragraph(val text: MdInline) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class ListBlock(val ordered: Boolean, val start: Int, val items: List<List<MdBlock>>) : MdBlock
    data class CodeBlock(val code: String, val info: String?) : MdBlock
    data class Image(val source: String, val alt: String, val title: String?) : MdBlock
    data object Rule : MdBlock
}

enum class InlineStyle { BOLD, ITALIC, STRIKE, CODE, LINK }

data class MdSpan(val start: Int, val end: Int, val style: InlineStyle, val url: String? = null)

/** 일반 텍스트 + 스타일 구간. AnnotatedString(화면)과 Spannable(PDF)로 각각 변환된다. */
data class MdInline(val text: String, val spans: List<MdSpan> = emptyList()) {

    /** 앞뒤 공백/줄바꿈을 잘라내고 스타일 구간을 맞춰 옮긴다. */
    fun trimmed(): MdInline {
        var start = 0
        var end = text.length
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start == 0 && end == text.length) return this
        val newSpans = spans.mapNotNull { s ->
            val ns = (s.start - start).coerceIn(0, end - start)
            val ne = (s.end - start).coerceIn(0, end - start)
            if (ne > ns) s.copy(start = ns, end = ne) else null
        }
        return MdInline(text.substring(start, end), newSpans)
    }
}
