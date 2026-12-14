import { StudioDB, replaceDatabase, db } from '../src/lib/db'
import { clock } from '../src/lib/repo'

let counter = 0

/** 테스트마다 새 저장소와 고정된 시계를 쓴다 */
export function freshEnv() {
  replaceDatabase(new StudioDB(`test-${Date.now()}-${counter++}`))
  const env = { now: 1_700_000_000_000 }
  clock.now = () => env.now
  return env
}

export async function putImage(path: string, bytes = new Uint8Array([1, 2, 3])) {
  await db.imageData.put({ path, data: bytes.buffer as ArrayBuffer, type: 'image/png', width: 1, height: 1, createdAt: 0 })
}

export async function hasImage(path: string) {
  return !!(await db.imageData.get(path))
}
