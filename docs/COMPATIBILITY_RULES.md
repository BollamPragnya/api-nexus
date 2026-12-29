# Phase 1 compatibility rule matrix

Ruleset 1.0, prepared before implementing Phase 1. These choices interpret the approved baseline-to-candidate defaults for existing callers. Assume tolerant readers for added response fields. Evaluate the effective operation after applying shared parameters and inherited security. Match exact case-sensitive path templates and uppercase methods. Treat path placeholder renames conservatively as remove/add. Ignore documentation, info.version, examples and map order.

| Rule family | Change | Severity | Reason or counterexample |
|---|---|---|---|
| endpoint.added | New path | COMPATIBLE | No existing operation disappears |
| operation.added | Additional verb | COMPATIBLE | Original verb remains |
| operation.removed | Lost path or verb | BREAKING | Existing call fails. Emit per lost operation |
| method.changed | Exactly one removed and one added verb on same path | BREAKING | A replacement invalidates old calls. Ambiguous changes use separate events |
| parameter.added | Required / optional input added | BREAKING / COMPATIBLE | Existing calls can omit only optional inputs |
| parameter.removed | Declared parameter lost | BREAKING | A caller may depend on its semantics |
| parameter.required | Optional becomes required / reverse | BREAKING / COMPATIBLE | Compare effective location and name, ignoring header case |
| parameter.type | Wire type changes | BREAKING | Includes array item types |
| request.body | Add required / optional body, remove body | BREAKING / COMPATIBLE / BREAKING | Existing clients may still send removed bodies |
| request.required | Body becomes required / optional | BREAKING / COMPATIBLE | Omission becomes invalid / permitted |
| request.property.added | Required / optional field added | BREAKING / COMPATIBLE | New mandatory input breaks old payloads |
| request.property.removed | Field removed | BREAKING | Declared input no longer supported |
| request.property.required | Required flag enabled / disabled | BREAKING / COMPATIBLE | Tightening request validation breaks callers |
| response.property.added | Optional or guaranteed field added | COMPATIBLE | Tolerant readers ignore additions |
| response.property.removed | Any declared field removed | BREAKING | Even optional fields may be consumed |
| response.property.required | Required flag enabled / disabled | COMPATIBLE / BREAKING | Strengthening an output guarantee helps callers |
| request.type, response.type | Scalar, object or array element type change | BREAKING | Compare nested objects and items at their field location |
| request.media, response.media | Media type removed / added | BREAKING / COMPATIBLE | Existing representation lost / retained |
| response.status | Status removed / added | BREAKING / WARNING | Lost documented outcome / clients may need new handling |
| authentication | New mandatory credentials / anonymous access allowed | BREAKING / WARNING | Existing access blocked / security relaxed |
| authentication | Existing alternative dropped / option added | BREAKING / WARNING | Compare OR alternatives as sets and AND requirements by scheme and scopes |
| authentication | Scheme definition or ambiguous scope change | REVIEW_REQUIRED | Credential semantics need confirmation |
| deprecation | Operation marked / unmarked deprecated | WARNING / INFORMATIONAL | Plan migration / notice withdrawn |
| unsupported | Composition, recursive reference, constraints outside supported rules, unsupported behavior | REVIEW_REQUIRED | Avoid approval based on incomplete interpretation |
| validation | Malformed input, missing reference, unsafe input, invalid OpenAPI | Processing error | Exit 1, no compatibility report |

## Evidence and release behavior

Each finding carries a stable ID, rule, severity, path, method, status, field, media type, parameter location, previous and candidate values and explanation. The report identifies its rule version. Sort independently of source key order. Match nested property paths with unambiguous escaping. Read local JSON Pointer references with depth and work limits. Never fetch resources.

BREAKING takes precedence and returns FAIL. Otherwise REVIEW_REQUIRED blocks. Both exit 2. WARNING, INFORMATIONAL and COMPATIBLE alone return PASS and exit 0. An unchanged supported contract has no findings. Keep the CLI flag order and output formats from Phase 0.
