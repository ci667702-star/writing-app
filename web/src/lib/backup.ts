import { strFromU8, strToU8, unzipSync, zipSync, type Zippable } from 'fflate'
import { db } from './db'
import { Formatters } from './format'
import { newId } from './ids'
import { extractImageRefs, isSafeImagePath, IMAGE_DIRECTORY } from './markdown'
import { clearAllData, clock, getSettings, replaceSettings } from './repo'
import { decodeSettings } from './settings'
import type { Book, ChapterMeta, ImageRecord, SafetyBackup } from './types'

/**
 * 백업 ZIP 구조 (안드로이드 앱과 같다 → 서로 백업을 주고받을 수 있다)
 * ```
 * manifest.json                  ← 형식/버전/개수
 * database/library.json          ← 작품·챕터 정보·태그·이미지 목록
 * books/<bookId>/<chapterId>.md  ← 챕터 본문 (Markdown 원본 그대로)
 * images/<파일>                   ← 이미지 원본
 * settings/settings.json         ← 앱 설정
 * ```
 */
export const BACKUP_FORMAT = 'PersonalWritingStudioBackup'
export const BACKUP_VERSION = 1
/** 데이터 구조 버전 (안드로이드 DB 스키마 버전과 맞춘다) */
export const DATA_VERSION = 2
export const APP_VERSION = 'web-1.0.0'
const APP_VERSION_CODE = 1

const MANIFEST = 'manifest.json'
const LIBRARY = 'database/library.json'
const SETTINGS = 'settings/settings.json'
const KEEP_SAFETY = 3

export interface BackupManifest {
  format: string
  backupVersion: number
  appVersion: string
  appVersionCode: number
  createdAt: number
  bookCount: number
  chapterCount: number
  imageCount: number
  dataVersion: number
}

interface BookJson {
  id: string
  title: string
  author: string
  description: string
  authorNote: string
  coverImagePath: string | null
  genre: string | null
  status: string
  createdAt: number
  updatedAt: number
  sortOrder: number
  deletedAt: number | null
}

interface ChapterJson {
  id: string
  bookId: string
  title: string
  sortOrder: number
  wordCount: number
  createdAt: number
  updatedAt: number
  contentFile: string
  deletedAt: number | null
}

interface LibraryJson {
  books: BookJson[]
  chapters: ChapterJson[]
  tags: { id: string; bookId: string; name: string }[]
  images: { id: string; bookId: string; chapterId: string | null; relativePath: string; createdAt: number }[]
}

export type RestoreMode = 'OVERWRITE' | 'MERGE'

export class BackupError extends Error {}

export interface BackupPreview {
  manifest: BackupManifest
  bookTitles: string[]
  /** 목록에는 있지만 ZIP 안에 파일이 없는 이미지 수 */
  missingImages: number
}

export interface RestoreResult {
  bookCount: number
  chapterCount: number
  imageCount: number
  skippedItems: number
}

export function backupFileName(time = clock.now()): string {
  return `WritingStudio_Backup_${Formatters.fileStamp(time)}.zip`
}

export function contentPath(bookId: string, chapterId: string): string {
  return `books/${bookId}/${chapterId}.md`
}

export function isSafeEntryName(name: string): boolean {
  return (
    name.length > 0 &&
    name.length < 512 &&
    !name.startsWith('/') &&
    !name.includes('\\') &&
    !name.includes(':') &&
    !name.split('/').some((p) => p === '..' || p === '.')
  )
}

// ---------------------------------------------------------------- 백업 만들기

/** 모든 작품·챕터·이미지·설정을 ZIP 하나로 만든다 (휴지통 상태 포함, 버전 기록은 제외) */
export async function createBackup(): Promise<{ bytes: Uint8Array; manifest: BackupManifest }> {
  // 일관된 스냅샷을 위해 한 트랜잭션 안에서 읽는다
  const snap = await db.transaction('r', [db.books, db.chapters, db.contents, db.images], async () => ({
    books: await db.books.toArray(),
    chapters: await db.chapters.toArray(),
    contents: await db.contents.toArray(),
    images: await db.images.toArray(),
  }))
  const settings = await getSettings()
  const contentById = new Map(snap.contents.map((c) => [c.id, c.markdown]))

  const referenced = new Set<string>()
  snap.images.forEach((i) => referenced.add(i.relativePath))
  snap.books.forEach((b) => b.coverImagePath && referenced.add(b.coverImagePath))
  snap.contents.forEach((c) => extractImageRefs(c.markdown).forEach((p) => referenced.add(p)))
  const imageFiles: [string, Uint8Array][] = []
  for (const path of referenced) {
    if (!isSafeImagePath(path)) continue
    const data = await db.imageData.get(path)
    if (data) imageFiles.push([path, new Uint8Array(data.data)])
  }

  const manifest: BackupManifest = {
    format: BACKUP_FORMAT,
    backupVersion: BACKUP_VERSION,
    appVersion: APP_VERSION,
    appVersionCode: APP_VERSION_CODE,
    createdAt: clock.now(),
    bookCount: snap.books.length,
    chapterCount: snap.chapters.length,
    imageCount: imageFiles.length,
    dataVersion: DATA_VERSION,
  }
  const library: LibraryJson = {
    books: snap.books.map(bookToJson),
    chapters: snap.chapters.map((c) => chapterToJson(c)),
    tags: snap.books.flatMap((b) => b.tags.map((t) => ({ id: t.id, bookId: b.id, name: t.name }))),
    images: snap.images.map((i) => ({ id: i.id, bookId: i.bookId, chapterId: i.chapterId, relativePath: i.relativePath, createdAt: i.createdAt })),
  }

  const files: Zippable = {
    [MANIFEST]: strToU8(JSON.stringify(manifest)),
    [LIBRARY]: strToU8(JSON.stringify(library)),
  }
  for (const c of snap.chapters) files[contentPath(c.bookId, c.id)] = strToU8(contentById.get(c.id) ?? '')
  // 이미지는 이미 압축된 형식이라 다시 압축하지 않는다
  for (const [path, data] of imageFiles) files[path] = [data, { level: 0 }]
  files[SETTINGS] = strToU8(JSON.stringify(settings))
  const bytes = zipSync(files, { level: 6 })
  return { bytes, manifest }
}

function bookToJson(b: Book): BookJson {
  return {
    id: b.id,
    title: b.title,
    author: b.author,
    description: b.description,
    authorNote: b.authorNote,
    coverImagePath: b.coverImagePath,
    genre: b.genre,
    status: b.status,
    createdAt: b.createdAt,
    updatedAt: b.updatedAt,
    sortOrder: b.sortOrder,
    deletedAt: b.deletedAt,
  }
}

function chapterToJson(c: ChapterMeta): ChapterJson {
  return {
    id: c.id,
    bookId: c.bookId,
    title: c.title,
    sortOrder: c.sortOrder,
    wordCount: c.wordCount,
    createdAt: c.createdAt,
    updatedAt: c.updatedAt,
    contentFile: contentPath(c.bookId, c.id),
    deletedAt: c.deletedAt,
  }
}

// ---------------------------------------------------------------- 읽기·확인

interface Validated {
  preview: BackupPreview
  library: LibraryJson
  entries: Record<string, Uint8Array>
  imagePaths: Set<string>
}

function readJson<T>(entries: Record<string, Uint8Array>, name: string, error: string): T {
  try {
    return JSON.parse(strFromU8(entries[name])) as T
  } catch {
    throw new BackupError(error)
  }
}

function validate(bytes: Uint8Array): Validated {
  let entries: Record<string, Uint8Array>
  try {
    entries = unzipSync(bytes)
  } catch {
    throw new BackupError('ZIP 파일을 열 수 없어요. 파일이 손상되었을 수 있어요.')
  }
  const names = Object.keys(entries).filter((n) => !n.endsWith('/'))
  for (const name of names) {
    if (!isSafeEntryName(name)) throw new BackupError(`안전하지 않은 경로가 들어 있는 파일이에요: ${name}`)
  }
  if (!entries[MANIFEST]) throw new BackupError('Writing Studio 백업 파일이 아니에요 (manifest.json 없음)')
  const manifest = readJson<BackupManifest>(entries, MANIFEST, '백업 정보(manifest.json)를 읽을 수 없어요')
  if (manifest.format !== BACKUP_FORMAT) throw new BackupError('Writing Studio 백업 파일이 아니에요')
  if (manifest.backupVersion > BACKUP_VERSION || manifest.dataVersion > DATA_VERSION) {
    throw new BackupError(`더 새로운 버전의 앱(${manifest.appVersion})에서 만든 백업이에요. 앱을 업데이트한 뒤 복원해 주세요.`)
  }
  if (!entries[LIBRARY]) throw new BackupError('작품 목록(database/library.json)이 없어요')
  const raw = readJson<Partial<LibraryJson>>(entries, LIBRARY, '작품 목록을 읽을 수 없어요. 파일이 손상되었을 수 있어요.')
  const library: LibraryJson = { books: raw.books ?? [], chapters: raw.chapters ?? [], tags: raw.tags ?? [], images: raw.images ?? [] }

  const bookIds = new Set(library.books.map((b) => b.id))
  if (bookIds.size !== library.books.length) throw new BackupError('작품 목록에 중복된 항목이 있어요')
  for (const c of library.chapters) {
    if (!bookIds.has(c.bookId)) continue
    if (!c.contentFile?.startsWith('books/') || !entries[c.contentFile]) {
      throw new BackupError(`'${c.title}' 챕터 본문 파일이 백업에 없어요`)
    }
  }

  const wanted = new Set<string>()
  library.images.forEach((i) => wanted.add(i.relativePath))
  library.books.forEach((b) => b.coverImagePath && wanted.add(b.coverImagePath))
  const present = new Set([...wanted].filter((p) => isSafeImagePath(p) && entries[p]))
  const missing = library.images.filter((i) => !present.has(i.relativePath)).length
  // 본문에서만 참조하는 이미지도 함께 가져온다
  names.filter((n) => n.startsWith(`${IMAGE_DIRECTORY}/`) && isSafeImagePath(n)).forEach((n) => present.add(n))

  return {
    preview: {
      manifest,
      bookTitles: [...library.books].sort((a, b) => a.sortOrder - b.sortOrder).map((b) => b.title),
      missingImages: missing,
    },
    library,
    entries,
    imagePaths: present,
  }
}

export function previewBackup(bytes: Uint8Array): BackupPreview {
  return validate(bytes).preview
}

// ---------------------------------------------------------------- 복원

function mimeOf(path: string): string {
  const ext = path.split('.').pop()?.toLowerCase()
  if (ext === 'png') return 'image/png'
  if (ext === 'webp') return 'image/webp'
  if (ext === 'gif') return 'image/gif'
  return 'image/jpeg'
}

/**
 * 백업에서 복원한다. 복원 직전 상태는 안전 백업으로 남긴다.
 * - OVERWRITE: 지금 데이터를 모두 지우고 백업으로 바꾼다 (설정도 바뀐다)
 * - MERGE: 백업에 있는 작품만 덮어쓰고 나머지는 그대로 둔다
 */
export async function restoreBackup(bytes: Uint8Array, mode: RestoreMode): Promise<RestoreResult> {
  const v = validate(bytes)
  const { library, entries } = v
  await createSafetyBackup(mode === 'OVERWRITE' ? 'restore' : 'merge')

  const bookIds = new Set(library.books.map((b) => b.id))
  let skipped = 0
  const chapters: ChapterMeta[] = []
  const contents: { id: string; markdown: string }[] = []
  for (const c of library.chapters) {
    if (!bookIds.has(c.bookId)) {
      skipped++
      continue
    }
    chapters.push({
      id: c.id,
      bookId: c.bookId,
      title: c.title,
      sortOrder: c.sortOrder,
      wordCount: c.wordCount ?? 0,
      createdAt: c.createdAt,
      updatedAt: c.updatedAt,
      deletedAt: c.deletedAt ?? null,
    })
    contents.push({ id: c.id, markdown: strFromU8(entries[c.contentFile]) })
  }
  const chapterIds = new Set(chapters.map((c) => c.id))
  const tagsByBook = new Map<string, { id: string; name: string }[]>()
  for (const t of library.tags) {
    if (!bookIds.has(t.bookId)) {
      skipped++
      continue
    }
    tagsByBook.set(t.bookId, [...(tagsByBook.get(t.bookId) ?? []), { id: t.id, name: t.name }])
  }
  const books: Book[] = library.books.map((b) => ({
    id: b.id,
    title: b.title,
    author: b.author ?? '',
    description: b.description ?? '',
    authorNote: b.authorNote ?? '',
    coverImagePath: b.coverImagePath ?? null,
    genre: b.genre ?? null,
    status: b.status ?? 'ONGOING',
    createdAt: b.createdAt,
    updatedAt: b.updatedAt,
    sortOrder: b.sortOrder ?? 0,
    deletedAt: b.deletedAt ?? null,
    tags: tagsByBook.get(b.id) ?? [],
  }))
  const images: ImageRecord[] = []
  for (const i of library.images) {
    if (!bookIds.has(i.bookId) || !v.imagePaths.has(i.relativePath)) {
      skipped++
      continue
    }
    images.push({ id: i.id, bookId: i.bookId, chapterId: i.chapterId && chapterIds.has(i.chapterId) ? i.chapterId : null, relativePath: i.relativePath, createdAt: i.createdAt })
  }
  const now = clock.now()
  const imageData = [...v.imagePaths].map((path) => ({
    path,
    data: entries[path].slice().buffer as ArrayBuffer,
    type: mimeOf(path),
    width: 0,
    height: 0,
    createdAt: now,
  }))

  // 한 트랜잭션으로 바꾼다 → 실패하면 전부 되돌아간다
  await db.transaction('rw', [db.books, db.chapters, db.contents, db.images, db.imageData, db.versions, db.kv], async () => {
    if (mode === 'OVERWRITE') {
      await Promise.all([db.books.clear(), db.chapters.clear(), db.contents.clear(), db.images.clear(), db.versions.clear()])
    } else {
      for (const b of books) {
        const old = await db.chapters.where('bookId').equals(b.id).primaryKeys()
        await db.chapters.bulkDelete(old)
        await db.contents.bulkDelete(old)
        await db.versions.where('chapterId').anyOf(old).delete()
        await db.images.where('bookId').equals(b.id).delete()
        await db.books.delete(b.id)
      }
    }
    await db.books.bulkPut(books)
    await db.chapters.bulkPut(chapters)
    await db.contents.bulkPut(contents)
    for (const img of images) {
      await db.images.where('relativePath').equals(img.relativePath).delete()
      await db.images.put(img)
    }
    await db.imageData.bulkPut(imageData)
    if (mode === 'OVERWRITE' && entries[SETTINGS]) {
      try {
        const restored = decodeSettings(JSON.parse(strFromU8(entries[SETTINGS])))
        const current = await getSettings()
        await replaceSettings({ ...restored, lastBackupAt: current.lastBackupAt, helpSeen: true })
      } catch {
        // 설정을 읽지 못해도 글 복원은 그대로 진행한다
      }
    }
  })
  return { bookCount: books.length, chapterCount: chapters.length, imageCount: v.imagePaths.size, skippedItems: skipped }
}

// ---------------------------------------------------------------- 안전 백업

/** 복원·전체 삭제 직전의 상태를 이 기기 안에 보관한다. 최근 3개만 남긴다. */
export async function createSafetyBackup(reason: string): Promise<SafetyBackup> {
  const { bytes } = await createBackup()
  const item: SafetyBackup = {
    id: newId(),
    createdAt: clock.now(),
    reason,
    size: bytes.byteLength,
    data: bytes.slice().buffer as ArrayBuffer,
  }
  await db.transaction('rw', db.safety, async () => {
    await db.safety.add(item)
    const all = await db.safety.orderBy('createdAt').reverse().toArray()
    const stale = all.slice(KEEP_SAFETY)
    if (stale.length) await db.safety.bulkDelete(stale.map((s) => s.id))
  })
  return item
}

export async function safetyBackups(): Promise<Omit<SafetyBackup, 'data'>[]> {
  const all = await db.safety.orderBy('createdAt').reverse().toArray()
  return all.map(({ data: _data, ...rest }) => rest)
}

export async function safetyBackupBytes(id: string): Promise<Uint8Array | null> {
  const item = await db.safety.get(id)
  return item ? new Uint8Array(item.data) : null
}

export const SAFETY_REASON_LABEL: Record<string, string> = {
  restore: '복원 전',
  merge: '합치기 전',
  reset: '전체 삭제 전',
}

/** 모든 데이터를 지운다. 지우기 직전 상태는 안전 백업으로 남긴다. */
export async function resetAllData(): Promise<void> {
  await createSafetyBackup('reset')
  await clearAllData()
}
