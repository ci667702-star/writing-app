import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import { VitePWA } from 'vite-plugin-pwa'

// base: './' → 어느 주소(하위 경로 포함)에 올려도 동작한다
export default defineConfig({
  base: './',
  // PDF 화면(글꼴 처리 라이브러리 포함)은 필요할 때만 따로 불러오므로 큰 조각이어도 괜찮다
  build: { chunkSizeWarningLimit: 1300 },
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      injectRegister: 'auto',
      // 아이콘·manifest 는 아래 globPatterns 가 이미 담는다 (중복 방지)
      includeManifestIcons: false,
      manifest: {
        id: './',
        name: 'Writing Studio',
        short_name: 'Writing Studio',
        description: '인터넷 없이 쓰는 개인 집필 앱',
        lang: 'ko',
        start_url: './',
        scope: './',
        display: 'standalone',
        orientation: 'any',
        background_color: '#F7F7F7',
        theme_color: '#F7F7F7',
        icons: [
          { src: 'icons/icon-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'icons/icon-512.png', sizes: '512x512', type: 'image/png' },
          { src: 'icons/icon-maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
      },
      workbox: {
        // 아이콘·글꼴(약 10MB)까지 미리 받아 두어 처음부터 인터넷 없이 PDF 를 만들 수 있게 한다.
        // (includeAssets 를 함께 쓰면 같은 파일이 두 번 올라가므로 globPatterns 하나로만 정한다)
        globPatterns: ['**/*.{js,css,html,png,svg,ttf}'],
        maximumFileSizeToCacheInBytes: 8 * 1024 * 1024,
        navigateFallback: 'index.html',
        cleanupOutdatedCaches: true,
      },
    }),
  ],
  test: {
    environment: 'node',
    include: ['test/**/*.test.ts'],
    setupFiles: ['test/setup.ts'],
  },
})
