# First-Admin pre-prompt check — 8 November 2026

`INITIALIZE_FIRST_ADMIN.bat` still calls `scripts/Initialize-FirstAdmin.ps1`. After existing native database readiness, the helper invokes the packaged `FirstAdminCheck` entry point through Boot's existing PropertiesLauncher. It uses the same backend working directory, `dev,bootstrap-admin` profiles and Spring datasource resolution as the actual bootstrap, including environment overrides. The check imports only datasource auto-configuration: no component scan, Flyway, JPA, Mongo client, application workers or web server. JVM heap/metaspace are bounded to 128 MB each.

The query uses the same Admin-membership predicate as the unchanged backend bootstrap guard. It runs on a read-only connection/transaction with a five-second statement timeout and rolls back afterward. It does not filter by account status. Only fixed outcome markers/codes reach PowerShell; driver errors, connection configuration, credentials and account details are not printed.

| Result | Launcher behavior |
| --- | --- |
| Any Admin exists | Exact already-configured/Add Admin guidance; exit 10, no prompts and no bootstrap |
| No Admin exists | Continue to existing email/name/masked-password prompts and guarded bootstrap, with backend stopped |
| Failed connection/query or unrecognized result | Clear database-check error; exit 1, no prompts and no bootstrap |

The BAT distinguishes already-configured from newly completed setup. An already-running backend does not prevent the read-only existing-Admin check. The backend administration lock and duplicate check remain unchanged, covering races after a successful early check. START/STOP, Add Admin and Forgot Password code are unchanged.

## Verification

Executed sequentially with native Windows installations and existing dependencies:

- Backend packaging: **12 unit/API tests passed**, zero failures/errors/skips. The new configuration test proves datasource overrides resolve and no initializer/mail/admin/Flyway/JPA/Mongo beans load in the check context.
- `FirstAdminCheckIT`: **6 targeted integration tests passed**. Session-local temporary tables shadow identity tables only inside `digital_zoo_test`. Fixtures cover active/inactive/pending Admin, no Admin, broken query and closed connection; read-only state and retained fixture rows are checked. No permanent table, account, role membership or credentials change.
- `First-Admin-Preflight.Tests.ps1 -NativeJdbc`: **17 checks passed** through the actual copied BAT/helper and real packaged checker using temporary tables in the existing test database. All three required branches pass. Readiness ordering, matched profiles/working directory, no-prompt exits, masked entry and messages are checked. Account creation is a stub, even in the no-Admin case.
- Default preflight harness: **22 checks passed**, including unrecognized successful-looking results failing closed. Launcher plumbing: **10 checks passed** in paths containing spaces. All three changed PowerShell files parse.
- **11 out-of-scope source fingerprints match**, including START/STOP, native lifecycle/Gmail helpers, user administration/initializer/controller, authentication and frontend account/sign-in pages.

The existing native servers were resumed with `-ExistingOnly` and shut down through the existing authenticated native helper afterward. No setup or preflight targeted the development identity database; native readiness performs only its existing version/authentication checks. No real invitation, email or account creation occurred. Earlier full backend/frontend gates were not repeated because this change is limited to first-Admin startup.

Evidence: ignored `.runtime/dependencies/first-admin-preflight-build.log`, `first-admin-preflight-integration.log`, generated JUnit XML, and source fingerprints in `first-admin-preflight-unchanged.json`. All required checks pass; project servers are stopped.
