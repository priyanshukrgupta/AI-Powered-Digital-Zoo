# Cross-database consistency and reliable delivery

MySQL and MongoDB do not share a transaction. The design uses a small MySQL transactional outbox and one scheduled backend worker, not a distributed transaction coordinator or another service.

## Animal creation with optional educational content

```mermaid
sequenceDiagram
  participant UI as React
  participant API as Animal service
  participant SQL as MySQL
  participant W as Outbox worker
  participant M as MongoDB
  UI->>API: Create animal + optional validated education
  API->>SQL: BEGIN; animal + audit + sync state + outbox
  SQL-->>API: COMMIT
  API-->>UI: 201; animal committed, content PENDING, job ID
  W->>SQL: Claim eligible job with expiring lease
  SQL-->>W: Revisioned command
  W->>M: Atomic revision-guarded document operation
  alt Mongo operation succeeded or already applied
    M-->>W: Applied revision
    W->>SQL: Mark job completed; advance applied revision
  else Mongo unavailable or rejects document
    W->>SQL: Record sanitized failure + retry/dead status
  end
  UI->>API: Read job/document status
  API-->>UI: SYNCED / PENDING / RETRYING / FAILED
```

An animal created without educational content has `contentStatus=NOT_PROVIDED`, not a fake success document. An educational update to an existing animal returns **202 Accepted** with job location, requested revision, and current applied revision. Animal creation returns **201 Created** because SQL identity exists, but includes explicit PENDING content status; it never claims both databases succeeded. If the SQL transaction rolls back, no job exists and Mongo is never called.

Example response fragment (illustrative contract, not fabricated runtime output):

```json
{
  "animalId": "c75df95b-df89-4458-8b7a-1a7d0d949de1",
  "animalStatus": "COMMITTED",
  "educationalContent": {
    "status": "PENDING",
    "requestedRevision": 1,
    "appliedRevision": 0,
    "jobId": "ecf06c7b-d902-4414-9840-73a03e2b9b4f"
  }
}
```

## Acceptance transaction

Validate DTO/schema, permissions and live SQL animal identity. Under an animal/sync-state lock, compare `If-Match`/expected revision, allocate the next monotonic revision for the document stream, and insert one outbox command with an operation idempotency key and request fingerprint. Persist sync state and audit in the same MySQL transaction. Identical retried requests return the existing job; reuse of a key for a different body is rejected. A second editor with a stale revision gets 409/412.

Content JSON in an outbox command is a temporary delivery buffer, not a second user-editable document store. Mongo owns applied educational text. Do not copy species master fields, stock, credentials, tickets, or SOS state into it. Clear completed content payloads after a short configurable retention (proposed seven days); retain non-content delivery metadata longer for audit. Failed jobs retain the required protected payload until an administrator retries or explicitly abandons/replaces it.

No raw reset token is stored in SQL/outbox. For mail jobs, encrypt the one-use action-link payload with an application key or use a protected short-lived spool; the SQL action-token row holds only its digest. Delete encrypted delivery material after send/expiry. Logs and job-status endpoints never reveal payloads, mail links, or credentials.

## Worker, retries, and idempotency

1. In a short MySQL transaction, claim due jobs using a locking read/`SKIP LOCKED`; set PROCESSING, lease owner and lease expiry. Do not hold a SQL transaction open during Mongo or SMTP calls. Only process the earliest unresolved revision in a document stream.
2. Mongo `_id` is stable. Atomically apply a command only when its incoming `sourceRevision` exceeds the document's current revision. A replay at the same revision is already applied; an older command is superseded, never permitted to overwrite newer content/lifecycle. Resolve creation races via unique `_id` and a bounded reread/retry. A revision mismatch must not silently replace another author's document.
3. After success, another short SQL transaction marks the job completed and advances `applied_revision` monotonically. If Mongo succeeded but SQL acknowledgment failed, the lease expires and a replay observes the applied revision. Thus delivery is at least once with idempotent effects.
4. Retry transient connection/timeouts with exponential backoff and jitter (proposed 5 seconds to 15 minutes). Configure a bounded retry count (proposed 10) and DEAD state; validation/authorization errors fail immediately for correction. Record sanitized error codes/summaries and attempts. Expose oldest queued age and dead-job count to operators.
5. Reclaim expired leases after crashes. A late worker must use lease-owner/version compare-and-set before changing job state. Mongo revision guards prevent a stale worker overwriting a newer document. A job cannot advance later revisions while its earlier unresolved revision is still failed.
6. `POST /admin/document-sync-jobs/{id}/retry` checks ADMIN/`document.sync.retry`, preserves revision/event key, and audits the retry. A permanently invalid payload is superseded only through an explicitly audited replacement operation that unblocks the stream; never allow arbitrary job-body editing. Owners can view sanitized status of their authorized animal/content job; visitors cannot enumerate operational failures.

The worker uses separate event-type handlers for educational/media writes, notification publication, and mail. WebSocket and SMTP do not have a cross-system exactly-once guarantee. Client notification IDs deduplicate repeated messages; emailed link reuse is harmless because the action token is one-use. If SQL cannot record a delivery result, duplicate email is possible and documented.

## Archive and media policies

Animal deletion means archival. Under MySQL locks close current placement and active animal assignments, set lifecycle/archived_at, add audit, and queue document archive commands using the same revision stream. Existing health, feeding, ticket-independent references remain. Mongo retains educational content with lifecycle ARCHIVED for authorized historical viewing, with a revision tombstone preventing late pre-archive commands from republishing it. An animal with no Mongo document may receive a minimal archive tombstone without educational text; validators distinguish this from published content.

Public document and media requests first check the SQL animal/media link and active/public eligibility, so stale Mongo data cannot expose an archived animal while a worker is offline. Unarchive is an explicit audited SQL action and a newer lifecycle command; it is not inferred from a Mongo document. SQL animal identities are not physically purged in Stage 1. Media removal follows an analogous SQL-first visibility change and optional Mongo-metadata archive. File cleanup occurs after references are closed and a grace period, never as a required step inside a placement transaction.

## Read semantics and outages

| Situation | Observable behavior |
| --- | --- |
| SQL active animal, applied educational document | 200 with document revision/ETag and available languages |
| SQL animal missing/archived on public route | 404, even if a Mongo document remains |
| Education never supplied | 404 CONTENT_NOT_PROVIDED with UI explaining no published education |
| First educational write pending | 202 with sync status; no fabricated description |
| Newer educational write pending | 200 with last applied document plus explicit pending revision; editing UI waits or shows conflict state |
| Mongo down | 503 EDUCATIONAL_CONTENT_UNAVAILABLE; SQL animal/booking/care modules continue where otherwise healthy |
| Permanent document failure | Sanitized FAILED status visible to authorized editors, retry/correction available; no claim of complete sync |
| SQL down | Transactional API 503; do not write independently to Mongo or browser storage |
| Worker down | SQL transactions remain valid, visible pending status; alerts on queue age, recovery when worker resumes |

No periodic two-way synchronization is needed. A bounded administrator reconciliation command can check requested/applied revisions and detect orphan documents; it reports findings and schedules controlled repair, rather than inventing SQL animals or silently deleting Mongo content. Content directly edited through MongoDB Compass is outside the supported authoring path; migration/admin accounts should not be used by the application UI.

## Required failure tests

Test Mongo outage after SQL commit, SQL rollback before enqueue, worker crash after claim, Mongo success before SQL acknowledgment failure, expired lease recovery, repeated job execution, duplicate creation, stale revision replay, concurrent content editors, archive while content is pending, inaccessible archived content, retry authorization, permanent invalid document handling, and recovery after restoring matching backups. These tests remain to be implemented and run in the relevant phases.
