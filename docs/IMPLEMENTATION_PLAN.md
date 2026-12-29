# Development checkpoints

The [implementation guide](IMPLEMENTATION_GUIDE.md) controls order. The [structure guide](PROJECT_STRUCTURE_GUIDE.md) defines module boundaries and tools. The [consolidated draft](SPECIFICATION.md) maps requirements, acceptance evidence and missing details to phases.

- Phase 0 initializes the local engine, CLI, fixtures, verification and CI definitions from scratch.
- Phase 1 completes parsing, normalization and directional rules under the [approved defaults](COMPATIBILITY_RULES.md).
- Phases 2–3 introduce identity, PostgreSQL, Flyway, organizations, workspaces and the frontend. Confirm container support first.
- Phases 4–6 introduce registry, impact and governance. Verify the self-contained contract demo before considering v0.1.
- Phases 7–9 introduce the sandbox, protected executor and collections.
- Phases 10–12 add assertions, suites, monitoring and reporting.
- Phase 13 audits, verifies a fresh checkout and prepares v1.0.0.

Phases 0 through 13 are approved for local work. Verify each phase separately. Review acceptance criteria, fix failures, rerun checks and record limitations before advancing. No push, publication, deployment or tag is approved.
