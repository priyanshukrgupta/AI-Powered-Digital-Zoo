# AI-Powered Digital Zoo — Stage 1 report

Status: **COMPLETE for native local Stage 1 development.** Final review: **7 November 2026, Asia/Kolkata**. All remaining Phase 10 gates below passed; no required local workflow failure remains in the executed checks. Deployment limitations remain explicit. Phases 1–2 remain approved/completed historical records; Phases 3–9 were already complete when execution resumed. Work continued only with Phase 10. No database reset, project recreation, package reinstallation or Stage 2 implementation occurred.

## Architecture delivered

Java 21 / Spring Boot **3.5.16** / JUnit **5.12.2** remain unchanged. The user selected Option A; maintenance/support trade-offs and remaining package findings are explicit in the [security review](../verification/stage-1-security.md). React/TypeScript/Vite calls one modular Spring backend. MySQL 8.4.13 owns operational truth; MongoDB 8.2.12 owns authored educational/media documents. Files live outside the web root. Native Windows only, bounded for an 8 GB RAM / Intel i5 laptop; Docker was not used.

```mermaid
flowchart LR
  browser[React browser] -->|REST and authenticated STOMP| app[Single Spring Boot modular monolith]
  app -->|Transactions, locks, versions| sql[(MySQL operational records)]
  sql -->|Durable ordered outbox| worker[Document delivery worker]
  worker -->|Idempotent source revision| mongo[(Mongo authored documents)]
  app -->|Validated authorized files| files[Private local storage]
  app -->|SQL eligibility and sync status| mongo
```

No distributed SQL/Mongo transaction is claimed. SQL preserves the intent and requested/applied revisions; a visible PENDING/FAILED status, lease/retry and audited validated replacement handle document delivery failures. Archive/lifecycle checks remain SQL authoritative. A lost acknowledgement after a successful Mongo write safely replays the same revision.

The [implemented schema](../database/stage-1-schema.md) lists actual tables/migrations and relationships. [Ownership](../database/ownership.md), [Mongo definitions](../database/mongodb-phase2.md) and the approved Phase 1 diagrams explain the stable boundaries. Where proposal table names differ, the immutable implemented migrations are authoritative. There is one shared stock catalog/journal for food, medicine and supplies; attendance, care occurrences, payment history, notification delivery and SOS state history are distinct records.

## Seven objectives retained

| Original objective | Stage 1 disposition |
| --- | --- |
| 1. Role-based centralized zoo operations | Implemented with admin/staff/visitor authentication, current grants, scoped workflows and audits. |
| 2. Real-time species identification, descriptions, multilingual support and voice | AI identification/voice remain explicitly Stage 2. Human-authored multilingual descriptions work in Stage 1; this does not satisfy or replace the deferred AI objective. |
| 3. Online booking and visitor experience | Implemented with capacity-safe reservations, signed tickets, real pay-at-gate cash status, events and map. |
| 4. RAG Zoo Assistant | Retained and postponed to Stage 2. No models, embeddings, vector search or AI service is installed. |
| 5. Staff-managed real-time notifications/emergency alerts | Implemented with persistent SQL visibility/history, authenticated STOMP and separate emergency authority. |
| 6. AI sentiment analysis | Retained and postponed to Stage 2. Original feedback and separate human responses work without fabricated predictions. |
| 7. Visitor SOS assistance | Implemented with location selection, assignment, validated response states, history and notifications. |

## Implemented feature groups

| Group | Actual behavior |
| --- | --- |
| Accounts/security | Visitor-only register, login/logout, hashed passwords, rotating sessions/replay revocation, own profile, reset/activation, interactive first admin, staff invitations, status/role/grant APIs and last-admin protection. |
| Animals/species/enclosures | Search/pagination, codes/classification, lifecycle archive, capacity/species-safe placements and retained movement history, public-safe records and signed animal-page QR images. |
| Staff/workforce | Staff profiles, permission plus current assignment scope, shifts/overlap checks, attendance, certifications and maintenance state/history. |
| Authored education/media | Valid SQL references, English/Hindi/Kannada content, safe JPEG/PNG upload/download and durable revision delivery/recovery. Clinical images are private. |
| Health/treatment | Observations, clinical history, vaccination/weight fields, scheduled veterinary visits, veterinarian-controlled treatments, prescriptions, explicit doses and atomic administration/stock allocation. |
| Feeding/inventory | Zoned recurring schedules, pending/missed/completed occurrences, assignment checks, FEFO unexpired batches, nonnegative journal/balances, low-stock/expiry reminders and idempotent operations. |
| Admissions/cash | Configured categories/days/cutoffs, backend prices/snapshots, locked person capacity, visitor-owned bookings/QR, actual CASH collections/refunds, cutoff cancellation and atomic single-use gate admission. |
| Events/map | Published event details, locked registration capacity, attendee management; normalized SVG landmarks, measured configured paths, accessible-path routing and explicit disconnected states. |
| Notifications/safety | Persistent announcements, targeted recipients, read history, emergency publishing/resolution, own-user STOMP queue, current-session validation and REST reconnection recovery. |
| SOS/feedback | SUBMITTED → ACKNOWLEDGED → ASSIGNED → IN_PROGRESS → RESOLVED → CLOSED, responder eligibility/history, optimistic versions and current assignments; immutable original feedback, ratings/filters and audited human responses. |
| Dashboards/reports/audit | Actual scoped SQL aggregates, deferred Recharts with table alternatives, eleven bounded CSV report types, formula protection, protected audit and document-delivery workspaces. |

There are no hardcoded production statistics or simulated successful payments. A pending reservation is not paid; refunds require an actual recorded cash refund. SOS does not claim guaranteed response, live GPS or external authority contact.

## Verification record

| Gate | Result / evidence |
| --- | --- |
| Final backend build/regression | **PASS: 8 unit/API + 51 real-database integration tests, zero failures/errors/skips.** Maven `-Pintegration verify`, 07:51 IST. Local log `.runtime/dependencies/phase10-final-backend.log`; JUnit reports in `backend/target/{surefire,failsafe}-reports`. |
| Failure and boundary coverage | Mongo unavailable/lost acknowledgement/validator rejection/replacement, stock calendar expiry, concurrent stock/booking/event/placement/gate actions, ownership/grant revocation, treatment/feeding rollback, SOS invalid edges and scoped exports are covered. |
| Databases | Existing dedicated native instances reused; app/migration accounts authenticated. Flyway V001–V011 validate, Mongo V001 checksum/strict validators and denied schema management pass. Normal dev startup applied only pending additive SQL migrations. Existing technical metadata and root environment were preserved. |
| Frontend | **PASS: typecheck, 26 tests across eight test files and production build.** The three new contracts cover later-page choices, failed-page rejection and unpaged sources. Main JS 217.23 kB; deferred charts 416.87 kB. Two nonblocking Zod annotation warnings remain. Logs: `.runtime/dependencies/phase10-frontend-corrections.log` and `phase10-frontend-production.log` (build completed 08:21 IST). |
| Native startup/HTTP | **PASS:** one bounded backend on 8180 and Vite on 5173. Combined/independent MySQL/Mongo/readiness/liveness health UP with status only, exact-origin CORS, anonymous account denial, frontend API proxy, Swagger and OpenAPI 3.1.0 verified in test and restored development mode; 120 paths/157 REST operations. Local evidence: `phase10-test-http-smoke.json` and `phase10-final-http-smoke.json`. |
| Browser | **PASS, sampled real UI workflows:** native VS Code integrated browser used because the separate browser host was unavailable. Public home/empty directory, login validation/anonymous redirect, admin dashboard and persisted species creation/logout, scoped staff dashboard/denied administration, visitor-only dashboard/navigation, saved feedback/history, live notifications/read status, SVG map/SOS controls and compact-screen navigation/logout verified. This is manual acceptance plus component/API contracts, not a claim of an exhaustive automated browser test suite. |
| Frontend real time | Running browser established an authenticated WebSocket CONNECT/CONNECTED session with no abnormal transport closure. Backend integration tests cover private subscription and prohibited publication. |
| Security | npm audit zero known advisories. OSV checked 110 runtime artifacts and found two Spring MVC advisories for currently unconfigured rendering features; retained as risks, with real-context absence checks. No production security clearance is claimed. |

The first resumed expanded run had one expired QR test-day fixture; the other 50 integration tests passed. The fixture now creates a new dedicated date and controls BusinessClock without changing prior test data. The complete rerun above passes. This was a test-date correction, not a production cutoff relaxation.

Browser fixes corrected the old foundation page title, a squeezed directory search, hidden compact-screen sign-out and truncated reference choices. The final frontend gate includes these changes. Browser fixtures stay in existing test schemas and display an explicit test banner. Real development data is not auto-populated. No real administrator credential is invented. The native backend was restored to the development profile on 8180 and passed the final HTTP gate; the public home was visibly refreshed without the test banner. Test accounts/keys are not development credentials.

## Current project structure

```text
AI-powered Digital Zoo/
  AGENTS.md, PROJECT_PROGRESS.md, README.md, .env.example
  backend/
    pom.xml, mvnw.cmd, .mvn/wrapper/
    src/main/java/com/digitalzoo/
      auth/, security/, user/, audit/, common/, config/, foundation/
      species/, animal/, enclosure/, staff/, document/
      health/, feeding/, inventory/, booking/, ticket/, event/
      map/, notification/, sos/, feedback/, report/
    src/main/resources/db/migration/        V001–V011 SQL
    src/main/resources/db/mongodb/          validator definition copy
    src/test/                              JUnit 5/API/native DB contracts
  frontend/
    package.json, package-lock.json, vite.config.ts
    src/app/, routes/, pages/, services/, components/, modules/
      auth/, zoo/, care/, visitor/, map/, notifications/, safety/, reporting/, shared/
  database/mongodb/                        versioned validators/migration/verification
  scripts/                                 native runtime, keys, bootstrap, backend helpers
  docs/architecture/, database/, api/, operations/, verification/
  .runtime/                                ignored data, secrets, mail, uploads, caches, evidence
```

Historical container files from Phase 2 are preserved and unused; current instructions authorize native Windows operation only. Existing installed dependencies are reused.

## Run, stop and operate

From the root in PowerShell, resume stopped owned databases with `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1`, then run `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Run`. In another terminal, `Set-Location frontend`, set `$env:NODE_OPTIONS='--max-old-space-size=768'`, and run `npm.cmd run dev`. Stop the frontend and backend with **Ctrl+C in their respective terminals**. Then `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Stop-NativeRuntime.ps1` performs authenticated shutdown of only the verified owned databases. Never terminate all Java/MySQL/Mongo processes by name.

Frontend: [127.0.0.1:5173](http://127.0.0.1:5173). Backend: [127.0.0.1:8180](http://127.0.0.1:8180/actuator/health). [Development Swagger](http://127.0.0.1:8180/swagger-ui/index.html), [exact API inventory](../api/stage-1-api.md), [Windows setup/execution/memory guide](../operations/stage-1-windows.md), [first administrator/mail](../operations/authentication.md), [backup/restore procedure](../database/backup-restore.md).

## Known limits and deployment work

- Two unpatched legacy Spring MVC package advisories remain under the explicitly approved Boot/JUnit baseline. A supported patch/maintenance strategy must be resolved before external deployment.
- Development reset/activation mail is private file delivery; SMTP is unconfigured. Clinical documents accept safe JPEG/PNG scans, not PDF; malware scanning is not installed.
- This is a single native backend/simple STOMP broker. HTTPS hosting, Secure cookies, multi-instance broker/rate-limit design and external operations are not verified here.
- CSV reports are capped at 5,000 rows/367 inclusive days. Reference selection is bounded to 10,000 choices and reports a failure rather than silently returning a partial list. There is no PDF report export.
- Backup/restore is documented; MongoDB Database Tools were not found and a coordinated restore drill was not executed. Another empty-machine installation was not performed. Existing native startup and real databases were verified without repeating Phase 2 provisioning.
- Development starts empty unless the operator creates real records. Automated fixtures are isolated and fictional; no production/demo default password or automatic fictional cash/SOS data is installed.
- Stage 2 AI, payment gateways, GPS/indoor tracking and external emergency dispatch remain outside Stage 1.

Phase 10 completion is recorded in [PROJECT_PROGRESS.md](../../PROJECT_PROGRESS.md). All current delivery-document relative links and all twelve PowerShell helper syntaxes validate. The application was left in normal development mode; the temporary test backend was stopped. Work stops at Stage 1. Stage 2 requires separate approval.
