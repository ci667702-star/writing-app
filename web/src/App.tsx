import { lazy, Suspense, useEffect } from 'react'
import { replace, useRoute } from './router'
import { BackupScreen } from './screens/Backup'
import { BookDetailScreen } from './screens/BookDetail'
import { BookEditScreen } from './screens/BookEdit'
import { BookImagesScreen } from './screens/BookImages'
import { EditorScreen } from './screens/Editor'
import { HelpScreen } from './screens/Help'
import { HistoryScreen } from './screens/History'
import { MainScreen, type MainTab } from './screens/Main'
import { ReaderScreen } from './screens/Reader'
import { SearchScreen } from './screens/Search'
import { TrashScreen } from './screens/Trash'
import { OverlayHost } from './ui/overlay'

// PDF 엔진(글꼴 포함)은 무거워서 필요할 때만 불러온다
const PdfExportScreen = lazy(() => import('./screens/PdfExport').then((m) => ({ default: m.PdfExportScreen })))

export function App() {
  const route = useRoute()
  const [first, second, third] = route.parts
  let screen: React.ReactNode
  switch (first) {
    case undefined:
    case 'library':
    case 'stats':
    case 'settings':
      screen = <MainScreen tab={(first ?? 'library') as MainTab} />
      break
    case 'book':
      if (second === 'new') screen = <BookEditScreen key="new" bookId={null} />
      else if (third === 'edit') screen = <BookEditScreen key={second} bookId={second} />
      else if (third === 'images') screen = <BookImagesScreen key={second} bookId={second} />
      else if (third === 'pdf') screen = <PdfExportScreen key={second} bookId={second} />
      else if (second) screen = <BookDetailScreen key={second} bookId={second} />
      break
    case 'write':
      if (second) screen = <EditorScreen key={second} chapterId={second} jumpTo={numberOrNull(route.query.get('at'))} findQuery={route.query.get('q')} />
      break
    case 'read':
      if (second) screen = <ReaderScreen key={second} chapterId={second} />
      break
    case 'search':
      screen = <SearchScreen />
      break
    case 'trash':
      screen = <TrashScreen />
      break
    case 'history':
      screen = <HistoryScreen chapterId={route.query.get('chapter')} />
      break
    case 'help':
      screen = <HelpScreen />
      break
    case 'backup':
      screen = <BackupScreen />
      break
  }
  return (
    <>
      <Suspense fallback={<div className="screen" />}>{screen ?? <NotFound />}</Suspense>
      <OverlayHost />
    </>
  )
}

function numberOrNull(v: string | null): number | null {
  if (v == null) return null
  const n = Number(v)
  return Number.isFinite(n) ? n : null
}

function NotFound() {
  useEffect(() => replace('/'), [])
  return null
}
