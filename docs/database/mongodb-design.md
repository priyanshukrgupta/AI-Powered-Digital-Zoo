# MongoDB collection design

Status: proposed; no collections, indexes, documents, or validation rules have been created. Examples are fictional design examples, not existing zoo records. Use database `digital_zoo_content` with an application account limited to its required collection operations and a separate migration account.

## Common contract

Use stable string `_id` values, BSON UTC Date timestamps, `schemaVersion` integer, `sourceRevision` BSON long where SQL-outbox-managed, and bounded document sizes (application limits substantially below MongoDB's document maximum). References to SQL UUIDs are lowercase canonical strings, never animal codes or independent Mongo animal identities. `createdAt`, `updatedAt`, `isDemo`, and provenance fields distinguish fixtures and sources. Reject unknown top-level fields with `$jsonSchema.additionalProperties: false`, including explicitly allowed framework mapping fields if used. Configure Spring Data mapping to suppress `_class` or consistently include it in validators; do not let class-name metadata bypass validation.

For the first two collections, only backend outbox handlers write documents after MySQL validation; a SQL sync state records requested/applied revision. Knowledge collections contain authored/curated source content, not live operational authority. Knowledge document initialization is a versioned curated seed/import process in Stage 1; a general RAG authoring/ingestion workflow is Stage 2.

## animal_educational_content

One document per SQL animal. `_id` **equals** `animalId` **equals** `animals.id`. An archived tombstone may omit languages/sections; a published document must include an English translation. These documents never contain independently editable species_id, health_status, enclosure_id, ticket, inventory, or user fields.

```json
{
  "_id": "c75df95b-df89-4458-8b7a-1a7d0d949de1",
  "animalId": "c75df95b-df89-4458-8b7a-1a7d0d949de1",
  "schemaVersion": 1,
  "sourceRevision": {"$numberLong": "1"},
  "lifecycle": "PUBLISHED",
  "isDemo": true,
  "languages": {
    "en": {"title": "Lion", "description": "Demonstration educational content about a lion. Lions live in social groups called prides.", "funFacts": ["Lions are social cats."]},
    "hi": {"title": "शेर", "description": "यह शेर के बारे में प्रदर्शन के लिए शैक्षिक सामग्री है। शेर समूह में रहते हैं।", "funFacts": []},
    "kn": {"title": "ಸಿಂಹ", "description": "ಇದು ಸಿಂಹದ ಕುರಿತು ಪ್ರಾತ್ಯಕ್ಷಿಕೆಗಾಗಿ ನೀಡಿರುವ ಶೈಕ್ಷಣಿಕ ಮಾಹಿತಿ. ಸಿಂಹಗಳು ಗುಂಪಿನಲ್ಲಿ ವಾಸಿಸುತ್ತವೆ.", "funFacts": []}
  },
  "educationalSections": [
    {"key": "habitat", "translations": {"en": {"heading": "Habitat", "body": "Demonstration habitat information."}}}
  ],
  "sourceNotes": "Fictional demonstration record; educational text requires curator review before real publication.",
  "createdAt": {"$date": "2026-11-06T10:00:00Z"},
  "updatedAt": {"$date": "2026-11-06T10:00:00Z"}
}
```

Validation specification:

| Field | BSON contract |
| --- | --- |
| `_id`, `animalId` | Required UUID strings; validator `$expr` enforces equality |
| `schemaVersion` | Required int, enum [1] |
| `sourceRevision` | Required long, minimum 1; monotonic updates enforced by worker |
| `lifecycle` | Required string, enum PUBLISHED/ARCHIVED |
| `isDemo` | Required bool |
| `languages` | Object with supported language-code keys (initially en/hi/kn); required with en for PUBLISHED |
| Translation | Object; required nonblank title <= 160 chars, description <= 20000, funFacts array <= 30 strings <= 1000 each; no arbitrary identity fields |
| `educationalSections` | Optional array <= 30; unique validated key in application; translations of heading <= 160/body <= 10000 |
| `sourceNotes` | Optional string <= 2000 |
| `createdAt`, `updatedAt` | Required BSON dates |

Apply a base `$jsonSchema`, combined with `$expr: {$eq: ["$_id", "$animalId"]}` and a publication rule requiring valid English content unless lifecycle is ARCHIVED. Use `validationLevel: "strict"`, `validationAction: "error"`. Mongo validates type/shape; the backend validates actual SQL existence, permissions, language availability, and content length before enqueue. [MongoDB's schema validation documentation](https://www.mongodb.com/docs/manual/core/schema-validation/) explains rejection behavior.

Indexes: inherent unique `_id`; `(lifecycle, updatedAt)` for editorial/reconciliation lists. Do not create a redundant animalId index when all reads use `_id`; `_id == animalId` is already enforced. Public reads first validate SQL identity, then load by `_id`. Available-language metadata comes from the document, and a missing requested translation falls back explicitly to English.

## animal_media_metadata

Optional flexible descriptions for an existing SQL `animal_media` link; storage path, MIME, byte count, uploader, privacy, and binary content stay outside this document.

```json
{
  "_id": "aab9f306-1913-4dc5-b6bb-878ad38ae2b1",
  "animalId": "c75df95b-df89-4458-8b7a-1a7d0d949de1",
  "schemaVersion": 1,
  "sourceRevision": {"$numberLong": "2"},
  "lifecycle": "PUBLISHED",
  "isDemo": true,
  "captions": {"en": "Demonstration lion photograph", "hi": "शेर का प्रदर्शन चित्र", "kn": "ಸಿಂಹದ ಪ್ರಾತ್ಯಕ್ಷಿಕೆ ಚಿತ್ರ"},
  "altText": {"en": "A lion resting in its enclosure"},
  "credits": {"creator": "Demonstration author", "license": "Replace with verified license before publication"},
  "focalPoint": {"x": 0.5, "y": 0.4},
  "createdAt": {"$date": "2026-11-06T10:00:00Z"},
  "updatedAt": {"$date": "2026-11-06T10:00:00Z"}
}
```

`_id` is the SQL animal_media UUID. Required common fields: `_id`, `animalId`, schemaVersion=1, sourceRevision long >=1, lifecycle, isDemo, dates. Optional captions <=1000 chars/language, altText <=500, credits bounded strings, focalPoint numeric x/y in [0,1]; reject additional top-level fields. An archived tombstone can omit descriptive fields. Index `(animalId, lifecycle)`; unique `_id` prevents duplicate metadata per link. Validate both SQL link existence and link.animal_id equality before enqueue and on public access.

The media stream is serialized per animal, with each media command naming its media UUID and a revision from `document_sync_states` for that animal/kind. A parent archive fans out guarded archive operations to its media documents. Partial fan-out failure retries the command; already applied documents are safe to revisit. Mark the SQL job complete only after every applicable document succeeds. No multi-document atomicity is claimed.

## zoo_knowledge_documents

Authored source documents for future RAG, not copies of private operational tables. Stage 1 may seed approved public zoo guidance and educational material; no conversational assistant is exposed.

```json
{
  "_id": "eb01d45d-a4b8-441f-8799-19c850600f56",
  "schemaVersion": 1,
  "documentRevision": 1,
  "status": "PUBLISHED",
  "language": "en",
  "title": "Demonstration visitor accessibility guidance",
  "documentType": "VISITOR_GUIDE",
  "sections": [{"key": "assistance", "heading": "Visitor assistance", "body": "Demonstration guidance. Use the information counter for assistance."}],
  "tags": ["accessibility", "visitor-information"],
  "source": {"kind": "CURATED", "reference": "demo-guide-v1", "checksum": "sha256:placeholder-replaced-during-import"},
  "visibility": "PUBLIC",
  "isDemo": true,
  "createdAt": {"$date": "2026-11-06T10:00:00Z"},
  "updatedAt": {"$date": "2026-11-06T10:00:00Z"}
}
```

Required: UUID `_id`, schemaVersion int=1, documentRevision int>=1, status DRAFT/PUBLISHED/ARCHIVED, language en/hi/kn, title <=200, documentType POLICY/VISITOR_GUIDE/EDUCATION/FAQ, sections <=100, source, visibility PUBLIC/INTERNAL, isDemo bool, dates. Source requires kind CURATED/FILE/URL, reference <=1000 and an actual checksum calculated on import (the illustrative placeholder is not seed data). Section objects require key/heading/body and bounded string lengths; tags array <=30 strings. Published documents require nonempty sections and reviewed provenance. Internal content must never enter a public RAG index in Stage 2.

Indexes: `(status, visibility, language, updatedAt)`; `(source.reference, language, documentRevision)` unique for versioned import idempotency while allowing translated documents. One `_id` identifies the current document revision; source reference is stable. Updating a document uses optimistic revision comparison. In Stage 1, curated initialization owns this workflow; no unsupported admin editor is claimed. Content revisions invalidate older chunks rather than serving mismatched revisions.

## zoo_knowledge_chunks

Create the collection and validation/index contract in Stage 1, but leave it **empty** until a real, tested ingestion process exists. A chunk is source text with provenance; it is not an embedding. No vector/prediction/confidence fields are allowed.

Illustrative shape only (not a proposed populated fixture):

```json
{
  "_id": "<deterministic SHA-256 hex of documentId/revision/language/ordinal/content checksum>",
  "documentId": "eb01d45d-a4b8-441f-8799-19c850600f56",
  "schemaVersion": 1,
  "documentRevision": 1,
  "language": "en",
  "ordinal": 0,
  "text": "<actual source text produced by the future ingestion process>",
  "sectionKeys": ["assistance"],
  "checksum": "<actual source-text SHA-256 hex>",
  "createdAt": {"$date": "2026-11-06T10:00:00Z"}
}
```

Validator requires 64-hex `_id`/checksum, UUID documentId, schemaVersion=1, positive documentRevision, supported language, nonnegative ordinal, nonempty text <=16000 chars, sectionKeys array <=30 strings, and BSON createdAt. Examples with angle-bracket placeholders intentionally do not satisfy the future validator. Unique index `(documentId, documentRevision, language, ordinal)` and index `(documentId, documentRevision)` support replacement/retrieval. There is no native Mongo foreign key: the future ingestion service must check parent document, exact revision/language, visibility, and checksum. Deleting/archiving parents must remove or exclude obsolete chunks through an idempotent ingestion lifecycle.

## Initialization and lifecycle

Phase 2 will create versioned idempotent collection validators and named indexes; Phase 4 adds education/media fixtures referencing actual seeded SQL UUIDs. Never generate unrelated Mongo UUIDs for existing animals. Fail a migration on incompatible existing documents and report them; do not silently drop/recreate collections. Changes to validator/schemaVersion are reviewed migrations with a compatibility rollout.

Use short server-selection/connect timeouts and explicit transient errors. No TTL index is applied to educational or knowledge content; archival/retention is deliberate. Avoid transactions across collections when single-document versioned writes and repeatable bulk operations suffice. Maximum payload sizes protect outbox and Mongo performance. Mongo aggregation may summarize curated language/content coverage for editors; operational population, stock, booking, feedback, and SOS analytics remain MySQL queries.
