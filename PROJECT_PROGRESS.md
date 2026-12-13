# AI-Powered Digital Zoo

**Full-stack zoo management and visitor experience platform with a multilingual, retrieval-augmented AI assistant.**

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](backend/pom.xml)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)](backend/pom.xml)
[![React](https://img.shields.io/badge/React-UI-087EA4?logo=react&logoColor=white)](frontend/package.json)
[![TypeScript](https://img.shields.io/badge/TypeScript-Frontend-3178C6?logo=typescript&logoColor=white)](frontend/package.json)
[![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)](database/mysql)
[![MongoDB](https://img.shields.io/badge/MongoDB-8.2-47A248?logo=mongodb&logoColor=white)](database/mongodb)
[![AI](https://img.shields.io/badge/AI-RAG%20%2B%20Gemini-6750A4)](docs/operations/stage-2-assistant.md)
[![Status](https://img.shields.io/badge/Status-Active%20development-amber)](PROJECT_PROGRESS.md)

[Overview](#overview) · [Features](#key-features) · [Architecture](#system-architecture) · [AI assistant](#stage-2-zoo-assistant) · [Technology stack](#technology-stack) · [Setup](#getting-started) · [Testing](#testing-and-validation) · [Roadmap](#development-roadmap)

## Overview

AI-Powered Digital Zoo is a software engineering project that brings zoo administration, animal welfare operations and digital visitor services into a single web application. It connects day-to-day operational records with a public discovery experience and a conversational AI interface for accessing reviewed zoo knowledge.

The application addresses a practical problem: animal care, staff coordination, admission, visitor communication and educational information often need different workflows but must share reliable data. The project models these workflows with distinct user permissions, transactional business operations, flexible multilingual content and a modular backend.

**Project status:** Stage 1 is complete for native local development; the Stage 2 RAG assistant is implemented behind explicit provider configuration. Selected live AI API scenarios and automated tests have been completed. Broader browser acceptance, production deployment and additional AI capabilities remain future work. See the [development checkpoint](PROJECT_PROGRESS.md) for the detailed status.

## Key Features

### Zoo administration and animal care

| Module | Capabilities |
| --- | --- |
| Animal and species management | Maintain animal identities, species records, educational profiles and media. |
| Enclosure management | Manage habitats, animal placements, movement history and maintenance. |
| Staff operations | Manage staff accounts, assignments, shifts, attendance and certifications. |
| Clinical care | Track private clinical records, scans, treatments and explicit medication doses. |
| Feeding | Manage recurring feeding activities. |
| Inventory | Track stock, batches, expiry and inventory transactions. |
| Reporting | Review operational dashboards, run reports and export supported reports as CSV. |

### Visitor services

| Module | Capabilities |
| --- | --- |
| Ticket booking | Reserve admission, manage bookings and use individually signed QR tickets. |
| Admission operations | Record gate payments and refunds; verify tickets at entry. Payments are recorded manually, not processed by an online payment gateway. |
| Animal discovery | Browse animal information, photos, educational content, origin atlas and available videos. |
| Events | Discover events and register for available places. |
| Interactive zoo map | Explore landmarks and walking routes; authorized staff can configure map positions and walkway details. |
| Symbolic adoption | Submit adoption requests, track approval and access certificates. |
| Visitor engagement | Save favourites, provide feedback and receive announcements. |
| Emergency assistance | Submit SOS requests and support authorized staff response workflows. |

### Communication and access management

- Public visitor registration, sign-in, account activation and password recovery.
- Administrator and staff invitations with permission-aware workflows.
- Real-time notifications through WebSocket/STOMP and persistent notification history.
- SMTP integration for email delivery, with a private local delivery option for development.
- Audit trails for important administrative and operational actions.

## User Roles

| Role | Typical responsibilities |
| --- | --- |
| Public user | Explore published zoo information, animals, events and maps. |
| Visitor | Manage personal bookings, tickets, favourites, adoption requests, feedback and SOS cases; use the zoo assistant when configured. |
| Staff | Perform operational work according to assigned permissions and resources. |
| Administrator | Manage accounts, permissions, zoo records, announcements, reports and assistant knowledge. |

Access is enforced by the backend. A staff designation alone does not automatically grant unrestricted access to operational or clinical records.

## System Architecture

The application uses a React single-page frontend, a modular Spring Boot backend and two complementary databases. The diagram below is a high-level view of the principal components, rather than a deployment or network topology.

```mermaid
flowchart TB
    U[Public users / Visitors / Staff / Administrators]
    F[React + TypeScript frontend]
    A[Spring Boot REST API]
    S[Feature services and authorization]
    W[WebSocket / STOMP]
    SQL[(MySQL operational data)]
    M[(MongoDB knowledge and content)]
    R[RAG retrieval service]
    E[Local multilingual E5 embeddings]
    G[Google Gemini API]
    L[Local file storage]
    MAIL[SMTP / development mail]
    U --> F
    F -->|REST| A
    F <-->|Real-time events| W
    A --> S
    S --> SQL
    S --> M
    S --> L
    S --> MAIL
    S --> W
    S --> R
    R --> SQL
    R --> M
    R --> E
    R --> G
```

### Database design

The persistence layer uses a deliberate separation of responsibilities:

| Component | Responsibility |
| --- | --- |
| MySQL | Authoritative relational data for identity, access, animal operations, staff, bookings, finance records, events, safety and audit history. |
| MongoDB | Flexible educational content, language-specific documents, knowledge sources and associated document metadata. |
| Local filesystem | Media and private attachments managed by the backend. |
| Flyway | Version-controlled relational schema migrations. |

Operational data that requires consistency remains in MySQL. Document delivery uses durable, revision-aware processing to coordinate changes with MongoDB. Pending or failed delivery is visible and recoverable; no distributed atomic transaction is claimed. The browser communicates through the application API rather than connecting directly to either database.

For details, see [database ownership](docs/database/ownership.md), [consistency design](docs/architecture/consistency.md) and the [system design](docs/architecture/system-design.md). Some architecture documents describe earlier proposed designs; the progress and verification reports record subsequent implementation.

## Stage 2 zoo assistant

The AI component is a **Retrieval-Augmented Generation (RAG)** assistant. Rather than relying solely on a language model's general knowledge, it retrieves relevant, eligible zoo records and educational material before generating an answer.

### How it works

```mermaid
flowchart LR
    Q[Visitor question] --> E[Multilingual query embedding]
    E --> R[Relevant source retrieval]
    K[Published knowledge and education] --> R
    D[Current public operational facts] --> R
    R --> C[Context and source evidence]
    C --> G[Gemini generation]
    G --> V[Response and evidence checks]
    V --> A[Answer with citations or insufficient evidence]
```

### AI implementation highlights

- **Generation:** Google Gemini, with `gemini-3.5-flash-lite` recorded as the verified model in the project's acceptance report.
- **Embeddings:** Multilingual E5 embeddings generated locally on CPU.
- **Retrieval:** semantic similarity search over indexed knowledge using mean-pooled, normalized 384-dimensional embeddings and bounded candidate selection. The documented configuration uses 1,200-character chunks, 150-character overlap, top five retrieval, a 0.40 minimum similarity threshold, up to 64 chunks per source and a 512-token tokenizer. Similarity alone does not establish factual relevance.
- **Grounding:** source quotations and citations, with checks against eligible current content and operational facts.
- **Multilingual support:** English, Hindi and Kannada, including cross-language answers referencing original source text.
- **Conversation context:** follow-up questions and account-scoped conversation state.
- **Knowledge administration:** indexing, exclusion, restoration and revision-aware refresh of derived knowledge.
- **Failure handling:** insufficient-evidence responses for unsupported questions and sanitized errors when the AI provider is unavailable.

The assistant uses existing database and Java infrastructure; a separate Python inference service, dedicated vector database and GPU are not required for the documented local setup. Gemini answer generation still requires network access and a configured API key.

### Example demonstration

After publishing and indexing appropriate demo content, ask questions such as:

| Language | Example |
| --- | --- |
| English | Tell me about elephants. |
| English (follow-up) | What do they eat? |
| Hindi | हाथी क्या खाते हैं? |
| Kannada | ಆನೆಗಳು ಏನು ತಿನ್ನುತ್ತವೆ? |

An unsupported query, such as opening hours when no approved source provides them, should produce an insufficient-evidence response rather than an invented fact.

See the [assistant setup guide](docs/operations/stage-2-assistant.md) and [live API acceptance report](docs/verification/stage-2-provider-integration.md).

## Technology Stack

| Layer | Technologies |
| --- | --- |
| Frontend | React, TypeScript, Vite |
| Backend | Java 21, Spring Boot 3.5.16, REST APIs, JPA and MongoDB integration |
| Persistence | MySQL 8.4, MongoDB 8.2, Flyway |
| AI and NLP | RAG, Gemini API, multilingual E5 embeddings |
| Real-time and integration | WebSocket, STOMP, SMTP, REST APIs, Swagger |
| Testing | JUnit 5.12.2, backend/API and integration tests, frontend tests, PowerShell checks |
| Development | Maven Wrapper, npm, Git, GitHub, PowerShell and Windows launch scripts |

Exact dependency versions are maintained in [`backend/pom.xml`](backend/pom.xml) and [`frontend/package.json`](frontend/package.json).

## Security and Engineering Practices

The codebase is designed around the following engineering concerns:

- Role-based and resource-level authorization, with controlled administrator initialization and invitations.
- Rotating sessions, account activation, password recovery and configured trusted origins. Activation links expire after 48 hours and password reset links after 30 minutes; both are single-use.
- Server-side input validation and access restrictions for protected records.
- Transactional admission and inventory operations, with duplicate-use and consistency safeguards.
- Auditable operational changes and revision-aware knowledge delivery.
- Local credential storage separated from source control. Gemini and Gmail settings use Windows DPAPI current-user encryption in the documented setup.
- Separate development and integration-test databases to avoid overwriting operational data during tests.
- Resource-conscious local operation, targeting an 8 GB RAM / Intel Core i5 development machine, with configured backend heap of 384 MB and frontend Node heap of 768 MB (heap settings, not total process memory).

These are implemented design measures, not a claim of completed independent penetration testing or production security certification.

## Engineering Highlights

| Challenge | Design approach |
| --- | --- |
| Consistent operational records | Relational ownership, capacity-safe movements and admissions, and an immutable stock journal. |
| Flexible multilingual educational content | Separate MongoDB ownership with controlled document revisions and recoverable cross-database delivery. |
| Trustworthy AI answers | Published evidence, current structured facts, citations, revision-aware indexing and insufficient-evidence handling. |
| Secure onboarding | First-Admin guard, permission-aware invitations, single-use activation links and protection of the last active administrator. |
| Low-resource development | Native startup/shutdown orchestration, readiness checks, CPU embeddings and bounded runtime settings. |

## Repository Structure

```text
AI-Powered-Digital-Zoo/
├── backend/                 # Spring Boot application
│   ├── src/main/java/       # Feature services, APIs and security
│   ├── src/main/resources/  # Configuration and SQL migrations
│   ├── src/test/            # Backend and integration tests
│   └── pom.xml
├── frontend/                # React and TypeScript application
│   ├── src/modules/         # Feature-oriented UI modules
│   ├── src/components/      # Shared UI components
│   ├── src/services/        # API communication
│   ├── public/              # Public assets
│   └── package.json
├── database/                # MySQL and MongoDB setup/migrations
├── deployment/              # Deployment-related configuration
├── docs/                    # Design, API, operations and verification
├── scripts/                 # Native runtime, setup and test utilities
├── .env.example             # Environment variable template
├── INITIALIZE_FIRST_ADMIN.bat
├── START_PROJECT.bat
├── STOP_PROJECT.bat
├── PROJECT_PROGRESS.md
└── README.md
```

## Getting Started

### Prerequisites

The verified development workflow is **native Windows**. Use native Windows setup only; do not install, configure or run Docker for this workflow, even though Docker-related configuration files are present.

| Requirement | Version / notes |
| --- | --- |
| Windows | Native Windows development environment |
| Java | JDK 21 |
| Node.js | Use the version specified in the native setup guide and `.nvmrc` |
| npm | Use the version specified in the native setup guide |
| MySQL | 8.4 server and client tools |
| MongoDB | 8.2 and mongosh |
| Maven | Provided Maven Wrapper |
| Gemini API key | Required only for live AI generation |
| SMTP configuration | Optional; local development mail is supported |

### 1. Clone the repository

```powershell
git clone https://github.com/priyanshukrgupta/AI-Powered-Digital-Zoo.git
cd AI-Powered-Digital-Zoo
```

### 2. Provision a new local workspace

Read the [native Windows first-installation guide](docs/operations/stage-1-windows.md) before running setup. Follow the native setup documentation for database prerequisites, runtime preparation and initial configuration before using the launchers.

A fresh clone does **not** contain the original developer's local database data, credentials, installed dependencies or encrypted AI settings. The launchers assume the initial provisioning is complete. Do not rerun initialization on an already configured workspace just to start it.

For configuration, consult [`.env.example`](.env.example) and [`frontend/.env.example`](frontend/.env.example). Use generated or locally supplied credentials rather than committing real secrets.

### 3. Configure the AI assistant (optional)

From the provisioned project root, in PowerShell:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Install-AssistantModel.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGemini.ps1 -ChatModel gemini-3.5-flash-lite
```

Supply your own Gemini key at the masked local prompt. Model access, quotas and costs depend on the provider account; check its settings before making requests. The complete [assistant guide](docs/operations/stage-2-assistant.md) covers configuration and knowledge indexing.

### 4. Run the existing workspace

#### Double-click start and stop (Windows 11)

After provisioning, run the root launcher:

```powershell
.\START_PROJECT.bat
```

The launcher starts the owned native services, backend and frontend and performs readiness checks. Keep its application log windows open during the session.

| Service | Local address |
| --- | --- |
| Frontend | http://127.0.0.1:5173 |
| Backend health | http://127.0.0.1:8180/actuator/health |
| Swagger UI (development) | http://127.0.0.1:8180/swagger-ui/index.html |

Stop the application using:

```powershell
.\STOP_PROJECT.bat
```

These are local development URLs, not publicly hosted endpoints.

### First Admin and additional Admins

A newly provisioned database without an administrator needs its first administrator initialized through `INITIALIZE_FIRST_ADMIN.bat` or the documented PowerShell setup. The launcher checks for an existing administrator before prompting. There is no default public administrator password. If an Admin already exists, use that account; additional administrators are invited through the authorized account-management interface. See the [administrator setup instructions](docs/operations/authentication.md).

### Gmail staff invitations for a college demonstration

The native setup guide describes optional Gmail configuration for activation and recovery emails. From the project root, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\\scripts\\Setup-ProjectGmail.ps1`, supply your own credentials at the protected prompt and restart the app. Without SMTP, development messages are delivered to a private local mail sink instead. See [Gmail verification](docs/verification/project-gmail.md).

## Demonstration for Reviewers

Once the local environment is running, a short demonstration can showcase the application across three workflows:

1. **Administration:** sign in as an administrator, add the reference demo collection, review animal records and configure an enclosure or map landmark.
2. **Visitor experience:** register a visitor, explore animal profiles, request a booking, view the map and submit feedback or an adoption request.
3. **AI and operational integration:** publish educational content, index it from the assistant administration interface, ask questions in different languages and compare cited information with its source.

Use fictional records and dedicated demonstration accounts. Do not expose real account credentials or private records during a demonstration.

## Testing and Validation

The repository includes automated unit, API, database integration, frontend and native runtime checks, together with detailed evidence reports. The following are recorded results from the project verification checkpoint, not a new test run performed for this README.

| Verification gate | Documented result |
| --- | ---: |
| Backend unit/API suite | 33 passed |
| Isolated MySQL/MongoDB integration suite | 84 passed |
| Targeted RAG integration tests | 3 passed |
| Gemini configuration and startup checks | 54 passed |
| Frontend suite | 70 passed |
| Frontend typecheck and production build | Passed |

The suites overlap and should **not** be added into a single total. The live AI acceptance report covers multilingual responses, source revision and archival, conversation isolation, unsupported queries and selected provider failure cases. Full browser and responsive acceptance remains incomplete.

### Run verification locally

After initial provisioning, stop the application backend and execute the documented verification steps sequentially from the project root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Verify
Set-Location frontend
$env:NODE_OPTIONS='--max-old-space-size=768'
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
```

Use the designated integration-test databases for database verification. See [native operation](docs/operations/stage-1-windows.md) and [quality audit](docs/verification/final-quality-audit.md) for prerequisites and outstanding checks.

## Development Roadmap

| Status | Milestone |
| --- | --- |
| Implemented | Core zoo operations, administration and visitor services |
| Implemented | Multilingual RAG assistant and knowledge administration |
| Pending verification | Complete browser, mobile/responsive and end-to-end acceptance |
| Awaiting approval / not implemented | AI image-based species identification |
| Awaiting approval / not implemented | AI voice/audio functionality |
| Awaiting approval / not implemented | AI sentiment analysis of visitor feedback |
| Future enhancement | Automated CI pipeline and production deployment |

See [PROJECT_PROGRESS.md](PROJECT_PROGRESS.md) for the maintained development history. This repository is a development project; a public live demo and production readiness are not claimed.

## Known Limitations

- The validated environment is a local, single-backend Windows deployment; there is no public live demo claimed.
- Full browser/responsive acceptance, external inbox delivery, malware scanning, HTTPS operations and verified coordinated restore remain deployment checks.
- The documented audit notes two remaining package advisories involving unconfigured features; consult the security and quality reports for details.
- Online payment processing, GPS tracking and external emergency dispatch are not implemented. SOS supports internal staff workflows.
- Clinical attachments accept re-encoded JPEG/PNG scans; PDF uploads are rejected. CSV exports are bounded by date and row limits.
- The RAG assistant requires a configured provider for live generation. Image identification, voice functionality and sentiment analysis are separate, unimplemented capabilities.

## Technical Documentation

| Document | Contents |
| --- | --- |
| [Project progress](PROJECT_PROGRESS.md) | Development milestones and verification checkpoints |
| [System design](docs/architecture/system-design.md) | Architecture, service boundaries and design rationale |
| [Database ownership](docs/database/ownership.md) | SQL and document storage responsibilities |
| [MySQL schema](docs/database/mysql-schema.md) | Relational database design |
| [MongoDB design](docs/database/mongodb-design.md) | Document model and collection design |
| [API documentation](docs/api/stage-1-api.md) | Core API contracts |
| [Windows setup](docs/operations/stage-1-windows.md) | Installation, operation and verification |
| [RAG assistant guide](docs/operations/stage-2-assistant.md) | AI configuration, indexing and demonstration |
| [Live AI acceptance](docs/verification/stage-2-provider-integration.md) | Provider tests and reviewed response scenarios |
| [Quality audit](docs/verification/final-quality-audit.md) | End-to-end evidence and outstanding coverage |
| [Media provenance](docs/architecture/reference-media.md) | Reference image and media information |
| [Authentication and administration](docs/operations/authentication.md) | First Admin, invitations and access management |
| [Security review](docs/verification/stage-1-security.md) | Documented security controls and limitations |
| [Backup and restore](docs/database/backup-restore.md) | Database recovery runbook |

## Project and Repository

**Repository maintainer:** [priyanshukrgupta](https://github.com/priyanshukrgupta)

This project demonstrates full-stack application development, Java backend engineering, relational and document database design, API integration, practical AI/NLP, secure application design and software testing in one domain-focused system.

Feedback and reproducible bug reports are welcome through [GitHub Issues](https://github.com/priyanshukrgupta/AI-Powered-Digital-Zoo/issues). Please exclude credentials and personal or confidential records from any issue or contribution.

Public repository visibility alone does not establish an open-source license. See the repository for any applicable licensing terms.
