import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// 学员端挂载在 /learn/ 子路径下，与运营端共用同一个域名与 Nginx
export default defineConfig({
  base: '/learn/',
  plugins: [vue()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  server: {
    port: 5175,
    proxy: { '/api': { target: 'http://localhost:8090', changeOrigin: true } }
  },
  build: { outDir: 'dist' }
})
