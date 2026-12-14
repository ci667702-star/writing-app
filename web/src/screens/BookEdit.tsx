import { useEffect, useRef, useState } from 'react'
import { importImageFile } from '../lib/images'
import { createBook, getBook, registerImage, updateBook, deleteImageIfUnused } from '../lib/repo'
import type { BookDraft } from '../lib/types'
import { goBack, replace } from '../router'
import { ScrollArea, TopBar } from '../ui/controls'
import { Cover } from '../ui/Cover'
import { Icon } from '../ui/Icon'
import { confirm, showSnackbar, withBusy } from '../ui/overlay'

const EMPTY: BookDraft = { title: '', description: '', authorNote: '', coverImagePath: null, genre: null, tags: [] }

export function BookEditScreen({ bookId }: { bookId: string | null }) {
  const [draft, setDraft] = useState<BookDraft | null>(bookId ? null : EMPTY)
  const original = useRef<BookDraft>(EMPTY)
  const [tagInput, setTagInput] = useState('')
  const [titleError, setTitleError] = useState(false)
  const fileRef = useRef<HTMLInputElement>(null)
  // 이 화면에서 새로 가져온 표지 (저장하지 않고 나가면 정리)
  const imported = useRef<string[]>([])

  useEffect(() => {
    if (!bookId) return
    getBook(bookId).then((b) => {
      if (!b) return goBack('/')
      const d: BookDraft = {
        title: b.title,
        description: b.description,
        authorNote: b.authorNote,
        coverImagePath: b.coverImagePath,
        genre: b.genre,
        tags: b.tags.map((t) => t.name),
      }
      original.current = d
      setDraft(d)
    })
  }, [bookId])

  if (!draft) return <div className="screen"><TopBar back="/" /></div>
  const set = (patch: Partial<BookDraft>) => setDraft({ ...draft, ...patch })
  const dirty = JSON.stringify({ ...draft, tags: pendingTags(draft.tags, tagInput) }) !== JSON.stringify(original.current)

  const leave = async () => {
    if (dirty && !(await confirm({ title: '저장하지 않고 나갈까요?', message: '입력한 내용이 저장되지 않습니다.', confirmText: '나가기', danger: true }))) return
    for (const p of imported.current) void deleteImageIfUnused(p)
    goBack(bookId ? `/book/${bookId}` : '/')
  }

  const save = async () => {
    const final = { ...draft, title: draft.title.trim(), tags: pendingTags(draft.tags, tagInput) }
    if (!final.title) {
      setTitleError(true)
      return
    }
    if (bookId) {
      await updateBook(bookId, final)
      if (final.coverImagePath) await registerImage(bookId, null, final.coverImagePath)
      const old = original.current.coverImagePath
      if (old && old !== final.coverImagePath) void deleteImageIfUnused(old)
      goBack(`/book/${bookId}`)
    } else {
      const id = await createBook(final)
      if (final.coverImagePath) await registerImage(id, null, final.coverImagePath)
      replace(`/book/${id}`)
    }
    for (const p of imported.current) if (p !== final.coverImagePath) void deleteImageIfUnused(p)
  }

  const pickCover = async (file: File | undefined) => {
    if (!file) return
    try {
      const path = await withBusy('이미지를 가져오는 중…', () => importImageFile(file))
      imported.current.push(path)
      set({ coverImagePath: path })
    } catch (e) {
      showSnackbar(`이미지를 가져오지 못했어요: ${(e as Error).message}`)
    }
  }

  const addTags = () => {
    const next = pendingTags(draft.tags, tagInput)
    setTagInput('')
    set({ tags: next })
  }

  return (
    <div className="screen">
      <TopBar
        onBack={leave}
        title={bookId ? '작품 정보' : '새 작품'}
        actions={
          <button type="button" className="text-btn" onClick={save}>
            저장
          </button>
        }
      />
      <ScrollArea>
        <div className="content-width pad" style={{ paddingBottom: 80 }}>
          <div style={{ display: 'flex', gap: 16, alignItems: 'flex-end', marginBottom: 20 }}>
            <Cover path={draft.coverImagePath} title={draft.title} style={{ width: 96, flex: 'none' }} />
            <div className="stack" style={{ flex: 1 }}>
              <button type="button" className="btn tonal" onClick={() => fileRef.current?.click()}>
                <Icon name="Image" size={18} />
                {draft.coverImagePath ? '표지 바꾸기' : '표지 선택'}
              </button>
              {draft.coverImagePath && (
                <button type="button" className="btn outline" onClick={() => set({ coverImagePath: null })}>
                  표지 없애기
                </button>
              )}
              <div className="small muted">이미지는 앱 안에 복사되어 보관돼요.</div>
            </div>
            <input
              ref={fileRef}
              type="file"
              accept="image/*"
              hidden
              onChange={(e) => {
                void pickCover(e.target.files?.[0])
                e.target.value = ''
              }}
            />
          </div>
          <label className="field">
            <span className="field-label">제목 *</span>
            <input
              className="input"
              value={draft.title}
              maxLength={200}
              autoFocus={!bookId}
              onChange={(e) => {
                setTitleError(false)
                set({ title: e.target.value })
              }}
              style={titleError ? { borderColor: 'var(--error)' } : undefined}
            />
            {titleError && <span className="small" style={{ color: 'var(--error)' }}>제목을 입력해 주세요</span>}
          </label>
          <label className="field">
            <span className="field-label">장르</span>
            <input className="input" value={draft.genre ?? ''} placeholder="예: 판타지, 로맨스, 에세이" maxLength={60} onChange={(e) => set({ genre: e.target.value })} />
          </label>
          <div className="field">
            <span className="field-label">태그</span>
            <div style={{ display: 'flex', gap: 8 }}>
              <input
                className="input"
                value={tagInput}
                placeholder="입력 후 추가 (쉼표로 여러 개)"
                enterKeyHint="done"
                onChange={(e) => setTagInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                    e.preventDefault()
                    addTags()
                  }
                }}
              />
              <button type="button" className="btn tonal" onClick={addTags} disabled={!tagInput.trim()} aria-label="태그 추가">
                추가
              </button>
            </div>
            {draft.tags.length > 0 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginTop: 10 }}>
                {draft.tags.map((t) => (
                  <span key={t} className="chip selected">
                    #{t}
                    <button type="button" aria-label={`${t} 삭제`} onClick={() => set({ tags: draft.tags.filter((x) => x !== t) })} style={{ display: 'inline-flex' }}>
                      <Icon name="Close" size={16} />
                    </button>
                  </span>
                ))}
              </div>
            )}
          </div>
          <label className="field">
            <span className="field-label">작품 소개</span>
            <textarea className="textarea" rows={4} value={draft.description} onChange={(e) => set({ description: e.target.value })} />
          </label>
          <label className="field">
            <span className="field-label">작가의 말</span>
            <textarea className="textarea" rows={4} value={draft.authorNote} onChange={(e) => set({ authorNote: e.target.value })} />
          </label>
        </div>
      </ScrollArea>
    </div>
  )
}

/** 입력 중인 태그도 저장할 때 함께 넣는다 */
function pendingTags(tags: string[], input: string): string[] {
  const extra = input
    .split(',')
    .map((t) => t.trim().replace(/^#/, '').trim())
    .filter(Boolean)
  const out = [...tags]
  for (const t of extra) if (!out.includes(t)) out.push(t)
  return out
}
