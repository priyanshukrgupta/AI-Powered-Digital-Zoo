# Backend API module plan

All paths below are **proposed**, not implemented. Base path `/api/v1`; `/ws` and management/OpenAPI paths are separate. Swagger/OpenAPI is generated from actual controllers in Phase 2 onward, not a claim that this planning table is a live API.

## Contract conventions

- JSON DTOs with Bean Validation and bounded collections/strings; reject unexpected privilege/price/state fields on sensitive input. Never serialize entities, token digests, password hashes, or private document internals.
- A successful resource returns a stable DTO; lists return `{items, page, size, totalElements, totalPages}` or a documented cursor envelope. Use 201+Location for created resources, 202+job location for asynchronous writes, 204 for no-content mutations. Errors use `application/problem+json` with type, title, status, code, safe detail, instance, correlationId, and fieldErrors where applicable.
- Use 400 invalid input, 401 missing/invalid credentials, 403 denied actions, 404 missing or concealed other-owner resources, 409 business conflict, 412 stale If-Match, 413 upload too large, 415 invalid media, 429 rate limit, 503 dependency unavailable. No stack traces, secrets, or clinical text in errors.
- Use Bearer JWT plus server-resolved current authorities on protected routes. `self` means ID from the authenticated principal, never a trusted visitorId in the request body. `assigned` also requires an active staff-resource relationship, unless an explicitly privileged admin action applies.
- Mutable entities expose version/ETag and require If-Match for conflicting edits. Booking, inventory, payment, scan, SOS, and educational commands accept Idempotency-Key with a retained fingerprint or equivalent natural key. Reusing a key for a different request is 409. Critical DTOs validate business state in services, not only on form submission.
- Lists support allowlisted filters, stable sorting, default 20/max 100 page size, and bounded report dates. Clinical/staff/private data is never included in public animal DTOs.

## Authentication and account administration

| Endpoints | Access / behavior |
| --- | --- |
| `POST /auth/register` | Public, rate-limited; visitor role only, normalized-email unique constraint |
| `POST /auth/login` | Public, rate-limited; generic invalid-login response, active/activated account required |
| `GET /auth/csrf` | Bootstrap CSRF protection for cookie-bearing auth actions; no sensitive session data |
| `POST /auth/refresh`, `POST /auth/logout` | Refresh cookie + CSRF/Origin checks; atomic rotation/revocation, no raw token response to JS |
| `GET /auth/me` | Current identity, roles and effective permissions, never credentials |
| `POST /auth/change-password` | Authenticated, old-password verification; revoke sessions/security version bump |
| `POST /auth/forgot-password`, `POST /auth/reset-password` | Generic request acknowledgment; one-use token workflow and actual configured email delivery |
| `POST /auth/activate-staff` | One-use emailed invitation token; no self-selected role or grants |
| `GET /users/me`, `PATCH /users/me` | Own allowed profile fields; separate visitor/staff read DTOs |
| `GET /users`, `GET /users/{id}`, `PATCH /users/{id}/status` | ADMIN/account management, last-admin invariant and session invalidation |
| `GET /roles`, `GET /permissions`, `PUT /roles/{id}/permissions`, `PUT /users/{id}/roles`, `PUT /users/{id}/permissions` | ADMIN only; supported grant catalog, audited changes, no privilege via profile edits |

## Core zoo and staff

| Endpoints | Access / behavior |
| --- | --- |
| `GET /animals`, `GET /animals/{id}` | Public active-animal projection with search/species/category/health-publication-safe filters; private history excluded |
| `GET /animals/{id}/operations`, `GET /animals/{id}/history` | `animal.read` + assignment or admin; authorized operational details and movement/care history |
| `POST /animals`, `PUT /animals/{id}`, `DELETE /animals/{id}` | `animal.write`; ADMIN or explicit grant; DELETE archives, never cascades clinical history |
| `GET /animals/{id}/qr` | Public signed/validated URL to the public animal page; no medical/private fields |
| `GET /species`, `GET /species/{id}`, `POST /species`, `PUT /species/{id}`, `DELETE /species/{id}` | Public reads; ADMIN/species.write edits; deactivate rather than break FK history |
| `GET /enclosures`, `GET /enclosures/{id}` | Public safe map/occupancy projection; private maintenance/incident detail protected |
| `POST /enclosures`, `PUT /enclosures/{id}`, `DELETE /enclosures/{id}` | ADMIN/enclosure.write; validate capacity and active occupants; archive only with safe placement policy |
| `PUT /enclosures/{id}/allowed-species` | ADMIN/enclosure.write; refuse removal incompatible with current occupants |
| `POST /animals/{id}/movements` | ADMIN/animal.assign; species, current placement, capacity, closure, history transaction |
| `GET /enclosures/{id}/maintenance`, `POST /enclosures/{id}/maintenance`, `PATCH /maintenance/{id}` | maintenance.read/write + assigned enclosure; closure alerts require additional publication authority |
| `GET /enclosures/{id}/incidents`, `POST /enclosures/{id}/incidents`, `PATCH /incidents/{id}` | incident.read/write + assignment; sanitized public closure messages are separate |
| `GET /staff`, `GET /staff/{id}`, `POST /staff`, `PUT /staff/{id}`, `PATCH /staff/{id}/status` | ADMIN/staff.manage; provisioning creates role/profile/grants and activation delivery atomically |
| `GET /staff/me/assignments`, `POST /staff-assignments`, `PATCH /staff-assignments/{id}/end` | Self reads; ADMIN/staff.assign edits; validate eligibility and target |
| `GET /staff/me/shifts`, `GET /staff-shifts`, `POST /staff-shifts`, `PUT /staff-shifts/{id}` | Self reads; ADMIN/shift.manage edits; reject overlap |
| `POST /staff-shifts/{id}/check-in`, `POST /staff-shifts/{id}/check-out`, `PATCH /staff-attendance/{id}` | Own assigned shift for check-in/out; ADMIN/attendance.manage corrections with reason |
| `GET /staff/{id}/certifications`, `POST /staff/{id}/certifications`, `PUT /staff-certifications/{id}` | Self permitted reads; ADMIN/staff.manage controls verification and document attachment |

## Mongo-backed educational content

| Endpoints | Access / behavior |
| --- | --- |
| `GET /animals/{id}/educational-content`, `GET /animals/{id}/educational-content/{language}` | SQL active-identity check, Mongo published content; explicit fallback/revision and sync status |
| `PUT /animals/{id}/educational-content` | educational.write; SQL ownership/animal validation, schema validation, If-Match; 202 durable outbox job |
| `GET /animals/{id}/media/{mediaId}/metadata`, `PUT /animals/{id}/media/{mediaId}/metadata` | Public eligible captions read; educational.write + valid SQL media link for queued metadata updates |
| `GET /document-sync-jobs/{id}` | Sanitized job state for authorized content editors/admin; no raw payload |
| `GET /admin/document-sync-jobs`, `POST /admin/document-sync-jobs/{id}/retry` | ADMIN/document.sync.retry; filters, failure reasons and audited safe retry |
| `GET /admin/knowledge-documents`, `GET /admin/knowledge-documents/{id}` | ADMIN/knowledge.read; inspect curated imports and provenance only in Stage 1; no claimed RAG chatbot |

## Animal care and inventory

| Endpoints | Access / behavior |
| --- | --- |
| `GET /health-records`, `GET /health-records/{id}`, `POST /health-records`, `PUT /health-records/{id}` | health.read/write with active assignment; veterinarian restriction for clinical diagnosis/prescription fields; history retained |
| `GET /veterinary-visits`, `POST /veterinary-visits`, `PATCH /veterinary-visits/{id}` | vet scheduling/clinical grants; same-animal links checked |
| `GET /treatments`, `POST /treatments`, `PUT /treatments/{id}` | authorized veterinarian/admin clinical authority, animal scope |
| `POST /treatments/{id}/prescriptions`, `PUT /prescriptions/{id}`, `GET /treatment-schedules` | clinical grants; schedule generation uses unique prescription/due time |
| `POST /treatment-schedules/{id}/administer` | medication.administer + assigned scope; prescription/dose/batch eligibility, atomic FEFO stock allocation |
| `GET /feeding-schedules`, `POST /feeding-schedules`, `PUT /feeding-schedules/{id}`, `PATCH /feeding-schedules/{id}/status` | feeding.read/write; assigned animals/staff validated |
| `GET /feeding-occurrences`, `POST /feeding-occurrences/{id}/complete`, `GET /feeding-logs` | feeding.complete + assigned occurrence; one log per occurrence, missed/late traceability |
| `GET /medications`, `GET /medications/{id}`, `POST /medications`, `PUT /medications/{id}` | inventory.read/manage; real aggregated usable/batch stock and expiry |
| `GET /medications/{id}/batches`, `POST /medications/{id}/receipts`, `POST /medication-batches/{id}/adjustments`, `GET /medications/{id}/transactions` | inventory.read/adjust; reason, idempotency and stock journal; no direct independent quantity PUT |

## Visitor booking, events, map, feedback

| Endpoints | Access / behavior |
| --- | --- |
| `GET /ticket-categories`, `GET /visit-days` | Public prices, configured open dates/capacity availability; no guarantee until commit |
| `POST /ticket-categories`, `PUT /ticket-categories/{id}`, `PUT /visit-days/{date}` | ADMIN/ticket.configure; rate/capacity/cutoff validation under appropriate locks |
| `POST /bookings/quote` | Authenticated visitor; server price estimate for date/category quantities; no reservation or payment claim |
| `POST /bookings` | Visitor self; no trusted submitted price/status/visitorId; idempotent locked capacity reservation and signed-ticket issue |
| `GET /bookings`, `GET /bookings/{id}`, `POST /bookings/{id}/cancel` | Self-owned records only; date/status rules and one-time capacity release |
| `GET /bookings/{id}/tickets`, `GET /tickets/{id}/qr` | Self owner or explicit ticket-support authority; return payload/image with truthful unpaid indicator |
| `POST /tickets/verify` | STAFF/ADMIN + ticket.verify; signed QR, current date/payment/booking checks, single admission |
| `POST /bookings/{id}/payments`, `POST /bookings/{id}/refunds` | ticket.payment.collect/refund, real recorded cashier action; idempotent and audited |
| `GET /admin/bookings`, `GET /admin/bookings/{id}` | ADMIN/booking.manage; staff scanner does not get unrestricted booking history |
| `GET /events`, `GET /events/{id}` | Public published future/current events |
| `POST /events`, `PUT /events/{id}`, `POST /events/{id}/publish`, `POST /events/{id}/cancel` | ADMIN/event.manage; registration capacity/date checks and cancellation alerts |
| `POST /events/{id}/registrations`, `DELETE /events/{id}/registrations/me`, `GET /events/registrations/me` | Visitor self, locked registration/release; no duplicate active registration |
| `GET /events/{id}/registrations` | event.manage, staff assignment where policy allows; private attendee information |
| `GET /map/locations`, `GET /map/locations/{id}`, `POST /map/locations`, `PUT /map/locations/{id}` | Public active landmarks; ADMIN/map.manage edits; coordinates and categories validated |
| `POST /feedback`, `GET /feedback/me`, `GET /feedback/{id}` | Visitor self; rating 1..5, optional owned booking, original content preserved |
| `GET /admin/feedback`, `PATCH /admin/feedback/{id}` | ADMIN/feedback.manage; moderation/admin response, no fabricated sentiment field |

## Safety, communication, reporting, files

| Endpoints | Access / behavior |
| --- | --- |
| `GET /notifications/public`, `GET /notifications`, `GET /notifications/{id}`, `PUT /notifications/{id}/read` | Public published scope or authenticated recipient; cannot mark another user's row read |
| `POST /notifications`, `PUT /notifications/{id}`, `POST /notifications/{id}/publish`, `POST /notifications/{id}/withdraw` | announcement.publish for ordinary messages; emergency.publish for EMERGENCY/safety escalation; audience and expiry validated |
| `POST /sos`, `GET /sos/me`, `GET /sos/{id}` | Visitor self; selected map location/details, no authority-contact claim |
| `GET /admin/sos`, `GET /sos/assigned` | sos.monitor for operations; sos.respond limited to assigned cases |
| `POST /sos/{id}/acknowledge`, `POST /sos/{id}/assign`, `POST /sos/{id}/reassign` | sos.assign, eligible active responder, atomic assignment/history; reason on reassignment |
| `POST /sos/{id}/start`, `POST /sos/{id}/responses`, `POST /sos/{id}/resolve` | sos.respond + current assignment or explicit admin authority; expected version and valid transition |
| `GET /dashboards/admin`, `GET /dashboards/staff`, `GET /dashboards/visitor` | Appropriate role/permission and self scope; SQL-based aggregates, no hardcoded demonstration totals |
| `GET /reports/{reportType}`, `GET /reports/{reportType}/export?format=csv|pdf` | reports.read plus per-report sensitivity/assigned-resource scope; bounded queries and audited exports |
| `GET /audit-logs`, `GET /audit-logs/{id}` | ADMIN/audit.read; append-only, filtered and paginated |
| `POST /files`, `GET /files/{id}`, `DELETE /files/{id}` | Upload-type/target permissions; private download authorization; safe staging/linking/deletion policy |
| `POST /animals/{id}/media`, `DELETE /animals/{id}/media/{mediaId}` | animal.write; valid staged image attachment, optional Mongo metadata via outbox |
| `POST /species/{id}/media`, `DELETE /species/{id}/media/{mediaId}`, `POST /enclosures/{id}/media`, `DELETE /enclosures/{id}/media/{mediaId}` | respective write permission; safe image attachments, versioned media links |
| `POST /health-records/{id}/attachments`, `DELETE /health-records/{id}/attachments/{fileId}`, `PUT /staff/{id}/avatar` | Clinical or staff profile permission and target scope; verified staged file |

Report types cover animal population/species, occupancy, health/treatment, feeding, stock/expiry, staff activity, visitor admissions, booking value and actual revenue, event registrations, ratings/feedback, and SOS lifecycle. CSV export escapes formula-leading cells; PDF export uses a selected compatible Java PDF library after license review. Small exports are synchronous with row/date limits; large exports require an explicitly implemented background export workflow rather than unlimited memory use.

## STOMP and operational endpoints

WebSocket endpoint `/ws`; CONNECT Bearer auth, Origin checking and frame/subscription limits. Topic policy: `/topic/public` for authenticated clients, `/user/queue/notifications` resolved to the principal, `/topic/operations/sos` only with sos.monitor. Deny client SENDs to topics and unauthorized subscriptions. Mutations remain REST commands. Status events prompt authorized REST refetch, including notification-history cursor recovery.

Actuator health under `/actuator/health` provides minimal liveness/readiness responses; other actuator details restricted. OpenAPI `/v3/api-docs`, Swagger `/swagger-ui/index.html` enabled in development and protected/disabled appropriately in production. Their exact startup URLs are verified once the backend exists.

Rate limits initially target login/register/reset, uploads, ticket scans, booking mutation, and duplicate SOS submission, with bounded per-instance buckets and a reverse-proxy deployment limit. Do not throttle an incident's progress reads like abusive repeated creation, or claim cross-instance rate limiting without a shared implementation.
