import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5174,
    strictPort: true,
    host: 'localhost',
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return undefined
          if (id.includes('/recharts/') || id.includes('\\recharts\\') || id.includes('/d3-') || id.includes('\\d3-') || id.includes('/victory-vendor/') || id.includes('\\victory-vendor\\')) {
            return 'vendor-recharts'
          }
          if (id.includes('/lucide-react/') || id.includes('\\lucide-react\\')) {
            return 'vendor-icons'
          }
          if (id.includes('/react-router') || id.includes('\\react-router') || id.includes('/react-dom/') || id.includes('\\react-dom\\') || id.includes('/react/') || id.includes('\\react\\')) {
            return 'vendor-react'
          }
          return undefined
        },
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: './src/test/setup.js',
  },
})
