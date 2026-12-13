# Frontend Phase 2 foundation

Local-only React/TypeScript/Vite foundation. This is a development connectivity preview, not an implemented visitor/admin/staff business application.

The page requests `/api/v1/platform`, overall `/actuator/health`, and independent `/actuator/health/mysql` and `/actuator/health/mongodb` responses through the backend. It never connects directly to either database. Loading, invalid responses, timeouts and unavailable services are visible; there are no fabricated animal counts, payments, charts, or AI outputs. Authentication remains Phase 3.

All requested frontend libraries are retained. The initial shared Button is a project-owned shadcn/ui-style component using Radix Slot and class-variance-authority; `components.json` is configured for future shadcn components. Tailwind 4 is integrated through its Vite plugin. Recharts, React Hook Form and its Zod adapter are installed for subsequent phases rather than exposed as placeholder business features.

## Commands

Use Node 24.11.0 and npm 11.6.1 or the supported engine range. From `frontend/`: `npm ci`, `npm run dev`, `npm run typecheck`, `npm test`, and `npm run build`. The development server uses port 5173 and proxies `/api` and `/actuator` to `http://127.0.0.1:8080`. `BACKEND_PROXY_TARGET` changes the server-side proxy target. Only optional `VITE_API_BASE_URL` enters browser code; it must never contain credentials.

## Verification status

Source and exact stable-version candidates have been written. Registry metadata lookup was denied by the sandbox; its escalation was interrupted before completion. The parent agent is handling final dependency resolution/install and verification centrally. Until that completes, the package versions are candidates, no dependency lock exists, and tests/build/audit are **not yet verified**. Update this section with actual command results after installation. Browser visual inspection has not been performed.
