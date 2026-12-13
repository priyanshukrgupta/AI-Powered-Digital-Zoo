# Development phases, validation gates, and risks

All nine phases retain the requested order. Phase 1 is approved with Option A; **Phase 2 is complete following final native-environment verification on 6 November 2026**. See the [completion report](phase-2-report.md) for evidence and limits. Phases 3–9 are not started. Do not generate all modules at once or substitute placeholder screens for workflows.

## Phase sequence

| Phase | Implement and deliver | Acceptance evidence before moving on |
| --- | --- | --- |
| 1 — Analysis and architecture | Workspace/tool inspection; architecture, schema/ER, Mongo structures, ownership, consistency, API/module design, repository plan, risks | Cross-check documents, preserve seven objectives and sixteen modules, publish concrete proposal for review; get architecture/dependency approval before Phase 2 |
| 2 — Environment and setup | React/Vite/TypeScript scaffold and locked dependencies; Java 21 Maven Wrapper project; JPA/Mongo separation; Flyway; OpenAPI; validation/errors; Compose and native configuration; `.env.example`, `.gitignore`, health and logging | Java/frontend builds; independently authenticated MySQL and Mongo health tests; real MySQL Flyway initialization and Hibernate validation; Mongo validator/index verification; dependency tree and security review; document Docker/native paths |
| 3 — Authentication and security | SQL identity/roles/grants/profiles/tokens; one-time first-admin initialization; register/login/rotate/logout/password/reset/activation/profile; backend policies; role route layouts | Role/permission/ownership tests, duplicate registration, invalid login, no privilege injection, inactive/revoked account access, refresh replay and concurrency, CSRF/Origin checks, real local mail-sink flow, activation/reset expiry and one-use; no default passwords |
| 4 — Core zoo | Species, animals, enclosures, placement/history, staff/assignments/shifts/attendance/certifications, validated file service and media, Mongo education, outbox/repair UI | Real SQL/Mongo integration, search/paging/sort, movement capacity concurrency, incompatible species, permissions, active assignment scope, file path/type/size abuse, valid SQL content IDs, Mongo outage/retry/archive failure cases; English/Hindi/Kannada fixture rendering |
| 5 — Animal care | Health/visits/diagnosis/vaccination/weight/treatment, prescriptions/administering, batch inventory/journal, feeding occurrence generation/logging/missed detection, maintenance/incidents | Concurrent stock debit and reversal safety; expiry and dose allocation; same-animal references; clinical access; duplicate feeding completion; scheduler catch-up/restart; history and daily/weekly/monthly views; no negative quantities or fake readings |
| 6 — Visitor experience | Public home/about/animals; visitor dashboard; configurable prices/days; transactional pay-at-gate booking; QR generation/scan; actual cashier collection/refund; events/registrations; coordinate map/search/filter; feedback | Tampered prices and another-user access rejected; last-place booking/event races; duplicate key and replay handling; one admission only; unpaid entry blocked; cancellation/cash/refund history; map keyboard/mobile use; rating validation and original text retention |
| 7 — Safety and communication | MySQL notification/read/history, audience publishing and emergency authority, authenticated STOMP, enclosure alerts, SOS submission/acknowledgment/assignment/response/reassignment/resolution | Cross-user/topic subscription denial, unauthorized SEND denial, token expiry/deactivation while connected, after-commit delivery, reconnect recovery/dedup, full SOS state machine and resource ownership; missed live event still recoverable over REST |
| 8 — Reporting | Actual database dashboards and all requested reports; bounded CSV and practical PDF exports; audit viewer | Verify metrics against inserted controlled records, timezone/date boundaries, net cash vs booked value, canceled/used counts, staffing/clinical scopes, formula-safe CSV; empty state rather than invented stats |
| 9 — Testing and finalization | Cross-module journeys, dual-database recovery/security/concurrency regression, fresh clone setup, exports, performance review, docs/demo guide, final feature report/known limitations | Backend/frontend/DB suites pass, fresh install and startup reproduced, backup restore drill, all roles demonstrated, critical acceptance criteria checked with evidence; no unimplemented module marked complete |

Every phase report must explain behavior, list changed files, list migrations/collections/index changes, list implemented APIs, give actual test commands/results, disclose errors/limitations, and distinguish completed/remaining work. Add only migrations for the phase being delivered; do not leave unused placeholder services or empty UI navigation items presented as available features.

## Dependency and environment gate

The [approved dependency baseline](phase-1-review.md#approved-dependency-baseline) is Spring Boot 3.5.16 and JUnit 5. Keep Java release=21, MySQL=8.4 LTS, and both data technologies. Use Spring Boot's dependency BOM for Spring Security/Data/Hibernate/driver/Flyway/Jackson/test dependencies instead of independently choosing incompatible versions. Add MySQL-specific Flyway support where required by the chosen version. Pin springdoc to the compatible Boot line. Resolve extra JWT/STOMP/QR libraries only where needed, review their maintenance/licenses, and commit exact Maven/npm/container locks or digests as appropriate. Do not use snapshot/preview versions.

Frontend compatibility is resolved as a group: React and React DOM, TypeScript, Vite and React plugin, Tailwind and Vite integration, shadcn/Radix, Router DOM, Query, Axios, React Hook Form/Zod adapter, Recharts, Lucide, and Framer Motion. Use current compatible stable patches at setup; do not invent a tested version matrix before installing/building it. STOMP client, QR renderer, form adapter, test tooling, and Java PDF export library are justified support dependencies. Vitest/React Testing Library and Playwright provide component/form/route and critical journey checks.

Docker is not detected. Phase 2 can verify native MySQL/Mongo services independently with dedicated accounts, but Compose/Testcontainers remain unverified until Docker is actually available. Do not run H2 as evidence for MySQL locking, generated keys, checks, or Flyway compatibility. Integration tests may use isolated native databases with dedicated test names/accounts when Docker is unavailable; never point a cleanup-enabled suite at a user's existing database. Tests must fail rather than silently skip when the integration profile is explicitly requested.

## Sixteen-module coverage

| Required module | Primary delivery phases | UI and persistent workflow |
| --- | --- | --- |
| 1. Authentication / users | 3 | Visitor access, profile, account lifecycle, admin grants/staff provisioning |
| 2. Three dashboards | 4–8 | Incremental real SQL metrics; complete role dashboards in 8 |
| 3. Animals / species | 4 | Management, history, media, public QR info, multilingual Mongo education |
| 4. Health / welfare | 5 | Clinical history, vet visits, vaccination, weight, treatment and follow-up |
| 5. Feeding / care | 5 | Assigned due work, logged completion, missed/late history |
| 6. Medicine / inventory | 5 | Batch receipt, expiry/threshold, locked usage journal and alerts |
| 7. Enclosures / habitat | 4–5 | Placements/capacity/history, maintenance and incidents |
| 8. Staff | 3–5 | Provisioning, designation/grants, assignments, shifts, attendance, certifications |
| 9. Ticket booking | 6 | Capacity-safe booking, price snapshots, own history, QR and verified gate entry |
| 10. Interactive map | 6 | Actual configured landmarks/animals, SVG search/filter/details |
| 11. Events | 6 | Published events, locked registration/cancellation and admin management |
| 12. Notifications / alerts | 7 | Scoped publication, persistent recipients/read history and STOMP |
| 13. SOS | 7 | Visitor tracking, staff response, admin monitoring and reassignment history |
| 14. Feedback | 6, 8 | Rating/comments, own history, admin response/statistics; original text retained |
| 15. Reports | 8 | Real aggregate queries and practical exports for all operational domains |
| 16. Audit | 3–8 | Instrument mutations as built; authorized audit browsing/export |

Human-authored multilingual content is part of Stage 1. Species identification, voice interaction, RAG, sentiment analysis, AI assistance, embeddings and inference collections stay Stage 2; that deferral does not remove the original seven objectives.

## Required critical test contracts

These are planned tests, not passing results.

| Brief scenario | Test evidence required |
| --- | --- |
| 1. Visitor denied admin | MockMvc/API tests with a real visitor token across admin routes; 403/hidden 404 and zero writes |
| 2. Staff denied unauthorized admin | Staff token without grant and with unrelated assignment cannot mutate target |
| 3. Duplicate registration | Normalized duplicate emails, including concurrent attempts, yield one account |
| 4. Invalid login | Wrong/unknown/inactive credentials return generic failure with no session issuance |
| 5. Enclosure capacity | Concurrent moves into last place yield one success; open-placement count remains <= max |
| 6. Nonnegative stock | Concurrent final-unit usage, insufficient multi-batch dose and duplicate request leave nonnegative, journal-consistent balances |
| 7. Booking capacity | Concurrent final-capacity reservations produce only allowed admissions; counters/tickets match |
| 8. Server pricing | Tampered price, currency, discount or payment-state payload cannot lower/change accepted total |
| 9. Single verification | Two simultaneous scans produce one accepted verification and one USED ticket |
| 10. Visitor ownership | Other-user booking/QR/SOS/feedback/profile reads and writes denied; list results scoped |
| 11. Emergency authority | announcement.publish alone cannot publish emergency, over REST or STOMP |
| 12. SOS transitions | Every allowed edge works; skipped/backward/terminal/unassigned actions fail with no partial history |
| 13. Valid SQL education reference | Unknown/archived animal and mismatched SQL media link cannot enqueue public content |
| 14. Mongo failure isolation | SQL creation commits with a visible pending job; no false document success; SQL rollback never writes Mongo |
| 15. Safe idempotent retry | Crash/replay/out-of-order content and archive jobs retain latest revision, do not duplicate or resurrect public content |

Also test event capacity, reset/refresh token replay, CSRF, subscription/resource isolation, real SQL migration constraints, Mongo strict validator rejection, file traversal/signature abuse, timezone cutoffs, audit secret exclusion, report aggregates, outbox leases, notification reconnection, and restore/reconciliation. Focus component tests on validation/access/error states and end-to-end tests on booking, staff care, and SOS across roles, not snapshots of incidental markup.

## Risk register

| Risk | Mitigation / release gate |
| --- | --- |
| JUnit 5 conflicts with actively maintained Boot line | Explicit baseline review; retain requested testing major unless approved, expose 3.5 support risk, never force incompatible Spring 7/Jupiter 5 |
| Maven startup warning / dependencies unresolved | Diagnose warning, wrapper pin, dependency resolution and actual compile before marking setup done |
| Running services mistaken for DB connectivity | Dedicated credentials and independent authenticated health/migration tests; verify server versions |
| Docker absent | Document installation prerequisite and native path; Compose/Testcontainers results remain unverified |
| Cross-database partial commit | SQL authoritative identity + durable outbox + visible sync state, revision guard, retry/recovery tests |
| Async stale content/late archive | SQL eligibility check on reads and monotonic archive tombstones; no direct UI Mongo writes |
| Capacity/stock lost-update races | Defined lock order, unique constraints, atomic transactions and concurrent real-MySQL tests |
| Staff overprivilege / IDOR | Explicit permission plus assignment/ownership checks, deny by default, separate DTOs and subscription rules |
| Refresh replay / privilege revocation lag | Hash-only tokens, row-locked rotation/family revocation, security-version/current-account checks, CSRF and origin protection |
| Fake payment or revenue | Visible pay-at-gate/UNPAID, real audited cashier ledger, separate booked value/net collections, no auto-refund success |
| Ticket QR reuse or leaked PII | Signed minimal payload, key rotation, protected QR retrieval, atomic single entry, no raw-token logging |
| Emergency message missed or staff unavailable | Persistent REST recovery, queue-age monitoring, explicit in-zoo assistance scope, no external-authority or guaranteed-response claim |
| Upload compromise / sensitive records exposed | Safe filenames/root confinement, signature/size checks, private storage, download authorization, deployment malware scanning boundary |
| Unbounded reports / N+1 | Bounded filters/page sizes, DTO projections, measured indexes, export row caps, query inspection |
| Time-zone and expiry mistakes | Injected Clock, UTC instants + configured local dates/timezone, boundary tests for visits/shifts/feeding/batch expiry |
| Data loss or unmatched SQL/Mongo restore | Coordinated maintenance snapshot, media/key backup, revision-aware restore drill and reconciliation |
| Demo data presented as reality | Opt-in, stable fixture IDs and visible demo labels; dashboards query fixture records rather than constants |
| Scope lost across many modules | Module/acceptance checklist, sequential phase reports and no completion claim without evidence |
| Library/license vulnerabilities | Recheck stable patches, supported minor lines and export/QR library licenses; lock and audit dependencies at setup/release |
| Single-instance STOMP deployment limit | Document one-instance target; persistent recovery; broker relay requires approved later deployment design |

## Stage 1 final acceptance

Phases 2–9 must yield a runnable frontend/backend, independently verified MySQL and MongoDB, working cross-database references, all role experiences and all sixteen modules, secure uploads and audits, real-time notification/SOS behavior, truthful payment state, database-driven reports, and the fifteen critical test contracts above. Complete clone-to-start instructions, `.env.example`, Compose/native paths, generated Swagger, migrations/validators, demo initialization, backup/restore execution, and a feature completion report with actual evidence. Document any remaining limitation and do not call Stage 1 complete if it blocks a required workflow.
