import { describe, expect, it } from 'vitest'
import { cleanSnippet, countText, extractImageRefs, parseMarkdown } from '../src/lib/markdown'

describe('parseMarkdown', () => {
  it('keeps single line breaks and styles', () => {
    const blocks = parseMarkdown('"여기서 뭐 해?"\n"그냥."\n\n**굵게** 와 *기울임*, ~~취소~~')
    expect(blocks).toHaveLength(2)
    const first = blocks[0]
    expect(first.type === 'paragraph' && first.text.text).toBe('"여기서 뭐 해?"\n"그냥."')
    const second = blocks[1]
    if (second.type !== 'paragraph') throw new Error('paragraph expected')
    expect(second.text.text).toBe('굵게 와 기울임, 취소')
    expect(second.text.spans.map((s) => s.style).sort()).toEqual(['BOLD', 'ITALIC', 'STRIKE'])
  })

  it('splits images out of paragraphs', () => {
    const blocks = parseMarkdown('앞 문장 ![삽화](images/a.png) 뒤 문장')
    expect(blocks.map((b) => b.type)).toEqual(['paragraph', 'image', 'paragraph'])
    const img = blocks[1]
    expect(img.type === 'image' && img.source).toBe('images/a.png')
    expect(img.type === 'image' && img.alt).toBe('삽화')
  })

  it('parses headings, quotes, lists, rules and code', () => {
    const blocks = parseMarkdown('# 제목\n\n> 인용\n\n- 하나\n- 둘\n\n3. 셋\n\n---\n\n```\ncode\n```\n\n| a | b |\n|---|---|')
    expect(blocks.map((b) => b.type)).toEqual(['heading', 'quote', 'list', 'list', 'rule', 'code', 'paragraph'])
    const ordered = blocks[3]
    expect(ordered.type === 'list' && ordered.ordered && ordered.start).toBe(3)
  })
})

describe('countText', () => {
  it('counts body characters without markdown marks', () => {
    const stats = countText('# 제목\n\n**굵은 글씨**와 [링크](https://example.com)\n\n![이미지](images/a.png)')
    // "제목" + "굵은 글씨와 링크"
    expect(stats.characters).toBe(2 + 9)
    expect(stats.charactersNoSpaces).toBe(2 + 7)
    expect(stats.paragraphs).toBe(2)
  })

  it('ignores line breaks', () => {
    expect(countText('가나\n다라').characters).toBe(4)
    expect(countText('   ').characters).toBe(0)
  })
})

describe('helpers', () => {
  it('extracts app image paths only', () => {
    expect([...extractImageRefs('![a](images/x-1.png) ![b](https://x.com/images/../y.png) images/z.jpg')]).toEqual([
      'images/x-1.png',
      'images/z.jpg',
    ])
  })

  it('cleans snippets', () => {
    expect(cleanSnippet('## 제목\n**굵게** *기울임* ![a](images/b.png) [링크](http://x)')).toBe('제목 굵게 기울임 링크')
  })
})
