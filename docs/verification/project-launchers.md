# One-click native project launchers

Verified on Windows, 7 November 2026. Stage 1 business code and dependencies were unchanged.

Root entry points: **START_PROJECT.bat** and **STOP_PROJECT.bat**. Both resolve their own directory, handle the existing path containing spaces and retain the status window for success/errors. `--no-pause` is available for command-line testing; START also accepts a second `--no-browser` argument for repeated automated checks. Double-clicking needs no arguments.

`scripts/Project-Lifecycle.ps1` serializes operations with a checkout-specific Windows mutex. It verifies exact Java jar/Vite entry paths, executable identity, creation time and full command line. The Oracle Java shim plus its child JVM count as one server tree. Project log windows are independently recorded with their script path, role and run ID. State under ignored `.runtime/project-launcher` contains process identities, not environment/key files.

Backend startup uses the existing `Invoke-Backend.ps1 -Task Run`, with its 384 MB heap. Frontend startup uses `npm.cmd run dev` with `NODE_OPTIONS=--max-old-space-size=768`. They run sequentially in separate visible PowerShell console windows. Missing built artifacts/packages cause a clear error rather than an installation/build. Existing matching servers are reused. Browser opening follows readiness: backend combined database health, application identity, frontend HTML/proxy and verified port owners.

`Start-NativeRuntime.ps1 -ExistingOnly` requires completed provisioning, existing secrets/configs/data and free or correctly owned ports. It resumes the existing servers and authenticates the existing accounts without rewriting configs, environment files or keys. STOP closes verified project server/log processes before calling the unchanged authenticated `Stop-NativeRuntime.ps1`; no process-name-wide or process-tree kill is used.

## Executed checks

| Check | Observed result |
| --- | --- |
| Focused ownership/readiness contracts | **19 passed**, including another checkout, IDE Java, opaque/relative identities, eval text, stale PID, changed command, window role/run identity and Java shim grouping. |
| START with existing running servers | Reused the verified Phase 10 backend/frontend; authenticated both databases and passed readiness. |
| Foreign port owner | A temporary unrelated listener on 5173 caused startup to fail before starting databases; the listener remained reachable. |
| Concurrent operation | A held checkout mutex caused another START to fail clearly without starting anything. |
| Cold START | Resumed native MySQL/MongoDB, created two tracked live log consoles with native window handles, reached backend/frontend proxy readiness and opened the actual application in default Chrome. |
| Repeated START | Exact same backend/frontend PID set and two log windows; no duplicate servers/windows. |
| STOP | Project servers, both tracked log windows and all captured child processes exited. Owned databases shut down cleanly. |
| Repeated STOP | Succeeded again; ports 5173, 8180, 3307 and 27018 were closed. |
| Other working directory | Root STOP batch succeeded when invoked from the frontend folder; its absolute project path contains spaces. |
| Configuration preservation | All **8 before/after SHA-256 hashes** matched: root/generated native environment, native credentials, database configs, auth/ticket keys and frontend lockfile. |
| Unrelated processes | All **5 unrelated Java/database process identities** remained unchanged, including existing service processes. |

Tests use the existing installation, without resetting/deleting data, reinstalling dependencies, creating keys or running initialization. The focused safety tests can be repeated with:

All fourteen PowerShell files also passed syntax validation; current delivery-document links validated.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/Project-Lifecycle.Tests.ps1
```

Final test state: **project stopped**, freeing its runtime memory. Double-click START_PROJECT.bat to use it; double-click STOP_PROJECT.bat when finished. Stage 2 remains unimplemented.
