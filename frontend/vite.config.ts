import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '..', '')
  const proxy = env.VITE_API_PROXY || `http://localhost:${env.BACKEND_PORT || 8080}`

  return {
    plugins: [vue()],
    server: {
      port: Number(env.FRONTEND_PORT || 5173),
      proxy: { '/api': proxy, '/actuator/health': proxy },
    },
  }
})
