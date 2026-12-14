package com.writingstudio.core.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `heading and inline styles`() {
        val blocks = MarkdownParser.parse("# 제목\n\n**굵게** 그리고 *기울임* ~~취소~~")
        assertEquals(MdBlock.Heading(1, MdInline("제목")), blocks[0])
        val para = blocks[1] as MdBlock.Paragraph
        assertEquals("굵게 그리고 기울임 취소", para.text.text)
        val styles = para.text.spans.map { it.style to para.text.text.substring(it.start, it.end) }
        assertTrue(InlineStyle.BOLD to "굵게" in styles)
        assertTrue(InlineStyle.ITALIC to "기울임" in styles)
        assertTrue(InlineStyle.STRIKE to "취소" in styles)
    }

    @Test
    fun `single newline is kept as a line break`() {
        val para = MarkdownParser.parse("\"안녕.\"\n\"응, 안녕.\"").single() as MdBlock.Paragraph
        assertEquals("\"안녕.\"\n\"응, 안녕.\"", para.text.text)
    }

    @Test
    fun `image inside a paragraph becomes its own block`() {
        val blocks = MarkdownParser.parse("앞 문장\n![삽화](images/abc.jpg)\n뒤 문장")
        val image = blocks.filterIsInstance<MdBlock.Image>().single()
        assertEquals("images/abc.jpg", image.source)
        assertEquals("삽화", image.alt)
        val texts = blocks.filterIsInstance<MdBlock.Paragraph>().map { it.text.text }
        assertEquals(listOf("앞 문장", "뒤 문장"), texts)
    }

    @Test
    fun `rule, quote and ordered list`() {
        val blocks = MarkdownParser.parse("가\n\n---\n\n> 인용\n\n3. 셋\n4. 넷")
        assertEquals(MdBlock.Rule, blocks[1])
        val quote = blocks[2] as MdBlock.Quote
        assertEquals("인용", (quote.blocks.single() as MdBlock.Paragraph).text.text)
        val list = blocks[3] as MdBlock.ListBlock
        assertTrue(list.ordered)
        assertEquals(3, list.start)
        assertEquals(2, list.items.size)
    }

    @Test
    fun `blank input gives no blocks`() {
        assertTrue(MarkdownParser.parse("  \n\n ").isEmpty())
    }
}

class TextCounterTest {

    @Test
    fun `markdown symbols are not counted`() {
        val stats = TextCounter.count("**안녕** 하세요")
        assertEquals(6, stats.characters) // 안 녕 ' ' 하 세 요
        assertEquals(5, stats.charactersNoSpaces)
        assertEquals(2, stats.words)
        assertEquals("**안녕** 하세요".length, stats.markdownLength)
    }

    @Test
    fun `images, rules and link targets are not counted`() {
        val stats = TextCounter.count("글\n\n![이미지](images/a.jpg)\n\n---\n\n[링크](https://example.com/very/long)")
        assertEquals(3, stats.characters) // 글 + 링크
    }

    @Test
    fun `line breaks are not counted and emoji counts once`() {
        assertEquals(2, TextCounter.count("가\n나").characters)
        assertEquals(1, TextCounter.count("😀").characters)
    }

    @Test
    fun `empty text`() {
        assertEquals(0, TextCounter.count("").characters)
        assertEquals(0, TextCounter.count("   ").paragraphs)
    }
}

class ImageReferencesTest {

    @Test
    fun `extracts app image paths`() {
        val md = "![a](images/1111-aaaa.jpg) 글 ![b](images/b.png) ![c](https://x.com/c.png)"
        assertEquals(setOf("images/1111-aaaa.jpg", "images/b.png"), ImageReferences.extract(md))
    }

    @Test
    fun `rejects unsafe paths`() {
        assertTrue(ImageReferences.isSafeRelativePath("images/abc-1.jpg"))
        assertFalse(ImageReferences.isSafeRelativePath("../images/a.jpg"))
        assertFalse(ImageReferences.isSafeRelativePath("images/../db"))
        assertFalse(ImageReferences.isSafeRelativePath("/images/a.jpg"))
        assertFalse(ImageReferences.isSafeRelativePath("images/sub/a.jpg"))
    }
}
