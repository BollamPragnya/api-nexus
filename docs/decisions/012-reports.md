# ADR 012 — Workspace reporting

Select a workspace in the shell and open Dashboard. The default window is today and the previous 29 UTC calendar days. Both endpoints accept from and to as ISO dates. Include the start and exclude midnight after the final date. The maximum separation is one calendar year. Workspace access is checked before querying stored data. No synthetic metrics are injected.

- Requests count every stored send, including retries. Errors have status zero or at least 400. Daily counts include days with executions.
- P50 and p95 use PostgreSQL percentile_cont on elapsed milliseconds for completed HTTP responses, including HTTP errors. This interpolates between observed values.
- Pass rate is 100 times passed assertions divided by passed plus failed. Skips are counted separately. Availability is 100 times successful health runs divided by all health runs. A retry sequence counts as one final outcome. Undefined metrics display a dash.
- Findings count saved comparison findings by severity and rule, including repeated comparisons. Release checks are grouped by decision. Activity shows the 20 most recent matching tenant events.
- GET /reports under a workspace returns JSON. GET /reports/csv returns UTF-8 rows with section, row number, field and value. Apache Commons CSV quotes delimiters and newlines. Prefix formula-like values with an apostrophe. CSV uses a fresh query at download time. Refresh before comparing exports on an active workspace.
