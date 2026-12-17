package com.writingstudio.core.markdown

/**
 * 본문에 그냥 적은 주소(https://…, www.…)도 누를 수 있게 LINK 구간을 더한다.
 * 웹앱(web/src/lib/markdown.ts 의 linkify)과 같은 규칙이다.
 * - 도메인에는 영문·숫자만 받는다: "https://a.com에서" 는 a.com 까지만 링크.
 * - 경로(/ 뒤)에는 한글도 받는다: https://namu.wiki/w/고양이
 * - 끝에 붙은 문장 부호(. , ) 」 등)는 뺀다. 괄호는 짝이 맞으면 남긴다.
 */
object AutoLink {

    /** 경로에 넣지 않는 글자: 공백류와 < > " (웹앱의 정규식과 같은 목록) */
    private val pathStop: String = (
        listOf(0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x20, 0x3C, 0x3E, 0x22, 0xA0, 0x1680, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000, 0xFEFF) +
            (0x2000..0x200B)
        ).joinToString("") { "\\x{" + Integer.toHexString(it) + "}" }

    private val pattern = Regex(
        "(?:https?://|www\\.)[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*(?::[0-9]{1,5})?(?:[/?#][^$pathStop]*)?",
        RegexOption.IGNORE_CASE,
    )
    private val wwwHost = Regex("^www\\.[A-Za-z0-9-]+\\.[A-Za-z0-9]", RegexOption.IGNORE_CASE)
    private val httpHost = Regex("^https?://[A-Za-z0-9]", RegexOption.IGNORE_CASE)

    private val trailing = setOf('.', ',', ';', ':', '!', '?', '\'', '"', '’', '”', '」', '』', '…', '·')
    private val closers = mapOf(')' to '(', ']' to '[', '}' to '{')

    fun apply(inline: MdInline): MdInline {
        val text = inline.text
        if (!text.contains("http://", true) && !text.contains("https://", true) && !text.contains("www.", true)) return inline
        val blocked = inline.spans.filter { it.style == InlineStyle.LINK || it.style == InlineStyle.CODE }
        val added = mutableListOf<MdSpan>()
        for (match in pattern.findAll(text)) {
            val start = match.range.first
            if (start > 0 && blocksStart(text[start - 1])) continue
            val raw = trimEnd(match.value)
            val www = raw.startsWith("www.", ignoreCase = true)
            if (www && !wwwHost.containsMatchIn(raw)) continue
            if (!www && !httpHost.containsMatchIn(raw)) continue
            val end = start + raw.length
            if (blocked.any { it.start < end && it.end > start }) continue
            added += MdSpan(start, end, InlineStyle.LINK, if (www) "https://$raw" else raw)
        }
        return if (added.isEmpty()) inline else inline.copy(spans = inline.spans + added)
    }

    /** 바로 앞 글자가 이런 것이면 주소의 시작이 아니다 (me@www.a.com, abc.www.x 등) */
    private fun blocksStart(c: Char): Boolean =
        c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '@' || c == '.' || c == '_' || c == '/' || c == '-'

    private fun trimEnd(s: String): String {
        var end = s.length
        while (end > 0) {
            val c = s[end - 1]
            val opener = closers[c]
            if (opener != null) {
                val head = s.substring(0, end)
                if (head.count { it == opener } >= head.count { it == c }) break
                end--
            } else if (c in trailing) {
                end--
            } else {
                break
            }
        }
        return s.substring(0, end)
    }
}
