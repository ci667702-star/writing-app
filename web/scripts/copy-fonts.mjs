// PDF 와 화면에 쓰는 한글 글꼴(나눔명조·나눔고딕, SIL OFL 1.1)을 node_modules 에서 public/fonts 로 복사한다.
import { copyFileSync, existsSync, mkdirSync, statSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const out = join(root, 'public', 'fonts')
mkdirSync(out, { recursive: true })

const fonts = [
  ['@expo-google-fonts/nanum-myeongjo/400Regular/NanumMyeongjo_400Regular.ttf', 'NanumMyeongjo-Regular.ttf'],
  ['@expo-google-fonts/nanum-myeongjo/700Bold/NanumMyeongjo_700Bold.ttf', 'NanumMyeongjo-Bold.ttf'],
  ['@expo-google-fonts/nanum-gothic/400Regular/NanumGothic_400Regular.ttf', 'NanumGothic-Regular.ttf'],
  ['@expo-google-fonts/nanum-gothic/700Bold/NanumGothic_700Bold.ttf', 'NanumGothic-Bold.ttf'],
]
for (const [from, to] of fonts) {
  const src = join(root, 'node_modules', from)
  const dest = join(out, to)
  if (!existsSync(src)) throw new Error(`글꼴을 찾을 수 없어요: ${src} (npm install 을 먼저 실행하세요)`)
  if (existsSync(dest) && statSync(dest).size === statSync(src).size) continue
  copyFileSync(src, dest)
}
console.log(`fonts: ${fonts.length}개 준비됨 → public/fonts`)
