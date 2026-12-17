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

describe('주소 자동 링크', () => {
  const links = (md: string) => {
    const b = parseMarkdown(md)[0]
    if (!b || (b.type !== 'paragraph' && b.type !== 'heading')) throw new Error('paragraph expected')
    return b.text.spans.filter((s) => s.style === 'LINK').map((s) => ({ text: b.text.text.slice(s.start, s.end), url: s.url }))
  }

  it('그냥 적은 주소를 링크로 만든다', () => {
    expect(links('자료: https://example.com/a?b=1#c 참고')).toEqual([{ text: 'https://example.com/a?b=1#c', url: 'https://example.com/a?b=1#c' }])
    expect(links('www.naver.com 에서')).toEqual([{ text: 'www.naver.com', url: 'https://www.naver.com' }])
  })

  it('도메인 바로 뒤 한글과 끝 문장 부호는 빼고, 경로의 한글은 남긴다', () => {
    expect(links('https://a.com에서 봤다')).toEqual([{ text: 'https://a.com', url: 'https://a.com' }])
    expect(links('여기(https://a.com/x). 끝')).toEqual([{ text: 'https://a.com/x', url: 'https://a.com/x' }])
    expect(links('https://ko.wikipedia.org/wiki/고양이_(동물), 그리고')).toEqual([
      { text: 'https://ko.wikipedia.org/wiki/고양이_(동물)', url: 'https://ko.wikipedia.org/wiki/고양이_(동물)' },
    ])
    expect(links('「https://a.com」')).toEqual([{ text: 'https://a.com', url: 'https://a.com' }])
  })

  it('이미 링크이거나 코드 안의 주소, 주소가 아닌 글은 건드리지 않는다', () => {
    expect(links('[여기](https://a.com) 와 <https://b.com>')).toEqual([
      { text: '여기', url: 'https://a.com' },
      { text: 'https://b.com', url: 'https://b.com' },
    ])
    expect(links('`https://a.com` 코드')).toEqual([])
    expect(links('www.x 와 me@www.a.com, README.md, https://')).toEqual([])
  })

  it('굵게 안의 주소와 이미지 앞뒤 문단도 링크가 된다', () => {
    expect(links('**https://a.com**')).toEqual([{ text: 'https://a.com', url: 'https://a.com' }])
    const blocks = parseMarkdown('앞 https://a.com ![그림](images/x.png) 뒤 www.b.org')
    const urls = blocks.flatMap((b) => (b.type === 'paragraph' ? b.text.spans.map((s) => s.url) : []))
    expect(urls).toEqual(['https://a.com', 'https://www.b.org'])
  })

  it('글자 수는 그대로다', () => {
    expect(countText('https://a.com 참고').characters).toBe('https://a.com 참고'.length)
  })
})
