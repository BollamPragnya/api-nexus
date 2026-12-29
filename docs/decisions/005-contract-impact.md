# ADR 005 — Stored contracts and impact evidence

Version contents, metadata and checksums are append-only. An approved version is referenced by the registry row. Upload never changes that pointer. Selecting a pair for comparison does not change approval either. Preview and import both run the same bounded engine validation. Versions remain scoped to the parent API and workspace.

Impact is based on registered dependencies, not telemetry. Match path and verb exactly. Match parameters by name and location, and response fields by status and the engine's escaped field path. Match a whole method when removed or replaced. API-wide, endpoint-only and other less-specific matches indicate possible impact. Do not infer consumer absence from a missing mapping. Deduplicate by consumer within each finding and prefer an exact match.

Persist the result with the compared version IDs. New dependencies apply to a fresh comparison only. The difference viewer loads Monaco locally and only when a saved comparison is opened. It displays the actual sources as plain text to avoid background schema retrieval. The React Flow graph represents the selected API and its registered consumers. Its edges show the number of dependency mappings.
