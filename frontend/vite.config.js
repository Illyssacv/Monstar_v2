import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxy = { '/api': env.API_PROXY_TARGET || 'http://localhost:8080' }

  return {
    plugins: [react()],
    // 5173 trùng với cors.allowed-origins mặc định của backend
    server: { port: 5173, proxy },
    preview: { port: 5173, proxy },
  }
})
