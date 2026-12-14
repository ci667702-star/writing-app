import { Fragment, useMemo, type ReactNode } from 'react'
import { useImageUrl } from '../lib/images'
import { parseMarkdown, type MdBlock, type MdInline, type MdSpan } from '../lib/markdown'

/** Markdown 원본을 화면용으로 그린다 (미리보기·읽기 모드) */
export function MarkdownView({ markdown, className, style }: { markdown: string; className?: string; style?: React.CSSProperties }) {
  const blocks = useMemo(() => parseMarkdown(markdown), [markdown])
  return (
    <div className={`md${className ? ' ' + className : ''}`} style={style}>
      {blocks.map((b, i) => (
        <Block key={i} block={b} />
      ))}
    </div>
  )
}

function Block({ block }: { block: MdBlock }): ReactNode {
  switch (block.type) {
    case 'heading': {
      const H = `h${Math.min(6, Math.max(1, block.level))}` as 'h1'
      return <H>{renderInline(block.text)}</H>
    }
    case 'paragraph':
      return <p>{renderInline(block.text)}</p>
    case 'quote':
      return (
        <blockquote>
          {block.blocks.map((b, i) => (
            <Block key={i} block={b} />
          ))}
        </blockquote>
      )
    case 'list': {
      const items = block.items.map((item, i) => (
        <li key={i}>
          {item.map((b, j) =>
            // 목록 안 문단은 <p> 대신 글자만 (간격이 너무 벌어지지 않도록)
            b.type === 'paragraph' && item.length === 1 ? <Fragment key={j}>{renderInline(b.text)}</Fragment> : <Block key={j} block={b} />,
          )}
        </li>
      ))
      return block.ordered ? <ol start={block.start}>{items}</ol> : <ul>{items}</ul>
    }
    case 'code':
      return (
        <pre>
          <code>{block.code}</code>
        </pre>
      )
    case 'image':
      return <MdImage source={block.source} alt={block.alt} />
    case 'rule':
      return (
        <div className="rule" role="separator">
          ＊　＊　＊
        </div>
      )
  }
}

function MdImage({ source, alt }: { source: string; alt: string }) {
  const local = source.startsWith('images/')
  const { url, loading } = useImageUrl(local ? source : null)
  if (local && loading) return <figure style={{ minHeight: 120 }} />
  if (!url) {
    return (
      <figure>
        <div className="missing-image">
          {local ? '이미지를 찾을 수 없어요' : '이 앱에서는 인터넷 이미지를 불러오지 않아요'}
          <br />
          <span className="small">{alt || source}</span>
        </div>
      </figure>
    )
  }
  return (
    <figure>
      <img src={url} alt={alt} loading="lazy" />
    </figure>
  )
}

const SAFE_URL = /^(https?:|mailto:)/i

/** 겹칠 수 있는 꾸밈(굵게 안의 기울임 등)을 경계마다 잘라 그린다 */
export function renderInline(inline: MdInline): ReactNode {
  const { text, spans } = inline
  if (!spans.length) return text
  const cuts = new Set<number>([0, text.length])
  for (const s of spans) {
    cuts.add(s.start)
    cuts.add(s.end)
  }
  const points = [...cuts].filter((p) => p >= 0 && p <= text.length).sort((a, b) => a - b)
  const out: ReactNode[] = []
  for (let i = 0; i < points.length - 1; i++) {
    const a = points[i]
    const b = points[i + 1]
    if (a === b) continue
    const active = spans.filter((s) => s.start <= a && s.end >= b)
    out.push(wrapSegment(text.slice(a, b), active, i))
  }
  return out
}

function wrapSegment(segment: string, active: MdSpan[], key: number): ReactNode {
  let node: ReactNode = segment
  for (const s of active) {
    switch (s.style) {
      case 'BOLD':
        node = <strong>{node}</strong>
        break
      case 'ITALIC':
        node = <em>{node}</em>
        break
      case 'STRIKE':
        node = <s>{node}</s>
        break
      case 'CODE':
        node = <code>{node}</code>
        break
      case 'LINK':
        node =
          s.url && SAFE_URL.test(s.url) ? (
            <a href={s.url} target="_blank" rel="noopener noreferrer">
              {node}
            </a>
          ) : (
            <u>{node}</u>
          )
        break
    }
  }
  return <Fragment key={key}>{node}</Fragment>
}
