# Project-local Gmail startup verification

Verified on 8 November 2026 with native Windows PowerShell 5.1. This change is limited to project startup/setup and operator guidance. Spring Mail, TLS/timeouts, encrypted SQL mail outbox, reset/invitation workflows, Java 21, Spring Boot 3.5.16 and JUnit 5 are unchanged. No Admin Manager or first-admin code was changed. Stage 2 remains unauthorized.

## Startup and storage

`scripts/Setup-ProjectGmail.ps1` prompts for the sender and a masked SecureString App Password, accepts Google's display spaces, and writes `.runtime/gmail/settings.json`. Keyless Windows `ConvertFrom-SecureString` uses DPAPI **CurrentUser** protection. The saved App Password is encrypted; the sender is configuration data protected by the private file/directory ACL. The existing `.runtime/` Git ignore rule covers the file. Setup replaces settings only after validation, encryption and a successful private temporary write. It sends no email and never edits Windows User/Machine variables or `.env`.

`Project-Lifecycle.ps1` preflights saved settings before resuming databases or starting windows. `Invoke-Backend.ps1 -Task Run` uses a `ProcessStartInfo` environment block for the Java child only. Credentials are never added to the launcher environment, arguments, Maven/build/test tasks or frontend/database child environments. The backend retains its live log window, existing absolute jar identity, 384 MB heap, 192 MB metaspace cap and `--debug=false`. The launcher's unchanged process ownership checks continue to recognize that identity. START/STOP batch files are unchanged.

No saved settings means the existing inherited environment and dev `auto`/local-file fallback are preserved. A present but malformed, unsupported, unreadable or undecryptable file stops startup with a fixed message naming `Setup-ProjectGmail.ps1`; it does not print file contents, sender, ciphertext or cryptographic diagnostics. Rerunning setup repairs/replaces saved settings. Stop/start is required for a running backend to pick up changes; repeated START still reuses it.

## Focused checks

Executed sequentially:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/Project-Gmail.Tests.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/Project-Lifecycle.Tests.ps1
```

| Check | Result |
| --- | --- |
| Gmail setup/startup suite | **30 checks pass**, dummy settings only |
| DPAPI | Saved ciphertext independently decrypted using explicit `DataProtectionScope.CurrentUser`; normalized dummy password matches |
| Masked setup | Actual setup script invoked with a simulated `Read-Host`; App Password prompt requires `-AsSecureString`; unreadable prior settings replaced |
| Credential replacement | Rerunning setup replaces saved sender/password; rejected sender input leaves saved settings intact |
| Missing setup | No Gmail overrides introduced; existing mail environment retained |
| Invalid saved settings | Malformed JSON, unsupported schema, invalid ciphertext and modified DPAPI ciphertext produce safe rerun guidance |
| Actual backend-window integration | Copied launcher `BackendWindow` calls the actual copied `Invoke-Backend.ps1 -Task Run`; a tiny native console probe replaces `java.exe` and verifies child settings/arguments |
| Isolation | Probe confirms launcher mail environment unchanged; complete Process/User/Machine environment fingerprints unchanged after checks |
| Output and arguments | No dummy sender/password values in launcher/setup output; no credentials in backend arguments |
| Exit reporting | Backend-window success recorded as zero; unreadable saved settings record failure and do not run the child |
| Launcher ownership/readiness suite | Existing **19 contracts pass**, including exact jar/window identity, foreign process refusal and duplicate detection |
| Syntax | Five changed/new PowerShell files parse in Windows PowerShell 5.1 |
| Real configuration | `.runtime/gmail/settings.json` was not created in the actual project; disposable fixture directories were removed |

DPAPI requires a loaded Windows user profile. The sandbox profile could not perform DPAPI encryption, so the dummy Gmail suite ran with approved access to the normal Windows user profile. It did not change credentials or environment settings outside its disposable fixture.

No real Gmail authentication, SMTP connection or email delivery was attempted. No application backend, frontend or database server was started/stopped; no database or completed Stage 1 tests/setup were repeated. The earlier SMTP transport/invitation evidence remains in [SMTP verification](smtp-invitations.md). The operator must run [one-time setup and the Forgot Password test](../../README.md#one-time-project-setup-and-daily-startup) with their App Password locally.
