# Multi-Admin verification — 8 November 2026

Implemented within the existing Stage 1 identity/access boundary. Java 21, Spring Boot 3.5.16, JUnit 5.12.2, native Windows MySQL/MongoDB ownership and all seven objectives are preserved. No AI, dependency installation, database initialization/reset or schema migration was introduced.

## Implementation

- Root `INITIALIZE_FIRST_ADMIN.bat` calls `Initialize-FirstAdmin.ps1 -ResumeNativeRuntime`, preserves exit codes and pauses for readable success/blocked/failure messages. The opt-in helper branch refuses an occupied backend port and resumes only the provisioned native servers. Existing SecureString entry, transient process-only bootstrap credentials, BSTR cleanup and backend bootstrap guard remain intact. The BAT has no password recovery or additional-Admin operation.
- `POST /api/v1/admin/admins` accepts only name/email and transactionally creates a pending ADMIN with an unknowable random initial password. No staff employment profile is created. `POST /api/v1/admin/admins/{id}/invitation` uses the existing protected replacement service. Both inherit the controller's ADMIN plus `user.manage` enforcement. Public registration remains visitor-only.
- Admin invitations reuse the existing `STAFF_ACTIVATION` purpose and `/activate-staff` route intentionally, avoiding schema/history changes. Existing hash-only, single-use, 48-hour token consumption, encrypted outbox, SMTP acceptance/file distinction and failure/retry handling apply. Activation UI wording is account-neutral; Admin mail subjects and audit actions identify the role. No activation request accepts a role or password on behalf of the recipient.
- Accounts & staff adds an Admin invitation form with only name/email. Names, registered emails and roles remain visible; the same bounded, parameterized search now also matches role codes. The UI queues invitations without claiming Sent, and selects the Admin replacement endpoint for Admin accounts.
- Existing administration lock, last-active-Admin count, session revocation, immutable audit records and role-permission guard remain in use. A pending Admin does not satisfy the active-Admin count. Admin invitation/reissue/activation actions are `ADMIN_INVITED`, `ADMIN_INVITATION_REISSUED`, `ADMIN_ACTIVATED`.
- Sign-in Forgot Password and reset semantics are unchanged. START/STOP and Gmail setup/startup helpers are unchanged.

## Verification

Heavy gates ran sequentially with existing packages, Maven heap 256 MB, test JVM heap 512 MB and Node heap 768 MB/one test worker.

| Gate | Result |
| --- | --- |
| Full `Invoke-Backend.ps1 -Task Verify` | **11 unit/API + 65 real-database integration tests**, no failures/errors/skips; finished 08:01 IST |
| New `AdminBootstrapIT` | **2 passed**: first bootstrap and inactive duplicate rejection; pending second Admin does not bypass last-active deactivation/demotion or `user.manage` retention |
| New `AdminInvitationIT` | **4 passed**: invite/activation/sign-in/search/audit; anonymous, visitor and staff denial even with direct `user.manage`; Admin missing `user.manage` denied by method security; replacement/expiry/tamper/duplicate/injected-field rejection |
| Existing auth and mail | All 12 authentication contracts, 3 private-file invitation contracts and 5 loopback SMTP contracts passed in the full gate |
| Frontend | **40 tests across 10 files**, typecheck and production build pass |
| New batch plumbing | **8 checks passed** using the real BAT copied into a disposable path containing spaces and a stub initializer; no actual bootstrap against development |
| PowerShell | Changed first-Admin helper parses in Windows PowerShell 5.1; test harness executes successfully |
| Preservation | Read-only before/after identity fingerprints match across **11 development tables**; **14 protected-file states** match |
| Shutdown | Existing `STOP_PROJECT.bat --no-pause` shut down owned native databases cleanly; final launcher state Stopped |

The successful second-Admin test proves pending sign-in rejection, status-activation bypass rejection, concurrent single activation (204/400), actual password-based sign-in, inherited `user.manage`, first-Admin name search with registered email, email search, role search, Activated status, Admin dashboard access and invitation/activation audit entries. Replacement tests verify old/expired/tampered links fail and active accounts cannot be re-invited.

Bootstrap/last-Admin tests are guarded to `digital_zoo_test` and `digital_zoo_content_test`. They temporarily remove Admin role memberships **only within a test-managed transaction that rolls back all changes**, then exercise the real bootstrap/administration services. No accounts are deleted; historical test memberships are restored by rollback. Other new fixtures are fictional additive test accounts. No bootstrap command or account mutation targeted the development database.

Only private test files and the existing native loopback SMTP fixture were used. Saved project Gmail credentials are not loaded by Maven/test tasks, and no real invitations were sent. Development DB checks were read-only; raw account data and secrets were never printed or saved as test evidence.

Protected states checked: `.env`, native `.env.native`/secrets, auth/ticket properties, saved Gmail settings, both START/STOP BAT files, lifecycle/Gmail setup/startup/native start/stop helpers, and the unchanged Java `FirstAdminInitializer`. Hashes only are stored in ignored `.runtime/dependencies/multi-admin-preservation.json`.

Evidence: ignored `.runtime/dependencies/multi-admin-backend.log`, `multi-admin-frontend.log`, `multi-admin-build.log`, and generated JUnit XML under `backend/target`. Frontend initially needed an approved rerun outside the Windows sandbox because esbuild could not traverse the project path; the final gates passed. Two existing Zod annotation build warnings remain nonblocking. No verification failures remain. Manual steps are in the [README](../../README.md#manual-multi-admin-demonstration).
