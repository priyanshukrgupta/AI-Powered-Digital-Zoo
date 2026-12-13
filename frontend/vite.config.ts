import { fileURLToPath, URL } from 'node:url';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';
import { loadEnv } from 'vite';
import { defineConfig } from 'vitest/config';

export default defineConfig(({ mode }) => {
  const rootEnvDir = fileURLToPath(new URL('..', import.meta.url));
  const env = loadEnv(mode, rootEnvDir, 'BACKEND_');
  const target = process.env.BACKEND_PROXY_TARGET || env.BACKEND_PROXY_TARGET || 'http://127.0.0.1:8080';
  return {
    envDir: rootEnvDir,
    envPrefix: 'VITE_',
    plugins: [react(), tailwindcss()],
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    server: {
      host: '127.0.0.1', port: 5173, strictPort: true,
      proxy: {
        '/ws': { target, ws: true, changeOrigin: false },
        '/api': { target, changeOrigin: false },
        '/actuator': { target, changeOrigin: false },
      },
    },
    build: {
      rollupOptions: {
        output: {
          manualChunks(id) {
            const moduleId = id.replaceAll('\\', '/');
            if (/\/node_modules\/(?:react|react-dom|scheduler|react-router|react-router-dom)\//.test(moduleId)) {
              return 'react-vendor';
            }
            if (/\/node_modules\/(?:@tanstack\/[^/]+|axios|zod)\//.test(moduleId)) {
              return 'data-vendor';
            }
            if (/\/node_modules\/(?:framer-motion|motion-dom|motion-utils|@radix-ui\/[^/]+|lucide-react|class-variance-authority|clsx|tailwind-merge)\//.test(moduleId)) {
              return 'motion-ui-vendor';
            }
          },
        },
      },
    },
    test: {
      maxWorkers: 1,
      environment: 'jsdom', setupFiles: ['./src/test/setup.ts'],
      include: ['src/**/*.test.{ts,tsx}'], clearMocks: true,
    },
  };
});
