import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  // Where the Spring Boot backend runs during development.
  const backendUrl = env.VITE_BACKEND_URL || 'http://localhost:8080'

  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 5173,
      // DEV PROXY: the browser calls http://localhost:5173/api/...,
      // and Vite forwards it to http://localhost:8080/api/...
      proxy: {
        '/api': { target: backendUrl, changeOrigin: true },
      },
    },
  }
})
