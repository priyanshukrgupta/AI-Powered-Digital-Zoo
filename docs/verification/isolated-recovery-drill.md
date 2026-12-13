# Isolated native recovery drill

Executed 9 November 2026 after explicit approval of the high-priority QA work. **The logical backup/restore comparison passed.** Application writers were stopped during the snapshot. Existing project databases, accounts, credentials and configuration were preserved.

## Actual source and targets

| Item | Source | New isolated destination |
| --- | --- | --- |
| MySQL | `digital_zoo` on owned native port 3307 | `digital_zoo_restore_qa_20261109_225424_4cc2e4d2` |
| MongoDB | `digital_zoo_content` on owned native port 27018 | `digital_zoo_content_restore_qa_20261109_225424_4cc2e4d2` |
| Private files | Existing environment, auth/mail key and ticket key files | New private recovery folder |
| Uploaded files | `.runtime/uploads` | Source contained zero uploaded files |

The script checked both destination names were absent before restoring. MySQL imported into a newly created schema. MongoDB used explicit source/destination namespace mapping. Application, workers and email delivery were disconnected from the restored copies. Existing app/migration accounts received no new permissions. The restored databases are retained for inspection.

## Tools and protection

MySQL's existing native `mysqldump` 8.4.13 and `mysql` utilities performed a single-transaction dump and restore. The dump excluded database-switch and table-drop statements. The import streamed the dump bytes directly to the client.

MongoDB Database Tools 100.20.1 were obtained from the official vendor as a portable Windows ZIP under `.runtime/tools`. SHA-256 matched the official release metadata. System PATH, server versions and installed services were preserved. Dump/restore ran with one collection at a time and bounded Go memory. MongoDB documents, collection options and index definitions were included. [Vendor download](https://www.mongodb.com/try/download/database-tools), [dump documentation](https://www.mongodb.com/docs/database-tools/mongodump/), [restore documentation](https://www.mongodb.com/docs/database-tools/mongorestore/).

Tool passwords used temporary private option/configuration files. Retained SQL, BSON and matching-private-file archives are Windows DPAPI CurrentUser encrypted, with restricted Windows ACLs. Encrypted archives were decrypted locally for the actual restore and round-trip hash checks. Generated plaintext temporary files were removed afterward. Recovery from these encrypted files requires the same Windows user's DPAPI context.

## Verified results

- **67 SQL tables**, including Flyway history, matched their source row content and table definitions by SHA-256 fingerprint.
- **Five MongoDB collections** matched document counts/content, collection options/validators and index definitions.
- Before/after source fingerprints matched for both databases.
- Three matching configuration/key files were archived, decrypted, extracted into a separate folder and SHA-256 compared.
- The source had **zero uploaded files**. Non-empty uploaded-media recovery was not exercised by this source set.
- The existing development identity/access/audit tables and 14 protected-file states also passed the separate preservation check.

The first two read-only dump attempts stopped before creating restore databases because the common MySQL client option file contained `connect-timeout`, which `mysqldump` rejects. The drill now creates a separate temporary dump-compatible option file. Existing native helpers/configuration were preserved. The corrected complete drill passed.

Private evidence is retained under `.runtime/restore-drills/20261109_225424_4cc2e4d2/manifest.json`, with encrypted archives beside it. The guarded execution script and log are under `.runtime/dependencies`. Existing source data was not reset, truncated or replaced.

## Scope of the result

This verifies restoration of the captured logical databases, metadata and matching private files on the existing native server versions. It does not establish off-machine recovery, point-in-time recovery, a public cutover, or application-level sign-off against a restored environment. Those operations were outside the isolated comparison. The new copies remain disconnected from the running QA application.
