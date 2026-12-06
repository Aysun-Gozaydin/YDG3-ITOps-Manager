import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// Gelistirmede /api istekleri backend'e yonlendirilir; bu yuzden backend'de CORS gerekmez.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      // API_TARGET ile baska backend'e yonlendirilebilir (ornek: test DB'ye bagli 8081 ornegi).
      '/api': { target: process.env.API_TARGET ?? 'http://localhost:8080', changeOrigin: true },
    },
  },
});
