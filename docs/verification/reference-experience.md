# Reference visitor-experience verification

Verified on 9 November 2026 using the existing native Windows installation and isolated test databases. The user-supplied reference ZIP was inspected as data. Its setup scripts, environment files and accounts were excluded. Stage 1 Phases 1–10 remain complete. This is the separately authorized visitor/reference extension.

## Passed gates

| Gate | Result | Evidence |
| --- | --- | --- |
| Backend unit/API and packaging | 16 passed | `reference-backend-final.log`, Surefire XML |
| Full MySQL/MongoDB integration regression | 80 passed, zero failures/errors/skips | Same log, Failsafe XML |
| Focused reference integration | 9 passed | `reference-backend-targeted.log` and final full gate |
| Frontend typecheck | Passed | Final frontend command and production build |
| Frontend tests | 62 passed across 15 files | `reference-frontend-final.log` |
| Production build | Passed | `reference-frontend-build.log` |
| Generated OpenAPI | 148 paths, 190 operations | Integration inventory assertion |
| Supplied photo integrity | All three match both application copies | SHA-256 comparison against ZIP entries |
| Development preservation | 11 identity/access/audit tables and 14 protected-file states unchanged | Read-only before/after fingerprints |
| Native teardown | Owned MySQL/MongoDB stopped cleanly | Existing authenticated shutdown helper |

Logs and fingerprints are private local evidence under `.runtime/dependencies`. XML reports are under `backend/target/surefire-reports` and `backend/target/failsafe-reports`.

The new regression contracts cover the following behavior.

- Visitor and staff dashboard payloads omit audit activity. The UI also hides stale activity payloads for these roles. Authorized Admin activity remains available.
- Explicit reference import rejects unauthorized users, labels demo records, retains placement metadata, reuses imported records on retry and serves the matching supplied photos. A fresh-creation regression runs inside a rolled-back test transaction, so it remains meaningful after earlier imports.
- Visitor favourites are owned and idempotent. Profile visits deduplicate by animal/visitor/date. Public rankings expose aggregates.
- Birthdays use recorded exact dates. Public country discovery retains private operational origin fields behind authorization. Conservation filters reject unsupported values.
- Concurrent identical adoption requests share one result. Changed payloads with the same operation key fail. Ownership, Admin review, versions, term completion and certificate eligibility are enforced.
- Actual cash collections/refunds preserve their ledger, obey pledge/original-collection bounds and tolerate retries.
- Video upload rejects unauthorized and invalid-container input. Public byte ranges return HTTP 206. Archived videos stop being served. The fixture checks transport behavior with a synthetic MP4 header.
- Frontend checks cover discovery/navigation, photo presentation, role privacy, empty/loading/error/reference refresh behavior, adoption retries/certificates, import confirmation, geographic drilling, QR pagination, habitat pagination, deferred video controls and versioned keyboard map-position editing.
- Existing authentication, first-Admin checks, multi-Admin/last-Admin protection, SMTP/local invitations, clinical care, stock, booking, routing, notifications, SOS, reports and document recovery pass in the full regression.

## Corrections during verification

The first expanded run passed 77 of 78 integration tests. The new import's JDBC demo-flag update was overwritten when JPA flushed a subsequent placement change. Import metadata now updates the managed entities. Six newly created fictional import fixtures in `digital_zoo_test` had their demo flags restored, restricted by import audit provenance. A fresh-import rollback regression and retry checks then passed, followed by the full 80-test integration gate. Development records were excluded from this repair.

## Runtime and preservation

Existing stopped native servers were resumed from their provisioned data directories. Tests target only `digital_zoo_test` and `digital_zoo_content_test`, guarded before Flyway/application startup. V013 migrated the test schema successfully. Existing Mongo migrations/validators and the SQL-to-Mongo delivery workflow passed their regression checks. The development schema receives V013 through normal startup. Reference animals are added only by the explicit Admin import action.

Java 21, Spring Boot 3.5.16, JUnit 5.12.2, dependency manifests, native launchers and the seven objectives are preserved. No dependency installation, database reset, credential/key/environment overwrite or real invitation email occurred. Verification used a 256 MB Maven heap, 512 MB test JVM heap and 768 MB Node limit. Heavy backend/frontend gates ran sequentially. Final project state is **Stopped**, with owned database processes stopped and data retained.

## Remaining acceptance work

- Chrome computer-use access was denied. Full browser visual acceptance, pointer dragging and responsive appearance remain for manual review. Component tests verify keyboard/coordinate editing and API save/version behavior.
- The reference contains three photos and zero video files. Its exact supplied photos are included. Other animal photos and decodable video clips require operator media. MP4/WebM container recognition and browser playback support are documented. No transcoding was introduced.
- Reference ages become estimated birth years. Exact birthdays, conservation classifications and example habitat/walkway coordinates require operator review. Demo status remains visible.
- The reference health predictor uses fixed risk weights. AI remains in Stage 2, awaiting explicit approval.
- Two existing Zod comment-annotation warnings remain in the passing frontend build. Earlier deployment/support limitations remain recorded in the Stage 1 security review.

Follow the [manual demonstration](../../README.md#explore-the-reference-collection) for normal startup, optional demo import, discovery, media, adoption and shutdown.
