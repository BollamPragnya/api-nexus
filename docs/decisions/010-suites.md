# ADR 010 — Declarative suites

The workspace Test Suites page saves versioned collection targets by collection name and optional environment. Save a collection first. Suite kinds are smoke, functional, regression, negative, data-driven and collection. Tags are labels. Every assertion runs for every request, in collection order, for each dataset row. Use synthetic, non-sensitive values only. JSON datasets are arrays of string maps. CSV requires a header row. The optional dataset has a 64 KiB limit and up to 40 rows. Row values override request variables.

Use PUT and GET on the workspace /suites endpoint. POST /suites/run?name=... executes a saved suite. GET /suites/history returns the 100 latest summaries and /suites/history/{id} returns details. Select two runs in Test Executions to see differences in totals and duration alongside assertion details.

| Type | Expected string | Path |
|---|---|---|
| STATUS | Exact HTTP status | Empty |
| TIME_MS | Inclusive maximum duration in milliseconds | Empty |
| SIZE | Inclusive maximum byte count | Empty |
| HEADER | Exact header value | Header name, case insensitive |
| BODY | Literal substring | Empty |
| JSON_PATH | Scalar value as text | Dollar root, dotted fields and numeric indexes |
| SCHEMA | JSON Schema draft 7 object as a string | Empty |

The local schema subset permits type, properties, required, items, minimum, maximum, minLength, maxLength, minItems, maxItems, additionalProperties, enum and const. Reject references, regexes, unknown keywords, schema nesting beyond ten levels and assertions over 8192 characters. No user scripts run.

At most 20 checks per request and 40 possible sends per run including retries. Retry failed checks only on GET, HEAD and OPTIONS, up to twice. Count the final attempt. A transport failure fails the assertions. Stop starting requests after two minutes and record skipped checks. The shared per-user executor limits still apply. Text comparisons retain match outcomes instead of copying response secrets into the database. Only synthetic assertion expectations and dataset values belong in definitions.
