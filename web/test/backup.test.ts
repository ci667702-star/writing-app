import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate'
import { beforeEach, describe, expect, it } from 'vitest'
import { BackupError, createBackup, previewBackup, restoreBackup, safetyBackups } from '../src/lib/backup'
import * as repo from '../src/lib/repo'
import { freshEnv, hasImage, putImage } from './helpers'

const draft = (title: string) => ({ title, description: '소개', authorNote: '', coverImagePath: null, genre: '드라마', tags: ['잔잔함'] })

beforeEach(() => {
  freshEnv()
})

describe('backup', () => {
  it('writes the same layout as the Android app', async () => {
    const bookId = await repo.createBook(draft('가을'))
    const chapterId = await repo.createChapter(bookId, '1화')
    await repo.saveContent(chapterId, '본문 ![a](images/a.png)')
    await putImage('images/a.png')
    const { bytes, manifest } = await createBackup()
    const files = unzipSync(bytes)
    expect(Object.keys(files).sort()).toEqual(
      ['database/library.json', `books/${bookId}/${chapterId}.md`, 'images/a.png', 'manifest.json', 'settings/settings.json'].sort(),
    )
    expect(manifest.format).toBe('PersonalWritingStudioBackup')
    expect(manifest.dataVersion).toBe(2)
    const library = JSON.parse(strFromU8(files['database/library.json']))
    expect(library.tags).toEqual([{ id: expect.any(String), bookId, name: '잔잔함' }])
    expect(library.chapters[0].contentFile).toBe(`books/${bookId}/${chapterId}.md`)
  })

  it('restores everything including trash state, and keeps a safety backup', async () => {
    const bookId = await repo.createBook(draft('가을'))
    const first = await repo.createChapter(bookId, '1화')
    const second = await repo.createChapter(bookId, '2화')
    await repo.saveContent(first, '첫 본문 ![a](images/a.png)')
    await putImage('images/a.png', new Uint8Array([9, 8, 7]))
    await repo.trashChapter(second)
    const { bytes } = await createBackup()

    await repo.clearAllData()
    expect(await repo.bookSummaries()).toHaveLength(0)
    const result = await restoreBackup(bytes, 'OVERWRITE')
    expect(result).toMatchObject({ bookCount: 1, chapterCount: 2, imageCount: 1 })
    expect((await repo.chapterMetas(bookId)).map((c) => c.id)).toEqual([first])
    expect((await repo.trashContents()).chapters.map((c) => c.id)).toEqual([second])
    expect((await repo.getChapter(first))!.markdownContent).toBe('첫 본문 ![a](images/a.png)')
    expect((await repo.getBook(bookId))!.tags.map((t) => t.name)).toEqual(['잔잔함'])
    expect(await hasImage('images/a.png')).toBe(true)
    expect(await safetyBackups()).toHaveLength(1)
  })

  it('merge keeps books that are not in the backup', async () => {
    const a = await repo.createBook(draft('A'))
    const { bytes } = await createBackup()
    const b = await repo.createBook(draft('B'))
    await repo.updateBook(a, { ...draft('A 고침') })
    await restoreBackup(bytes, 'MERGE')
    const titles = (await repo.bookSummaries()).map((s) => s.book.title).sort()
    expect(titles).toEqual(['A', 'B'])
    expect(await repo.getBook(b)).toBeDefined()
  })

  it('rejects files that are not backups or are from a newer app', () => {
    expect(() => previewBackup(new Uint8Array([1, 2, 3]))).toThrow(BackupError)
    const other = zipSync({ 'manifest.json': strToU8(JSON.stringify({ format: 'Other' })) })
    expect(() => previewBackup(other)).toThrow('Writing Studio 백업 파일이 아니에요')
    const newer = zipSync({
      'manifest.json': strToU8(JSON.stringify({ format: 'PersonalWritingStudioBackup', backupVersion: 1, dataVersion: 9, appVersion: '9.0' })),
    })
    expect(() => previewBackup(newer)).toThrow('더 새로운 버전')
    const unsafe = zipSync({ '../evil.txt': strToU8('x'), 'manifest.json': strToU8('{}') })
    expect(() => previewBackup(unsafe)).toThrow()
  })
})
