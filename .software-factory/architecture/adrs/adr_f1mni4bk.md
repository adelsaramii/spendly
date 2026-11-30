# ADR-005: PWA stack: React + Vite with vite-plugin-pwa

> `adr_f1mni4bk` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
The PRD requires an installable PWA client alongside the Android app. The PWA's job is: render the ~10 screens from the design brief (Sign In, Sign Up, Dashboard, Add/Edit/List Expense, Categories, Settings, Currency, Forgot), talk to the Spring REST API, and be installable on iOS Safari / Android Chrome / desktop Chrome. No server-side rendering, no server routes (Spring owns the API), no SEO (it is behind a login wall). Offline-first is explicitly not required for v1.

## Decision
Build the PWA as a React 18 single-page app bundled with Vite. Use TypeScript. Use vite-plugin-pwa (Workbox under the hood) for the service worker, Web App Manifest, install prompt, and update notifications. Use React Router for client-side routing. State: React Query (TanStack Query) for server state, React Context for ephemeral UI state. Styling: Tailwind CSS mapped to the design-token file exported from the Figma design system (via Phase 3 token export task). Deploy as static files from a Spring Boot `/static` route or a separate static-site host — decision deferred to infra ADR.

### Rationale
A single-page React + Vite build is the simplest PWA machinery for a login-gated app with no SEO needs. Vite's dev loop (<100ms HMR) is the best ergonomics on the market. vite-plugin-pwa is the paved-path PWA integration — it generates the manifest, registers the service worker, handles precaching, and surfaces update events with ~10 lines of config. Next.js is tempting but every page here is behind a login wall, which erases SSR's SEO and TTFB wins; we would be adopting Next's Node runtime, App Router conventions, and middleware model just to get client-side React. React Query over Redux Toolkit because server state is 95% of state here — RTK Query is also fine but React Query has a smaller surface and lighter runtime.

## Alternatives considered
- ★ **React 18 + Vite + TypeScript + vite-plugin-pwa**
  - Chosen. SPA, client-side routing, React Query, Tailwind on design tokens.
  - + Smallest PWA machinery for a login-gated app
  - + Vite HMR ergonomics; TypeScript catches API shape drift at build time
  - + React Query owns server state + cache + background refresh — matches the 'syncs across devices' PRD line
  - + Tailwind + design-token mapping keeps Figma → code round-trippable
  - - Client-rendered; first-paint waits on JS parse — acceptable for a logged-in app
  - - Routing + layout conventions are our problem (no framework convention)
-   **Next.js 14 (App Router)**
  - React framework with SSR/SSG, server components, API routes, image optimization.
  - + Opinionated file-based routing; less bikeshedding on project layout
  - + Server components / server actions are compelling for some patterns
  - + Great deploy story on Vercel
  - - SSR gains nothing for a login-gated app with no SEO
  - - Adopts a Node runtime just to serve what Vite ships as static files
  - - App Router conventions are a continuing moving target; 'framework for building a framework' tax
-   **SvelteKit or SolidStart**
  - Modern reactive frameworks with smaller runtimes.
  - + Smaller bundle size; arguably nicer DX for form-heavy apps
  - + Fine-grained reactivity avoids render-wave patterns
  - - Smaller ecosystem; the Figma → code story (tokens, component libraries) is React-first
  - - Hiring / mentoring pool is thinner
  - - No catalog entry — off-paved-path risk

## Consequences
- Positive: Fast dev loop; confident refactors via TypeScript
- Positive: Service worker + manifest handled by Workbox — PWA install works on day one
- Positive: React Query caching materially improves multi-device perceived sync
- Negative: We own layout conventions, route splitting, and bundle analysis discipline
- Negative: No streaming SSR — first paint waits on JS; mitigated by small bundle and skeleton screens

## Trade-offs
Chose minimal client-only machinery over framework opinionation. Next.js would give more conventions and fewer decisions; it would also ask us to run a Node server to serve pages we could ship as static files.

## Related catalog entries
- `frontend-react`
