import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['icons/icon-192.png', 'icons/icon-512.png'],
      workbox: {
        globPatterns: ['**/*.{js,css,html,ico,png,svg,webmanifest}'],
        // SPA fallback: unresolved navigation requests (e.g. /dashboard reached
        // directly while offline after a prior visit) fall through to the
        // precached app shell so React Router can hydrate the route.
        navigateFallback: '/index.html',
        navigateFallbackDenylist: [/^\/api\//],
        cleanupOutdatedCaches: true,
        runtimeCaching: [
          {
            // API GETs: fresh when online, cached fallback when offline.
            // Scoped to same-origin /api/* only so cross-origin fetches that
            // happen to share a path segment never land in this bucket
            // (CWE-525 defence). Opaque responses (status 0) are excluded to
            // avoid a cache-poisoning surface (CWE-345); only 200 is stored.
            urlPattern: ({ url, sameOrigin, request }) =>
              request.method === 'GET' &&
              sameOrigin &&
              url.pathname.startsWith('/api/'),
            handler: 'NetworkFirst',
            options: {
              cacheName: 'spendly-api-get',
              networkTimeoutSeconds: 5,
              expiration: {
                maxEntries: 100,
                maxAgeSeconds: 24 * 60 * 60, // 24h
              },
              cacheableResponse: {
                statuses: [200],
              },
            },
          },
          {
            // Google Fonts stylesheets — stale-while-revalidate keeps typography
            // crisp when back online but never blocks offline boots.
            urlPattern: ({ url }) => url.origin === 'https://fonts.googleapis.com',
            handler: 'StaleWhileRevalidate',
            options: {
              cacheName: 'spendly-google-fonts-stylesheets',
            },
          },
          {
            urlPattern: ({ url }) => url.origin === 'https://fonts.gstatic.com',
            handler: 'CacheFirst',
            options: {
              cacheName: 'spendly-google-fonts-webfonts',
              expiration: {
                maxEntries: 20,
                maxAgeSeconds: 60 * 60 * 24 * 365, // 1 year
              },
              cacheableResponse: {
                statuses: [0, 200],
              },
            },
          },
        ],
      },
      manifest: {
        name: 'Spendly',
        short_name: 'Spendly',
        description: 'Spendly — Calm Wallet. A warm, calm personal finance companion.',
        start_url: '/',
        scope: '/',
        display: 'standalone',
        orientation: 'portrait',
        // Brand surface (Light.surface-canvas → neutral-50 #F6F1E7)
        background_color: '#F6F1E7',
        // Brand accent (Light.accent-default → amber-700 #7E4E27 for AA contrast)
        theme_color: '#7E4E27',
        icons: [
          {
            src: '/icons/icon-192.png',
            sizes: '192x192',
            type: 'image/png',
            purpose: 'any maskable',
          },
          {
            src: '/icons/icon-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'any maskable',
          },
        ],
      },
    }),
  ],
  server: {
    port: 5173,
    strictPort: true,
  },
  preview: {
    port: 5173,
    strictPort: true,
  },
});
