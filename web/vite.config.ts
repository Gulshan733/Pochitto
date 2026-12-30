import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  // chrome95 is the last WebView available to Android 5.
  build: { target: 'chrome95', cssTarget: 'chrome95', outDir: '../agent/src/main/resources/web', emptyOutDir: true },
  server: { proxy: { '/api': 'http://127.0.0.1:8765' } }
})
