import { useLiveQuery } from 'dexie-react-hooks'
import { Formatters } from '../lib/format'
import { bookSummaries } from '../lib/repo'
import { navigate } from '../router'
import { Empty, ScrollArea, TopBar } from '../ui/controls'
import { Icon } from '../ui/Icon'

export function StatsTab() {
  const summaries = useLiveQuery(bookSummaries, [])
  if (!summaries) return <TopBar title="통계" />
  const books = [...summaries].sort((a, b) => b.totalWordCount - a.totalWordCount)
  const total = books.reduce((n, s) => n + s.totalWordCount, 0)
  const chapters = books.reduce((n, s) => n + s.chapterCount, 0)
  const max = Math.max(0, ...books.map((s) => s.totalWordCount))
  return (
    <>
      <TopBar title="통계" />
      {books.length === 0 ? (
        <Empty icon={<Icon name="BarChart" size={56} />} title="아직 통계가 없어요">
          작품을 만들고 글을 쓰면 글자 수가 여기에 모입니다.
        </Empty>
      ) : (
        <ScrollArea id="stats">
          <div className="content-width" style={{ padding: '8px 20px 40px' }}>
            <div className="card" style={{ padding: 20 }}>
              <div className="label">전체 본문 글자 수</div>
              <div style={{ fontSize: 32, fontWeight: 700, margin: '6px 0 4px' }}>{Formatters.chars(total)}</div>
              <div className="small faint">Markdown 기호·이미지 경로를 뺀 공백 포함 글자 수</div>
            </div>
            <div className="stat-tiles" style={{ marginTop: 12 }}>
              <Tile label="작품" value={Formatters.count(books.length)} />
              <Tile label="챕터" value={Formatters.count(chapters)} />
              <Tile label="챕터 평균" value={Formatters.chars(chapters ? Math.floor(total / chapters) : 0)} />
            </div>
            <div className="section-header" style={{ padding: '24px 0 8px' }}>
              작품별
            </div>
            {books.map((s) => (
              <button
                key={s.book.id}
                type="button"
                onClick={() => navigate(`/book/${s.book.id}`)}
                style={{ display: 'block', width: '100%', textAlign: 'left', padding: '8px 0' }}
              >
                <div style={{ display: 'flex', gap: 8, marginBottom: 6 }}>
                  <span className="ellipsis" style={{ flex: 1, fontSize: 15 }}>
                    {s.book.title}
                  </span>
                  <span className="small muted">
                    {Formatters.chars(s.totalWordCount)} · 챕터 {s.chapterCount}
                  </span>
                </div>
                <div className="bar-track">
                  <div className="bar-fill" style={{ width: `${max ? (s.totalWordCount / max) * 100 : 0}%` }} />
                </div>
              </button>
            ))}
          </div>
        </ScrollArea>
      )}
    </>
  )
}

function Tile({ label, value }: { label: string; value: string }) {
  return (
    <div className="stat-tile">
      <div className="label">{label}</div>
      <div className="stat-value">{value}</div>
    </div>
  )
}
