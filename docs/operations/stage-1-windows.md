# Stage 1 native Windows operation

This workspace already has Java 21, Node 24, npm, Maven wrapper/cache, native MySQL 8.4.13 and MongoDB 8.2.12. Do not reinstall them or regenerate `.env`, credentials, data directories or signing keys. Docker is prohibited.

## One-click operation

Double-click root **START_PROJECT.bat** and wait for **PROJECT STARTED**. Separate visible backend/frontend terminals retain logs; the default browser opens only after readiness succeeds. Double-click **STOP_PROJECT.bat** and wait for **PROJECT STOPPED** to stop this checkout and its owned databases. Leave log windows open while using the app. Repeated start/stop operations are safe; only exact project process identities are managed. Use [the README instructions](../../README.md#double-click-start-and-stop-windows-11) for details.

The controller is `scripts/Project-Lifecycle.ps1`; nonsecret process state stays under ignored `.runtime/project-launcher`. The database helper's `-ExistingOnly` mode requires completed provisioning and existing configs/data, and never falls through into initialization or environment/config/key generation. It authenticates the existing app/migration identities. Windows execution-policy flags apply only to child PowerShell processes, not machine/user settings.

## First installation on another Windows computer

This section is for a genuinely new checkout only; it was not rerun against the existing workspace. Install native Java 21, Node 24.11.0/npm 11.6.1, MySQL 8.4 server/client tools, MongoDB 8.2 and mongosh from their official vendors. Use compatible patched binaries; the local helper can select the verified workspace MongoDB 8.2.12 binary. Keep existing Windows database services unchanged. MySQL bin directory defaults to `C:\Program Files\MySQL\MySQL Server 8.4\bin`; use the helper's `-MySqlBin`, `-MongoBin` and `-MongoShell` arguments for other paths. Java, Node and mongosh must resolve in PowerShell.

The Maven wrapper downloads its pinned 3.9.11 distribution/dependencies on first use. From the new checkout root, with no pre-existing project environment/data:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1 -WriteEnvironment
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-AuthSecrets.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-TicketSecret.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-Mongo.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-Mongo.ps1 -TestDatabase -ProbeValidation
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Verify
Set-Location frontend
$env:NODE_OPTIONS='--max-old-space-size=768'
npm.cmd ci
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
Set-Location ..
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-FirstAdmin.ps1
```

The native helper generates protected random development/test app/migration credentials and creates `.env` only when absent. It provisions owned loopback instances on 3307/27018, preserving unrelated databases/services. Never substitute example passwords for existing credentials. Mongo initialization is for this first installation; later verification uses the installed validators. Flyway applies SQL migrations when the backend or initializer starts. Choose the first administrator interactively; no demo password is created. Then use the normal Start section below. This existing installation and its startup were verified; an additional empty-machine installation was not performed during Phase 10.

## Resource budget

Target: 8 GB RAM / Intel i5. Owned MySQL buffer pool: 128 MB; MongoDB WiredTiger cache: 0.25 GB. Backend default heap: 384 MB, metaspace: 192 MB. Maven heap: 256 MB; test heap: 512 MB with two cached Spring contexts. Frontend tests use one worker; set Node's heap to 768 MB. Native processes have overhead beyond these limits.

Run builds/tests before starting the application. Use one application backend at a time. Stop frontend/backend with Ctrl+C in their own terminals. Leave unrelated Windows services alone. The owned database stop helper verifies process identities before authenticated shutdown:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Stop-NativeRuntime.ps1
```

Never use process-name-wide termination or delete data to resolve startup problems.

## Start

From the workspace root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Get-NativeRuntimeStatus.ps1
# If stopped, resume the existing owned servers; preserve the root environment.
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1 -ExistingOnly
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Run
```

In another terminal:

```powershell
Set-Location frontend
$env:NODE_OPTIONS='--max-old-space-size=768'
npm.cmd run dev
```

Frontend `http://127.0.0.1:5173`; backend `http://127.0.0.1:8180`. MySQL `127.0.0.1:3307`; MongoDB `127.0.0.1:27018`. The frontend proxies REST and WebSocket requests; database credentials stay server-side. Production hosting must proxy `/api` and `/ws` with matching trusted origins.

Business Flyway migrations apply on normal backend startup. Mongo V001 is already installed: do not rerun initialization just to start. Diagnose failures from protected local logs; never clear migration history or reset schemas automatically.

## Administrator and staff

Keep the application backend stopped while the non-web initializer runs, then restart it normally. The documented PowerShell execution-policy flag applies only to that child process; no system/user policy change is needed.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-FirstAdmin.ps1
```

Choose an email, display name and strong password. The initializer refuses a second bootstrap administrator. No production credential is committed. Invite staff through Accounts & staff; they choose a password through a one-use activation link. Permissions and resource assignments are separate. A keeper needs feeding permission and a current animal/enclosure assignment. Clinical writes need veterinarian designation; cashier and emergency publication grants are explicit.

With SMTP settings absent, development mail is stored in private `.runtime/mail/*.txt` files and labeled as local delivery, not external email. Open its action URL on the same frontend origin. For Gmail, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGmail.ps1` once. Its masked prompt saves a DPAPI current-user encrypted App Password in Git-ignored `.runtime/gmail/settings.json`. Double-click STOP, then START; daily startup needs no commands. Only the backend child receives the Spring Mail SMTP environment settings; Windows User/Machine variables and `.env` are untouched. TLS/timeouts and the existing local fallback remain. Unreadable saved settings explicitly require rerunning setup. Stop/restart after changing credentials because a reused running backend retains its environment. See [exact setup, reset-email test and invitation demonstration](../../README.md#gmail-staff-invitations-for-a-college-demonstration). No initialization or account-recovery code changes are needed.

## Settings, keys and files

`.env.example` contains placeholders. Existing root `.env` is ignored and must be preserved. Authentication/mail keys: `.runtime/auth/auth.properties`; separate ticket key: `.runtime/auth/tickets.properties`. One-time generators preserve existing files and are unnecessary here.

`ZOO_TIMEZONE` defaults to `Asia/Kolkata`. Calendar expiry and admission dates use this zone; instants are stored in UTC. `FRONTEND_URL` and `CORS_ALLOWED_ORIGINS` must identify the actual frontend. Use `127.0.0.1` consistently. Loopback dev uses non-Secure cookies; real deployments require HTTPS and Secure cookies.

Ticket rotation uses `app.tickets.key-id`, `app.tickets.signing-key` and the controlled `app.tickets.previous-keys` map. Retain old verification keys while their tickets are valid. Losing a key invalidates its signatures; do not regenerate it during troubleshooting.

Storage defaults to `.runtime/uploads` when launched by the helper. JPEG/PNG images are decoded/re-encoded, size/pixel bounded, stored with generated names and linked in SQL. Clinical scans require authorized downloads. No PDF or malware-free claim is made. Back up matching files, data and keys.

## Verify and build

Keep the application backend stopped; run commands sequentially:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Verify
Set-Location frontend
$env:NODE_OPTIONS='--max-old-space-size=768'
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
```

JUnit 5 integration tests reject normal development database names and use existing dedicated test schemas. Fixtures are additive. Outage checks inject transport failures; neither native service is deliberately stopped. The helper no longer initializes Mongo during verification.

After backend source changes, run `Invoke-Backend.ps1 -Task Build` before Run; Run reuses the existing jar. Do not reinstall locked packages to diagnose application failures.

## Operating workflows

Configure landmarks, species and enclosure rules/capacity before placements. Archival closes current placements and pending care while preserving history. Start maintenance before completion. Recorded attendance prevents shift rescheduling.

Receive stock with quantity, batch, supplier and expiry (mandatory for medicine). Journal and balance commit together. Feeding/medication completion fails without enough unexpired stock. Missed feeding remains traceable; scheduler execution does not fabricate completed care.

Configure admission categories and dates/cutoffs. Reservations are pay-at-gate pending. Cashiers record actual collections and refunds. Paid cancellation remains refund-pending until cash is returned and recorded. Entry consumes one signed person ticket once.

Education publication returns PENDING after SQL acceptance; SYNCED means Mongo applied the requested revision. Retry transient failures in Content delivery. Replacing a permanently invalid revision requires a newer validated edit and an explicit audited supersede action; delivery history is retained.

Notifications survive disconnects. STOMP sends IDs/revisions to authenticated personal queues; reconnect recovers authorized REST history. SOS follows SUBMITTED → ACKNOWLEDGED → ASSIGNED → IN_PROGRESS → RESOLVED → CLOSED. Duty/workload inform dispatchers and do not guarantee availability or external contact.
