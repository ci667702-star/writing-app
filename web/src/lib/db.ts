import Dexie, { type Table } from 'dexie'
import type { Book, ChapterContent, ChapterMeta, ChapterVersion, ImageData, ImageRecord, SafetyBackup } from './types'

/** 버전 기록에는 같은 시각에 남긴 것끼리도 순서를 지키도록 일련번호를 둔다 */
export interface StoredVersion extends ChapterVersion {
  seq: number
}

export interface StoredImageData extends ImageData {
  createdAt: number
}

/**
 * 이 기기(브라우저) 안의 저장소. 서버로 보내지 않는다.
 * 본문(contents)은 챕터 정보(chapters)와 따로 두어 서재·목록 화면이 가볍게 동작한다.
 */
export class StudioDB extends Dexie {
  books!: Table<Book, string>
  chapters!: Table<ChapterMeta, string>
  contents!: Table<ChapterContent, string>
  images!: Table<ImageRecord, string>
  imageData!: Table<StoredImageData, string>
  versions!: Table<StoredVersion, string>
  kv!: Table<{ key: string; value: unknown }, string>
  safety!: Table<SafetyBackup, string>

  constructor(name = 'writing-studio') {
    super(name)
    this.version(1).stores({
      books: 'id',
      chapters: 'id, bookId',
      contents: 'id',
      images: 'id, bookId, relativePath',
      imageData: 'path',
      versions: 'id, chapterId, seq',
      kv: 'key',
      safety: 'id, createdAt',
    })
  }
}

export let db = new StudioDB()

/** 테스트에서 매번 새 저장소를 쓰기 위함 */
export function replaceDatabase(next: StudioDB): void {
  db = next
}
