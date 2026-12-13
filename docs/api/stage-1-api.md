# Stage 1 API guide

Endpoint inventory after the reference visitor-experience extension on 9 November 2026 is **148 paths, 190 REST operations**, verified from generated OpenAPI in the isolated integration gate. Request/response DTOs, required fields and query parameters are in [development Swagger](http://127.0.0.1:8180/swagger-ui/index.html) and [OpenAPI JSON](http://127.0.0.1:8180/v3/api-docs). Production disables documentation by default. The frontend uses the same backend through its /api proxy.

## Authentication and authorization

Obtain a CSRF cookie/token with GET /api/v1/auth/csrf before cookie-based authentication writes. Send the returned token in X-XSRF-TOKEN, retain cookies and use the configured exact frontend Origin. Register accepts visitor accounts only. Login/register/refresh return a short-lived accessToken and the current user; ZOO_REFRESH is an HttpOnly, SameSite=Strict cookie scoped to /api/v1/auth. The frontend holds the access JWT in memory and rotates the refresh token. Auth responses must not be cached or logged.

Protected REST calls use Authorization: Bearer <access JWT>. Grants, account status, token family and staff resource assignments are checked on the server. An ADMIN role does not replace an explicit permission check. A STAFF role does not grant access to all animals, clinical records or SOS cases. Public animal DTOs omit private clinical data. Use the application's sign-in flow for interactive authenticated calls; the generated schema is an endpoint/body reference, not an authorization grant.

## Staff invitation delivery

`POST /api/v1/admin/staff` still creates a pending staff account and queues its encrypted activation message transactionally. It never returns a token/password or claims SMTP acceptance. `GET /api/v1/users` now includes nullable `invitation` metadata: status, channel, delivery outcome, expiry/acceptance timestamps and a safe error code. Sent requires `SMTP_ACCEPTED` plus a recorded acceptance time; a private local file is `PENDING`/`LOCAL_FILE`/`FILE_READY`, not an emailed invitation. Activated and Expired reflect the actual token outcome/deadline. Unknown historical outcomes remain untracked.

Two additional endpoints require ADMIN plus `user.manage`:

| Method | Path | Result |
| --- | --- | --- |
| GET | `/api/v1/admin/staff/invitations/delivery` | Channel and configuration-presence boolean only; no SMTP identity, credentials or tokens. |
| POST | `/api/v1/admin/staff/{id}/invitation` | 202 after queuing a replacement for pending staff; old links invalidated, account/history retained. Activated/inactive accounts return conflict. |

Admin invitations additionally expose `POST /api/v1/admin/admins` (201; body `displayName`, `email` only) and `POST /api/v1/admin/admins/{id}/invitation` (202 replacement). Both require ADMIN plus `user.manage`. Admin accounts await the existing single-use 48-hour activation flow and do not require a staff profile. Existing `/auth/activate-staff` and the `STAFF_ACTIVATION` purpose serve both invited roles; role grants always come from the stored account, never the activation request. `/users?search=` matches names, registered emails and role codes. The existing staff replacement path remains compatible with both invited account types. Audit actions distinguish Admin invitation/reissue/activation. No schema migration was needed.

Gmail uses environment-only configuration and mandatory STARTTLS. The provider accepting SMTP DATA is not an inbox receipt. A delivery failure retains the record and encrypted intent for bounded retry; no silent SMTP-to-file fallback occurs. Reissue selects the current channel. See [setup/demonstration](../../README.md#gmail-staff-invitations-for-a-college-demonstration).

## Mutation contracts

- Use a stable UUID Idempotency-Key for the same logical booking, cash entry, stock, care or movement request wherever the endpoint declares it. Retain it on transport retry; changing the body under an acknowledged key is rejected. A new action needs a new key.
- Send the returned version or sourceRevision where declared. A stale write returns a conflict; reload before editing again. Database locks also protect capacity, journal balances, placements and single-use admission.
- Ordinary dates use the configured zoo timezone (Asia/Kolkata by default); instants use UTC. Prices and capacity are calculated and checked by the backend. Payment is PAY_AT_GATE and stays PENDING until actual cash collection is recorded; cancellation can require a separate recorded refund.
- DELETE animal archives it and retains history. No endpoint implies a distributed SQL/Mongo transaction.

Lists return page metadata and items, with bounded page sizes. Endpoint filters/sort fields are allowlisted. Reports accept bounded dates (at most 367 inclusive days); CSV exports stop at 5,000 rows and escape spreadsheet formula prefixes.

Errors use problem JSON with status, title, detail, code, path and correlationId, plus fieldErrors for validation when available. Typical responses: 400 invalid input, 401 missing/invalid session, 403 denied, 404 unavailable record, 409 stale/capacity/duplicate conflict, 413 oversized upload, 429 authentication rate limit, 503 unavailable data service. Do not expose raw exception or credentials to clients.

## Documents and files

Education accepts human-authored en/hi/kn maps. SQL commits the validated requested revision and durable outbox intent; 202/PENDING is not a completed Mongo publication. Read sync status and retry transient failed jobs through the protected administration API. A permanently rejected revision may be superseded only by an existing newer validated revision of the same stream with an audited explanation. Revision ordering and identifiers make retries idempotent. Delivered/superseded payloads have seven-day retention; their history remains.

Images/scans are JPEG/PNG, at most 5 MB input and 20 megapixels, decoded and re-encoded with generated storage names. Clinical attachments require private authorization. PDF uploads are rejected. Stored files stay outside the frontend/static web root; use the authorized download routes.

## Real-time contract

Native WebSocket endpoint: ws://127.0.0.1:8180/ws (the frontend proxies /ws). Send Authorization: Bearer <access JWT> on STOMP CONNECT from an allowed Origin. Subscribe only to /user/queue/notifications. Client SEND operations and subscriptions to other queues/users are denied. Events contain notification IDs/revisions; fetch current authorized content through REST. Reconnect recovers persisted REST history. Delivery means a server transmission attempt, not a client read receipt. This is a single-backend simple-broker deployment.

## Exact REST inventory

### Reference visitor-experience additions

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/v1/discovery/countries` | Public country choices |
| GET | `/api/v1/discovery/birthdays` | Public exact-date birthdays, bounded lookahead |
| GET | `/api/v1/discovery/origins` | Public country aggregates |
| GET | `/api/v1/discovery/origins/{country}/animals` | Public paged animals |
| GET | `/api/v1/discovery/zones` | Public habitats and actual occupancy |
| GET | `/api/v1/discovery/zones/{id}/animals` | Public current placements |
| GET | `/api/v1/discovery/leaderboard` | Public aggregate rankings |
| GET | `/api/v1/discovery/reference-media/{key}` | Three allowlisted bundled photos |
| GET | `/api/v1/visitor/favourites` | Visitor's own paged collection |
| GET | `/api/v1/visitor/animals/{id}/engagement` | Visitor's own favourite state |
| PUT, DELETE | `/api/v1/visitor/favourites/{id}` | Visitor's own idempotent favourite |
| PUT | `/api/v1/visitor/animal-visits/{id}` | Visitor's daily unique profile visit |
| GET | `/api/v1/animals/{id}/videos` | Public published metadata |
| POST | `/api/v1/animals/{id}/videos` | `animal.write` and assigned resource/Admin scope |
| DELETE | `/api/v1/animals/{animal}/videos/{id}` | Same scope, archive |
| GET | `/api/v1/videos/{id}/stream` | Public active footage with byte ranges |
| GET, POST | `/api/v1/visitor/adoptions` | Visitor's owned requests, keyed creation |
| GET | `/api/v1/visitor/adoptions/{id}` | Owning visitor |
| POST | `/api/v1/visitor/adoptions/{id}/cancel` | Owning visitor, current version |
| GET | `/api/v1/visitor/adoptions/{id}/certificate` | Owning visitor, approved/completed |
| GET | `/api/v1/admin/adoptions` | Admin + `adoption.manage` |
| GET | `/api/v1/admin/adoptions/summary` | Same, actual monthly/status/cash aggregates |
| GET, PATCH | `/api/v1/admin/adoptions/{id}` | Same, versioned review |
| POST | `/api/v1/admin/adoptions/{id}/payments` | Same, keyed actual cash entry |
| GET, POST | `/api/v1/admin/reference-collection` | Admin + animal/species/enclosure/map/education write grants |

The existing animal directory also accepts the allowlisted `conservationStatus` filter, and animal writes accept optional `originCountry`. Private operational origin/clinical fields remain excluded from public discovery. Dashboard audit activity is exclusive to Admins with `audit.read`. Reference collection creation is a locked, transactional and retry-safe explicit action. Video uploads accept multipart `file` and `title`, enforce a 25 MiB limit, and retain private generated filenames. Adoption creates/cash entries require `Idempotency-Key`. See [schema semantics](../database/stage-1-schema.md) and [verification](../verification/reference-experience.md).

The baseline operation names below were recorded from the earlier generated schema. Current generated IDs and payloads are available in the linked live schema. Controller/service permission checks remain authoritative.

### Account Dashboard

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/dashboards/{role}` | dashboard |

### Admission Configuration

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/ticket-categories` | categories |
| POST | `/api/v1/ticket-categories` | createCategory |
| GET | `/api/v1/ticket-categories/{id}` | category |
| PUT | `/api/v1/ticket-categories/{id}` | updateCategory |
| GET | `/api/v1/visit-days` | days |
| POST | `/api/v1/visit-days` | createDay |
| GET | `/api/v1/visit-days/{id}` | day |
| PUT | `/api/v1/visit-days/{id}` | updateDay |

### Animal

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/animals` | list_10 |
| POST | `/api/v1/animals` | create_12 |
| DELETE | `/api/v1/animals/{id}` | archive |
| GET | `/api/v1/animals/{id}` | get_8 |
| PUT | `/api/v1/animals/{id}` | update_11 |
| GET | `/api/v1/animals/{id}/history` | history_2 |
| POST | `/api/v1/animals/{id}/movements` | move |
| GET | `/api/v1/animals/{id}/operations` | operations_1 |
| GET | `/api/v1/operations/animals` | operations |

### Animal Media

| Method | Path | Operation |
| --- | --- | --- |
| DELETE | `/api/v1/animals/{animal}/images/{id}` | remove |
| GET | `/api/v1/animals/{id}/images` | images |
| POST | `/api/v1/animals/{id}/images` | upload_1 |
| GET | `/api/v1/animals/{id}/qr` | qr_1 |
| GET | `/api/v1/files/{id}` | image |

### Audit

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/audit-logs` | list_14 |

### Auth

| Method | Path | Operation |
| --- | --- | --- |
| POST | `/api/v1/auth/activate-staff` | activate |
| POST | `/api/v1/auth/change-password` | change |
| GET | `/api/v1/auth/csrf` | csrf |
| POST | `/api/v1/auth/forgot-password` | forgot |
| POST | `/api/v1/auth/login` | login |
| POST | `/api/v1/auth/logout` | logout |
| GET | `/api/v1/auth/me` | me |
| PATCH | `/api/v1/auth/profile` | update_12 |
| POST | `/api/v1/auth/refresh` | refresh |
| POST | `/api/v1/auth/register` | register_1 |
| POST | `/api/v1/auth/reset-password` | reset |

### Booking

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/bookings` | list_9 |
| POST | `/api/v1/bookings` | create_11 |
| GET | `/api/v1/bookings/{id}` | get_13 |
| POST | `/api/v1/bookings/{id}/cancel` | cancel_1 |
| POST | `/api/v1/bookings/{id}/payments` | payment |
| GET | `/api/v1/tickets/{id}/payload` | payload |
| GET | `/api/v1/tickets/{id}/qr` | qr |
| POST | `/api/v1/tickets/verify` | verify |

### Certification

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/staff/{id}/certifications` | list_12 |
| POST | `/api/v1/staff/{staff}/certifications` | create |
| PUT | `/api/v1/staff/certifications/{id}` | update_1 |

### Clinical Attachment

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/health/files/{id}` | download |
| GET | `/api/v1/health/records/{id}/attachments` | list_5 |
| POST | `/api/v1/health/records/{id}/attachments` | upload |

### Education

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/admin/document-jobs` | jobs |
| POST | `/api/v1/admin/document-jobs/{id}/retry` | retry |
| POST | `/api/v1/admin/document-jobs/{id}/supersede` | supersede |
| GET | `/api/v1/animals/{id}/education` | get_9 |
| PUT | `/api/v1/animals/{id}/education` | save |
| GET | `/api/v1/animals/{id}/education/status` | status_1 |

### Enclosure

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/enclosures` | list_8 |
| POST | `/api/v1/enclosures` | create_10 |
| GET | `/api/v1/enclosures/{id}` | get_7 |
| PUT | `/api/v1/enclosures/{id}` | update_10 |

### Event

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/event-registrations` | history_1 |
| GET | `/api/v1/events` | list_7 |
| POST | `/api/v1/events` | create_9 |
| GET | `/api/v1/events/{id}` | get_6 |
| PUT | `/api/v1/events/{id}` | update_9 |
| GET | `/api/v1/events/{id}/registration` | registration |
| POST | `/api/v1/events/{id}/registration/cancel` | cancel |
| GET | `/api/v1/events/{id}/registrations` | attendees |
| POST | `/api/v1/events/{id}/registrations` | register |
| GET | `/api/v1/operations/events` | manage_1 |

### Feedback

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/feedback` | list_6 |
| POST | `/api/v1/feedback` | create_8 |
| GET | `/api/v1/feedback/{id}` | get_12 |
| PUT | `/api/v1/feedback/{id}/response` | respond |

### Feeding

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/feeding/reminders` | reminders |
| GET | `/api/v1/feeding/schedules` | schedules |
| POST | `/api/v1/feeding/schedules` | schedule |
| POST | `/api/v1/feeding/schedules/{id}/stop` | stop |
| GET | `/api/v1/feeding/tasks` | tasks |
| POST | `/api/v1/feeding/tasks/{id}/complete` | complete |

### Health

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/health/doses` | doses |
| POST | `/api/v1/health/doses/{id}/administer` | administer |
| GET | `/api/v1/health/records` | records |
| POST | `/api/v1/health/records` | create_7 |
| GET | `/api/v1/health/records/{id}` | get_5 |
| PUT | `/api/v1/health/records/{id}` | update_8 |
| GET | `/api/v1/health/treatments` | treatments |
| POST | `/api/v1/health/treatments` | treatment |
| GET | `/api/v1/health/treatments/{id}` | treatmentDetail |
| POST | `/api/v1/health/treatments/{id}/{action}` | closeTreatment |
| POST | `/api/v1/health/treatments/{id}/prescriptions` | prescription |
| GET | `/api/v1/health/visits` | visits |
| POST | `/api/v1/health/visits` | visit |
| POST | `/api/v1/health/visits/{id}/complete` | completeVisit |

### Inventory

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/inventory/alerts` | alerts |
| GET | `/api/v1/inventory/batches` | batches |
| POST | `/api/v1/inventory/batches/{id}/adjustments` | adjust |
| GET | `/api/v1/inventory/items` | items |
| POST | `/api/v1/inventory/items` | create_6 |
| GET | `/api/v1/inventory/items/{id}` | get_4 |
| PUT | `/api/v1/inventory/items/{id}` | update_7 |
| POST | `/api/v1/inventory/receipts` | receipt |
| GET | `/api/v1/inventory/transactions` | transactions |

### Maintenance

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/maintenance` | list_4 |
| POST | `/api/v1/maintenance` | create_5 |
| GET | `/api/v1/maintenance/{id}` | get_3 |
| PUT | `/api/v1/maintenance/{id}` | update_6 |

### Map Location

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/map/locations` | list_3 |
| POST | `/api/v1/map/locations` | create_4 |
| GET | `/api/v1/map/locations/{id}` | get_2 |
| PUT | `/api/v1/map/locations/{id}` | update_5 |

### Map Path

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/map/paths` | list_2 |
| POST | `/api/v1/map/paths` | create_3 |
| GET | `/api/v1/map/paths/{id}` | get_1 |
| PUT | `/api/v1/map/paths/{id}` | update_4 |

### Notification

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/announcements` | announcements |
| GET | `/api/v1/notifications` | list_13 |
| GET | `/api/v1/notifications/{id}` | get_11 |
| POST | `/api/v1/notifications/{id}/read` | read |
| GET | `/api/v1/operations/notification-recipients` | eligible_1 |
| GET | `/api/v1/operations/notifications` | manage |
| POST | `/api/v1/operations/notifications` | create_2 |
| GET | `/api/v1/operations/notifications/{id}` | editor |
| PUT | `/api/v1/operations/notifications/{id}` | update_3 |
| GET | `/api/v1/operations/notifications/{id}/history` | history |
| POST | `/api/v1/operations/notifications/{id}/resolve` | resolve |

### Platform

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/platform` | Read non-sensitive foundation build information |

### Report

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/reports/{type}` | page |
| GET | `/api/v1/reports/{type}/export` | csv |
| GET | `/api/v1/reports/types` | types |

### Sos

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/sos` | list_1 |
| POST | `/api/v1/sos` | submit |
| GET | `/api/v1/sos/{id}` | get_10 |
| POST | `/api/v1/sos/{id}/{action}` | action |
| GET | `/api/v1/sos/available-staff` | available |

### Species

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/species` | list |
| POST | `/api/v1/species` | create_1 |
| GET | `/api/v1/species/{id}` | get |
| PUT | `/api/v1/species/{id}` | update_2 |

### Staff

| Method | Path | Operation |
| --- | --- | --- |
| GET | `/api/v1/staff` | list_11 |
| PUT | `/api/v1/staff/{id}` | update |
| GET | `/api/v1/staff/assignments` | assignments |
| POST | `/api/v1/staff/assignments` | assign |
| POST | `/api/v1/staff/assignments/{id}/end` | end |
| GET | `/api/v1/staff/eligible` | eligible |
| GET | `/api/v1/staff/shifts` | shifts |
| POST | `/api/v1/staff/shifts` | shift |
| PUT | `/api/v1/staff/shifts/{id}` | reschedule |
| POST | `/api/v1/staff/shifts/{id}/{action}` | attendance |

### User

| Method | Path | Operation |
| --- | --- | --- |
| POST | `/api/v1/admin/staff` | staff |
| GET | `/api/v1/permissions` | permissions |
| GET | `/api/v1/roles` | roles_1 |
| PUT | `/api/v1/roles/{id}/permissions` | rolePermissions |
| GET | `/api/v1/users` | users |
| GET | `/api/v1/users/{id}` | user |
| PUT | `/api/v1/users/{id}/permissions` | grants |
| PUT | `/api/v1/users/{id}/roles` | roles |
| PATCH | `/api/v1/users/{id}/status` | status |

