# Phase 2 MongoDB foundation

The four approved content collections are defined in the authoritative machine-readable migration [V001__content_collections.json](../../database/mongodb/migrations/V001__content_collections.json). The backend must load or verify this same JSON rather than maintaining divergent Java validators. The migration creates schemas and indexes only; it does not insert animals, educational text, knowledge documents, chunks, predictions, or embeddings.

## Collection contracts

| Collection | Stable identity and boundary | Explicit indexes beyond `_id_` |
| --- | --- | --- |
| `animal_educational_content` | UUID `_id` equals `animalId`; the future backend validates this UUID against MySQL; PUBLISHED requires English; ARCHIVED permits a minimal tombstone | lifecycle/updatedAt |
| `animal_media_metadata` | UUID `_id` references SQL animal_media; animalId references its owning SQL animal; only flexible captions/credits/focal points | animalId/lifecycle |
| `zoo_knowledge_documents` | Curated source UUID, supported language, revision, visibility and actual SHA-256 provenance | status/visibility/language/updatedAt; unique source.reference/language/documentRevision |
| `zoo_knowledge_chunks` | Deterministic 64-hex source chunk key and exact parent document revision; remains empty before a real ingestion workflow | unique documentId/documentRevision/language/ordinal; documentId/documentRevision |

All four collections use `validationLevel: strict`, `validationAction: error`, bounded nested shapes, and unknown-field rejection. BSON types are intentional: schemaVersion/documentRevision/ordinal are int32; sourceRevision is int64; timestamps are BSON dates. In mongosh use `NumberInt(1)`, `NumberLong(1)`, and `new Date()`; in Java use Integer, Long, and the configured date mapping. JSON-looking dates or raw ordinary JSON numbers do not automatically satisfy BSON contracts. Source document checksums use `sha256:` plus 64 lowercase hexadecimal characters; chunk checksums use 64 lowercase hex characters without a prefix.

The document validator cannot contact MySQL, enforce cross-document foreign keys, ensure monotonic updates, verify actual provenance, or establish veterinary/visitor authority. Those remain backend service responsibilities in later phases. MongoDB is not an editable second animal master. No operational transactions, credentials, inventory, booking, notification, feedback, or SOS copies are introduced.

## Initialization and verification

From the repository root, load dedicated migration credentials into the process environment using the protected local setup mechanism. Required variables are `MONGODB_MIGRATION_URI` and `MONGODB_DATABASE`. Do not put a credential-bearing URI in a shell command argument, paste it into logs, or commit it. The migration account needs schema-management privileges for the dedicated content database; the regular backend account does not need elevated migration credentials.

```powershell
mongosh --nodb --norc --quiet --file database/mongodb/migrate.js
```

`--nodb` avoids an implicit connection to the default local database. The script reads the secret URI inside the process and explicitly selects MONGODB_DATABASE. It refuses reserved `admin`, `local`, `config`, and generic `test` database names. It does not touch other databases, drop collections/indexes, or delete documents. The default migration directory is `database/mongodb/migrations`; `MONGODB_MIGRATIONS_DIR` may supply an absolute directory when running outside the project root.

Run the same initialization again to verify idempotence. Read-only verification uses the normal `MONGODB_URI` where set, otherwise the migration URI:

```powershell
mongosh --nodb --norc --quiet --file database/mongodb/verify.js
```

It checks applied history/checksums, strict validators, six named index definitions including compound key order/uniqueness, and current document counts. The four default `_id_` indexes are additional inherent indexes. Do not interpret nonzero counts from an existing content database as fictional data inserted by this migration.

### Technical migration records

`_platform_migrations` is a justified technical collection, separate from the four business-content collections. An applied row is:

```text
_id: "V001"
version: 1
description: "Initialize content collections"
checksum: SHA-256 of the exact raw UTF-8 migration file bytes, lowercase hex
appliedAt: BSON Date
```

A coordination row `_id: "__lock__"` contains a random owner and expiring lease. Release updates the lease; it does not delete history or content. Backend history queries should select the V001 record or exclude `__lock__`. No passwords/URIs are stored in these records. A five-minute lease is renewed between collection operations; only one shell migrator should run during a deployment maintenance step.

Applied migration files are immutable. Migration JSON is UTF-8 with LF line endings; Git attributes must retain LF on Windows so raw-byte checksums are portable. A changed checksum fails instead of silently replacing the recorded definition. Unknown validators, unexpected/changed indexes, invalid existing documents, and noncontiguous/missing history fail with a sanitized code and require inspection. Reruns never repair unexpected drift automatically. Missing indexes during an interrupted, unapplied initial migration may be created if the existing validator exactly matches the reviewed definition. A future reviewed migration can update a previously managed validator only after verifying previous definitions and checking existing documents against the new rule; index removals/replacements require a separately reviewed migration strategy rather than silent dropping.

## Negative validation probes

After applying the migration to a dedicated, authenticated test database named `digital_zoo_<purpose>_test`, set MONGODB_DATABASE and MONGODB_URI for that isolated database and run:

```powershell
mongosh --nodb --norc --quiet --file database/mongodb/probe-rejections.js
```

Seven malformed writes must fail with MongoDB validation code 121: mismatched education identity, missing English publication text, fake AI fields, wrong BSON revision type, duplicated SQL file metadata, placeholder knowledge checksum, and fabricated chunk embeddings. No valid fixture is inserted or removed. The script refuses production-style names. An unexpectedly accepted document is an explicit failure and must be inspected in that isolated test database. Positive valid-document, duplicate unique-index, and application-account connectivity cases are covered by backend/native integration checks rather than claimed by this negative-only probe.

## Verification status

Static CommonJS syntax checks passed for the shared runner and all three entry scripts. Each entry point uses an async main function and a handled final promise, with sanitized diagnostics and exit code 1 on failure. Actual `mongosh --file` loading with credentials deliberately absent verified parsing and the expected nonzero exit without connecting to a database. The JSON was parsed by Node and by the installed mongosh 2.14.1: one migration, four collections, six explicit indexes. The V001 checksum is `9bb108654262b79ca2bfd9e389bd664aae3d1fc25eadec0220c74cfdfb295812`. Live authenticated migration/idempotence/schema/index and rejection results are recorded centrally in the Phase 2 verification report; these offline checks do not prove database connectivity.

The sandboxed shell printed a permission warning about its default user-profile log directory while returning exit code 0. No user profile settings were changed. If log placement needs configuration, use the documented [mongosh logLocation setting](https://www.mongodb.com/docs/mongodb-shell/logs/location/) as part of an explicitly chosen local environment configuration.
