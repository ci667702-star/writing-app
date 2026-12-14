import { beforeEach, describe, expect, it } from 'vitest'
import * as repo from '../src/lib/repo'
import { freshEnv, hasImage, putImage } from './helpers'

const draft = (title: string, tags: string[] = []) => ({ title, description: '', authorNote: '', coverImagePath: null, genre: null, tags })

let env: { now: number }
beforeEach(() => {
  env = freshEnv()
})

async function bookWithChapter(body = '본문') {
  const bookId = await repo.createBook(draft('작품'))
  const chapterId = await repo.createChapter(bookId, '1화')
  await repo.saveContent(chapterId, body)
  return { bookId, chapterId }
}

describe('books and chapters', () => {
  it('creates books with unique tags, newest first in manual order', async () => {
    const a = await repo.createBook(draft('A', ['판타지', ' 판타지 ', '#성장']))
    const b = await repo.createBook(draft('B'))
    expect((await repo.getBook(a))!.tags.map((t) => t.name)).toEqual(['판타지', '성장'])
    expect((await repo.getBook(b))!.sortOrder).toBeLessThan((await repo.getBook(a))!.sortOrder)
  })

  it('saves content and keeps counts in summaries', async () => {
    const { bookId, chapterId } = await bookWithChapter('다섯글자임')
    const chapter = await repo.getChapter(chapterId)
    expect(chapter!.markdownContent).toBe('다섯글자임')
    const summary = (await repo.bookSummaries()).find((s) => s.book.id === bookId)!
    expect(summary.chapterCount).toBe(1)
    expect(summary.totalWordCount).toBe(5)
  })
})

describe('search', () => {
  it('ignores English case but matches Korean as is', async () => {
    const { chapterId } = await bookWithChapter('PDF 라는 말과 50% 할인')
    expect((await repo.search('pdf')).chapters.map((h) => h.chapterId)).toEqual([chapterId])
    expect((await repo.search('50%')).chapters).toHaveLength(1)
    expect((await repo.search('51%')).chapters).toHaveLength(0)
    expect((await repo.search('1화')).chapters[0].kind).toBe('chapter-title')
    expect((await repo.search('작품')).books).toHaveLength(1)
  })
})

describe('trash', () => {
  it('hides trashed books everywhere and restores them', async () => {
    const { bookId, chapterId } = await bookWithChapter('찾을말')
    await repo.updateSettings((s) => ({ ...s, lastEditedChapterId: chapterId }))
    await repo.trashBook(bookId)
    expect(await repo.bookSummaries()).toHaveLength(0)
    expect((await repo.search('찾을말')).chapters).toHaveLength(0)
    expect(await repo.recentChapter(chapterId)).toBeNull()
    const trash = await repo.trashContents()
    expect(trash.books.map((b) => b.id)).toEqual([bookId])
    expect(trash.chapters).toHaveLength(0)
    await repo.restoreBook(bookId)
    expect(await repo.bookSummaries()).toHaveLength(1)
  })

  it('keeps images while in trash and cleans them when emptied', async () => {
    const path = 'images/a.png'
    await putImage(path)
    const { bookId, chapterId } = await bookWithChapter(`![그림](${path})`)
    await repo.registerImage(bookId, chapterId, path)
    await repo.trashChapter(chapterId)
    expect(await repo.deleteImageIfUnused(path)).toBe(false)
    expect(await repo.emptyTrash()).toBe(1)
    expect(await repo.getChapter(chapterId)).toBeUndefined()
    expect(await hasImage(path)).toBe(false)
  })

  it('purges only expired items', async () => {
    const old = (await bookWithChapter()).bookId
    await repo.trashBook(old)
    env.now += repo.TRASH_RETENTION_MS + 1
    const recent = (await bookWithChapter()).bookId
    await repo.trashBook(recent)
    expect(await repo.purgeExpiredTrash()).toBe(1)
    expect(await repo.getBook(old)).toBeUndefined()
    expect(await repo.getBook(recent)).toBeDefined()
  })

  it('moves shared images to the other book when purging a book', async () => {
    const path = 'images/shared.png'
    await putImage(path)
    const a = await bookWithChapter(`![](${path})`)
    const b = await bookWithChapter(`![](${path})`)
    await repo.registerImage(a.bookId, a.chapterId, path)
    await repo.trashBook(a.bookId)
    await repo.emptyTrash()
    expect(await hasImage(path)).toBe(true)
    expect((await repo.bookImages(b.bookId)).map((i) => i.relativePath)).toEqual([path])
  })
})

describe('versions', () => {
  it('keeps the five newest and skips duplicates', async () => {
    const { chapterId } = await bookWithChapter()
    for (let i = 0; i < 7; i++) {
      env.now += 1000
      expect(await repo.addVersion(chapterId, '1화', `버전 ${i}`, 4, env.now, 'BEFORE_EDIT')).toBe(true)
    }
    expect(await repo.addVersion(chapterId, '1화', '버전 6', 4, env.now, 'BEFORE_EDIT')).toBe(false)
    expect((await repo.getVersions(chapterId)).map((v) => v.markdownContent)).toEqual(['버전 6', '버전 5', '버전 4', '버전 3', '버전 2'])
    expect(await repo.versionList(null)).toHaveLength(5)
  })

  it('restoring keeps the current text as a version', async () => {
    const { chapterId } = await bookWithChapter('지금 본문')
    await repo.addVersion(chapterId, '1화', '옛 본문', 2, 1, 'BEFORE_EDIT')
    const old = (await repo.getVersions(chapterId))[0]
    expect(await repo.restoreVersion(old.id)).toBe(true)
    expect((await repo.getChapter(chapterId))!.markdownContent).toBe('옛 본문')
    const latest = (await repo.getVersions(chapterId))[0]
    expect(latest.markdownContent).toBe('지금 본문')
    expect(latest.reason).toBe('BEFORE_RESTORE')
  })

  it('keeps images used only by an old version', async () => {
    const path = 'images/b.png'
    await putImage(path)
    const { bookId, chapterId } = await bookWithChapter(`![그림](${path})`)
    await repo.registerImage(bookId, chapterId, path)
    await repo.addVersion(chapterId, '1화', `![그림](${path})`, 0, 1, 'BEFORE_EDIT')
    await repo.saveContent(chapterId, '그림을 뺀 본문')
    expect(await repo.deleteImageIfUnused(path)).toBe(false)
  })
})
