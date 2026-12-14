import { db, type StoredVersion } from './db'
import { newId } from './ids'
import { cleanSnippet, countText, extractImageRefs } from './markdown'
import { decodeSettings, type AppSettings } from './settings'
import type {
  Book,
  BookDraft,
  BookSummary,
  Chapter,
  ChapterMeta,
  ChapterVersion,
  ChapterVersionMeta,
  ImageRecord,
  ImageUsage,
  SearchHit,
  Tag,
  VersionReason,
} from './types'
import { isImageUsed } from './types'

/** 테스트에서 시각을 바꿀 수 있도록 */
export const clock = { now: () => Date.now() }

/** 휴지통 보관 기간 */
export const TRASH_RETENTION_DAYS = 30
export const TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 24 * 60 * 60 * 1000
/** 챕터마다 보관하는 이전 버전 수 */
export const MAX_VERSIONS = 5

const active = <T extends { deletedAt: number | null }>(x: T | undefined): x is T => !!x && x.deletedAt == null

// ================================================================ 설정

export async function getSettings(): Promise<AppSettings> {
  const row = await db.kv.get('settings')
  return decodeSettings(row?.value)
}

export async function updateSettings(transform: (s: AppSettings) => AppSettings): Promise<AppSettings> {
  return db.transaction('rw', db.kv, async () => {
    const next = transform(await getSettings())
    await db.kv.put({ key: 'settings', value: next })
    return next
  })
}

export async function replaceSettings(settings: AppSettings): Promise<void> {
  await db.kv.put({ key: 'settings', value: settings })
}

// ================================================================ 작품

function normalizeTags(names: string[], existing: Tag[] = []): Tag[] {
  const seen = new Set<string>()
  const out: Tag[] = []
  for (const raw of names) {
    const name = raw.trim().replace(/^#/, '').trim()
    if (!name || seen.has(name)) continue
    seen.add(name)
    out.push(existing.find((t) => t.name === name) ?? { id: newId(), name })
  }
  return out
}

export async function createBook(draft: BookDraft): Promise<string> {
  const id = newId()
  const now = clock.now()
  await db.transaction('rw', db.books, async () => {
    const all = await db.books.toArray()
    // 직접 정렬에서 새 작품이 맨 앞에 오도록
    const first = all.length ? Math.min(...all.map((b) => b.sortOrder)) - 1 : 0
    await db.books.add({
      id,
      title: draft.title.trim(),
      author: '',
      description: draft.description.trim(),
      authorNote: draft.authorNote.trim(),
      coverImagePath: draft.coverImagePath,
      genre: draft.genre?.trim() || null,
      status: 'ONGOING',
      createdAt: now,
      updatedAt: now,
      sortOrder: first,
      deletedAt: null,
      tags: normalizeTags(draft.tags),
    })
  })
  return id
}

export async function updateBook(id: string, draft: BookDraft): Promise<void> {
  await db.transaction('rw', db.books, async () => {
    const book = await db.books.get(id)
    if (!book) return
    await db.books.put({
      ...book,
      title: draft.title.trim(),
      description: draft.description.trim(),
      authorNote: draft.authorNote.trim(),
      coverImagePath: draft.coverImagePath,
      genre: draft.genre?.trim() || null,
      tags: normalizeTags(draft.tags, book.tags),
      updatedAt: clock.now(),
    })
  })
}

export async function getBook(id: string): Promise<Book | undefined> {
  return db.books.get(id)
}

export async function getActiveBook(id: string): Promise<Book | undefined> {
  const book = await db.books.get(id)
  return active(book) ? book : undefined
}

export async function setCover(bookId: string, path: string | null): Promise<void> {
  await db.books.update(bookId, { coverImagePath: path, updatedAt: clock.now() })
}

export async function reorderBooks(orderedIds: string[]): Promise<void> {
  await db.transaction('rw', db.books, async () => {
    for (let i = 0; i < orderedIds.length; i++) await db.books.update(orderedIds[i], { sortOrder: i })
  })
}

async function touchBook(bookId: string, time: number): Promise<void> {
  await db.books.update(bookId, { updatedAt: time })
}

/** 서재·통계용: 휴지통에 없는 작품과 챕터 수·글자 수 */
export async function bookSummaries(): Promise<BookSummary[]> {
  const [books, chapters] = await Promise.all([db.books.toArray(), db.chapters.toArray()])
  const stats = new Map<string, { count: number; words: number }>()
  for (const c of chapters) {
    if (c.deletedAt != null) continue
    const s = stats.get(c.bookId) ?? { count: 0, words: 0 }
    s.count++
    s.words += c.wordCount
    stats.set(c.bookId, s)
  }
  return books
    .filter((b) => b.deletedAt == null)
    .map((book) => ({ book, chapterCount: stats.get(book.id)?.count ?? 0, totalWordCount: stats.get(book.id)?.words ?? 0 }))
}

// ================================================================ 챕터

export async function createChapter(bookId: string, title: string): Promise<string> {
  const id = newId()
  const now = clock.now()
  await db.transaction('rw', db.chapters, db.contents, db.books, async () => {
    const siblings = await db.chapters.where('bookId').equals(bookId).toArray()
    const order = siblings.length ? Math.max(...siblings.map((c) => c.sortOrder)) + 1 : 0
    await db.chapters.add({
      id,
      bookId,
      title: title.trim() || `챕터 ${siblings.filter((c) => c.deletedAt == null).length + 1}`,
      sortOrder: order,
      wordCount: 0,
      createdAt: now,
      updatedAt: now,
      deletedAt: null,
    })
    await db.contents.put({ id, markdown: '' })
    await touchBook(bookId, now)
  })
  return id
}

export async function renameChapter(id: string, title: string): Promise<void> {
  const t = title.trim()
  if (!t) return
  await db.chapters.update(id, { title: t })
}

export async function reorderChapters(bookId: string, orderedIds: string[]): Promise<void> {
  await db.transaction('rw', db.chapters, db.books, async () => {
    for (let i = 0; i < orderedIds.length; i++) await db.chapters.update(orderedIds[i], { sortOrder: i })
    await touchBook(bookId, clock.now())
  })
}

/** 휴지통에 없는 챕터, 순서대로 */
export async function chapterMetas(bookId: string): Promise<ChapterMeta[]> {
  const list = await db.chapters.where('bookId').equals(bookId).toArray()
  return list.filter((c) => c.deletedAt == null).sort((a, b) => a.sortOrder - b.sortOrder)
}

export async function getChapterMeta(id: string): Promise<ChapterMeta | undefined> {
  return db.chapters.get(id)
}

export async function getChapter(id: string): Promise<Chapter | undefined> {
  const [meta, content] = await Promise.all([db.chapters.get(id), db.contents.get(id)])
  if (!meta) return undefined
  return { ...meta, markdownContent: content?.markdown ?? '' }
}

/** @param includeTrashed 휴지통에 있는 챕터도 포함할지 */
export async function getChapters(bookId: string, includeTrashed = false): Promise<Chapter[]> {
  const metas = (await db.chapters.where('bookId').equals(bookId).toArray())
    .filter((c) => includeTrashed || c.deletedAt == null)
    .sort((a, b) => a.sortOrder - b.sortOrder)
  const contents = await db.contents.bulkGet(metas.map((m) => m.id))
  return metas.map((m, i) => ({ ...m, markdownContent: contents[i]?.markdown ?? '' }))
}

/** 본문 저장. 한 트랜잭션으로 본문·글자 수·작품 수정 시각을 함께 바꾼다. @return 챕터가 없으면 false */
export async function saveContent(id: string, markdown: string, wordCount?: number): Promise<boolean> {
  const words = wordCount ?? countText(markdown).characters
  const now = clock.now()
  return db.transaction('rw', db.chapters, db.contents, db.books, async () => {
    const meta = await db.chapters.get(id)
    if (!meta) return false
    await db.contents.put({ id, markdown })
    await db.chapters.update(id, { wordCount: words, updatedAt: now })
    await touchBook(meta.bookId, now)
    return true
  })
}

export interface RecentChapter {
  chapterId: string
  chapterTitle: string
  bookId: string
  bookTitle: string
}

export async function recentChapter(chapterId: string | null): Promise<RecentChapter | null> {
  if (!chapterId) return null
  const chapter = await db.chapters.get(chapterId)
  if (!active(chapter)) return null
  const book = await db.books.get(chapter.bookId)
  if (!active(book)) return null
  return { chapterId, chapterTitle: chapter.title, bookId: book.id, bookTitle: book.title }
}

// ================================================================ 검색

/**
 * 작품(제목·소개·장르·태그)과 챕터(제목·본문)를 찾는다.
 * 영문이 들어 있으면 대소문자를 무시하고, 그 밖에는 그대로 찾는다.
 */
export async function search(query: string, limit = 100): Promise<{ books: BookSummary[]; chapters: SearchHit[] }> {
  const q = query.trim()
  if (!q) return { books: [], chapters: [] }
  const ignoreCase = /[a-zA-Z]/.test(q)
  const needle = ignoreCase ? q.toLowerCase() : q
  const find = (hay: string) => (ignoreCase ? hay.toLowerCase() : hay).indexOf(needle)

  const summaries = await bookSummaries()
  const tagNeedle = needle.replace(/^#/, '')
  const books = summaries.filter(({ book }) =>
    [book.title, book.description, book.genre ?? ''].some((v) => find(v) >= 0) ||
    book.tags.some((t) => (ignoreCase ? t.name.toLowerCase() : t.name).includes(tagNeedle)),
  )

  const bookTitles = new Map(summaries.map((s) => [s.book.id, s.book.title]))
  const metas = (await db.chapters.toArray())
    .filter((c) => c.deletedAt == null && bookTitles.has(c.bookId))
    .sort((a, b) => b.updatedAt - a.updatedAt)
  const hits: SearchHit[] = []
  // 본문을 조금씩 읽어 메모리를 아낀다
  for (let i = 0; i < metas.length && hits.length < limit; i += 50) {
    const batch = metas.slice(i, i + 50)
    const contents = await db.contents.bulkGet(batch.map((m) => m.id))
    batch.forEach((m, j) => {
      if (hits.length >= limit) return
      const body = contents[j]?.markdown ?? ''
      const at = find(body)
      if (at < 0 && find(m.title) < 0) return
      const snippet = at >= 0 ? cleanSnippet(body.slice(Math.max(0, at - 40), at + 120)) : cleanSnippet(body.slice(0, 160))
      hits.push({
        bookId: m.bookId,
        bookTitle: bookTitles.get(m.bookId) ?? '',
        chapterId: m.id,
        chapterTitle: m.title,
        snippet,
        offset: Math.max(0, at),
        kind: at >= 0 ? 'content' : 'chapter-title',
      })
    })
  }
  return { books, chapters: hits }
}

// ================================================================ 휴지통

export async function trashBook(id: string): Promise<void> {
  await db.books.update(id, { deletedAt: clock.now() })
}

export async function restoreBook(id: string): Promise<void> {
  await db.books.update(id, { deletedAt: null })
}

export async function trashChapter(id: string): Promise<void> {
  const now = clock.now()
  await db.transaction('rw', db.chapters, db.books, async () => {
    const chapter = await db.chapters.get(id)
    if (!chapter) return
    await db.chapters.update(id, { deletedAt: now })
    await touchBook(chapter.bookId, now)
  })
}

export async function restoreChapter(id: string): Promise<void> {
  const now = clock.now()
  await db.transaction('rw', db.chapters, db.books, async () => {
    const chapter = await db.chapters.get(id)
    if (!chapter) return
    await db.chapters.update(id, { deletedAt: null })
    await touchBook(chapter.bookId, now)
  })
}

export interface TrashedBook {
  id: string
  title: string
  coverImagePath: string | null
  deletedAt: number
  chapterCount: number
}

export interface TrashedChapter {
  id: string
  bookId: string
  bookTitle: string
  title: string
  wordCount: number
  deletedAt: number
}

export async function trashContents(): Promise<{ books: TrashedBook[]; chapters: TrashedChapter[] }> {
  const [books, chapters] = await Promise.all([db.books.toArray(), db.chapters.toArray()])
  const byId = new Map(books.map((b) => [b.id, b]))
  const trashedBooks = books
    .filter((b) => b.deletedAt != null)
    .map((b) => ({
      id: b.id,
      title: b.title,
      coverImagePath: b.coverImagePath,
      deletedAt: b.deletedAt!,
      chapterCount: chapters.filter((c) => c.bookId === b.id && c.deletedAt == null).length,
    }))
    .sort((a, b) => b.deletedAt - a.deletedAt)
  // 작품째 휴지통에 있는 챕터는 따로 보여 주지 않는다
  const trashedChapters = chapters
    .filter((c) => c.deletedAt != null && active(byId.get(c.bookId)))
    .map((c) => ({
      id: c.id,
      bookId: c.bookId,
      bookTitle: byId.get(c.bookId)?.title ?? '',
      title: c.title,
      wordCount: c.wordCount,
      deletedAt: c.deletedAt!,
    }))
    .sort((a, b) => b.deletedAt - a.deletedAt)
  return { books: trashedBooks, chapters: trashedChapters }
}

/** 챕터를 완전히 지운다. 이 챕터(와 그 이전 버전)에서만 쓰이던 이미지도 정리한다. */
export async function purgeChapter(chapterId: string): Promise<void> {
  const chapter = await getChapter(chapterId)
  if (!chapter) return
  const candidates = new Set(extractImageRefs(chapter.markdownContent))
  for (const v of await getVersions(chapterId)) extractImageRefs(v.markdownContent).forEach((p) => candidates.add(p))
  for (const img of await db.images.where('bookId').equals(chapter.bookId).toArray()) {
    if (img.chapterId === chapterId) candidates.add(img.relativePath)
  }
  await db.transaction('rw', db.chapters, db.contents, db.versions, db.images, async () => {
    await db.chapters.delete(chapterId)
    await db.contents.delete(chapterId)
    await db.versions.where('chapterId').equals(chapterId).delete()
    const imgs = await db.images.where('bookId').equals(chapter.bookId).toArray()
    for (const img of imgs) if (img.chapterId === chapterId) await db.images.update(img.id, { chapterId: null })
  })
  for (const path of candidates) {
    // 다른 작품에 등록된 이미지는 그 작품의 이미지 관리에서 다룬다
    const owner = (await db.images.where('relativePath').equals(path).first())?.bookId
    if (owner == null || owner === chapter.bookId) await deleteImageIfUnused(path)
  }
}

/** 작품을 완전히 지운다. 다른 작품에서도 쓰는 이미지는 그 작품 소속으로 옮겨 남긴다. */
export async function purgeBook(bookId: string): Promise<void> {
  const book = await db.books.get(bookId)
  if (!book) return
  const candidates = new Set<string>()
  const index = await imageUsageIndex()
  for (const image of await db.images.where('bookId').equals(bookId).toArray()) {
    const usage = index(image.relativePath)
    const other = usage.chapters.find((c) => c.bookId !== bookId)?.bookId ?? usage.coverOf.find((b) => b.id !== bookId)?.id
    if (other) await db.images.update(image.id, { bookId: other, chapterId: null })
    else candidates.add(image.relativePath)
  }
  if (book.coverImagePath) candidates.add(book.coverImagePath)
  const chapters = await getChapters(bookId, true)
  for (const c of chapters) {
    extractImageRefs(c.markdownContent).forEach((p) => candidates.add(p))
    for (const v of await getVersions(c.id)) extractImageRefs(v.markdownContent).forEach((p) => candidates.add(p))
  }
  await db.transaction('rw', [db.books, db.chapters, db.contents, db.versions, db.images], async () => {
    const ids = chapters.map((c) => c.id)
    await db.chapters.bulkDelete(ids)
    await db.contents.bulkDelete(ids)
    await db.versions.where('chapterId').anyOf(ids).delete()
    await db.images.where('bookId').equals(bookId).delete()
    await db.books.delete(bookId)
  })
  for (const path of candidates) {
    if (await db.images.where('relativePath').equals(path).first()) continue
    await deleteImageIfUnused(path)
  }
}

async function purge(before: number | null): Promise<number> {
  const { chapters } = await trashContents()
  const allBooks = await db.books.toArray()
  const expired = (t: number) => before == null || t < before
  const chapterIds = chapters.filter((c) => expired(c.deletedAt)).map((c) => c.id)
  // 작품째 휴지통에 있는 챕터는 작품과 함께 지운다
  for (const id of chapterIds) await purgeChapter(id)
  const bookIds = allBooks.filter((b) => b.deletedAt != null && expired(b.deletedAt)).map((b) => b.id)
  for (const id of bookIds) await purgeBook(id)
  return chapterIds.length + bookIds.length
}

/** 휴지통 비우기. @return 완전히 지운 항목 수 */
export function emptyTrash(): Promise<number> {
  return purge(null)
}

/** 보관 기간이 지난 항목을 완전히 지운다 (앱 시작 시) */
export function purgeExpiredTrash(): Promise<number> {
  return purge(clock.now() - TRASH_RETENTION_MS)
}

// ================================================================ 버전 기록

const toVersion = ({ seq: _seq, ...v }: StoredVersion): ChapterVersion => v

export async function getVersions(chapterId: string): Promise<ChapterVersion[]> {
  const list = await db.versions.where('chapterId').equals(chapterId).toArray()
  return list.sort((a, b) => b.seq - a.seq).map(toVersion)
}

export async function getVersion(id: string): Promise<ChapterVersion | undefined> {
  const v = await db.versions.get(id)
  return v && toVersion(v)
}

/**
 * 버전을 남기고 챕터마다 최근 [MAX_VERSIONS] 개만 보관한다.
 * 가장 최근 버전과 내용이 같으면 남기지 않는다. @return 새로 남겼는지
 */
export async function addVersion(
  chapterId: string,
  title: string,
  markdown: string,
  wordCount: number,
  savedAt: number,
  reason: VersionReason,
): Promise<boolean> {
  return db.transaction('rw', db.chapters, db.versions, async () => {
    if (!(await db.chapters.get(chapterId))) return false
    const existing = (await db.versions.where('chapterId').equals(chapterId).toArray()).sort((a, b) => b.seq - a.seq)
    if (existing[0]?.markdownContent === markdown) return false
    const last = await db.versions.orderBy('seq').last()
    await db.versions.add({
      id: newId(),
      chapterId,
      title,
      markdownContent: markdown,
      wordCount,
      savedAt,
      createdAt: clock.now(),
      reason,
      seq: (last?.seq ?? 0) + 1,
    })
    const stale = existing.slice(MAX_VERSIONS - 1)
    if (stale.length) await db.versions.bulkDelete(stale.map((v) => v.id))
    return true
  })
}

/** 기록 목록 (본문 제외). @param chapterId 없으면 모든 챕터 (휴지통에 있는 것 제외) */
export async function versionList(chapterId: string | null): Promise<ChapterVersionMeta[]> {
  const versions = chapterId ? await db.versions.where('chapterId').equals(chapterId).toArray() : await db.versions.toArray()
  const [chapters, books] = await Promise.all([db.chapters.toArray(), db.books.toArray()])
  const chapterById = new Map(chapters.map((c) => [c.id, c]))
  const bookById = new Map(books.map((b) => [b.id, b]))
  return versions
    .sort((a, b) => b.seq - a.seq)
    .flatMap((v) => {
      const c = chapterById.get(v.chapterId)
      const b = c && bookById.get(c.bookId)
      if (!active(c) || !active(b)) return []
      return [{
        id: v.id,
        chapterId: v.chapterId,
        bookId: b.id,
        bookTitle: b.title,
        chapterTitle: c.title,
        versionTitle: v.title,
        wordCount: v.wordCount,
        savedAt: v.savedAt,
        createdAt: v.createdAt,
        reason: v.reason,
      }]
    })
}

/**
 * 편집 화면 밖에서 이전 버전으로 되돌린다.
 * 지금 본문은 '되돌리기 전' 버전으로 남기므로 되돌린 것을 다시 되돌릴 수 있다.
 */
export async function restoreVersion(versionId: string): Promise<boolean> {
  const version = await getVersion(versionId)
  if (!version) return false
  const chapter = await getChapter(version.chapterId)
  if (!chapter) return false
  if (chapter.markdownContent === version.markdownContent) return true
  await addVersion(chapter.id, chapter.title, chapter.markdownContent, chapter.wordCount, chapter.updatedAt, 'BEFORE_RESTORE')
  return saveContent(chapter.id, version.markdownContent)
}

// ================================================================ 이미지

export async function registerImage(bookId: string, chapterId: string | null, relativePath: string): Promise<void> {
  const existing = await db.images.where('relativePath').equals(relativePath).first()
  if (existing) {
    await db.images.update(existing.id, { bookId, chapterId: chapterId ?? existing.chapterId })
  } else {
    await db.images.add({ id: newId(), bookId, chapterId, relativePath, createdAt: clock.now() })
  }
}

export async function bookImages(bookId: string): Promise<ImageRecord[]> {
  const list = await db.images.where('bookId').equals(bookId).toArray()
  return list.sort((a, b) => b.createdAt - a.createdAt)
}

/** 모든 본문·표지·버전을 한 번 훑어 이미지별 사용처를 빠르게 찾는 함수를 만든다 */
export async function imageUsageIndex(): Promise<(path: string) => ImageUsage> {
  const [books, chapters, contents, versions] = await Promise.all([
    db.books.toArray(),
    db.chapters.toArray(),
    db.contents.toArray(),
    db.versions.toArray(),
  ])
  const chapterById = new Map(chapters.map((c) => [c.id, c]))
  const bookById = new Map(books.map((b) => [b.id, b]))
  const usedIn = new Map<string, ImageUsage['chapters']>()
  for (const content of contents) {
    const c = chapterById.get(content.id)
    if (!c) continue
    for (const path of extractImageRefs(content.markdown)) {
      const list = usedIn.get(path) ?? []
      list.push({ id: c.id, bookId: c.bookId, title: c.title, trashed: c.deletedAt != null || bookById.get(c.bookId)?.deletedAt != null })
      usedIn.set(path, list)
    }
  }
  const versionCount = new Map<string, number>()
  for (const v of versions) {
    for (const path of extractImageRefs(v.markdownContent)) versionCount.set(path, (versionCount.get(path) ?? 0) + 1)
  }
  return (path) => ({
    chapters: usedIn.get(path) ?? [],
    coverOf: books.filter((b) => b.coverImagePath === path).map((b) => ({ id: b.id, title: b.title })),
    versionCount: versionCount.get(path) ?? 0,
  })
}

export async function imageUsage(path: string): Promise<ImageUsage> {
  return (await imageUsageIndex())(path)
}

export async function deleteImage(path: string): Promise<void> {
  await db.transaction('rw', db.images, db.imageData, async () => {
    await db.images.where('relativePath').equals(path).delete()
    await db.imageData.delete(path)
  })
}

export async function deleteImageIfUnused(path: string): Promise<boolean> {
  if (isImageUsed(await imageUsage(path))) return false
  await deleteImage(path)
  return true
}

/** 이미지 관리: 쓰이지 않는 이미지 일괄 정리. @return 지운 개수 */
export async function cleanupUnusedImages(bookId: string): Promise<number> {
  const index = await imageUsageIndex()
  let removed = 0
  for (const image of await bookImages(bookId)) {
    if (isImageUsed(index(image.relativePath))) continue
    await deleteImage(image.relativePath)
    removed++
  }
  return removed
}

/** 앱 시작 시: 등록도 안 되고 어디서도 쓰이지 않는 이미지 데이터를 지운다 (막 가져온 것은 유예) */
export async function cleanupOrphanImageData(graceMs = 60 * 60 * 1000): Promise<number> {
  const known = new Set((await db.images.toArray()).map((i) => i.relativePath))
  const all = await db.imageData.toArray()
  const limit = clock.now() - graceMs
  let index: ((p: string) => ImageUsage) | null = null
  let removed = 0
  for (const item of all) {
    if (known.has(item.path) || item.createdAt > limit) continue
    index ??= await imageUsageIndex()
    if (isImageUsed(index(item.path))) continue
    await db.imageData.delete(item.path)
    removed++
  }
  return removed
}

export async function getImageData(path: string) {
  return db.imageData.get(path)
}

// ================================================================ 전체

/** 모든 글·이미지·기록·설정을 지운다 (안전 백업은 남긴다) */
export async function clearAllData(): Promise<void> {
  await db.transaction('rw', [db.books, db.chapters, db.contents, db.images, db.imageData, db.versions, db.kv], async () => {
    await Promise.all([
      db.books.clear(),
      db.chapters.clear(),
      db.contents.clear(),
      db.images.clear(),
      db.imageData.clear(),
      db.versions.clear(),
      db.kv.clear(),
    ])
  })
}
