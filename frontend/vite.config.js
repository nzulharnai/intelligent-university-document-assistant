import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// The app calls the API by the relative path /api (src/api/axios.js); the dev server and `vite preview` forward it to
// the backend. So one public tunnel to the frontend port is enough for a demo (README «Демо по публичной ссылке»).
const BACKEND = 'http://localhost:8080'
const proxy = { '/api': { target: BACKEND, changeOrigin: true } }
// Cloudflare Quick Tunnel hosts (https://<random>.trycloudflare.com); Vite refuses unknown Host headers otherwise.
const allowedHosts = ['.trycloudflare.com']

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    strictPort: true, // backend CORS and OAuth2 redirect are bound to :5173
    proxy,
    allowedHosts,
  },
  preview: { proxy, allowedHosts },
})
