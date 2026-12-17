package com.writingstudio.core.markdown

import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

/**
 * CommonMark(+취소선) 파서.
 *
 * 글쓰기 앱 특성상 한 번의 엔터(soft line break)도 줄바꿈으로 표시한다.
 * (표준 Markdown 은 공백으로 합치지만, 소설의 대사 줄바꿈이 사라지는 것을 막기 위함)
 */
object MarkdownParser {

    private val parser: Parser = Parser.builder()
        .extensions(listOf(StrikethroughExtension.create()))
        .build()

    fun parse(markdown: String): List<MdBlock> {
        if (markdown.isBlank()) return emptyList()
        val document = parser.parse(markdown)
        return convertChildren(document)
    }

    private fun convertChildren(parent: Node): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        var node = parent.firstChild
        while (node != null) {
            convertBlock(node, out)
            node = node.next
        }
        return out
    }

    private fun convertBlock(node: Node, out: MutableList<MdBlock>) {
        when (node) {
            is Heading -> out += MdBlock.Heading(node.level, InlineBuilder().apply { appendChildren(node) }.build().trimmed())
            is Paragraph -> splitParagraph(node, out)
            is BlockQuote -> out += MdBlock.Quote(convertChildren(node))
            is BulletList -> out += MdBlock.ListBlock(ordered = false, start = 1, items = listItems(node))
            is OrderedList -> out += MdBlock.ListBlock(
                ordered = true,
                start = node.markerStartNumber ?: 1,
                items = listItems(node),
            )
            is FencedCodeBlock -> out += MdBlock.CodeBlock(node.literal.orEmpty().trimEnd('\n'), node.info?.takeIf { it.isNotBlank() })
            is IndentedCodeBlock -> out += MdBlock.CodeBlock(node.literal.orEmpty().trimEnd('\n'), null)
            is ThematicBreak -> out += MdBlock.Rule
            is HtmlBlock -> out += MdBlock.Paragraph(MdInline(node.literal.orEmpty().trimEnd('\n')))
            else -> if (node.firstChild != null) out += convertChildren(node)
        }
    }

    private fun listItems(list: Node): List<List<MdBlock>> {
        val items = mutableListOf<List<MdBlock>>()
        var child = list.firstChild
        while (child != null) {
            if (child is ListItem) items += convertChildren(child)
            child = child.next
        }
        return items
    }

    /** 문단 안의 이미지는 독립된 블록으로 꺼내서, 앞뒤 텍스트를 별도 문단으로 나눈다. */
    private fun splitParagraph(paragraph: Paragraph, out: MutableList<MdBlock>) {
        val builder = InlineBuilder()
        builder.imageHandler = { image ->
            val before = builder.buildAndReset().trimmed()
            if (before.text.isNotEmpty()) out += MdBlock.Paragraph(before)
            out += MdBlock.Image(
                source = image.destination.orEmpty(),
                alt = altText(image),
                title = image.title?.takeIf { it.isNotBlank() },
            )
        }
        builder.appendChildren(paragraph)
        val rest = builder.build().trimmed()
        if (rest.text.isNotEmpty()) out += MdBlock.Paragraph(rest)
    }

    internal fun altText(node: Node): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            var c = n.firstChild
            while (c != null) {
                when (c) {
                    is Text -> sb.append(c.literal)
                    is Code -> sb.append(c.literal)
                    else -> walk(c)
                }
                c = c.next
            }
        }
        walk(node)
        return sb.toString()
    }

    private class InlineBuilder {
        private val sb = StringBuilder()
        private val spans = mutableListOf<MdSpan>()
        private var depth = 0

        /** 최상위(서식 밖) 이미지를 만나면 호출된다. null 이면 대체 텍스트를 넣는다. */
        var imageHandler: ((Image) -> Unit)? = null

        fun appendChildren(node: Node) {
            var child = node.firstChild
            while (child != null) {
                append(child)
                child = child.next
            }
        }

        private fun append(node: Node) {
            when (node) {
                is Text -> sb.append(node.literal)
                is SoftLineBreak, is HardLineBreak -> sb.append('\n')
                is Code -> styled(InlineStyle.CODE) { sb.append(node.literal) }
                is Emphasis -> styled(InlineStyle.ITALIC) { appendChildren(node) }
                is StrongEmphasis -> styled(InlineStyle.BOLD) { appendChildren(node) }
                is Strikethrough -> styled(InlineStyle.STRIKE) { appendChildren(node) }
                is Link -> styled(InlineStyle.LINK, node.destination) { appendChildren(node) }
                is Image -> {
                    val handler = imageHandler
                    if (handler != null && depth == 0) handler(node) else sb.append(altText(node))
                }
                is HtmlInline -> sb.append(node.literal)
                else -> appendChildren(node)
            }
        }

        private inline fun styled(style: InlineStyle, url: String? = null, block: () -> Unit) {
            val start = sb.length
            depth++
            block()
            depth--
            if (sb.length > start) spans += MdSpan(start, sb.length, style, url)
        }

        /** 글자와 서식 구간을 묶고, 그냥 적은 주소에 링크를 더한다 */
        fun build(): MdInline = AutoLink.apply(MdInline(sb.toString(), spans.toList()))

        fun buildAndReset(): MdInline {
            val result = build()
            sb.setLength(0)
            spans.clear()
            return result
        }
    }
}
