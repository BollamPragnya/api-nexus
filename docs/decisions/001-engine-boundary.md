# ADR 001 — Keep comparison independent

Accepted for the Phase 0 baseline on 2026-12-24.

The workspace had no starting archive or original tests. Initialize the target Maven reactor directly. Keep contract comparison in a Java library and package the command adapter as a shaded executable. This lets a later Spring server call the same logic without launching processes or duplicating rules.

Use Jackson for strict JSON and CLI serialization in Phase 0, ahead of the guide's Phase 1 timing. A YAML reader alone would accept invalid JSON. Restrict YAML to safe inputs and defer Swagger Parser to Phase 1. The tradeoff is limited validation and review results on complex contracts.

Use a separate fixed demo baseline so changing the PR target cannot redefine the regression examples. PR verification needs an existing base revision with v1.yaml.
