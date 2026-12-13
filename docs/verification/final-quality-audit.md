# Final end-to-end quality audit

Audit started 9 November 2026 and resumed 11 November 2026. Status is **in progress from the saved profile-fix checkpoint**. The earlier browser interruption and completed regression evidence are retained below.

## Continuation checkpoint — 11 November 2026

The 9 November continuation completed the approved isolated recovery drill. All 67 SQL tables and five MongoDB collections matched the source, with encrypted archive and matching-private-file checks. See [recovery evidence](isolated-recovery-drill.md). This completed drill remains accepted evidence.

The subsequent browser session verified Visitor sign-in, loaded dashboard data and role privacy, logout and registration in the built-in test browser. The new fictional account is `qa-visitor-1794245574440@example.test`. Its profile was edited during the loading race described below. No existing development account was used for these mutations.

A profile-loading race was the last active correction. The saved code disables profile editing until initial data is available and preserves dirty fields during refresh. On 11 November, the focused test's refresh assertion was corrected to await the asynchronous query/render result. **Both focused profile tests pass.** Native Chrome then signed in the fictional QA Visitor and saved the name `High QA Visitor Reviewed`, retaining the fictional phone and Hindi preference. The page displayed `Profile updated.` and the updated account name. Reload triggered the browser tool's URL-confidence stop. Reload persistence and the remaining role/module journeys remain unverified.

Current browser discovery reports that built-in local browser control is disabled in Work settings. Native Chrome controls are being used for the remaining approved browser work. Remaining work covers the profile recheck, Staff journeys, unvisited frontend modules, diagnostics and the structured security review. The earlier 16 unit/API, 80 integration and 63 frontend passing gates remain historical evidence. Affected checks will run after any further verified fixes.

The QA session used the existing isolated `digital_zoo_test` and `digital_zoo_content_test` databases, a visible TEST banner and private local email delivery. The 11 November Chrome session used an isolated Incognito window. Existing development accounts and protected configuration have a read-only preservation baseline. Native Windows servers and bounded JVM/Node settings were reused.

### Startup recovery after the browser interruption

On 11 November the user reported normal startup failing on port 8180. The remaining QA JVM was identified through its original execution session and parent chain. Its relative JAR argument did not satisfy the normal launcher's absolute-path ownership check. Stopped only that QA execution session, confirmed the project ports closed, and changed the ignored QA helper to pass the absolute JAR path. The normal launcher ownership guard remains intact.

Actual BAT verification also reproduced a second failure. CMD inherited the editor's PowerShell 7 security module path, and Windows PowerShell 5.1 failed to autoload `ConvertTo-SecureString` with `CouldNotAutoloadMatchingModule`. A credential-safe diagnostic confirmed the saved Gmail file could be read with the correct native module. The shared Gmail helper now imports the security module explicitly from its running shell's `$PSHOME`. No saved credential or environment file was rewritten.

All **31 focused Gmail/startup checks passed** through CMD, with dummy credentials and no SMTP calls. The actual STOP BAT cleanly shut down the verified application processes and owned databases. Fresh START BAT passed readiness, and repeated START BAT retained the same process IDs. Backend health is UP and the frontend proxy reports the normal LOCAL environment. Browser auto-open was suppressed during these command-line checks. The earlier development identity/all-14-file preservation check passed before the source fix. All 13 other protected-file states match afterward. The QA helper parses. The project was left **Running in the normal development environment**, with visible backend/frontend log windows. Full browser QA and security sign-off remain pending.

## Coverage ledger

| Area | Browser status | Notes |
| --- | --- | --- |
| Public home | Passed initial load | Three reference photos and discovery links render in Chrome |
| Authentication and account recovery | Partial | Fictional Admin sign-in passed. Other roles, logout and recovery await browser access |
| Admin accounts and staff invitations | Pending | Private local delivery only |
| Species, animals, media and education | Partial | Species creation, required selector validation, search and edit form checked in Chrome. An update was submitted. Reload verification was interrupted |
| Enclosures, placements and map | Pending | Include coordinate/drag/route checks |
| Staff, assignments, shifts and certifications | Pending | Include assigned-resource restrictions |
| Clinical, medication and feeding | Pending | Fictional animal care only |
| Inventory, batches and journal | Pending | Additive test stock entries only |
| Tickets, cash, refunds and gate | Pending | Fictional test transactions |
| Events and registrations | Pending | Test records only |
| Notifications and announcements | Pending | Local test delivery |
| SOS and feedback | Pending | Clearly fictional test requests |
| Visitor discovery and adoptions | Pending | Include ownership and certificate behavior |
| Dashboards, audit, reports and delivery | Partial | Admin dashboard metrics, audit section and sidebar render. Other role dashboards, exports and charts' interactions remain pending |
| Responsive and browser diagnostics | Partial | Home observed in an ordinary Chrome window. Admin/Species viewed maximized. Compact/mobile, console and network-panel checks remain pending |

## Findings and fixes

### Map-position save included a response-only ID

Investigated the user's 11 November Map landmarks screenshot. `MapPositionEditor` submitted its complete landmark draft to PUT, including `id`. The backend's Save request accepts the landmark's editable fields plus `version`, with identity supplied in the URL. Its configured rejection of unknown JSON properties rejected the request before any coordinate update. The previous frontend mock accepted the extra field, concealing the contract mismatch.

Changed only the position editor's request construction to send the nine accepted fields. Updated its existing regression to assert that contract. It failed before the fix with an unexpected `id` and passed afterward. All three focused editor tests pass, including rejected-save draft retention and Visitor restrictions. Added a focused backend integration contract that reproduces the response-shaped request's HTTP 400 and confirms the record is unchanged, then saves accepted decimal coordinates and reads them back. It also checks preserved metadata, version increment, HTTP 409 for stale updates and HTTP 403 for a Visitor. Both tests in `MapPathsIT` pass with zero failures/errors/skips using the existing isolated databases.

TypeScript compilation and production build pass. The two existing Zod annotation warnings remain. Private logs are `map-save-backend.log` and `map-save-build.log` under `.runtime/dependencies`. The dedicated map-save preservation check confirms development identity tables and all 14 protected-file states match before/after. No production backend implementation, schema, credentials or launcher changed. Browser inventory reports local browser control disabled, and native inventory has no Chrome window. Actual browser re-verification of this fix remains pending. The native databases started for these checks were stopped cleanly, restoring the initial Stopped project state.

### Required field markers broke onto a separate line

Reproduced in the Chrome Species creation form. The common form renderer placed the required asterisk as a separate child of a column-flex label. This inserted another row above every required input and stretched already long forms. Wrapped the label text and marker in one inline span. Reopened the saved audit species in Chrome and verified that code/name/classification markers stay alongside their labels. The edit form retained saved fields. Added a focused regression for inline marker structure, accessible input naming and native required validation.

## Browser interruption

The computer-use tool returned the following reason during Ctrl+R on the Species page.

> Computer Use has been stopped for this turn because it could not determine the current browser URL on Windows with enough confidence to enforce policy.

This ended the permitted browser session. No alternate automation interface was used afterward. Remaining browser workflows are blocked in this audit. API/component regression results will be recorded separately. The browser console and network panel had not yet been inspected. Backend log inspection through the executed workflow found no application ERROR/exception lines.

The species edit persisted independently. A read-only query confirmed `QA-1109-DEER` has the reviewed common name and version 1 in `digital_zoo_test`. This supports persistence of the browser-submitted update. It is separate from the interrupted browser reload check. The fictional species remains in the test schema as audit evidence.

## Implemented route inventory and browser coverage

Source inventory contains 64 route entries, including the fallback. The following ledger groups all entries. Pending browser checks are blocked by the tool interruption. Earlier component/API tests are distinct evidence.

| Routes | Browser coverage in this audit |
| --- | --- |
| `/` | Public home, discovery links and three photos rendered |
| `/login` | Admin form entry, masked fixture password, submit and redirect passed |
| `/admin` | Actual metrics, audit section and workspace navigation rendered |
| `/workspace/species` | Create, required Diet validation, search, edit, corrected layout and submitted update checked. Reload interrupted |
| `/system` | Blocked |
| `/register`, `/forgot-password`, `/reset-password`, `/activate-staff`, `/profile` | Blocked |
| `/admin/accounts`, `/staff`, `/visitor` | Blocked |
| `/animals`, `/animals/:id`, `/workspace/animals`, `/workspace/animals/:id` | Blocked |
| `/workspace/enclosures`, `/workspace/landmarks`, `/workspace/map-paths`, `/map` | Blocked |
| `/workspace/staff`, `/workspace/certifications`, `/workspace/maintenance` | Blocked |
| `/workspace/health`, `/workspace/health/:id`, `/workspace/visits` | Blocked |
| `/workspace/treatments`, `/workspace/treatments/:id`, `/workspace/medication`, `/workspace/feeding` | Blocked |
| `/workspace/inventory`, `/workspace/stock`, `/workspace/stock/:id` | Blocked |
| `/tickets`, `/bookings`, `/bookings/:id`, `/workspace/gate` | Blocked |
| `/workspace/ticket-categories`, `/workspace/visit-days` | Blocked |
| `/events`, `/events/:id`, `/my-events`, `/workspace/events`, `/workspace/events/:id` | Blocked |
| `/notifications`, `/announcements`, `/workspace/announcements` | Blocked |
| `/sos`, `/sos/:id`, `/feedback` | Blocked |
| `/explore/rankings`, `/explore/birthdays`, `/explore/qr`, `/explore/origins`, `/explore/videos` | Blocked |
| `/visitor/favourites`, `/visitor/adoptions`, `/visitor/adoptions/:id/certificate`, `/admin/adoptions` | Blocked |
| `/reports`, `/audit`, `/workspace/delivery` | Blocked |
| `*` fallback | Blocked |

## Improvement priorities for approval

### High

- Finish the blocked Admin/Staff/Visitor browser ledger, console/network review and compact-width checks before presentation sign-off. Then preserve repeatable end-to-end journeys with isolated accounts and media so regressions are caught at the visible workflow level.
- Perform a coordinated MySQL/MongoDB/upload backup-and-restore drill in a separately approved destination. Recovery confidence requires checking the restored relationships and files. The current preservation instruction excludes destructive restore testing against existing databases.
- Schedule a dedicated security acceptance review of authentication, invitations, role/resource access and upload handling against an explicit verification checklist. OWASP ASVS provides a maintained framework for defining that scope. [OWASP ASVS](https://asvs.owasp.org/).

### Medium

- Audit keyboard focus, narrow-width reflow, field errors, labels and contrast across all workspaces. This improves accessibility and makes forms more reliable during demonstrations. [WCAG 2.2](https://www.w3.org/TR/WCAG22/).
- Publish matching photos and playable clips for the demonstration animals, then verify codecs, loading and empty states in Chrome. The supplied reference has no video clips.
- Review saved demo map coordinates, walkway lengths, origin countries, conservation classifications and exact birthday data. This makes the visitor experience reflect reviewed zoo records.

### Low

- Consider a concise visitor onboarding panel and clearer grouped workspace navigation after the remaining usability review. These can reduce first-time navigation effort.
- Consider consistent export filenames and presentation-oriented report presets after real report interactions are verified. These can simplify a college demonstration.

These are proposals. The implementation in this audit is limited to the reproduced form-layout correction and its regression test.

## Final automated verification

| Gate | Result | Evidence |
| --- | --- | --- |
| Backend unit/API and packaging | 16 passed | `qa-final-backend.log`, Surefire XML |
| MySQL/MongoDB integration | 80 passed, zero failures/errors/skips | Same log, Failsafe XML, completed 22:15 IST |
| SQL migration validation | 13 migrations validate, V013 current in isolated schema | Backend startup and foundation integration checks |
| Mongo migrations/validators | Passed foundation integration contracts | Full backend gate |
| Generated API inventory | 148 paths, 190 operations | Reference integration contract |
| Frontend typecheck | Passed | `qa-final-typecheck.log` |
| Frontend tests | 63 passed across 16 files | `qa-final-frontend.log` |
| Production build | Passed | `qa-final-build.log` |
| Current-data/configuration preservation | Passed | 11 development identity/access/audit tables and 14 protected-file states match the baseline |

Private evidence lives under `.runtime/dependencies`. JUnit XML lives under `backend/target/surefire-reports` and `backend/target/failsafe-reports`.

The backend gate covers authentication/session replay, first-/multi-/last-Admin protections, role/resource restrictions, local and loopback-SMTP invitations, animal/species/enclosure placement, document recovery, clinical/medication/feeding/stock transactions, expiry, bookings/cash/refunds/gate/events, map paths, notification ownership and STOMP restrictions, SOS transitions/feedback, dashboard/report/workforce behavior, and the reference discovery/adoption/video contracts. These are real-database API/service integration results. Staff/Visitor frontend acceptance remains blocked in this audit.

## Data, runtime and performance disposition

The browser and integration work used only the existing dedicated test schemas. The new fictional audit species is retained there. Existing development identity tables, credentials, signing keys, environment files, saved Gmail settings and START/STOP helpers passed preservation checks. No production invitation was sent. The browser audit used local-file mail mode. Integration SMTP tests used their existing loopback fixture.

Backend and frontend audit servers were stopped before sequential verification. Tests retain the established 256 MB Maven, 512 MB test JVM and 768 MB Node limits. No production performance benchmark was completed. The visible form correction reduces the extra vertical row previously created by each required marker. Dependency/version/configuration changes were outside this fix.

Final state is **Stopped**. The existing authenticated native helper shut down owned MySQL and MongoDB cleanly after verification. Their data directories and protected credentials remain preserved. The source change is confined to common form label markup, with one new frontend regression. Native launchers, account-management implementation, technology versions and Stage 2 scope are preserved.

## Overall assessment

The automated backend/frontend regressions, typecheck and production build are green. The observed form-layout defect is corrected and visually rechecked. Two existing Zod comment-annotation warnings remain in the passing build. Full end-to-end presentation sign-off is **pending**. Only the public home, Admin login/dashboard and Species create/search/edit workflow received browser interaction in this audit. The unvisited routes, Staff/Visitor journeys, responsive checks and browser diagnostics remain explicitly blocked. A new permitted computer-use turn/session is needed to continue from the saved coverage ledger. No claim of exhaustive bug detection or complete browser acceptance is made.
