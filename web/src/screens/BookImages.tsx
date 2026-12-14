import { useLiveQuery } from 'dexie-react-hooks'
import { useState } from 'react'
import { Formatters } from '../lib/format'
import { forgetImageUrl, useImageUrl } from '../lib/images'
import { imageMarkdown } from '../lib/markdown'
import { bookImages, cleanupUnusedImages, deleteImage, getBook, imageUsageIndex, setCover } from '../lib/repo'
import { imageUseCount, isImageUsed, type ImageRecord, type ImageUsage } from '../lib/types'
import { db } from '../lib/db'
import { navigate } from '../router'
import { Empty, ScrollArea, TopBar } from '../ui/controls'
import { Icon } from '../ui/Icon'
import { confirm, Sheet, showSnackbar } from '../ui/overlay'

interface Item {
  image: ImageRecord
  usage: ImageUsage
  size: number
}

export function BookImagesScreen({ bookId }: { bookId: string }) {
  const book = useLiveQuery(() => getBook(bookId), [bookId])
  const items = useLiveQuery(async (): Promise<Item[]> => {
    const [images, index] = await Promise.all([bookImages(bookId), imageUsageIndex()])
    const sizes = await db.imageData.bulkGet(images.map((i) => i.relativePath))
    return images.map((image, i) => ({ image, usage: index(image.relativePath), size: sizes[i]?.data.byteLength ?? 0 }))
  }, [bookId])
  const [selected, setSelected] = useState<Item | null>(null)
  const unused = items?.filter((i) => !isImageUsed(i.usage)).length ?? 0

  const cleanup = async () => {
    if (!unused) {
      showSnackbar('정리할 이미지가 없어요')
      return
    }
    const ok = await confirm({ title: '미사용 이미지 정리', message: `본문과 표지 어디에도 쓰이지 않는 이미지 ${unused}개를 삭제합니다.`, confirmText: '정리', danger: true })
    if (!ok) return
    const removed = await cleanupUnusedImages(bookId)
    showSnackbar(removed ? `쓰이지 않는 이미지 ${removed}개를 정리했어요` : '정리할 이미지가 없어요')
  }

  const remove = async (item: Item) => {
    const count = imageUseCount(item.usage)
    const warning = count > 0 ? `이 이미지는 ${count}곳에서 쓰이고 있어요. 삭제하면 그 자리에 '이미지를 찾을 수 없어요'가 표시됩니다.` : '어디에서도 쓰이지 않는 이미지입니다.'
    const ok = await confirm({ title: '이미지 삭제', message: `${warning} 삭제한 이미지는 되돌릴 수 없어요.`, confirmText: '삭제', danger: true })
    if (!ok) return
    setSelected(null)
    await deleteImage(item.image.relativePath)
    forgetImageUrl(item.image.relativePath)
    showSnackbar('이미지를 삭제했어요')
  }

  return (
    <div className="screen">
      <TopBar
        back={`/book/${bookId}`}
        title={`이미지 관리${items ? ` (${items.length})` : ''}`}
        actions={
          <button type="button" className="text-btn" onClick={cleanup} disabled={!items?.length}>
            미사용 정리
          </button>
        }
      />
      {items?.length === 0 ? (
        <Empty icon={<Icon name="PhotoLibrary" size={56} />} title="이미지가 없어요">
          에디터의 이미지 버튼이나 작품 정보의 표지 선택으로 추가할 수 있어요.
        </Empty>
      ) : (
        <ScrollArea>
          <div className="image-grid">
            {items?.map((item) => (
              <button key={item.image.id} type="button" className="image-cell" onClick={() => setSelected(item)}>
                <Thumb path={item.image.relativePath} />
                <span className={isImageUsed(item.usage) ? 'muted' : ''} style={!isImageUsed(item.usage) ? { color: 'var(--error)' } : undefined}>
                  {book?.coverImagePath === item.image.relativePath ? '표지' : isImageUsed(item.usage) ? `사용 중 ${imageUseCount(item.usage)}` : '미사용'} · {Formatters.fileSize(item.size)}
                </span>
              </button>
            ))}
          </div>
        </ScrollArea>
      )}
      {selected && (
        <Sheet onClose={() => setSelected(null)} label="이미지 정보">
          <div style={{ fontSize: 18, fontWeight: 600, marginBottom: 10 }}>이미지 정보</div>
          <div style={{ display: 'flex', justifyContent: 'center', background: 'var(--container)', borderRadius: 12, padding: 8 }}>
            <Thumb path={selected.image.relativePath} large />
          </div>
          <div className="small muted" style={{ marginTop: 10, lineHeight: 1.6, wordBreak: 'break-all' }}>
            경로: {selected.image.relativePath}
            <br />
            크기: {Formatters.fileSize(selected.size)} · 추가: {Formatters.date(selected.image.createdAt)}
          </div>
          <div style={{ marginTop: 10, fontWeight: 600, fontSize: 14 }}>사용 위치</div>
          <div className="small" style={{ lineHeight: 1.7 }}>
            {!isImageUsed(selected.usage) && <div className="muted">없음</div>}
            {selected.usage.coverOf.map((b) => (
              <div key={b.id}>· 표지: {b.title}</div>
            ))}
            {selected.usage.chapters.map((c) => (
              <button key={c.id} type="button" style={{ display: 'block', color: 'var(--primary)' }} onClick={() => !c.trashed && navigate(`/write/${c.id}`)}>
                · 챕터: {c.title}
                {c.trashed && ' (휴지통)'}
              </button>
            ))}
            {selected.usage.versionCount > 0 && <div>· 이전 버전 기록 {selected.usage.versionCount}개</div>}
          </div>
          <div className="stack" style={{ marginTop: 16 }}>
            <button
              type="button"
              className="btn block tonal"
              onClick={async () => {
                await setCover(bookId, selected.image.relativePath)
                setSelected(null)
                showSnackbar('표지로 설정했어요')
              }}
            >
              이 작품의 표지로 설정
            </button>
            <button
              type="button"
              className="btn block tonal"
              onClick={async () => {
                try {
                  await navigator.clipboard.writeText(imageMarkdown(selected.image.relativePath))
                  showSnackbar('Markdown 코드를 복사했어요')
                } catch {
                  showSnackbar('복사하지 못했어요')
                }
              }}
            >
              Markdown 코드 복사
            </button>
            <button type="button" className="btn block outline" style={{ color: 'var(--error)' }} onClick={() => void remove(selected)}>
              삭제
            </button>
          </div>
        </Sheet>
      )}
    </div>
  )
}

function Thumb({ path, large }: { path: string; large?: boolean }) {
  const { url, loading } = useImageUrl(path)
  if (large) {
    return url ? <img src={url} alt="" style={{ maxWidth: '100%', maxHeight: '40vh', borderRadius: 6 }} /> : <div className="muted small">{loading ? '' : '이미지를 찾을 수 없어요'}</div>
  }
  return <div className="thumb">{url ? <img src={url} alt="" loading="lazy" /> : !loading && <Icon name="Image" className="faint" />}</div>
}

