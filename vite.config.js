import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Relative base is required so assets resolve correctly inside the
// Capacitor WebView (served from the app bundle, not a web root).
export default defineConfig({
  plugins: [react()],
  base: './',
  build: {
    outDir: 'dist',
  },
});
