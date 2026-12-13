# Environment inspection

Observed 6 November 2026. Commands were read-only; no installations, service changes, credential reads, authenticated database operations, or account creation were performed.

| Item | Observation | Meaning for Phase 2 |
| --- | --- | --- |
| Workspace | Empty, including hidden entries, before this documentation was written | No existing application to preserve or migrate |
| Ancestor instructions | No `AGENTS.md` found from the drive root through the workspace | No additional repository rules discovered |
| Java runtime/compiler | Oracle JDK 21.0.10; `java` and `javac` report 21.0.10 | Correct Java major; verify current security patch before deployment |
| Maven | 3.10.0 reported; uses Java 21.0.10 | A startup `Access is denied` message appeared despite version output; diagnose before treating builds as verified; provide Maven Wrapper |
| Node.js | 24.11.0 | Suitable candidate runtime; use `.nvmrc`/`engines` and test actual locked packages |
| npm | 11.6.1 | Reachable via `npm.cmd`; commit package lock in Phase 2 |
| Git | 2.53.0.windows.1 | CLI installed; workspace was not a repository |
| MySQL client | 8.4.13 | Client matches required MySQL 8.4 line; this is not a server-version query |
| MySQL service | `MYSQL84` running | Authentication, database grants, server version, and application connectivity not verified |
| Mongo shell | mongosh 2.14.1 | Shell installed; reported path is unusual, under an Apache/Maven directory; use verified executable in setup |
| MongoDB service | `MongoDB` running | Application authentication and server connectivity not verified |
| Mongo server files | `C:\Program Files\MongoDB\Server\8.2\bin\mongod.exe` found | Installation directory suggests 8.2; actual running server version remains unverified |
| Docker | Not found on PATH or at the standard inspected Docker executable path | Docker installation/availability remains a Phase 2 prerequisite for Compose and Testcontainers |
| Python | 3.12.6 | Not needed for Stage 1 runtime; useful tooling only |
| VS Code / ripgrep | Commands discovered | Developer tools available |
| Listener inventory | `Get-NetTCPConnection` did not produce usable listener results and returned a failing status | Do not infer ports are open or free; recheck in setup |

Inspected commands: `Get-ChildItem -Force`, ancestor `Test-Path`/`Get-Content`, `Get-Command`, tool `--version`/`-version`, `Get-Service`, targeted installation-directory inspection, and listener inventory. No secrets were requested or printed.

The frontend runtime requirement is checked against [Vite's official guide](https://vite.dev/guide/), which requires Node 20.19+ or 22.12+ for its current line. Exact Vite/plugin/React dependencies are selected together and locked during setup. No package installation or compatibility smoke test has occurred.

Independent authenticated MySQL and MongoDB health checks are a Phase 2 acceptance gate. A running Windows service alone is not evidence that the future application can connect. Use new dedicated application databases and least-privilege accounts; do not modify unrelated local databases.
