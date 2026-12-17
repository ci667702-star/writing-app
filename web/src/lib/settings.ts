import { decodeHiddenTools } from './toolbar'

/** 앱 설정. 안드로이드 앱의 AppSettings JSON 과 같은 모양이라 백업으로 주고받을 수 있다. */

export type ThemeMode = 'SYSTEM' | 'LIGHT' | 'DARK'
export type FontChoice = 'SANS' | 'SERIF' | 'MONO'
export type ReaderTheme = 'SYSTEM' | 'PAPER' | 'SEPIA' | 'DARK'
export type LibrarySort = 'UPDATED' | 'CREATED' | 'TITLE' | 'MANUAL'
export type LibraryLayout = 'GRID' | 'LIST'
export type PdfPageSize = 'A5' | 'B6' | 'SHINGUK' | 'A4'

export const THEME_LABEL: Record<ThemeMode, string> = { SYSTEM: '시스템', LIGHT: '라이트', DARK: '다크' }
export const FONT_LABEL: Record<FontChoice, string> = { SANS: '고딕', SERIF: '명조', MONO: '고정폭' }
export const READER_THEME_LABEL: Record<ReaderTheme, string> = { SYSTEM: '앱 테마', PAPER: '종이', SEPIA: '세피아', DARK: '어둡게' }
export const SORT_LABEL: Record<LibrarySort, string> = {
  UPDATED: '최근 수정순',
  CREATED: '만든 날짜순',
  TITLE: '제목순',
  MANUAL: '직접 정렬',
}

export const PAGE_SIZES: Record<PdfPageSize, { label: string; widthMm: number; heightMm: number }> = {
  A5: { label: 'A5', widthMm: 148, heightMm: 210 },
  B6: { label: 'B6', widthMm: 128, heightMm: 182 },
  SHINGUK: { label: '신국판', widthMm: 152, heightMm: 225 },
  A4: { label: 'A4', widthMm: 210, heightMm: 297 },
}

export interface PdfOptions {
  pageSize: PdfPageSize
  font: FontChoice
  fontSizePt: number
  lineSpacing: number
  marginMm: number
  chapterStartsNewPage: boolean
  includeCover: boolean
  includeToc: boolean
  includeAuthorNote: boolean
  indentParagraphs: boolean
}

export interface AppSettings {
  themeMode: ThemeMode
  editorFont: FontChoice
  editorFontSize: number
  editorLineSpacing: number
  autosaveEnabled: boolean
  autosaveDelaySeconds: number
  /** 에디터 도구 막대에서 숨긴 버튼 id (lib/toolbar.ts) */
  editorToolbarHidden: string[]
  readerFont: FontChoice
  readerFontSize: number
  readerLineSpacing: number
  readerMarginDp: number
  readerMaxWidthDp: number
  readerTheme: ReaderTheme
  defaultAuthor: string
  librarySort: LibrarySort
  libraryLayout: LibraryLayout
  lastEditedChapterId: string | null
  lastBackupAt: number | null
  helpSeen: boolean
  pdfOptions: PdfOptions
}

export const DEFAULT_PDF_OPTIONS: PdfOptions = {
  pageSize: 'A5',
  font: 'SERIF',
  fontSizePt: 10.5,
  lineSpacing: 1.6,
  marginMm: 18,
  chapterStartsNewPage: true,
  includeCover: true,
  includeToc: true,
  includeAuthorNote: true,
  indentParagraphs: false,
}

export const DEFAULT_SETTINGS: AppSettings = {
  themeMode: 'SYSTEM',
  editorFont: 'SANS',
  editorFontSize: 17,
  editorLineSpacing: 1.6,
  autosaveEnabled: true,
  autosaveDelaySeconds: 2,
  editorToolbarHidden: [],
  readerFont: 'SERIF',
  readerFontSize: 18,
  readerLineSpacing: 1.8,
  readerMarginDp: 24,
  readerMaxWidthDp: 640,
  readerTheme: 'PAPER',
  defaultAuthor: '',
  librarySort: 'UPDATED',
  libraryLayout: 'GRID',
  lastEditedChapterId: null,
  lastBackupAt: null,
  helpSeen: false,
  pdfOptions: DEFAULT_PDF_OPTIONS,
}

export const EDITOR_FONT_RANGE = [13, 26] as const
export const READER_FONT_RANGE = [13, 30] as const

function pick<T extends string>(value: unknown, allowed: readonly T[], fallback: T): T {
  return typeof value === 'string' && (allowed as readonly string[]).includes(value) ? (value as T) : fallback
}

function num(value: unknown, fallback: number, min: number, max: number): number {
  return typeof value === 'number' && Number.isFinite(value) ? Math.min(max, Math.max(min, value)) : fallback
}

function bool(value: unknown, fallback: boolean): boolean {
  return typeof value === 'boolean' ? value : fallback
}

/** 저장된 값(또는 백업 파일의 값)을 읽는다. 모르는 값·빠진 값은 기본값으로 채운다. */
export function decodeSettings(raw: unknown): AppSettings {
  const s = (raw && typeof raw === 'object' ? raw : {}) as Record<string, unknown>
  const d = DEFAULT_SETTINGS
  const p = (s.pdfOptions && typeof s.pdfOptions === 'object' ? s.pdfOptions : {}) as Record<string, unknown>
  const dp = DEFAULT_PDF_OPTIONS
  const fonts = ['SANS', 'SERIF', 'MONO'] as const
  return {
    themeMode: pick(s.themeMode, ['SYSTEM', 'LIGHT', 'DARK'], d.themeMode),
    editorFont: pick(s.editorFont, fonts, d.editorFont),
    editorFontSize: num(s.editorFontSize, d.editorFontSize, EDITOR_FONT_RANGE[0], EDITOR_FONT_RANGE[1]),
    editorLineSpacing: num(s.editorLineSpacing, d.editorLineSpacing, 1, 3),
    autosaveEnabled: bool(s.autosaveEnabled, d.autosaveEnabled),
    autosaveDelaySeconds: num(s.autosaveDelaySeconds, d.autosaveDelaySeconds, 1, 60),
    editorToolbarHidden: decodeHiddenTools(s.editorToolbarHidden),
    readerFont: pick(s.readerFont, fonts, d.readerFont),
    readerFontSize: num(s.readerFontSize, d.readerFontSize, READER_FONT_RANGE[0], READER_FONT_RANGE[1]),
    readerLineSpacing: num(s.readerLineSpacing, d.readerLineSpacing, 1, 3),
    readerMarginDp: num(s.readerMarginDp, d.readerMarginDp, 0, 80),
    readerMaxWidthDp: num(s.readerMaxWidthDp, d.readerMaxWidthDp, 320, 1200),
    readerTheme: pick(s.readerTheme, ['SYSTEM', 'PAPER', 'SEPIA', 'DARK'], d.readerTheme),
    defaultAuthor: typeof s.defaultAuthor === 'string' ? s.defaultAuthor : d.defaultAuthor,
    librarySort: pick(s.librarySort, ['UPDATED', 'CREATED', 'TITLE', 'MANUAL'], d.librarySort),
    libraryLayout: pick(s.libraryLayout, ['GRID', 'LIST'], d.libraryLayout),
    lastEditedChapterId: typeof s.lastEditedChapterId === 'string' ? s.lastEditedChapterId : null,
    lastBackupAt: typeof s.lastBackupAt === 'number' ? s.lastBackupAt : null,
    helpSeen: bool(s.helpSeen, d.helpSeen),
    pdfOptions: {
      pageSize: pick(p.pageSize, ['A5', 'B6', 'SHINGUK', 'A4'], dp.pageSize),
      font: pick(p.font, fonts, dp.font),
      fontSizePt: num(p.fontSizePt, dp.fontSizePt, 7, 20),
      lineSpacing: num(p.lineSpacing, dp.lineSpacing, 1, 3),
      marginMm: num(p.marginMm, dp.marginMm, 5, 40),
      chapterStartsNewPage: bool(p.chapterStartsNewPage, dp.chapterStartsNewPage),
      includeCover: bool(p.includeCover, dp.includeCover),
      includeToc: bool(p.includeToc, dp.includeToc),
      includeAuthorNote: bool(p.includeAuthorNote, dp.includeAuthorNote),
      indentParagraphs: bool(p.indentParagraphs, dp.indentParagraphs),
    },
  }
}
