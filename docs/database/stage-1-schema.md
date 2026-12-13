# Implemented Stage 1 schema

This is the implementation record, distinct from the approved Phase 1 proposal. Immutable Flyway V001–V013 are authoritative for exact columns, keys, checks and indexes. Hibernate validates the SQL mapping. App accounts have data privileges, while separate migration accounts manage schema. Existing technical metadata and Mongo V001 were preserved.

The post-completion SMTP extension adds [V012 invitation delivery metadata](../../backend/src/main/resources/db/migration/V012__invitation_delivery_tracking.sql): nullable outbox/action-token FK with uniqueness, delivery channel/acceptance timestamp, retry lease and activation timestamp/latest-action index. No new table or database is created. Historical data remains intact and untracked outcomes are not guessed. New mail references its existing hashed one-use action token; only the encrypted mail payload contains the activation URL.

## Actual SQL table groups

### V001 — foundation metadata

[Migration source](../../backend/src/main/resources/db/migration/V001__foundation_metadata.sql).

`platform_metadata`.

### V002 — identity and access

[Migration source](../../backend/src/main/resources/db/migration/V002__identity_and_access.sql).

`users`, `roles`, `permissions`, `user_roles`, `role_permissions`, `user_permissions`, `visitor_profiles`, `staff_profiles`, `refresh_token_families`, `refresh_tokens`, `account_action_tokens`, `activity_logs`, `auth_mail_outbox`.

### V003 — zoo catalog and assignments

[Migration source](../../backend/src/main/resources/db/migration/V003__zoo_catalog_and_assignments.sql).

`species`, `zoo_map_locations`, `enclosures`, `enclosure_species_rules`, `animals`, `animal_enclosure_history`, `staff_assignments`.

### V004 — documents uploads and workforce

[Migration source](../../backend/src/main/resources/db/migration/V004__documents_uploads_and_workforce.sql).

`document_sync_states`, `outbox_events`, `uploaded_files`, `staff_shifts`, `staff_attendance`.

### V005 — document request identity

[Migration source](../../backend/src/main/resources/db/migration/V005__document_request_identity.sql).

This migration extends existing tables rather than creating another table.

### V006 — clinical feeding inventory

[Migration source](../../backend/src/main/resources/db/migration/V006__clinical_feeding_inventory.sql).

`inventory_items`, `inventory_batches`, `inventory_stock_transactions`, `animal_health_records`, `health_record_attachments`, `veterinary_visits`, `animal_treatments`, `treatment_prescriptions`, `treatment_schedules`, `treatment_administrations`, `treatment_administration_stock`, `feeding_schedules`, `feeding_schedule_weekdays`, `feeding_occurrences`, `feeding_logs`, `operational_alerts`.

### V007 — admission and events

[Migration source](../../backend/src/main/resources/db/migration/V007__admission_and_events.sql).

`ticket_categories`, `zoo_visit_days`, `ticket_bookings`, `booking_tickets`, `ticket_verifications`, `booking_payments`, `zoo_events`, `event_registrations`.

### V008 — map paths and notifications

[Migration source](../../backend/src/main/resources/db/migration/V008__map_paths_and_notifications.sql).

`zoo_map_paths`, `notifications`, `notification_recipients`, `notification_deliveries`, `notification_history`.

### V009 — sos and feedback

[Migration source](../../backend/src/main/resources/db/migration/V009__sos_and_feedback.sql).

`sos_requests`, `sos_assignments`, `sos_response_records`, `visitor_feedback`.

### V010 — maintenance certifications and corrections

[Migration source](../../backend/src/main/resources/db/migration/V010__maintenance_certifications_and_corrections.sql).

`staff_certifications`, `enclosure_maintenance`.

### V011 — controlled document replacement

[Migration source](../../backend/src/main/resources/db/migration/V011__controlled_document_replacement.sql).

This migration extends existing tables rather than creating another table.

### V012 — invitation delivery tracking

Adds delivery, lease and activation metadata to existing identity/mail tables. Historical account records remain intact.

### V013 — visitor discovery and adoptions

[Migration source](../../backend/src/main/resources/db/migration/V013__visitor_discovery_and_adoptions.sql).

`animal_videos`, `animal_favourites`, `animal_profile_visits`, `animal_adoptions`, `adoption_payments`. Animals gain nullable public `origin_country` and an allowlisted bundled-photo pointer. The existing `is_demo` flags label explicitly imported reference records. The new `adoption.manage` permission is granted to the Admin role.

Video file metadata and adoption/engagement truth belong to MySQL. Educational/media documents continue through the existing SQL outbox into MongoDB. Favourites belong to their visitor. Visits are unique per visitor, animal and date. Adoption requests and immutable cash entries have scoped operation keys and request hashes. Row locks and versions guard transitions, concurrent requests and refund bounds. Adopter name/email snapshots remain owner/Admin scoped. Certificates require recorded approval. No account or demonstration animal is created by the migration itself.

There are **66 application tables** defined by these migrations, plus Flyway's technical history. A shared inventory catalog/batch/journal models food, medicines and supplies. Image/file metadata is centralized in uploaded_files, and bounded video metadata uses animal_videos. Clinical associations use health_record_attachments. Feeding occurrences distinguish scheduled work from completed feeding_logs. Staff/resource assignments, shifts and attendance are separate. Booking and adoption payment ledgers record actual collections/refunds. Notification recipients/delivery attempts/history remain SQL-owned.

## Core implemented relationships

Actor/audit references and many detail fields are omitted for readability; the SQL source defines all constraints.

```mermaid
erDiagram
  users ||--o{ user_roles : receives
  roles ||--o{ user_roles : grants
  users ||--o| staff_profiles : employee
  users ||--o| visitor_profiles : visitor
  species ||--o{ animals : classifies
  zoo_map_locations ||--o| enclosures : locates
  enclosures ||--o{ animal_enclosure_history : placement
  animals ||--o{ animal_enclosure_history : history
  staff_profiles ||--o{ staff_assignments : responsibility
  animals ||--o{ animal_health_records : clinical
  animal_health_records ||--o{ animal_treatments : treatment
  animal_treatments ||--o{ treatment_prescriptions : prescribes
  treatment_prescriptions ||--o{ treatment_schedules : doses
  inventory_items ||--o{ inventory_batches : batches
  inventory_batches ||--o{ inventory_stock_transactions : journal
  feeding_schedules ||--o{ feeding_occurrences : generates
  feeding_occurrences ||--o| feeding_logs : completes
  users ||--o{ ticket_bookings : reserves
  zoo_visit_days ||--o{ ticket_bookings : capacity
  ticket_bookings ||--o{ booking_tickets : persons
  ticket_bookings ||--o{ booking_payments : cash_ledger
  booking_tickets ||--o{ ticket_verifications : attempts
  zoo_events ||--o{ event_registrations : registration
  notifications ||--o{ notification_recipients : visibility
  users ||--o{ sos_requests : submits
  sos_requests ||--o{ sos_assignments : responders
  sos_requests ||--o{ sos_response_records : history
  users ||--o{ visitor_feedback : original_feedback
```

Unique open placement/assignment keys prevent overlapping active records; service transactions lock capacity and counters where an FK/CHECK alone cannot enforce the business rule. Financial/stock/SOS history is retained. Idempotency request fingerprints and optimistic versions supplement row locks.

## MongoDB and cross-database references

The four approved domain collections remain animal_educational_content, animal_media_metadata, zoo_knowledge_documents and zoo_knowledge_chunks. The first two hold human-authored descriptions/translations and content metadata referencing valid SQL animal/file identifiers. The two knowledge collections retain Phase 2 validators for future Stage 2 use; no RAG, embeddings, models or AI data pipeline is implemented. See [collection design](mongodb-design.md), [actual migration operations](mongodb-phase2.md) and [versioned definitions](../../database/mongodb/migrations/V001__content_collections.json).

MySQL document_sync_states and outbox_events own requested/applied revisions, leases, failures, retries and audited supersession. Mongo writes are monotonic/idempotent per stream. SQL existence/lifecycle gates prevent publication for an unknown or archived animal. Mongo cannot enforce a foreign key to MySQL: the service validates that reference and SQL decides public eligibility on reads. No cross-database atomic commit is claimed.

Final integration tests verify V001–V011 checksum validation, SQL app privilege restrictions, authenticated Mongo connectivity, immutable V001 checksum, strict/error collection validation and rejected malformed writes/validator changes. The four collections and their indexes were reused, not recreated. Startup also applied the additive business SQL migrations to the existing development schema.
