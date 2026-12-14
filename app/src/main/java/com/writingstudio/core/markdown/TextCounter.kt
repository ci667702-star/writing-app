package com.writingstudio.core.markdown

/**
 * 글자 수 통계.
 * - [characters]: 본문 글자 수(공백 포함, 줄바꿈 제외). Markdown 기호·링크 주소·이미지 경로는 세지 않는다.
 * - [charactersNoSpaces]: 공백 제외 글자 수
 * - [markdownLength]: Markdown 원본 길이 (기호 포함). 위 값들과 혼동하지 않도록 따로 둔다.
 */
data class TextStats(
    val characters: Int,
    val charactersNoSpaces: Int,
    val words: Int,
    val paragraphs: Int,
    val markdownLength: Int,
) {
    companion object {
        val EMPTY = TextStats(0, 0, 0, 0, 0)
    }
}

object TextCounter {

    fun count(markdown: String): TextStats {
        if (markdown.isBlank()) return TextStats(0, 0, 0, 0, markdown.length)
        val acc = Accumulator()
        acc.visit(MarkdownParser.parse(markdown))
        return TextStats(acc.characters, acc.noSpaces, acc.words, acc.paragraphs, markdown.length)
    }

    private class Accumulator {
        var characters = 0
        var noSpaces = 0
        var words = 0
        var paragraphs = 0

        fun visit(blocks: List<MdBlock>) {
            for (block in blocks) {
                when (block) {
                    is MdBlock.Heading -> text(block.text.text)
                    is MdBlock.Paragraph -> text(block.text.text)
                    is MdBlock.Quote -> visit(block.blocks)
                    is MdBlock.ListBlock -> block.items.forEach { visit(it) }
                    is MdBlock.CodeBlock -> text(block.code)
                    is MdBlock.Image, MdBlock.Rule -> Unit
                }
            }
        }

        private fun text(value: String) {
            if (value.isBlank()) return
            paragraphs++
            var inWord = false
            var i = 0
            while (i < value.length) {
                val cp = value.codePointAt(i)
                i += Character.charCount(cp)
                if (cp == '\n'.code || cp == '\r'.code) {
                    inWord = false
                    continue
                }
                characters++
                if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                    inWord = false
                } else {
                    noSpaces++
                    if (!inWord) {
                        words++
                        inWord = true
                    }
                }
            }
        }
    }
}
