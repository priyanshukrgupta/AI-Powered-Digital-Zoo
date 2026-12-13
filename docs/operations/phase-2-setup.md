# Phase 2 setup and execution

> Historical Phase 2 foundation instructions. For the completed application's current native-only commands, port 8180 and existing-workspace operation, use [Stage 1 Windows operation](stage-1-windows.md). Do not repeat initialization or use the historical container alternative.

Scope: environment/dependencies, independent database connectivity, migrations/validators, and a runnable foundation. There are no user accounts, JWT/login flows, animal/booking/SOS workflows, operational dashboards, or AI features in this phase. All seven original objectives and the approved MySQL/Mongo architecture remain in the architecture documents.

## Required software

Use Java **21**, Node **24.11.0**, npm **11.6.1**, and Git. The checked-in Maven Wrapper pins **3.9.11**; a global Maven install is unnecessary. Backend dependencies pin Spring Boot **3.5.16**, managed JUnit Jupiter **5.12.2**, and springdoc **2.10.0**. See the [completion report](../architecture/phase-2-report.md#dependency-baseline) for resolved versions, compatibility evidence, advisory results, and the approved maintenance/support trade-off.

Native Windows setup additionally needs MySQL **8.4** server/client executables, patched MongoDB **8.2** server binaries, and mongosh. The helper defaults to standard MySQL and Mongo installation paths and accepts explicit paths. It creates separate workspace-local servers; it does not change the existing Windows database services, their users, or their databases. Docker Desktop/Compose is an alternative, not detected on the inspected machine. Do not run native and Docker databases on the same ports concurrently.

## Native Windows quick start

Run from the repository root in PowerShell. ExecutionPolicy Bypass applies only to that command's child process; no machine-wide policy change is needed.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1 -WriteEnvironment
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-Mongo.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Build
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Run
```

The first startup initializes owned data under ignored `.runtime/native`, generates random secrets into private local files, and creates ignored `.env` only if one does not already exist. It uses MySQL **127.0.0.1:3307** and MongoDB **127.0.0.1:27018**, with separate development/test and application/migration identities. Keep this state with its data; do not delete secrets or data to “fix” authentication. See the [native runtime runbook](native-runtime.md) for exact paths, ownership checks, restart/recovery and safe shutdown. The patched local Mongo installation procedure is documented there when needed.

Flyway runs on backend startup with the separate SQL migrator account, applies `V001__foundation_metadata.sql`, then Hibernate validates the resulting schema. Only the technical `platform_metadata` table and Flyway history exist in Phase 2. Mongo initialization applies the authoritative JSON definition to four empty collections and verifies strict validators/indexes/checksum history; it seeds no animal or AI documents. The application Mongo identity cannot change validators. See [Mongo Phase 2 operations](../database/mongodb-phase2.md).

In a second terminal:

```powershell
cd frontend
npm ci
npm run dev
```

Open the Local URL printed by Vite (normally http://localhost:5173). The frontend proxies `/api` and `/actuator` to `BACKEND_PROXY_TARGET`, default http://127.0.0.1:8080, so browser requests remain same-origin. `VITE_API_BASE_URL` is an optional public URL only; never put database, JWT, or mail secrets into a `VITE_` variable. A backend outage must display an unavailable state, not invented successful checks.

## APIs and diagnostics

| URL | Purpose |
| --- | --- |
| `http://127.0.0.1:8080/api/v1/platform` | Non-sensitive build/phase information and `authenticationImplemented:false` |
| `http://127.0.0.1:8080/actuator/health` | Combined health, status only |
| `http://127.0.0.1:8080/actuator/health/mysql` | Independent authenticated SQL health |
| `http://127.0.0.1:8080/actuator/health/mongodb` | Independent authenticated Mongo health |
| `http://127.0.0.1:8080/actuator/health/readiness` | Core readiness: MySQL + application readiness; Mongo outage may degrade education later |
| `http://127.0.0.1:8080/actuator/health/liveness` | Process liveness; not proof databases work |
| `http://127.0.0.1:8080/swagger-ui/index.html` | Development OpenAPI UI; foundation API only |
| `http://127.0.0.1:8080/v3/api-docs` | Actual generated OpenAPI JSON |

The `dev` profile enables public loopback Swagger. Without that profile both OpenAPI and Swagger are disabled. Other APIs are denied by default and no basic/form login or generated default password is enabled. Phase 3 will add actual authentication. CSRF protection stays enabled; CORS only permits configured exact origins and Phase 2 GET/OPTIONS. No STOMP endpoint is exposed yet; the compatible starter is resolved for Phase 7.

## Verify

```powershell
# Java 21/JUnit 5, API access and CORS checks; no live DB required
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Test

# Explicit real-MySQL/Mongo suite; initializes only dedicated test Mongo DB
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Verify

cd frontend
npm run typecheck
npm test
npm run build
npm audit
```

The integration profile fails if its dedicated `digital_zoo_test` and `digital_zoo_content_test` configuration is absent/wrong; it does not silently skip or use H2. It verifies actual MySQL version/migration/JPA schema, app grants, Mongo ping and migration checksum, strict validators, permission boundaries, independent health, and OpenAPI. Mongo negative probes are restricted to the dedicated test database; no successful animal/AI fixtures are inserted.

## Docker Compose alternative

Populate `.env` from `.env.example` with different random, URL-safe account passwords of at least 24 characters. The native helper's generated values can be reused only for a new owned Compose environment, with its native servers stopped first. Compose overrides internal hostnames/ports; it never routes backend container traffic to its own loopback for a database. Credentials are supplied through environment variables for local development; production secret management is outside this foundation deployment.

```powershell
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

Open http://localhost:8081. Backend and Swagger are on http://localhost:8080. All host port publications bind to loopback. Images are pinned by registry-verified digest. MySQL creates restricted app and separate schema-management users on a fresh named volume. Mongo creates authenticated app/migration users; a one-shot `mongo-migrate` job applies validators before the backend starts. The backend Docker build runs JUnit tests and the frontend build runs its production build. Persistent named volumes retain data across `docker compose down`.

Compose has not been executed unless the Phase 2 verification report explicitly records a successful run. Docker was not installed/detected during initial inspection. Do not use `down --volumes` as routine shutdown or troubleshooting; it destroys database storage. Changing `.env` passwords after initialization does not rotate users already stored in a volume: use a controlled authenticated rotation process.

## Shutdown and troubleshooting

Stop backend/frontend with Ctrl+C in their owning terminals. Native databases: `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Stop-NativeRuntime.ps1`; it verifies recorded owned processes before authenticated shutdown and preserves all files/data. Docker: `docker compose down` preserves volumes.

If credentials are placeholders, stop before startup and populate local configuration. If ports conflict, identify the owning process and choose/configure another port; never kill an unrelated service. If Flyway checksum/schema validation fails, inspect the accepted migration and schema instead of resetting migration history. A Mongo checksum/index/schema drift error requires review and a new migration, not dropping collections. Database connection failures must be reported as failed health/status rather than successful mock responses. Never paste `.env`, native secret files, process environments, or database URIs into logs or bug reports.

There is no demo account or first administrator in Phase 2; secure initialization is Phase 3 work. No real payment, email, SOS response, or external authority integration is claimed.
