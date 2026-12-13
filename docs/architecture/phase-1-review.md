# Phase 1 — architecture for review

Review date: 6 November 2026, Asia/Kolkata. **Approved by the user on 6 November 2026, with Option A (Spring Boot 3.5.16 and JUnit 5). Phase 2 only is authorized.** The system architecture, database ownership, module boundaries, consistency strategy, and seven objectives remain unchanged.

## Proposed design

One React application provides public, visitor, staff, and admin layouts. A single Java 21 Spring Boot deployment contains business modules, REST APIs, authenticated STOMP messaging, and background workers. MySQL is the transactional system of record. MongoDB stores flexible educational and future knowledge documents. Local files hold media binaries behind backend access checks.

The root of this workspace is the project root; a redundant nested `digital-zoo-platform` directory is unnecessary. No existing files or ancestor `AGENTS.md` instructions were found during inspection.

| Requested design | Review artifact | Main decision |
| --- | --- | --- |
| 1. System architecture | [System design](system-design.md) | Modular monolith; explicit JPA and Mongo repository boundaries |
| 2. MySQL schema and ER | [Schema](../database/mysql-schema.md), [ER](../database/mysql-er.md) | Relational constraints plus serialized capacity/stock transactions |
| 3. Mongo collections | [Document design](../database/mongodb-design.md) | Four collections; no authentication, booking, stock, or SOS copies |
| 4. Ownership table | [Allocation](../database/ownership.md) | MySQL operations, Mongo authored documents, filesystem binaries |
| 5. Consistency | [Consistency design](consistency.md) | MySQL outbox, leased retries, monotonic revisions, truthful pending status |
| 6. Folder structure | [Structure](folder-structure.md) | Feature modules; separate persistence packages and test suites |
| 7. API breakdown | [API plan](../api/module-plan.md) | `/api/v1`; permissions and ownership enforced by backend |
| 8. Development plan | [Delivery plan](delivery-plan.md) | Nine sequential phases with explicit verification gates |
| 9. Risks and mitigations | [Risk register](delivery-plan.md#risk-register) | Concurrency, database outage, permissions, dependency support, demo honesty |

## Decisions proposed within the requested architecture

1. Animal IDs and all public resource IDs are application-generated UUIDs. MySQL stores UUIDs as `CHAR(36)` with ASCII binary collation; Mongo references the exact same lowercase string. A human-readable animal code is a separate unique attribute. No secondary editable animal master exists.
2. Animal placement is represented by the open row in `animal_enclosure_history`. Occupancy is derived from open placements; there is no independently editable occupancy counter. Daily admissions and event registrations use locked aggregate counters because those workflows reserve capacity.
3. Archive animals instead of deleting historical records. Public Mongo reads first validate active MySQL identity. Educational writes are durable asynchronous requests with visible sync status.
4. Ticket bookings use pay-at-gate until a real payment provider exists. Confirmation reserves capacity and states `UNPAID`; entry requires actual recorded payment or an explicitly free booking. A restricted cashier action records a real collection; no successful payment is fabricated.
5. The visitor map uses normalized SVG coordinates and selected landmarks. No GPS, sensor telemetry, or indoor navigation is claimed.
6. A single backend instance and an in-process STOMP broker are the first deployment target. Durable REST history supports recovery. Multi-instance broadcasting requires a later approved broker/deployment decision.
7. Development fixtures are opt-in and visibly fictional. Bootstrap administrator credentials are supplied locally through protected configuration or an interactive initialization command, never committed.

## Approved dependency baseline

The user explicitly selected **Option A: Spring Boot 3.5.16 with JUnit 5** to preserve the original brief. Phase 2 resolves **JUnit Jupiter 5.12.2** through the Boot BOM and **springdoc 2.10.0**, with Java 21. The Maven build rejects Jupiter 6 dependencies; no testing-major upgrade is authorized.

**Maintenance/support trade-off:** Spring identifies 3.5.16 as the last OSS release of the 3.5 generation. The project does not receive a commercial support entitlement merely by using that version. Retain this approved baseline, review advisories and compatible dependency patches explicitly, and document unresolved risks before any real deployment. A later major-version/testing-stack change requires user approval. See the [official release/support statement](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/) and the Phase 2 dependency report for actual resolved versions and checks.

Evidence: [Boot 3.5 Java requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [Boot 3.5 managed JUnit](https://docs.spring.io/spring-boot/3.5/appendix/dependency-versions/coordinates.html), [Spring's active Boot lines](https://github.com/spring-projects/spring-boot/wiki/), [Spring 7 test requirements](https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/support-classes.html), [springdoc compatibility matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot).

## Scope preserved

| Original objective | Stage and implementation boundary |
| --- | --- |
| 1. Role-based centralized zoo operations | Stage 1: all operational modules and backend permission enforcement |
| 2. Real-time species identification, multilingual descriptions, voice interaction | Stage 1 supplies human-authored multilingual content; identification and voice interaction remain Stage 2 |
| 3. Online booking and visitor experience | Stage 1: capacity-safe booking, signed QR tickets, events, map, visitor history |
| 4. RAG Zoo Assistant | Stage 2: clean knowledge documents and integration boundary only in Stage 1 |
| 5. Staff-managed real-time notifications and emergency alerts | Stage 1: persistent notifications, recipient authorization, authenticated STOMP |
| 6. AI sentiment analysis of feedback | Stage 2: original feedback remains in MySQL; no simulated sentiment |
| 7. Visitor SOS assistance | Stage 1: submission, assignment, controlled response workflow, tracking |

## Review gate

The pasted brief explicitly says: “Present these designs for review before implementing the full application” and “After the architecture is approved, proceed phase by phase.” The user has now approved the design and Option A, and authorized **Phase 2 only**. Authentication/business modules and Stage 2 AI are not authorized by this phase. Operational defaults such as opening hours, daily capacity, ticket prices, and cancellation cutoff remain configurable future module work, with labeled development values rather than claims about a real zoo.
