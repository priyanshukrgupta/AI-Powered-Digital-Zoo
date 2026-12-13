# Repository and module structure

> This is the approved Phase 1 proposal. The actual implemented structure and current acceptance record are in the [Stage 1 report](stage-1-report.md).

The following is the proposed implementation structure. Only `README.md` and Phase 1 documentation exist now; folders below are not claims of implemented modules.

```text
AI-powered Digital Zoo/
├── frontend/
│   ├── src/
│   │   ├── app/                    # providers, router, query client
│   │   ├── assets/                 # licensed images, SVG map geometry
│   │   ├── components/
│   │   │   ├── ui/                 # shadcn components / Radix primitives
│   │   │   └── shared/             # tables, forms, states, charts
│   │   ├── layouts/                # public, visitor, staff, admin
│   │   ├── pages/                  # public home, about, access errors
│   │   ├── modules/
│   │   │   ├── auth/               # pages, forms, schemas, api, queries
│   │   │   ├── dashboards/
│   │   │   ├── animals/
│   │   │   ├── species/
│   │   │   ├── enclosures/
│   │   │   ├── staff/
│   │   │   ├── health/
│   │   │   ├── feeding/
│   │   │   ├── medications/
│   │   │   ├── bookings/
│   │   │   ├── events/
│   │   │   ├── map/
│   │   │   ├── notifications/
│   │   │   ├── sos/
│   │   │   ├── feedback/
│   │   │   ├── reports/
│   │   │   └── audit/
│   │   ├── hooks/
│   │   ├── services/               # Axios, auth refresh, STOMP adapter
│   │   ├── routes/                 # route / permission guards
│   │   ├── context/                # session and preferences only
│   │   ├── schemas/                # shared Zod primitives
│   │   ├── types/                  # shared API/problem/page types
│   │   ├── utils/
│   │   └── test/                   # Vitest/RTL setup and fixtures
│   ├── e2e/                       # critical Playwright journeys
│   ├── public/
│   ├── package.json
│   ├── package-lock.json
│   ├── components.json
│   └── vite.config.ts
├── backend/
│   ├── .mvn/wrapper/
│   ├── mvnw / mvnw.cmd
│   ├── pom.xml
│   ├── src/main/java/com/digitalzoo/
│   │   ├── DigitalZooApplication.java
│   │   ├── config/                 # JPA/Mongo, CORS, OpenAPI, clock
│   │   ├── security/               # JWT, principal, policy, rate limits
│   │   ├── auth/
│   │   ├── user/
│   │   ├── animal/
│   │   ├── species/
│   │   ├── enclosure/
│   │   ├── health/
│   │   ├── feeding/
│   │   ├── medication/
│   │   ├── staff/
│   │   ├── booking/
│   │   ├── events/
│   │   ├── map/
│   │   ├── notification/
│   │   ├── sos/
│   │   ├── feedback/
│   │   ├── reports/
│   │   ├── audit/
│   │   ├── educationalcontent/     # Mongo document ownership
│   │   ├── knowledge/              # curated document import/read boundary
│   │   ├── storage/                # interface + local adapter
│   │   ├── outbox/                 # SQL queue, leases, typed handlers
│   │   ├── websocket/              # CONNECT / subscription authorization
│   │   └── common/                 # problem details, paging, shared IDs
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   ├── application-dev.yml
│   │   └── db/migration/           # authoritative Flyway SQL
│   ├── src/test/java/com/digitalzoo/
│   │   ├── unit/
│   │   ├── integration/            # MySQL + Mongo, never H2 substitution
│   │   ├── security/
│   │   └── workflows/              # concurrency / recovery contracts
│   └── src/test/resources/
├── database/
│   ├── mysql/                     # grants, seed/import helpers; not duplicate migrations
│   └── mongodb/                   # versioned validators, indexes, curated fixtures
├── docs/
│   ├── architecture/
│   ├── database/
│   ├── api/
│   ├── operations/                # setup, runbook, backup execution (later phases)
│   └── verification/              # actual results, not generated success claims
├── scripts/                       # safe local setup/check/backup helpers
├── .env.example                   # placeholders only
├── .gitignore
├── docker-compose.yml
└── README.md
```

Within a backend feature, use `api/` (controller/request/response), `application/` (use cases), `domain/` (rules/types), and `persistence/jpa/` (entities/repositories) where needed. Mongo features use `persistence/mongo/` for documents/repositories. Separate packages and explicit scanning distinguish these technologies. Avoid extra interfaces for classes with no boundary or alternate implementation.

The animal module owns SQL animal identity; educationalcontent owns Mongo text and resolves identity through an animal query service. outbox handlers depend on typed feature ports rather than serializing arbitrary class names. booking owns reservations/tickets/payment records; reports consumes read projections rather than modifying domain entities.

Frontend features colocate `api.ts`, `queries.ts`, `schemas.ts`, `types.ts`, `components/`, `pages/`, and relevant tests. Shared Axios handles standard errors and one in-flight refresh. Do not retry non-idempotent mutations automatically. React Router guards improve UX, while server checks provide actual authorization. STOMP messages invalidate/refetch TanStack Query data; they do not become an independent source of business state.
