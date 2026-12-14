import { useImageUrl } from '../lib/images'

export function Cover({ path, title, className, style }: { path: string | null; title: string; className?: string; style?: React.CSSProperties }) {
  const { url, loading } = useImageUrl(path)
  if (path && (url || loading)) {
    return (
      <div className={`cover${className ? ' ' + className : ''}`} style={style}>
        {url && <img src={url} alt="" draggable={false} />}
      </div>
    )
  }
  return (
    <div className={`cover text-cover${className ? ' ' + className : ''}`} style={style}>
      <span className="clamp-4" style={{ overflowWrap: 'anywhere' }}>{title || '제목 없음'}</span>
    </div>
  )
}
