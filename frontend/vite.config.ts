import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  // xfwd: gửi kèm IP thật của trình duyệt để backend giới hạn số lượt theo từng máy
  const proxy = { '/api': { target: env.API_PROXY_TARGET || 'http://localhost:8080', xfwd: true } }

  return {
    plugins: [react()],
    // 5173 trùng với cors.allowed-origins mặc định của backend
    server: { port: 5173, proxy },
    preview: { port: 5173, proxy },
  }
})
