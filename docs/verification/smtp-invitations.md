# SMTP staff invitation verification

Completed **7 November 2026**. Java 21, Spring Boot 3.5.16, JUnit Jupiter 5.12.2, native Windows, existing MySQL/MongoDB and all seven objectives are preserved. No dependency was added/reinstalled and no initialization/reset was run.

## Changes

Reused Spring Boot Mail, the encrypted SQL mail outbox, token generation/hash/expiry/consumption and activation UI. Gmail configuration is environment-only; STARTTLS, certificate identity checks and five-second connect/read/write timeouts are defaults. The dev profile now honors AUTH_MAIL_MODE and defaults to auto/file fallback when SMTP settings are absent. A partial/failed SMTP configuration never silently becomes successful local delivery. SMTP health does not make core zoo/database readiness fail; invitation delivery status reports its actual outcome.

Additive Flyway **V012** adds action-token linkage, channel, acceptance time and lease metadata to existing tables, plus token activation time and a latest-action index. Existing records are neither deleted nor guessed into a new channel/outcome. MySQL remains authoritative; Mongo definitions/data ownership are unchanged. Mail jobs are claimed atomically, lease guarded and retried at most ten times at one-minute intervals until expiry. Failed intents retain encrypted payloads; successful/expired payloads are scrubbed. Email delivery remains at-least-once if a provider acknowledgement/database acknowledgement is lost; the activation token itself is still single-use.

Admin status is **Pending / Sent / Activated / Expired / Failed**, with a separate channel/outcome. Sent requires SMTP acceptance plus its recorded time; an accepted SMTP message is not a confirmed inbox receipt. Local files show Pending / Local file ready / Not emailed. Old untracked outcomes are clearly labeled. Statuses refresh every five seconds. Protected reissue preserves the account/history, replaces only the invitation link, and rejects activated/inactive accounts. SMTP exceptions are converted to fixed safe codes; no SMTP credentials, payload or token is exposed in status APIs/logging.

Admin initialization scripts/initializer and the full UserAdministration implementation (including bootstrap and Admin-role protection) have unchanged checksums. Recovery/password-reset behavior is covered by the original authentication regression. No real administrator was created or modified for testing.

## Executed gates

| Gate | Result |
| --- | --- |
| Targeted authentication/invitation gate | 3 configuration unit tests + 20 native-database integration tests passed. |
| Final complete backend gate | **11 unit/API + 59 integration tests**, zero failures/errors/skips; Maven integration verify passed. |
| SMTP acceptance | Real JavaMail client connected/authenticated to a loopback SMTP fixture. Holding the server's final DATA acknowledgement kept status Pending; releasing 250 acceptance produced Sent. |
| SMTP errors/retry | Authentication rejection and a closed connection produced Failed without losing the user/token/encrypted intent. Retrying successful authentication reused the same account. No SMTP failure became a private-file success. |
| Transport security | Application-default mandatory STARTTLS refused the plaintext fixture; server identity/authentication defaults were checked. Protocol debug is disabled. |
| Activation security | Delivered link, tampered link, competing activation requests (one success), replay, expiry, reissue/old-link rejection and activated-account reissue denial passed. |
| File/legacy delivery | Private file activation remained functional; a file was never publicly classified Sent. Concurrent workers claimed one delivery. Unknown old delivery/activation data was not fabricated. |
| Frontend | **34 tests across 10 files**, typecheck and production build passed. Tests cover all statuses, local-file labeling, queued invite creation without a password, and confirmed reissue. Two pre-existing nonblocking Zod comment warnings remain. |
| Native startup | Updated jar and Vite started through existing one-click launchers with SMTP credentials absent. Combined DB health UP, frontend proxy LOCAL, OpenAPI 122 paths/159 operations; anonymous mail configuration access rejected with 401. |
| Existing development migration | Read-only Flyway check confirmed V012 success=1 after normal native startup; no schema/database recreation. |
| Preservation/shutdown | Eight before/after file hashes match: Admin initialization/administration source, private environments/credentials and auth/ticket keys. Existing native shutdown helper stopped only owned runtime processes. Final state: project stopped. |

Evidence: ignored `.runtime/dependencies/mail-unit.log`, `mail-integration-targeted.log`, `mail-final-backend.log`, `mail-frontend-typecheck.log`, `mail-final-frontend.log`, `mail-native-smoke.json`; generated JUnit reports under backend/target. Full backend verification completed at 10:57 IST on 7 November 2026. No unrelated service was reset/stopped.

## Operator demonstration

[README Gmail setup and demonstration](../../README.md#gmail-staff-invitations-for-a-college-demonstration) now provides one-time project-local DPAPI setup with masked App Password entry, automatic backend-only settings on double-click startup, reset-email testing, restart requirements and file-mode switching. The [project Gmail startup checks](project-gmail.md) use dummy settings and no email. Gmail end-to-end sending/inbox delivery was **not performed**: no real Gmail credential/recipient was supplied. Automated SMTP mail stays inside the earlier loopback fixture and uses fictional `.test` addresses. Real Gmail acceptance requires the operator to enter their App Password locally and use an actual recipient. Loopback activation URLs work on this laptop only unless hosting is separately configured.

Stage 2 remains outside scope; no AI or container functionality was introduced or used.
