# MySQL entity relationships

> Approved design reference. The implemented migrations V001–V011 are authoritative; see the [Stage 1 report](../architecture/stage-1-report.md) for the actual schema groups and implementation refinements. Proposed tables in these diagrams are not automatically claims of implemented features.

These diagrams split the complete domain model into readable groups. Table/column definitions, nullable FKs, generated unique keys, checks, and indexes are in [the schema](mysql-schema.md). Repeated `created_by`/`updated_by` audit-actor references are intentionally omitted. Each non-junction table has UUID `id PK`; junction PKs are described in the schema. Relationships here do not replace FK constraints or aggregate workflow tests.

## Identity and personnel

```mermaid
erDiagram
  users ||--o{ user_roles : has
  roles ||--o{ user_roles : grants_role
  roles ||--o{ role_permissions : includes
  permissions ||--o{ role_permissions : maps
  users ||--o{ user_permissions : receives
  users ||--o{ user_permissions : granted_by
  permissions ||--o{ user_permissions : explicitly_grants
  users ||--o| staff_profiles : staff_identity
  users ||--o| visitor_profiles : visitor_identity
  users ||--o{ refresh_tokens : owns
  refresh_tokens o|--o| refresh_tokens : replacement
  users ||--o{ account_action_tokens : requests
  stored_files o|--o{ staff_profiles : avatar
  staff_profiles ||--o{ staff_shifts : scheduled
  zoo_map_locations o|--o{ staff_shifts : shift_location
  staff_shifts ||--o| staff_attendance : attendance
  users ||--o{ staff_attendance : records
  staff_profiles ||--o{ staff_certifications : holds
  stored_files o|--o{ staff_certifications : evidence
  staff_profiles ||--o{ staff_assignments : assigned
  animals o|--o{ staff_assignments : animal_target
  enclosures o|--o{ staff_assignments : enclosure_target
```

An assignment has exactly one target: an animal or an enclosure. A user-role mapping does not itself create the required profile. Service transactions maintain role/profile eligibility. Accounts with both staff and visitor use cases may have both profiles; they still use distinct permission checks and cannot self-assign elevated roles.

## Animals, enclosures, placement, media

```mermaid
erDiagram
  species ||--o{ animals : classifies
  zoo_map_locations ||--o| enclosures : locates
  enclosures ||--o{ enclosure_species_rules : permits
  species ||--o{ enclosure_species_rules : permitted_species
  animals ||--o{ animal_enclosure_history : placement_history
  enclosures ||--o{ animal_enclosure_history : houses
  users ||--o{ animal_enclosure_history : moved_by
  users ||--o{ stored_files : uploads
  animals ||--o{ animal_media : has
  stored_files ||--o{ animal_media : file
  species ||--o{ species_media : has
  stored_files ||--o{ species_media : file
  enclosures ||--o{ enclosure_media : has
  stored_files ||--o{ enclosure_media : file
  enclosures ||--o{ enclosure_maintenance : requires
  staff_profiles o|--o{ enclosure_maintenance : assigned_to
  enclosures ||--o{ enclosure_incidents : has
  animals o|--o{ enclosure_incidents : involves
  users ||--o{ enclosure_incidents : reported_by
```

The unique generated open-placement key permits at most one current enclosure per animal. Occupancy is a count of those open rows. MySQL cannot enforce enclosure capacity with an FK or row CHECK: services lock enclosures and validate occupancy before any movement or capacity change.

## Animal care and medicine

```mermaid
erDiagram
  animals ||--o{ animal_health_records : observed
  staff_profiles ||--o{ animal_health_records : recorded_by
  animal_health_records ||--o{ health_record_attachments : attaches
  stored_files ||--o{ health_record_attachments : private_file
  animals ||--o{ veterinary_visits : examined
  staff_profiles ||--o{ veterinary_visits : veterinarian
  animal_health_records o|--o{ veterinary_visits : documented_by
  animals ||--o{ animal_treatments : treated
  animal_health_records ||--o{ animal_treatments : supports
  staff_profiles ||--o{ animal_treatments : prescribed_by
  medications ||--o{ medication_batches : stocked_in
  medication_batches ||--o{ medication_stock_transactions : journal
  users ||--o{ medication_stock_transactions : performed_by
  medication_stock_transactions o|--o| medication_stock_transactions : reverses
  animal_treatments ||--o{ treatment_prescriptions : prescribes
  medications ||--o{ treatment_prescriptions : medication
  treatment_prescriptions ||--o{ treatment_schedules : schedules
  staff_profiles ||--o{ treatment_schedules : assigned_to
  treatment_schedules ||--o| treatment_administrations : administered
  staff_profiles ||--o{ treatment_administrations : administered_by
  treatment_administrations ||--|{ treatment_administration_stock : allocates
  medication_stock_transactions ||--o| treatment_administration_stock : debit
  animals ||--o{ feeding_schedules : fed_on
  staff_profiles ||--o{ feeding_schedules : assigned_to
  feeding_schedules ||--o{ feeding_schedule_weekdays : weekly_recurrence
  feeding_schedules ||--o{ feeding_occurrences : generates
  animals ||--o{ feeding_occurrences : scheduled_animal
  staff_profiles ||--o{ feeding_occurrences : scheduled_keeper
  feeding_occurrences ||--o| feeding_logs : completion
  staff_profiles ||--o{ feeding_logs : completed_by
```

Treatment/visit/health-record references must concern the same animal. This is enforced in the service transaction and covered by integration tests; separate FKs alone do not establish it. FEFO allocation and medication-unit checks keep stock journals consistent with an administered prescription.

## Booking, admission, events, feedback

```mermaid
erDiagram
  users ||--o{ ticket_bookings : visitor
  zoo_visit_days ||--o{ ticket_bookings : reserves
  ticket_bookings ||--|{ booking_tickets : individual_entries
  ticket_categories ||--o{ booking_tickets : price_snapshot_source
  booking_tickets ||--o{ ticket_verifications : scan_attempts
  users ||--o{ ticket_verifications : gate_verifier
  ticket_bookings ||--o{ booking_payments : actual_collections_refunds
  users ||--o{ booking_payments : cashier
  booking_payments o|--o{ booking_payments : refunds_collection
  zoo_map_locations ||--o{ zoo_events : hosts
  zoo_events ||--o{ event_registrations : registrations
  users ||--o{ event_registrations : visitor
  users ||--o{ visitor_feedback : submits
  ticket_bookings o|--o{ visitor_feedback : optional_visit_context
  users o|--o{ visitor_feedback : responded_by
```

Every booking contains at least one ticket; a transaction establishes that invariant. Only one accepted verification per ticket is permitted by a generated unique key and atomic state change. Category snapshots preserve historical prices after a category is edited.

## Communication, safety, audit, delivery

```mermaid
erDiagram
  users ||--o{ notifications : publishes
  enclosures o|--o{ notifications : concerns_enclosure
  zoo_events o|--o{ notifications : concerns_event
  notifications ||--o{ notification_recipients : audience_members
  users ||--o{ notification_recipients : receives
  users ||--o{ sos_requests : raises
  zoo_map_locations o|--o{ sos_requests : selected_location
  sos_requests ||--o{ sos_assignments : assignment_history
  staff_profiles ||--o{ sos_assignments : responder
  users ||--o{ sos_assignments : assigned_by
  sos_requests ||--|{ sos_response_records : response_history
  sos_assignments o|--o{ sos_response_records : assignment_context
  users ||--o{ sos_response_records : actor
  users o|--o{ activity_logs : actor
  animals ||--o{ document_sync_states : document_coordination
  outbox_events o|--o{ document_sync_states : latest_job
```

Outbox aggregate references and audit entity references are deliberately polymorphic rather than FKs. `document_sync_states.owner_id` is a real FK to animals. Mongo references are **not** MySQL ER foreign keys and are documented separately.
