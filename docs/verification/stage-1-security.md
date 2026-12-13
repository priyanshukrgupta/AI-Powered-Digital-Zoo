# Stage 1 security review

Reviewed 7 November 2026 against the approved Java 21 / Spring Boot 3.5.16 / JUnit 5 baseline. This records source review, dependency audit and executable contracts; it is not a penetration-test certificate or a production security clearance.

## Dependency findings and maintenance

The final npm audit of the installed locked dependency graph reports **zero known advisories** across 334 dependencies. Evidence: [frontend audit](stage1-frontend-security-audit.json). The OSV audit checked **110 backend runtime artifacts** and found two advisories affecting `org.springframework:spring-webmvc:6.2.19`. Evidence, affected ranges and source references: [backend audit](stage1-backend-security-audit.json). Historical pre-override audit files remain historical evidence.

| Advisory | Condition | Current assessment |
| --- | --- | --- |
| [CVE-2026-47890](https://spring.io/security/cve-2026-47890), GHSA-j9f9-w8pj-32f8 | Server-sent event fragment rendering | This application uses REST DTOs and STOMP, not SSE fragment rendering. A real-context regression check rejects SseEmitter/ModelAndView application handlers. |
| [GHSA-pc63-qcmh-9cmg](https://github.com/advisories/GHSA-pc63-qcmh-9cmg) | XSLT view path handling | No XsltView/XsltViewResolver is configured; the real application context verifies their absence. |

These are **remaining package findings**, not patched vulnerabilities. Absence of their current preconditions reduces exposure; new views or rendering features require a new assessment. Audit databases can omit issues and change later.

Spring Boot 3.5.16 is the user-selected Option A so that JUnit 5 remains unchanged. Spring identifies it as the final OSS release of its 3.5 generation in its [release statement](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/). Commercial maintenance is separate and is not assumed. A real deployment needs a supported security-patch strategy or an explicitly approved framework/testing migration. No Boot 4/JUnit 6 upgrade was performed.

The passing build resolves Jupiter 5.12.2, springdoc 2.10.0, Tomcat 10.1.61, Jackson BOM 2.21.8, Log4j 2.26.1, Commons Lang 3.18.0 and Flyway core/MySQL 11.20.3. Additional application dependencies are Spring resource-server/mail support, ZXing 3.5.4 and STOMP client 7.5.0. Native MySQL is 8.4.13 and MongoDB is 8.2.12. Exact frontend versions remain locked.

## Reviewed controls and executed evidence

| Area | Implementation / verified behavior |
| --- | --- |
| Identity | Visitor-only public registration, BCrypt cost 12, UTF-8 password bound, one-use reset/activation links, private development mail, no default administrator. |
| Sessions | HS256 pinned signature/issuer/audience/expiry; access JWT in memory; hash-only rotating refresh tokens; concurrent consume/replay tests; family revocation and current SQL account/security-version/grants on requests. |
| Browser boundary | HttpOnly SameSite=Strict refresh cookie, path restriction, exact Origin and CSRF protection for cookie-authenticated writes, explicit credentialed CORS, cross-tab logout and private-cache clearing. |
| Authorization | Current permission plus staff assignment/visitor ownership checks, veterinarian designation for clinical writes, separate emergency publication permission, protected audit and delivery operations. Last-active-admin invariant is row locked. |
| Data access | Bound SQL parameters, allowlisted sorting, DTO validation and unknown-field rejection. Separate app/migration accounts; tests prove SQL app cannot manage schema and Mongo app cannot change validators. |
| Consistency | MySQL transactions and locks protect capacity, stock, cash, SOS and single-use entry. Document outbox is revision ordered, leased and retryable. Tests inject Mongo transport failure and lost SQL acknowledgement and verify safe recovery without stopping services. |
| Uploads | Signature, size and pixel checks, image decode/re-encode, generated private filenames, SQL metadata, authorized clinical downloads. Executable and PDF uploads are rejected. |
| Real time | Origin restriction, JWT CONNECT, only own notification subscription, prohibited client SEND, current-session checks and persistent REST recovery. Real STOMP tests cover unauthorized subscriptions/publication. |
| Errors and exports | Safe problem details/correlation IDs, no stack/connection credential response, bounded reports, scoped CSV and formula-prefix escaping. |
| Secrets and audit | Ignored protected local environment/key files; no credentials in React. Mail intent AES-GCM encrypted then scrubbed. Audits record actor/action/entity without passwords, JWTs or raw document payloads. |

Final backend verification passed **8 unit/API and 51 real-database integration tests**, with no failures, errors or skips. These include the fifteen critical contracts from the original brief, expiry boundaries, role/ownership restrictions and recovery paths. The frontend has **26 passing tests** plus a passing typecheck and production build, including later-page reference selection and failure contracts. Native HTTP checks reject anonymous account access and an untrusted CORS origin while accepting the exact configured origin. See [progress](../../PROJECT_PROGRESS.md) and [the final report](../architecture/stage-1-report.md) for acceptance status and browser evidence.

## Deployment limitations

Local loopback HTTP uses the dev profile and non-Secure cookies. Internet-facing operation needs HTTPS, Secure cookies, trusted origins, private signing/encryption key backup, an explicit mail channel and an agreed supported dependency baseline. SMTP delivery and malware scanning are not configured/tested. Rate limits and STOMP broker are single-instance. No payment gateway, external emergency dispatch, GPS, AI service or coordinated restore guarantee is represented as implemented.

No native database, unrelated service or user account was reset during review. Docker was not installed, configured, executed or used.
