# Workspace constraints

- Use native Windows installations only. Never install, configure, execute, or use Docker.
- Target hardware is 8 GB RAM and Intel i5. Run heavy verification sequentially, keep one application backend at a time, and bound JVM/Node memory.
- Preserve Java 21, Spring Boot 3.5.16, JUnit 5, MySQL ownership of operational data, MongoDB ownership of authored content, and all seven objectives. AI remains postponed to Stage 2.
- Reuse the existing isolated native databases. Do not reset databases, overwrite credentials, recreate projects, or repeat completed initialization. A stopped, already-provisioned native server may be resumed from its existing data directory.
- Read `PROJECT_PROGRESS.md` before continuing work. Stage 1 Phases 1–10 are complete and final verification evidence is recorded. Do not restart phases or repeat completed setup/tests without a relevant new change or failure. Stop at Stage 1; Stage 2 requires explicit user approval.
