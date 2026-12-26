import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

const backendProxy = {
  '^/api(?:/|$)': {
    target: 'http://127.0.0.1:8080',
    changeOrigin: true,
  },

  '^/actuator/health$': {
    target: 'http://127.0.0.1:8080',
    changeOrigin: true,
  },
}

export default defineConfig({
  plugins: [react(), tailwindcss()],

  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: backendProxy,
  },

  preview: {
    host: '127.0.0.1',
    port: 4173,
    strictPort: true,
    proxy: backendProxy,
  },

  test: {
    environment: 'jsdom',
    setupFiles: ['./src/tests/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
  },
})
