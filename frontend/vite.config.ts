import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        // Preserva o Host original (localhost ou 127.0.0.1) para manter mesma origem nos cookies e CSRF.
        changeOrigin: false,
      },
    },
  },
});
