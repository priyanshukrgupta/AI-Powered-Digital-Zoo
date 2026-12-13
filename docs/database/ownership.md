# Database ownership and allocation

| Information / operation | Authoritative storage | Relationships and rationale |
| --- | --- | --- |
| Users, credentials, roles, grants, profiles, refresh/reset state | MySQL | Relational authorization and revocation; never copied into Mongo |
| Staff designation, shifts, attendance, certifications, assignments | MySQL | FK integrity and audited personnel operations |
| Species / animal identity, codes, operational description, health summary | MySQL | Animal UUID is stable across APIs and document references |
| Enclosures, allowed species, current placements, movements, maintenance/incidents | MySQL | Capacity and historical integrity; occupancy derived from open placements |
| Health records, diagnoses, visits, weight, vaccinations, treatments/prescriptions | MySQL | Clinical history and restricted permissions; current weight derived from records |
| Feeding plans, scheduled occurrences, missed/completed logs | MySQL | Reliable occurrence uniqueness and staff accountability |
| Medication master, batches, suppliers, stock balance and journal | MySQL | Single transactional stock truth with nonnegative invariant |
| Ticket prices, visit capacity, bookings, individual tickets, entry verification | MySQL | Money/capacity consistency, ownership, replay prevention |
| Actual manual payment/refund records | MySQL | Honest payment/revenue states; no provider success is simulated |
| Events, registration counts and attendees | MySQL | Capacity locking and visitor ownership |
| Map landmarks / enclosure coordinates | MySQL | Authoritative selected locations; SVG geometry is a frontend asset |
| Announcements, alerts, recipients, read state | MySQL | Durable history, audience restrictions, REST reconnection |
| SOS state, assignments, response notes | MySQL | One state machine and accountable response history |
| Original visitor feedback, ratings, admin response | MySQL | Ownership, reporting, and future consent-controlled AI boundary |
| Audit entries | MySQL | Append-only operational trace, no credential/token contents |
| Document revision metadata and outbox/retries | MySQL | Commit coordination with authoritative animal changes; payload is a delivery buffer |
| Flexible animal education / English, Hindi, Kannada sections | MongoDB `animal_educational_content` | One document per MySQL animal UUID; no editable operational animal fields |
| Optional media captions, translations, credits, focal point | MongoDB `animal_media_metadata` | References SQL animal_media UUID and animal UUID; actual file metadata stays SQL |
| Authored zoo policies, visitor guidance, educational knowledge | MongoDB `zoo_knowledge_documents` | Flexible sections, language/source/version; separate from live operational data |
| Future source text chunks and provenance | MongoDB `zoo_knowledge_chunks` | Versioned references to knowledge documents; initially empty, no fabricated embeddings |
| File storage keys, sizes, checksums, privacy and attachments | MySQL `stored_files` and typed link tables | Relational access control and orphan management |
| Image/PDF binaries | Filesystem storage adapter | Outside web root, persistent volume; not large database binaries |
| Charts and dashboard metrics | Derived MySQL queries | No hardcoded totals or duplicate independently editable reporting store |
| AI inference, vectors, model results | Stage 2 only | Not implemented, populated, or labeled as working in Stage 1 |

An animal media link belongs to SQL; optional flexible metadata belongs to Mongo. Operational description explains care context; public educational sections belong to Mongo. This distinction prevents gradual duplication of an animal master.

Cross-database foreign keys are application-enforced, not database constraints. The backend validates active SQL identity and permissions before accepting educational/media writes or public reads. Only backend/migration accounts can write Mongo. The outbox handles requested changes and archives; no periodic full two-way animal synchronization exists.

`visitor_interaction_documents` is omitted because Stage 1 defines no feature needing it. Notifications do not need a Mongo copy. AI analysis collections are deferred until actual models and retention requirements exist. No database connection string, credential, Mongo collection access, or SQL query is shipped to the browser.
