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

/** 웹앱 test/markdown.test.ts 의 '주소 자동 링크' 와 같은 경우를 확인한다 */
class AutoLinkTest {

    private fun links(md: String): List<Pair<String, String?>> {
        val inline = when (val b = MarkdownParser.parse(md).first()) {
            is MdBlock.Paragraph -> b.text
            is MdBlock.Heading -> b.text
            else -> error("paragraph expected")
        }
        return inline.spans.filter { it.style == InlineStyle.LINK }.map { inline.text.substring(it.start, it.end) to it.url }
    }

    @Test
    fun `plain addresses become links`() {
        assertEquals(listOf("https://example.com/a?b=1#c" to "https://example.com/a?b=1#c"), links("자료: https://example.com/a?b=1#c 참고"))
        assertEquals(listOf("www.naver.com" to "https://www.naver.com"), links("www.naver.com 에서"))
    }

    @Test
    fun `korean after the domain and trailing punctuation are left out`() {
        assertEquals(listOf("https://a.com" to "https://a.com"), links("https://a.com에서 봤다"))
        assertEquals(listOf("https://a.com/x" to "https://a.com/x"), links("여기(https://a.com/x). 끝"))
        val wiki = "https://ko.wikipedia.org/wiki/고양이_(동물)"
        assertEquals(listOf(wiki to wiki), links("$wiki, 그리고"))
        assertEquals(listOf("https://a.com" to "https://a.com"), links("「https://a.com」"))
    }

    @Test
    fun `existing links, code and non addresses are untouched`() {
        assertEquals(listOf("여기" to "https://a.com", "https://b.com" to "https://b.com"), links("[여기](https://a.com) 와 <https://b.com>"))
        assertEquals(emptyList<Pair<String, String?>>(), links("`https://a.com` 코드"))
        assertEquals(emptyList<Pair<String, String?>>(), links("www.x 와 me@www.a.com, README.md, https://"))
    }

    @Test
    fun `links inside bold and around images`() {
        assertEquals(listOf("https://a.com" to "https://a.com"), links("**https://a.com**"))
        val urls = MarkdownParser.parse("앞 https://a.com ![그림](images/x.png) 뒤 www.b.org")
            .filterIsInstance<MdBlock.Paragraph>()
            .flatMap { p -> p.text.spans.map { it.url } }
        assertEquals(listOf("https://a.com", "https://www.b.org"), urls)
    }

    @Test
    fun `character count is unchanged`() {
        assertEquals("https://a.com 참고".length, TextCounter.count("https://a.com 참고").characters)
    }
}
