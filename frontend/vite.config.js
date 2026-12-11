import { defineConfig } from 'vite';
import Uni from '@dcloudio/vite-plugin-uni';

export default defineConfig({
  plugins: [(Uni.default ?? Uni)()],
  server: {
    host: '127.0.0.1',
    proxy: {
      '/api': { target: process.env.VITE_API_TARGET || 'http://127.0.0.1:8080' },
    },
  },
});
