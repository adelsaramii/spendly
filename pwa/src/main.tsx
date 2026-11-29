import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { registerSW } from 'virtual:pwa-register';
import App from './App';
import { authFetch } from './api/httpClient';
import './styles/global.css';

// Dev-only hook so the Playwright silent-refresh suite can drive authFetch
// from `page.evaluate` without coupling the test runner to our module graph.
// Guarded on `import.meta.env.DEV` so this is tree-shaken out of prod bundles.
if (import.meta.env.DEV && typeof window !== 'undefined') {
  (window as unknown as { __authFetchForTest?: typeof fetch }).__authFetchForTest =
    authFetch as unknown as typeof fetch;
}

// Register the service worker as early as possible so the app shell and
// opportunistically-fetched API responses are available on the next cold load
// even when the network is unavailable.
if (typeof window !== 'undefined') {
  registerSW({ immediate: true });
}

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

const rootEl = document.getElementById('root');
if (!rootEl) {
  throw new Error('Missing #root element in index.html');
}

ReactDOM.createRoot(rootEl).render(
  <React.StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </QueryClientProvider>
  </React.StrictMode>
);
