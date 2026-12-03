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
        '/api': {
          target: backendUrl,
          changeOrigin: true,
          // The browser already only talks to this Vite server (same origin). Removing the Origin header
          // lets the app also work from another address, such as http://localhost:4173 (npm run preview)
          // or a phone on the same Wi-Fi (http://192.168.x.x:4173), without editing CORS_ALLOWED_ORIGINS.
          configure: (proxy) => {
            proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'))
          },
        },
      },
    },
    // `npm run preview` (the built app with the offline service worker) uses the same /api proxy.
    // allowedHosts: also accept a temporary https link from a Cloudflare quick tunnel (iPhone offline demo, guide 17).
    preview: { port: 4173, allowedHosts: ['.trycloudflare.com'] },
  }
})
