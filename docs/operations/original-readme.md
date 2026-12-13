# AI-Powered Digital Zoo

**Stage 1 is complete for native local development.** The visitor-experience extension ports the supplied reference project's useful Stage 1 features into the existing application. See [current progress](PROJECT_PROGRESS.md), the [reference comparison](docs/architecture/reference-feature-review.md) and [verification](docs/verification/reference-experience.md). The approved stack remains Java 21, Spring Boot **3.5.16**, JUnit **5.12.2**, React/TypeScript/Vite, MySQL 8.4 and MongoDB 8.2.

Stage 2 saved-key startup and reviewed live English/Hindi/Kannada API acceptance passed with **`gemini-3.5-flash-lite`**. Verification includes **33 unit/API tests, 84 isolated integration tests, 3 targeted RAG integration tests, 54 Gemini security/startup checks and 70 frontend tests**, plus focused final checks, typecheck, builds and packaging. These gates overlap; counts are not additive. See [the final evidence and changed-file report](docs/verification/stage-2-provider-integration.md). Browser presentation checks remain manual because the browser host is unavailable. Existing data/configuration are preserved and the project is **Stopped**. The earlier [full-project QA audit](docs/verification/final-quality-audit.md) retains its separate coverage gaps.

**Native Windows only. Docker must not be installed, configured, executed or used.** Operating defaults target an 8 GB RAM / Intel i5 laptop. The Stage 2 RAG assistant is implemented behind explicit provider configuration. AI identification, voice and sentiment analysis await separate approval.

## Stage 2 zoo assistant

The existing `/assistant` and `/admin/assistant` workflows now support **local multilingual E5 CPU embeddings** and Google's **Gemini Chat Completions** endpoint. Existing accounts, authored content, MySQL/MongoDB ownership and native launchers are preserved. No Python service, GPU runtime or new vector database is needed. Backend heap stays 384 MB and frontend Node stays 768 MB.

The verified saved model is **`gemini-3.5-flash-lite`**. The requested 2.5 model returned HTTP 404 for this account; Google's [notice](https://aistudio.google.com/docs/models/gemini-2.5-flash) restricts it to existing API users until 1 December 2026. Flash-Lite was explicitly selected without re-entering or changing the encrypted key. Use a project without linked billing and check its active [free quota/pricing](https://aistudio.google.com/docs/pricing#gemini-3.5-flash-lite). No billing or paid service was enabled.

**This checkout's model and saved key are already configured. Daily use needs only START/STOP.** The following commands are for first-time preparation or deliberate configuration changes. Install the pinned, checksum-verified model once if missing:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Install-AssistantModel.ps1
```

Configure Gemini once in a PowerShell terminal in the project root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGemini.ps1 -ChatModel gemini-3.5-flash-lite
```

Enter the key only at the masked local prompt. It is saved separately from Gmail in ignored `.runtime/gemini/settings.json`, encrypted with Windows **DPAPI CurrentUser** and restricted Windows file permissions. Only the backend launcher decrypts it and injects it into the Java child environment. The key never enters `.env`, frontend variables, command arguments or logs. Use a free project without linked billing; setup does not contact Google or enable billing.

For normal use, double-click **START_PROJECT.bat**, then **STOP_PROJECT.bat** when finished. No further key entry is needed. If already running when you configure or replace the key, STOP then START. Rerun setup to replace the key; its selected model is retained unless explicitly changed. Append `-Remove` to remove only Gemini's saved settings. Removal takes effect in the running backend after STOP/START; revoke the key in AI Studio if needed. DPAPI settings work only with the same Windows account/profile and are not a portable backup.

To change only the saved model without another key prompt, run setup with `-ModelOnly -ChatModel gemini-3.5-flash-lite`, then STOP/START. The existing `Start-AssistantBackend.ps1 -LocalOnly` remains available for temporary indexing without chat. Its masked per-session mode is an optional diagnostic workflow; pass `-ChatModel gemini-3.5-flash-lite` for the verified model. Real JSON-object/700-token generation, citations, current SQL facts, follow-ups, isolation, revisions, exclusions/restoration, archival and injection/refusal checks passed in the isolated TEST application. Browser rendering/dialog/responsive checks remain manual.

As Admin, publish reviewed animal education through the existing animal workspace, open **Assistant knowledge**, and select **Index updated knowledge**. Embeddings and chat configuration are shown separately. Unchanged sources reuse vectors; unpublished, archived, revised or excluded evidence cannot reuse stale vectors. Original authored documents are preserved. The existing 1,200-character chunks/150 overlap/top five/0.40 minimum/64 chunks per source remain, with model-correct query/passage prefixes, 384-dimensional mean-pooled normalized vectors and a bounded 512-token tokenizer.

As Visitor, ask **Tell me about elephants.**, then **What do they eat?**, **हाथी क्या खाते हैं?**, and **ಆನೆಗಳು ಏನು ತಿನ್ನುತ್ತವೆ?** after publishing the supporting diet facts. Compare quotations with current sources. Try a ticket-category example, Simba's actual enclosure and **What time does the zoo open?**; opening hours must return insufficient information because no structured source exists. Broad lists return one cited example, with no complete-inventory claim. A high E5 cosine score alone does not establish a relevant fact.

See the [complete Windows setup, exact environment contract, multilingual demonstration and troubleshooting guide](docs/operations/stage-2-assistant.md), [new verification evidence and remaining acceptance](docs/verification/stage-2-provider-integration.md), and [current checkpoint](PROJECT_PROGRESS.md). Wider Stage 1 browser-QA gaps remain recorded separately.

## Double-click start and stop (Windows 11)

1. Double-click **[START_PROJECT.bat](START_PROJECT.bat)** in the project root. Wait for **PROJECT STARTED**. It resumes the existing owned databases, starts the backend and frontend in separate visible log windows, checks backend/database health and the frontend proxy, then opens **http://127.0.0.1:5173** in your default browser.
2. Keep the backend and frontend log windows open while using the application. Repeating START reuses verified running servers instead of creating duplicates. Backend heap remains 384 MB; frontend `NODE_OPTIONS` is `--max-old-space-size=768`.
3. To shut everything down, double-click **[STOP_PROJECT.bat](STOP_PROJECT.bat)**. Wait for **PROJECT STOPPED**. It stops only this checkout's backend/frontend, closes its launcher log windows, then safely shuts down owned MySQL/MongoDB using the existing authenticated helper. Press any key to close the status window.

The launchers work with paths containing spaces and do not require administrator mode. They reuse the completed Phase 10 installation: no dependency installation, database initialization, credential/key generation or environment-file changes. Startup refuses missing prerequisites, foreign port owners and simultaneous start/stop operations. If startup fails, read the status/log windows and use STOP before retrying. Existing manually started servers for this exact checkout may be reused and stopped; unrelated Java, Node and database services are left alone.

## Explore the reference collection

1. Double-click **START_PROJECT.bat** and wait for **PROJECT STARTED**. Normal startup applies the additive V013 migration. Sign in with your existing Admin account.
2. Open **Species → Add reference demo collection** and confirm. This adds up to five species, six clearly labelled demo animals, their habitats, map landmarks, example walkways and educational descriptions. Repeating the action reuses those reference records. Existing real records and accounts keep their identity. Reference code collisions are reported for review.
3. Return to **Animal register → Add record**. The Species dropdown now lists active species. You can also create your own species first. If an animal form is already open, return to that tab to refresh its choices while retaining the entered details.
4. Sign out and sign in as a Visitor, or use public registration to create a demonstration visitor. The overview includes animal photos, discovery cards and links to animals, events, tickets, the zoo map and news. **Explore more** opens rankings, birthdays, the origin atlas, QR cards and habitat videos. Login/logout activity appears only to authorized Admins.
5. Open Simba or Jumbo to see the matching supplied photo. Visitors can save favourites and submit a symbolic adoption request. Under **My adoptions**, follow its status. As Admin, open **Symbolic adoptions**, review the request and approve it. The visitor can then view and print their certificate. Record cash only when actually received. Cancellation preserves the ledger and any outstanding actual refund.
6. In **Map landmarks**, use **Arrange the zoo map** to select a landmark, drag its marker or use arrow keys/coordinates, then save. Public walking routes use configured walkway lengths and accessibility. Demo positions and 100-metre example edges need review against the real zoo plan.
7. To publish footage, open **Animal register → animal workspace → Animal videos**. Give a title and upload an MP4 or WebM clip up to **25 MiB**. It appears in the public animal profile and its currently assigned habitat. Playback uses browser controls and deferred loading. Archive a clip from the same workspace.
8. Double-click **STOP_PROJECT.bat** when finished.

The supplied archive contains **three photos and no video files**. All three photos appear in the wildlife collage. The lion and elephant photos are assigned only to their matching demo animals. The green parrot photo is kept in the collage because Polly is described as a scarlet macaw. Upload the remaining animals' own photos and any video clips through the existing workspaces. Browser-supported codecs are required for playback. The video check recognizes MP4/WebM containers and enforces size limits. It does not transcode footage.

The reference supplies estimated ages, so the imported animals retain estimated birth years. Birthdays appear after an operator records an exact date. New demo species use **NE** pending conservation review. The origin atlas uses explicitly published countries and country-centre markers. Public rankings expose aggregate counts. The Admin adoption overview shows actual request totals, monthly counts and recorded net cash. Existing clinical, keeper, medication, inventory, reports, booking, SOS and notification workspaces remain available through their permissions. The reference's fixed-weight health scoring is recorded for Stage 2 review.

See [media provenance](docs/architecture/reference-media.md) and the [feature comparison](docs/architecture/reference-feature-review.md).

## Run the existing workspace

The environment, private keys, installed packages and isolated database data already exist. Preserve them. From the workspace root in PowerShell:

```powershell
# Resume the existing owned native servers only when stopped.
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1 -ExistingOnly

# Start one backend using the already-built application.
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Run
```

In a second PowerShell terminal:

```powershell
Set-Location frontend
$env:NODE_OPTIONS='--max-old-space-size=768'
npm.cmd run dev
```

Open [the application](http://127.0.0.1:5173). Backend: [health](http://127.0.0.1:8180/actuator/health), [development Swagger](http://127.0.0.1:8180/swagger-ui/index.html). Use `127.0.0.1` consistently for cookies and trusted origins.

There is no default administrator password. **Your current database already has an Admin: keep using that account and skip first-Admin initialization.** For a provisioned database with no Admin, see the first-Admin launcher below. Public registration creates visitors only. Without SMTP setup, development activation/reset messages are private files in `.runtime/mail`; use the one-time Gmail setup below for external delivery.

Stop the frontend/backend with Ctrl+C in their own terminals. Stop the owned databases with `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Stop-NativeRuntime.ps1`. Child-process execution-policy flags above do not change the Windows machine/user policy. Do not stop unrelated services.

## First Admin and additional Admins

**First Admin only:** double-click **[INITIALIZE_FIRST_ADMIN.bat](INITIALIZE_FIRST_ADMIN.bat)**. It resumes only the already provisioned native databases and calls `scripts/Initialize-FirstAdmin.ps1`. Before requesting any details, a read-only process checks the same Spring datasource configuration as bootstrap. If any Admin exists (including inactive/pending), it displays **“First Admin is already configured. To add another Admin, sign in and go to Accounts & Staff → Add Admin.”** and exits without prompting. A failed database check also exits without prompts. Only when no Admin exists and the backend is stopped does it ask for email, display name and a concealed password (at least 12 characters, at most 72 UTF-8 bytes). The locked backend duplicate guard remains authoritative if simultaneous attempts pass the early check. This BAT never resets a password or creates additional Admins. Use **STOP_PROJECT.bat** afterward if you do not intend to start the project.

**Additional Admin:** sign in as an Admin with `user.manage`, open **Accounts & staff → Add Admin**, and enter the recipient's full name and registered email. Select **Create Admin invitation**. A new account starts **PENDING ACTIVATION** with the **ADMIN** role; no staff number or employment profile is needed. Existing email addresses are rejected rather than replacing accounts. Only an authorized Admin can invite or grant Admin access, and the backend enforces both role and permission.

The recipient receives the existing one-time activation link, chooses their own password and signs in. Links expire after **48 hours** and cannot be reused. Admin and staff activation share the existing `/activate-staff` page/API for compatibility; the page says account activation and the Admin email identifies an Admin invitation. Invitation states and SMTP/private-file delivery behave as described below. **Resend invitation** replaces a pending account's link without recreating the account. Admin invitations, reissues, activation and grant/status changes use the existing audit trail. The last **active** Admin cannot be deactivated or demoted, even when another Admin is still awaiting activation. Admin role permissions must retain `user.manage`.

**Password recovery:** use **Forgot password?** on the sign-in page with the account's registered email. This remains the existing reset-link workflow and is separate from first-Admin setup.

### Manual multi-Admin demonstration

1. Double-click **START_PROJECT.bat** and sign in with your existing Admin. Do **not** rerun first-Admin setup against your current database.
2. Open **Accounts & staff → Add Admin**. Enter a different demonstration recipient's name and email, then create the invitation. No password is entered by the inviting Admin. Check **Pending** and the displayed **ADMIN** role.
3. With Gmail configured, wait for **Sent** (SMTP acceptance, not an inbox guarantee). In private local-file mode, open the matching message under `.runtime/mail`; it stays **Pending / Local file ready / Not emailed**. Use only the latest invitation for that recipient.
4. Open the link on this laptop in an incognito/private window, choose a password and select **Activate account**. Sign in as the invited Admin. The original Admin's table should now show **Activated**.
5. As the second Admin, open **Accounts & staff**, search for the original Admin's name and confirm the registered email and roles are visible. Also try searching by email or `ADMIN`. Account search remains available only to authorized account managers.
6. Reopening/submitting the used activation link must fail. To test replacement safely, invite a separate demonstration account and choose **Resend invitation** before activation; only the new link works. Do not deactivate/demote your working Admins merely for a demonstration; those protections are verified in isolated automated tests.
7. Sign out and confirm **Forgot password?** is still available. When finished, double-click **STOP_PROJECT.bat**.

Automated verification uses only the existing dedicated test schemas, fictional accounts, private test files and a loopback SMTP fixture. No real invitations are sent. First-Admin/last-Admin fixtures run inside rolled-back transactions; no current development account is used or changed. See [multi-Admin verification](docs/verification/multi-admin.md).

## Gmail staff invitations for a college demonstration

Spring Boot Mail is already included. Gmail uses `smtp.gmail.com`, port **587**, authenticated **STARTTLS** with certificate verification. Connect/read/write timeouts are bounded at five seconds. SMTP settings are environment variables; **never put SMTP credentials in `.env`, YAML/properties, batch files, GitHub or a `VITE_*` variable**. See [Google's SMTP reference](https://developers.google.com/workspace/gmail/imap/imap-smtp) and [Spring Boot 3.5 Mail](https://docs.spring.io/spring-boot/3.5/reference/io/email.html).

### Create the Google App Password

Enable **2-Step Verification** on the sending Google account. Open [Google App Passwords](https://myaccount.google.com/apppasswords), create one named `Digital Zoo demo`, and use its generated 16-character value without display spaces. Use this App Password rather than your normal Google sign-in password. App Passwords may be unavailable for managed school/work accounts, Advanced Protection or security-key-only verification; use an eligible demonstration account or contact its administrator. Changing the Google account password revokes existing App Passwords. [Google's instructions](https://support.google.com/accounts/answer/185833).

### One-time project setup and daily startup

Open PowerShell under your normal Windows account in this project root and run this once. Setup prompts for the sending Gmail address and **masks the App Password**; display spaces are accepted. It does not send any email.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGmail.ps1
```

Setup stores the sender and a **Windows DPAPI current-user encrypted** App Password in Git-ignored `.runtime/gmail/settings.json`, with a private Windows ACL. Use the same Windows account on this laptop; copying this file to another account/computer is not a setup method. No SMTP credentials are written to `.env`, source code, command-line arguments or logs. Windows User and Machine environment variables are untouched.

If the project is running, double-click **STOP_PROJECT.bat**, then double-click **START_PROJECT.bat** and wait for **PROJECT STARTED**. Daily startup now only requires double-clicking START. A repeated START reuses a running backend, so stop/start after rerunning setup to change credentials. Rerun the same setup command whenever you replace/revoke the App Password. If saved settings cannot be read or decrypted, startup explicitly tells you to rerun setup and does not silently switch to local delivery.

Only the backend child receives `AUTH_MAIL_MODE=smtp`, `SPRING_MAIL_HOST=smtp.gmail.com`, `SPRING_MAIL_PORT=587`, the saved `SPRING_MAIL_USERNAME`/`SPRING_MAIL_PASSWORD`, and matching `AUTH_MAIL_FROM`. They are supplied through its private process environment, reusing Spring Mail and the existing encrypted mail outbox. The parent launcher, frontend and database processes receive no saved Gmail settings. Maven/build/test tasks do not load them. Existing external environment settings are not edited by setup.

`FRONTEND_URL` retains the existing project setting. The loopback reset/activation link works **on this laptop only**: open the email/link here. Another device requires reachable hosting and separately configured origins. If you previously followed older Windows user-variable instructions, those variables remain untouched; review/remove them yourself in Windows Environment Variables if no longer wanted.

### Test a Forgot Password email

1. After stop/start, open **http://127.0.0.1:5173/login** and choose **Forgot password?**
2. Enter the email of an **existing active account** whose inbox you can open, then submit. The same generic response appears for known and unknown accounts; it does not confirm SMTP delivery.
3. Allow about ten seconds for the mail worker, then check the recipient's Inbox and Spam. The sending Gmail account can differ from the account being reset.
4. Open the reset link on this laptop, choose a new password (at least 12 characters and at most 72 UTF-8 bytes), and sign in with it. Reset links expire after **30 minutes**, are single-use, and reset revokes existing sessions.
5. If no email arrives, check **Accounts & staff** with your existing Admin account for the SMTP configuration banner. Configuration presence is not an inbox receipt. For authentication failure, create/check the Google App Password, rerun setup, stop/start, and submit a fresh reset request. Avoid repeated rapid requests because recovery is rate-limited.

### Invite and activate a staff member

1. Sign in with your **existing Admin account**. Open **Accounts & staff** and check the banner says SMTP is configured. This confirms settings are present; it does not claim a successful connection yet.
2. Select **Invite staff member**, enter the actual recipient email, name, unique staff number, designation, start date and suitable permissions. Select **Create invitation**. No password is collected or emailed.
3. The invitation starts **Pending**. The queue checks approximately every ten seconds; the table refreshes every five seconds. **Sent** appears only after SMTP accepts the message. This does not guarantee inbox placement—check Spam too. Authentication/connection failures show **Failed**, preserve the account/invitation and retain the encrypted message for bounded retry (up to ten attempts, one minute apart, before link expiry).
4. Open the invitation email on this laptop. Open its activation link in a private/incognito window to keep the Admin demonstration session separate. Choose a password of at least 12 characters and at most 72 UTF-8 bytes, then activate and sign in as staff.
5. Return to the Admin table: the invitation shows **Activated**. Opening/submitting the same link again fails; links also stop working after **48 hours** and show **Expired**.
6. For a pending, failed or expired account, **Resend invitation** issues a new secure link on the currently configured channel without recreating the account. Confirming invalidates older links. Activated accounts cannot be re-invited this way. Correct SMTP settings and restart before retrying; detailed provider errors/credentials are never returned to the browser.

### Switch back to private file delivery

Stop the project, remove only `.runtime/gmail/settings.json` in File Explorer, then start again. Rerun setup to enable Gmail again. Without saved Gmail settings, the launcher preserves the existing environment and development `auto` behavior: when no external SMTP settings are present, delivery falls back to private local files. If you previously supplied mail settings elsewhere, review them separately; this setup never edits global environment settings.

New invitations then show **Pending · Local file ready · Not emailed**, with private messages under `.runtime/mail`. Open the latest message for the intended recipient and use the same activation flow. **Sent is never used for a local file.** With `AUTH_MAIL_MODE` unset, the dev profile uses `auto`: no SMTP host/username/password means private file delivery; partial SMTP settings produce a visible failure instead of a silent file fallback. Previously queued SMTP messages are paused in file mode; reissue an invitation to choose the new channel. Historical deliveries without channel metadata are labeled untracked rather than guessed.

SMTP success/failure, server acceptance, one-use/concurrent activation, expiry/reissue and private file fallback were tested with a native loopback SMTP fixture and the existing isolated databases. Project-local DPAPI setup and backend startup are verified separately with dummy settings and a harmless child-process probe: see [Gmail startup verification](docs/verification/project-gmail.md). Actual Gmail inbox delivery requires your locally entered App Password and recipient; no real Gmail credentials are included or used in automated tests.

## Verify without repeating setup

Run heavy commands sequentially. Keep the application backend stopped while running integration tests.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Verify
Set-Location frontend
$env:NODE_OPTIONS='--max-old-space-size=768'
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
```

Verification reuses `digital_zoo_test` and `digital_zoo_content_test`. It adds isolated fixtures; it never resets databases. Mongo initialization is not part of verification. Existing Flyway migrations and Mongo V001 validators are immutable.

## Working features

- Visitor authentication, rotating sessions, reset/activation, profiles, account status, roles/permissions and audits.
- Species, animals, archival, capacity-safe enclosure movements/history, staff assignments, shifts, attendance, certifications and maintenance.
- Private clinical records/scans, treatments, explicit medication doses, recurring feeding, expiry-aware batch inventory and an immutable stock journal.
- Capacity-safe admission/events, signed person tickets, single-use gate validation, actual cash collections and refunds. Pay-at-gate bookings stay pending until cash is recorded.
- Human-authored multilingual Mongo education, validated images, durable document delivery and controlled failed-revision replacement.
- SVG landmarks/configured walking paths, persistent notifications/read state, authenticated STOMP updates, emergency resolution, SOS history and original feedback.
- Actual database dashboards, scoped bounded CSV reports and delivery/audit workspaces.

MySQL owns operational data. MongoDB owns published document content. Files stay outside the web root. Pending/failed cross-database delivery is visible and recoverable; no distributed atomic transaction is claimed.

## Guides and limits

- [Native operation and memory limits](docs/operations/stage-1-windows.md)
- [Authentication and first administrator](docs/operations/authentication.md)
- [Current implementation/API guide](docs/api/stage-1-api.md)
- [Architecture and final acceptance](docs/architecture/stage-1-report.md)
- [Security review](docs/verification/stage-1-security.md)
- [Backup/restore runbook](docs/database/backup-restore.md)
- [Historical Phase 2 foundation evidence](docs/architecture/phase-2-report.md)

The approved Boot line is at the end of OSS maintenance. Two package advisories remain for unconfigured XSLT/SSE-fragment features, whose absence is regression checked. This is a local single-backend deployment. Gmail SMTP requires a locally entered Google App Password through one-time project setup; external inbox delivery, malware scanning, HTTPS operations and a verified coordinated restore drill remain deployment checks. Clinical attachments accept re-encoded JPEG/PNG scans; PDF uploads are rejected. CSV exports have date/row limits. No online payment gateway, GPS tracking, external emergency dispatch or AI capability is claimed.
