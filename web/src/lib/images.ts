import { useEffect, useState } from 'react'
import { db } from './db'
import { newId } from './ids'
import { clock } from './repo'

/** 아주 큰 사진은 긴 변 기준으로 줄여 저장한다 (안드로이드 앱과 같은 기준) */
export const MAX_IMAGE_EDGE = 2560

/**
 * JPEG 의 EXIF 방향 값 (1 = 그대로, 6 = 시계 방향 90도 …). 없거나 읽을 수 없으면 1.
 * 휴대폰 카메라 사진은 픽셀은 눕혀 둔 채 이 값으로만 방향을 알려 주는 경우가 많다.
 */
export function jpegOrientation(bytes: Uint8Array): number {
  if (bytes.length < 4 || bytes[0] !== 0xff || bytes[1] !== 0xd8) return 1
  let i = 2
  while (i + 4 <= bytes.length && bytes[i] === 0xff) {
    const marker = bytes[i + 1]
    if (marker === 0xda || marker === 0xd9) break // 이미지 데이터 시작 → 더 볼 것 없음
    const len = (bytes[i + 2] << 8) | bytes[i + 3]
    if (len < 2) break
    // APP1 "Exif\0\0"
    if (marker === 0xe1 && bytes[i + 4] === 0x45 && bytes[i + 5] === 0x78 && bytes[i + 6] === 0x69 && bytes[i + 7] === 0x66) {
      const t = i + 10
      const end = Math.min(bytes.length, i + 2 + len)
      const le = bytes[t] === 0x49 && bytes[t + 1] === 0x49
      const u16 = (o: number) => (o + 2 > end ? 0 : le ? bytes[o] | (bytes[o + 1] << 8) : (bytes[o] << 8) | bytes[o + 1])
      const u32 = (o: number) => (o + 4 > end ? 0 : le ? (u16(o + 2) << 16) | u16(o) : (u16(o) << 16) | u16(o + 2)) >>> 0
      const ifd = t + u32(t + 4)
      const count = u16(ifd)
      for (let k = 0; k < count; k++) {
        const e = ifd + 2 + k * 12
        if (e + 12 > end) break
        if (u16(e) === 0x0112) {
          const v = u16(e + 8)
          return v >= 1 && v <= 8 ? v : 1
        }
      }
      return 1
    }
    i += 2 + len
  }
  return 1
}

async function decode(file: Blob): Promise<{ source: CanvasImageSource; width: number; height: number; close: () => void }> {
  if (typeof createImageBitmap === 'function') {
    try {
      // EXIF 방향을 반영해 바로 선 그림으로 읽는다 (이 옵션을 모르는 옛 브라우저는 아래 <img> 로)
      const bmp = await createImageBitmap(file, { imageOrientation: 'from-image' })
      return { source: bmp, width: bmp.width, height: bmp.height, close: () => bmp.close() }
    } catch {
      // 아래 방법으로 다시 시도
    }
  }
  const url = URL.createObjectURL(file)
  try {
    const img = new Image()
    img.decoding = 'async'
    img.src = url
    await img.decode()
    return { source: img, width: img.naturalWidth, height: img.naturalHeight, close: () => undefined }
  } finally {
    URL.revokeObjectURL(url)
  }
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality?: number): Promise<Blob> {
  return new Promise((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('이미지를 변환하지 못했어요'))), type, quality),
  )
}

/**
 * 고른 사진의 복사본을 앱 저장소에 넣는다. 원본을 지워도 글 속 이미지는 남는다.
 * @return 본문에 쓸 상대 경로 (images/…)
 */
export async function importImageFile(file: Blob): Promise<string> {
  const decoded = await decode(file)
  try {
    const { width, height } = decoded
    if (!width || !height) throw new Error('이미지를 읽을 수 없어요')
    const scale = Math.min(1, MAX_IMAGE_EDGE / Math.max(width, height))
    // 원본을 그대로 두는 건 줄일 필요가 없고 방향 정보도 없는 JPEG·PNG 뿐.
    // 방향 정보만 있는 사진을 그대로 두면 PDF 와 안드로이드 앱에서 옆으로 누워 나온다.
    const original = scale === 1 && (file.type === 'image/jpeg' || file.type === 'image/png') ? await file.arrayBuffer() : null
    const keepOriginal = original != null && (file.type === 'image/png' || jpegOrientation(new Uint8Array(original)) === 1)
    let data: ArrayBuffer
    let type: string
    let w = width
    let h = height
    if (keepOriginal) {
      data = original
      type = file.type
    } else {
      w = Math.max(1, Math.round(width * scale))
      h = Math.max(1, Math.round(height * scale))
      const canvas = document.createElement('canvas')
      canvas.width = w
      canvas.height = h
      const ctx = canvas.getContext('2d')
      if (!ctx) throw new Error('이미지를 변환하지 못했어요')
      ctx.drawImage(decoded.source, 0, 0, w, h)
      // 투명할 수 있는 형식은 PNG, 사진은 JPEG
      type = file.type === 'image/png' || file.type === 'image/gif' || file.type === 'image/webp' ? 'image/png' : 'image/jpeg'
      data = await (await canvasToBlob(canvas, type, 0.9)).arrayBuffer()
    }
    const path = `images/${newId()}.${type === 'image/png' ? 'png' : 'jpg'}`
    await db.imageData.put({ path, data, type, width: w, height: h, createdAt: clock.now() })
    return path
  } finally {
    decoded.close()
  }
}

// ---------------------------------------------------------------- 화면 표시용 주소

const urlCache = new Map<string, string>()
const pending = new Map<string, Promise<string | null>>()

export function imageUrl(path: string): Promise<string | null> {
  const cached = urlCache.get(path)
  if (cached) return Promise.resolve(cached)
  let p = pending.get(path)
  if (!p) {
    p = db.imageData.get(path).then((item) => {
      pending.delete(path)
      if (!item) return null
      const url = URL.createObjectURL(new Blob([item.data], { type: item.type }))
      urlCache.set(path, url)
      return url
    })
    pending.set(path, p)
  }
  return p
}

/** 이미지 경로(images/…)를 화면에 보여 줄 주소로 바꾼다. 없으면 null (찾을 수 없음) */
export function useImageUrl(path: string | null | undefined): { url: string | null; loading: boolean } {
  const [state, setState] = useState<{ path: string | null; url: string | null; loading: boolean }>({
    path: path ?? null,
    url: path ? urlCache.get(path) ?? null : null,
    loading: !!path && !urlCache.has(path),
  })
  useEffect(() => {
    if (!path) {
      setState({ path: null, url: null, loading: false })
      return
    }
    const cached = urlCache.get(path)
    if (cached) {
      setState({ path, url: cached, loading: false })
      return
    }
    let alive = true
    setState({ path, url: null, loading: true })
    imageUrl(path).then((url) => alive && setState({ path, url, loading: false }))
    return () => {
      alive = false
    }
  }, [path])
  return state.path === (path ?? null) ? { url: state.url, loading: state.loading } : { url: null, loading: true }
}

export function forgetImageUrl(path: string): void {
  const url = urlCache.get(path)
  if (url) URL.revokeObjectURL(url)
  urlCache.delete(path)
}
