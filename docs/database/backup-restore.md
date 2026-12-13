# Native Windows backup and restore runbook

Status at Stage 1 review, 7 November 2026: this coordinated procedure is documented but **no backup/restore drill has been executed**. It is a deployment limitation, not a verified recovery guarantee. Use native Windows tools only; Docker is prohibited. Existing data must never be overwritten to test recovery.

Current source set: MySQL `digital_zoo` on `127.0.0.1:3307`, MongoDB `digital_zoo_content` on `127.0.0.1:27018`, private `.runtime/uploads`, protected `.env`, authentication/mail keys and separate ticket key under `.runtime/auth`. Dedicated test schemas are not development backups. SQL migrations V001–V011 and Mongo V001 metadata belong in the matching set.

## What must be recoverable

Back up MySQL operational data including Flyway history, grants/roles, signed-ticket key identifiers, sync states and unfinished outbox work; Mongo collections plus validators/indexes and curated-import versions; attached media/private documents; application version/configuration; and necessary signing/encryption keys through a separate protected secret backup. A database-only restore cannot regenerate missing private files, verify old QR tickets without their signing keys, or decrypt an outstanding action-mail payload without its key.

Keep credentials and key material out of repository archives and public backup storage. Use separate backup accounts with least-privilege read/backup permissions, encrypted archives, access controls, checksums, and off-machine copies. Proposed development cadence is daily with seven daily and four weekly copies; a real deployment must explicitly set retention, privacy requirements, and recovery objectives. No point-in-time recovery capability is claimed until binlog/oplog procedures are actually implemented and tested.

## Coordinated Stage 1 backup

1. Announce a maintenance window and stop acceptance of mutations, including new STOMP-triggered actions (mutations are REST). Pause scheduled feeding generation and other writers. Never continue to accept SOS requests while pretending they are persisted during maintenance; display clear service-unavailable guidance.
2. Let active MySQL transactions finish. Drain document jobs if possible, then stop workers. If Mongo is unavailable, record pending/dead job counts and preserve their payloads; SQL backup still contains the recoverable intent. Document requested/applied revision high-water marks in a nonsecret manifest.
3. Take a consistent InnoDB logical MySQL dump with schema, data, Flyway history and required database objects, using `mysqldump --single-transaction` and controlled schema state. No concurrent DDL is permitted. Use a protected client option file or password prompt, not a password in the command line. On Windows use the tool's output-file option to avoid shell encoding changes.
4. Dump the Mongo application database with Database Tools `mongodump`, preserving collection metadata/validators/indexes, to a compressed archive. With writers stopped, this standalone-server dump does not depend on replica-set oplog capture. Do not assume a MySQL transaction makes the Mongo dump atomic.
5. Snapshot/copy the storage root after writes are quiescent. Record file count/bytes and checksums/manifest; exclude unneeded transient upload files under the documented staging policy. Back up keys/configuration separately with restricted access.
6. Record application commit/build, DB server/tool versions, migration levels, time window, document revision manifest, checksums and encrypted archive locations. Test archive readability. Resume workers/schedulers and mutation traffic, and check queue/service health. Monitor for new failures.

This maintenance procedure deliberately avoids an unsupported simultaneous hot-snapshot guarantee. A future zero-downtime backup requires a documented, tested consistency/replay design and operational approval.

## Restore drill and recovery

1. Restore first into new isolated MySQL/Mongo databases and a new storage directory. Keep the application, workers, mail delivery, and public traffic stopped. Verify archive checksums and source versions. Never drop/overwrite an existing unrelated database as part of an automatic helper.
2. Restore MySQL schema/data and matching Mongo database metadata/data. Use a compatible application build and migrations; inspect Flyway checksums rather than resetting history. Restore file storage and retrieve required key versions from the protected key backup.
3. Verify FK integrity, unique active placements, stock balance vs journal, booking/day and event/registration counters, ticket states, user/role/grant counts, sync requested/applied revisions, and expected media checksums. Validate Mongo document schemas and stable SQL references.
4. Requeue expired PROCESSING leases using controlled administrative logic. Keep COMPLETED job metadata; do not reset all revision counters or blindly replay every old job. Compare actual Mongo sourceRevision with SQL states; replay retained pending/retry payloads idempotently. A Mongo write applied before SQL acknowledgment can safely be acknowledged after its revision is verified.
5. If Mongo is older than SQL applied revisions and completed payloads were purged, do not mark it synchronized: use the matching Mongo backup, a retained source export, or explicitly report unrecoverable educational edits. A SQL operational row cannot reconstruct arbitrary lost educational text. If Mongo is newer than restored SQL, quarantine/report mismatched streams; do not let stale SQL revisions overwrite them without an audited reconciliation plan. Always restore the matched set where possible.
6. Revoke restored refresh token families and invalidate/expire restored account-action tokens to avoid reviving previously revoked sessions/links. Retain ticket signing verification keys for existing legitimate bookings. Check mail jobs before resuming to avoid resending obsolete reset links.
7. Run integration and smoke checks against restored copies: sign in through fresh sessions, inspect real animal/content references, reconcile counts, generate and scan a dedicated test ticket, reject duplicate scans, create/resolve a test SOS, and inspect notification recovery. Mark test records as drill-only.
8. Only after verification and an explicit operational cutover decision should production traffic target a restored environment. Record actual recovery duration, data loss window, failures and remediation. Until this drill passes, backup/restore is a design rather than a verified capability.

## Windows tool prerequisites and execution boundaries

Native MySQL supplies `mysqldump.exe` and `mysql.exe`. MongoDB Database Tools (`mongodump.exe` and `mongorestore.exe`) were not found on PATH or in the project runtime during final review; the Mongo server alone does not provide them. Obtain compatible tools from the official vendor before scheduling a drill. No tool installation or restore is performed by ordinary application startup.

Use an interactive password prompt or a protected tool option file. Never put real passwords in PowerShell command history, arguments, documentation or the backup manifest. Use `mysqldump`'s `--result-file` rather than piping its output through PowerShell text encoding. Use `--single-transaction` with InnoDB and no DDL during the stopped-writer window. For this standalone Mongo server, dump one database with writers stopped; do not claim oplog point-in-time recovery. Keep the Mongo archive/collection metadata together so indexes and validators are restored too.

An operator must choose new, explicitly named restore databases and storage paths, inspect those targets and arrange matching restricted accounts before invoking `mysql`/`mongorestore`. Do not use `--drop`, reset Flyway history, replace existing native data directories, or let an application point to recovered copies before the integrity/revision checks above pass. Exact restore commands depend on the approved new target names and protected backup account; this runbook intentionally does not embed commands that overwrite the existing schemas.

Record the eventual drill date, command/tool versions, checksums, source/target names, row/document/file reconciliation, elapsed recovery time and failures in a separate verification record. Until then, the application is functionally tested locally and its coordinated restore remains unverified.
