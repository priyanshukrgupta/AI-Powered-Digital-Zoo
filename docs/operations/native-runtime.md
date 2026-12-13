# Isolated Windows native databases

The Phase 2 native helper uses installed MySQL 8.4 and MongoDB 8.2 binaries to start **new workspace-local processes**. It does not change the existing `MYSQL84` or `MongoDB` Windows services, guess their credentials, use their data directories, or alter their accounts.

The native path is useful when Docker is unavailable. It verifies actual MySQL/MongoDB connectivity, but is not evidence that Docker Compose or Testcontainers have run.

## Start

From the project root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1 -WriteEnvironment
```

The default MySQL binaries are `C:\Program Files\MySQL\MySQL Server 8.4\bin`. MongoDB prefers the verified workspace-local `.runtime/tools/mongodb-8.2.12/bin` installation when available, otherwise uses `C:\Program Files\MongoDB\Server\8.2\bin`; mongosh is discovered on PATH. Override `-MySqlBin`, `-MongoBin`, or `-MongoShell` for another compatible installation. These are directory/executable paths, never credentials. The separate `Install-LocalMongo.ps1` helper downloads the pinned patched Mongo binary without changing the existing service installation.

The helper creates protected, ignored `.runtime/native` state and generates cryptographically random 256-bit hexadecimal passwords. On NTFS it grants the current Windows identity, existing owner, workspace owner and SYSTEM so both the sandbox identity and the normal workspace owner retain access. It reads only owner/access information and writes only the DACL, preserving ownership and audit rules without requiring SeSecurityPrivilege. Runtime data, server logs, generated client files and credential state remain inside this project's `.runtime/native` directory. A root `.env` is created only with `-WriteEnvironment` and only if absent; an existing `.env` is preserved. Generated values are also in protected `.runtime/native/.env.native`. Do not print or commit either file.

The `.env` format is unquoted `KEY=value`, compatible with the backend's Java properties import. Scripts parse it as data; they never dot-source or execute shell text from it. Secrets are not passed in command arguments. MySQL clients use short-lived protected option files; Mongo clients use short-lived protected JavaScript files for runtime provisioning and environment variables for collection migrations. Mongosh uses `--norc` to avoid running unrelated user startup code. Its own default profile-log setting is not changed; a restricted host may emit a profile-log warning, which does not by itself establish a database failure. Individual temporary files are removed after use; no recursive delete/reset helper exists.

| Process / account | Scope |
| --- | --- |
| Native MySQL | Loopback `127.0.0.1:3307`, `.runtime/native/mysql-data`; MySQL X protocol disabled |
| Native MongoDB | Loopback `127.0.0.1:27018`, `.runtime/native/mongo-data`; authentication enabled from first startup |
| `digital_zoo_app` SQL | SELECT/INSERT/UPDATE/DELETE on `digital_zoo` only |
| `digital_zoo_migrator` SQL | DDL/data privileges on `digital_zoo` only |
| `digital_zoo_test_app` SQL | SELECT/INSERT/UPDATE/DELETE on isolated `digital_zoo_test` only |
| `digital_zoo_test_migrator` SQL | DDL/data privileges on isolated `digital_zoo_test` only |
| `digital_zoo_app` Mongo | `readWrite` on `digital_zoo_content` |
| `digital_zoo_migrator` Mongo | `dbOwner` on `digital_zoo_content` for validators/indexes |
| `digital_zoo_test_app` Mongo | `readWrite` on `digital_zoo_content_test` |
| `digital_zoo_test_migrator` Mongo | `dbOwner` on `digital_zoo_content_test` |
| Native administration accounts | Protected setup/shutdown credentials; never application identities |

MySQL initialization creates an empty local data directory without TCP listeners. A protected init-file configures root/admin credentials, application/migration/test accounts and databases during a `--skip-networking` startup. A private randomly named Windows shared-memory transport allows an authenticated graceful shutdown before the normal TCP instance starts. This avoids exposing a passwordless TCP server. MySQL configuration and logs are confined to the protected runtime. See [MySQL's init-file documentation](https://dev.mysql.com/doc/refman/8.4/en/server-system-variables.html#sysvar_init_file).

MongoDB starts with authorization enabled and uses its [localhost exception](https://www.mongodb.com/docs/manual/core/localhost-exception/) only to create the initial local administrator. It then authenticates that administrator to provision scoped application/migration accounts. No business data is seeded by this helper.

The isolated Mongo configuration permits only snappy/zstd compression, explicitly excluding zlib. This is a temporary mitigation for CVE-2025-14847 on the preinstalled 8.2.1 executable, not a claim that it is patched. Prefer the verified local patched 8.2.12 binary; do not mark dependency security review complete using mitigation alone. MongoDB's [8.2 release notes](https://www.mongodb.com/docs/manual/release-notes/8.2/) identify the CVE fix beginning with 8.2.3. No configuration of the existing MongoDB Windows service is changed.

## Authenticate and initialize

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Get-NativeRuntimeStatus.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-Mongo.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-Mongo.ps1 -TestDatabase -ProbeValidation
```

Status checks first verify the recorded process IDs, executable paths, configuration references, and process start times. They then authenticate all four accounts independently for each database technology and print only database names and server versions. This check does not imply that Flyway, JPA schema validation, Mongo validators, or business workflows have passed.

`Initialize-Mongo.ps1` loads ignored `.env`, invokes the authoritative `database/mongodb/migrate.js` and `verify.js` scripts, and can run rejection probes only when `-TestDatabase` explicitly selects the isolated test database. The real Mongo definitions and test probe details are documented under [database/mongodb](../../database/mongodb/README.md). Failed clients produce sanitized errors; private local logs can be inspected without sharing credentials.

For a command that must inherit local environment values, use a new PowerShell session and:

```powershell
. ./scripts/Import-ProjectEnvironment.ps1
Import-ProjectEnvironment
# Run the documented Maven/backend command in this same process.
```

Existing process environment variables take precedence unless `-OverwriteExisting` is explicitly selected. Do not print the loaded environment or use a credential-bearing URI as a command argument. `Initialize-Mongo.ps1` temporarily maps test connection variables when requested; no production/default service is selected implicitly.

## Stop and resume

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Stop-NativeRuntime.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Start-NativeRuntime.ps1
```

Stop validates both owned process identities before sending authenticated graceful shutdown commands. It never stops Windows services, kills unrelated processes, or deletes data. Start reuses protected secrets and initialized data; an occupied port owned by an unrelated process is an error, not an instruction to kill that process. A stale/reused PID fails identity checks rather than being terminated.

If initialization is interrupted, the helper preserves state/data and refuses to reset unknown or partially initialized directories. Inspect protected logs and the state file locally. For a recorded still-running initial MySQL shared-memory bootstrap, rerunning Start verifies that exact process, authenticates with the retained root/shared-memory credential, checks the expected account/grant counts, shuts it down gracefully, and then continues normal authenticated startup. It does not rotate/reset passwords or delete initialized data. An unexpected process/state or incomplete provisioning fails safely for inspection.

An early helper version could grant only the sandbox account, then fail when Set-Acl attempted an audit-section write. If the ordinary workspace owner cannot read that runtime, use the owning sandbox/default context and run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Repair-NativeRuntimePermissions.ps1
```

The targeted repair updates only access rules under the validated `.runtime/native` tree and root `.env` if present, grants the workspace/current/original owners and SYSTEM, preserves all data, and starts/stops no database. It does not require changing Windows services or taking ownership. Then rerun Start to recover the recorded bootstrap. A completed normal runtime can always use the standard stop helper. Do not mark setup complete until status, migrations, schema validation and both integration suites actually pass.

Docker-native account/configuration separation is intentional: Compose uses its own volume state. Switching to Compose does not migrate native data automatically, and database integration tests must continue to target only the isolated `*_test` databases.
