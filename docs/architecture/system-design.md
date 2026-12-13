# System architecture

Status: proposed Stage 1 design. All components below are planned.

```mermaid
flowchart TB
  B[Browser: public / visitor / staff / admin]
  F[React + TypeScript + Vite SPA]
  API[Spring Boot /api/v1: Security, DTO validation, controllers]
  S[Feature application services: permissions, ownership, transactions]
  J[JPA repositories + MySQL transaction manager]
  M[Mongo document repositories]
  SQL[(MySQL 8.4 / InnoDB)]
  DOC[(MongoDB)]
  W[Leased outbox worker + scheduled tasks]
  WS[Authenticated STOMP + subscription authorization]
  FS[Local storage adapter: private files and public media]
  MAIL[SMTP adapter / local development mail sink]
  B --> F
  F -->|HTTPS REST| API
  F <-->|WSS STOMP| WS
  API --> S
  S --> J
  S -->|Document reads| M
  J --> SQL
  M --> DOC
  S --> FS
  SQL --> W
  W -->|Idempotent document writes| M
  W --> WS
  W --> MAIL
  WS -->|Resolve current permissions| S
```

## Deployment and boundaries

Use one backend process, one frontend build, MySQL, MongoDB, and a persistent media volume. A production reverse proxy serves the SPA and routes `/api`, `/ws`, and authorized media requests over TLS to the backend. Vite's development proxy gives local REST/cookie/WebSocket requests one browser origin. Databases are never exposed to React. Docker Compose will provide independent health checks and persistent volumes; native Windows services remain an alternative development path.

Feature modules own controllers, DTOs, services, and persistence. Controllers never expose JPA entities or Mongo documents directly. Cross-module operations call narrow application services, not another module's controllers. Avoid bidirectional entity graphs and open-session-in-view; map DTOs within service boundaries and fetch pages/projections intentionally. No Kafka, Redis, service mesh, or Python runtime is needed in Stage 1.

Explicit `@EnableJpaRepositories`/`@EntityScan` and `@EnableMongoRepositories` package boundaries prevent ambiguous repository detection. Name the MySQL `JpaTransactionManager` explicitly on operational transactions. Do not enable a Mongo transaction manager as a substitute for cross-database coordination. Mongo writes use atomic single-document operations; the design does not require a replica set to function.

MySQL migrations use Flyway with Hibernate `ddl-auto=validate`. Mongo validators/indexes use versioned initialization scripts with an applied-version record or equivalent idempotent migration runner. The application DB user lacks schema-management privileges in production; migration credentials are supplied separately. Never run destructive schema initialization on startup.

## Identity and authorization

Access JWTs expire after a proposed 10 minutes and include `sub`, `jti`, issuer, audience, issued/expiry times, and the user's security version. Validate algorithm allowlists and the configured signing key; do not accept user-selected algorithms. Resolve the account's current active state, security version, roles, and permissions on protected requests so deactivation, privilege removal, and password changes take effect immediately. Key rotation retains verification keys only until old tokens expire.

The SPA keeps access tokens in memory. Opaque, cryptographically random refresh tokens use Secure, HttpOnly, SameSite cookies with a restricted auth path; store only SHA-256 token digests and token-family metadata in MySQL. Refresh rotates under a row lock and marks the old token used. Replay revokes the family. The browser serializes refresh through one in-flight request, coordinates tabs where practical, and does not automatically retry a refresh whose response is lost. Users may need to sign in again after an ambiguous rotation. Logout revokes the family and clears its cookie. Password reset revokes all families and increments security version.

Cookie-bearing auth mutations require a CSRF token and allowed Origin checks; do not disable CSRF protection for refresh/logout merely because other REST calls use Bearer JWTs. REST bearer-only routes remain stateless. Restrict CORS to configured origins and credential rules. Never use `*` with credentialed requests. Use BCrypt with a benchmarked work factor; enforce its UTF-8 byte-length limit so password truncation is impossible. Password policy is validated server-side.

Visitor registration ignores/rejects role fields and creates VISITOR only. An administrator provisions STAFF with a designation and explicit grants; designation is descriptive and supplies optional default grants rather than automatic unrestricted access. ADMIN is seeded by a one-time initializer only when no administrator exists; initialization is serialized and disabled afterward. A new staff member receives a short-lived activation link and chooses their own password. Reset endpoints return the same response for unknown and known addresses. Store one-use, expiring action-token digests; delivery uses configured SMTP. A development mail sink is clearly identified, never presented as real email delivery.

Use method-level permission checks and service ownership/assignment checks together. Examples: `animal.write`, `health.write`, `feeding.complete`, `inventory.adjust`, `ticket.verify`, `ticket.payment.collect`, `announcement.publish`, `emergency.publish`, `sos.assign`, `sos.respond`, `reports.read`, `audit.read`. A staff member also needs an active matching assignment for assigned-resource work. Separate self-profile update DTOs from role/grant/account-management DTOs. Permission edits cannot grant ADMIN implicitly or allow removal/deactivation of the last active administrator; serialize that invariant.

## Frontend experience

Keep every required frontend library: React, TypeScript, Vite, Tailwind CSS, shadcn/ui, Radix UI, React Router DOM, TanStack Query, Axios, React Hook Form, Zod, Recharts, Lucide React, and Framer Motion. shadcn components are project-owned accessible wrappers around Radix primitives; they do not replace Radix. TanStack Query owns remote state and invalidation; auth context holds session state. Form schemas support usability, while the backend remains authoritative.

Public routes introduce the zoo, animals, events, selected announcements, and the coordinate map. Visitor routes cover dashboard, bookings and QR tickets, profile, feedback, and personal SOS. Staff routes cover assignments, care tasks, authorized health records, announcements, scans, and SOS response. Admin routes cover all sixteen modules. Shared components include paginated tables, status badges, error/empty/loading states, file pickers, audit details, chart legends, and permission-aware actions.

Use forest green, warm neutral surfaces, restrained amber alerts, clear typography, and content-led wildlife imagery. Emergency actions remain visible and distinguish severity with text/icons as well as color. Support keyboard access, labeled errors, focus management, reduced motion, mobile navigation, and accessible tabular alternatives to charts. An educational-language selector uses available English/Hindi/Kannada content and an explicit English fallback. No AI or voice controls imply functionality that Stage 1 does not implement.

## Reliable workflows

MySQL transactions cover bookings/cancellations, entry scans, enclosure movements, inventory transactions, event registrations, SOS transitions, and relevant audit/outbox inserts. The [schema](../database/mysql-schema.md) specifies invariants; [consistency design](consistency.md) specifies retries. Every critical mutation accepts an idempotency key or has a natural unique operation key. Stale human edits use version/ETag checks.

Reports read real SQL aggregates and record their filter/time-zone definitions. Revenue is actual recorded net collections, separate from booked value and unpaid balances. MySQL operational dashboards still work during Mongo downtime; educational panels explicitly report temporary unavailability. MySQL unavailability fails transactional operations with a meaningful 503; no local fake success or browser-only persistence is substituted.

## Media and private documents

`StorageService` provides a local adapter initially and a future object-storage boundary. Keep files outside the web root with random storage keys, maximum sizes, allowlisted extensions, verified file signatures, and decoded-image validation. Reject executable/HTML/SVG uploads in the initial policy; allow re-encoded JPEG/PNG/WebP images and restricted PDF medical attachments. Proposed limits: 5 MiB image and 10 MiB PDF, configurable. Resolve canonical paths under the storage root and never derive paths from client names.

Uploads are staged, checked, and attached to an authorized SQL resource before becoming available. Private clinical documents require permission and animal assignment checks at download time. Filenames are escaped and `Content-Disposition`/`nosniff` headers are controlled. Orphan cleanup has a delay and skips attached files; media-link changes and deletions are audited. Metadata includes ownership, MIME, byte count, checksum, and status in SQL. Mongo media metadata only contains optional captions/credits/focal points. Malware scanning is a documented deployment extension; do not label files malware-free without a scanner.

## Real-time design

Use native WebSocket with STOMP. Check Origin on handshake; authenticate the STOMP CONNECT frame using a Bearer JWT header rather than query parameters. A transport connection before CONNECT has no messaging privileges. Enforce token expiry and current account permissions, including changes during an established connection. Apply explicit inbound message and SUBSCRIBE rules; clients cannot SEND to broker topics. HTTP command APIs persist mutations before any broadcast.

Authenticated clients may read `/topic/public` for public messages and `/user/queue/notifications` for their own deliveries. `/topic/operations/sos` requires `sos.monitor`; assigned-case details go to authorized user queues. Never let visitors subscribe to arbitrary `/user/{id}` paths or global operational feeds. Anonymous public pages poll the public REST feed; they do not bypass the authenticated-connection requirement.

Persist notifications and recipient state in MySQL, enqueue delivery in the same transaction, and publish only after commit. Message envelopes contain an event ID, resource ID, type, revision, and timestamp. Clients deduplicate and fetch authorized details over REST. Reconnect uses paginated notification history and a server-issued cursor; delivery is at least once, not exactly once. Slow clients and broker restarts cannot erase persisted history. Live delivery is a best-effort convenience alongside persistent SOS/announcement workflows, not a guarantee of emergency response or contact with external authorities.

## Operations and future AI

Actuator exposes liveness and readiness without public internals; protect other management endpoints. A Mongo health failure degrades educational features while MySQL remains the readiness requirement for core operations. Track failed/old outbox tasks, stock and capacity conflicts, mail failures, SOS age, request errors, and dependency health. Structured logs contain correlation IDs, never passwords, raw tokens, medical text, or full SOS messages.

Stage 2 may add a separate FastAPI service using service-to-service authentication and versioned DTOs. It receives approved content/feedback through backend-controlled APIs rather than direct access to authentication or operational tables. Knowledge documents/chunks support actual future ingestion; no models, vectors, predictions, or synthetic responses are created in Stage 1.
