/** 안드로이드 앱과 같은 데이터 모델 (백업 파일을 주고받을 수 있도록 필드 이름도 같다) */

export interface Tag {
  id: string
  name: string
}

export interface Book {
  id: string
  title: string
  /** 예전 버전에서 쓰던 값. 지금은 설정의 작가명을 쓴다 (비어 있으면 이 값) */
  author: string
  description: string
  authorNote: string
  coverImagePath: string | null
  genre: string | null
  /** 예전 버전 호환용 (ONGOING/COMPLETE/HIATUS) */
  status: string
  createdAt: number
  updatedAt: number
  sortOrder: number
  /** 휴지통에 넣은 시각 */
  deletedAt: number | null
  tags: Tag[]
}

export interface BookDraft {
  title: string
  description: string
  authorNote: string
  coverImagePath: string | null
  genre: string | null
  tags: string[]
}

/** 챕터 정보 (본문은 따로 저장해 목록이 가볍게 유지된다) */
export interface ChapterMeta {
  id: string
  bookId: string
  title: string
  sortOrder: number
  wordCount: number
  createdAt: number
  updatedAt: number
  deletedAt: number | null
}

export interface ChapterContent {
  id: string
  markdown: string
}

export interface Chapter extends ChapterMeta {
  markdownContent: string
}

export interface ImageRecord {
  id: string
  bookId: string
  chapterId: string | null
  relativePath: string
  createdAt: number
}

export interface ImageData {
  path: string
  data: ArrayBuffer
  type: string
  width: number
  height: number
}

export type VersionReason = 'BEFORE_EDIT' | 'BEFORE_RESTORE'

export const VERSION_REASON_LABEL: Record<VersionReason, string> = {
  BEFORE_EDIT: '편집 전',
  BEFORE_RESTORE: '되돌리기 전',
}

export interface ChapterVersion {
  id: string
  chapterId: string
  title: string
  markdownContent: string
  wordCount: number
  savedAt: number
  createdAt: number
  reason: VersionReason
}

export interface ChapterVersionMeta {
  id: string
  chapterId: string
  bookId: string
  bookTitle: string
  chapterTitle: string
  versionTitle: string
  wordCount: number
  savedAt: number
  createdAt: number
  reason: VersionReason
}

export interface BookSummary {
  book: Book
  chapterCount: number
  totalWordCount: number
}

export interface SearchHit {
  bookId: string
  bookTitle: string
  chapterId: string | null
  chapterTitle: string | null
  snippet: string
  /** 본문 안의 위치 (Markdown 원본 기준) */
  offset: number
  kind: 'book' | 'chapter-title' | 'content'
}

export interface ImageUsage {
  chapters: { id: string; bookId: string; title: string; trashed: boolean }[]
  coverOf: { id: string; title: string }[]
  versionCount: number
}

export function isImageUsed(u: ImageUsage): boolean {
  return u.chapters.length > 0 || u.coverOf.length > 0 || u.versionCount > 0
}

export function imageUseCount(u: ImageUsage): number {
  return u.chapters.length + u.coverOf.length + u.versionCount
}

export interface SafetyBackup {
  id: string
  createdAt: number
  reason: string
  size: number
  data: ArrayBuffer
}
