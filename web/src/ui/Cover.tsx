import { useImageUrl } from '../lib/images'
import { Icon } from './Icon'

/** @param title 비워 두면 (작은 표지) 글자 대신 책 아이콘을 보여 준다 */
export function Cover({ path, title, className, style }: { path: string | null; title: string; className?: string; style?: React.CSSProperties }) {
  const { url, loading } = useImageUrl(path)
  if (path && (url || loading)) {
    return (
      <div className={`cover${className ? ' ' + className : ''}`} style={style}>
        {url && <img src={url} alt="" draggable={false} />}
      </div>
    )
  }
  const named = title.trim() !== ''
  return (
    <div className={`cover text-cover${named ? '' : ' no-title'}${className ? ' ' + className : ''}`} style={style}>
      {named ? <span className="clamp-4" style={{ overflowWrap: 'anywhere' }}>{title}</span> : <Icon name="MenuBook" />}
    </div>
  )
}
