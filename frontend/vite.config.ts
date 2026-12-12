import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  // The release workflow and Docker build pass the classified release version and a
  // UTC build timestamp as VITE_BUILD_VERSION/VITE_BUILD_TIMESTAMP. Local development
  // and builds without that metadata still get a fresh UTC timestamp computed here,
  // never the visitor's clock.
  const buildTimestamp = env.VITE_BUILD_TIMESTAMP || new Date().toISOString()
  return {
    plugins: [vue(), tailwindcss()],
    define: {
      __FLIGHTLOG_BUILD_VERSION__: JSON.stringify(env.VITE_BUILD_VERSION ?? ''),
      __FLIGHTLOG_BUILD_TIMESTAMP__: JSON.stringify(buildTimestamp),
    },
    server: {
      proxy: {
        '/api': {
          target: env.VITE_BACKEND_URL ?? 'http://localhost:8080',
          changeOrigin: true,
        },
      },
    },
    test: {
      environment: 'jsdom',
      clearMocks: true,
    },
  }
})