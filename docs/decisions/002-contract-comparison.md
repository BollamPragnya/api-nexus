# ADR 002 — Directional comparison and safe parsing

Accepted during Phase 1 on 2026-12-24 under the approved defaults. See the [rule matrix](../COMPATIBILITY_RULES.md).

Use Jackson 2.23.0 with strict duplicate detection, UTF-8 decoding and bounded nesting for both formats. Reject YAML aliases and explicit tags. Swagger Parser 2.1.49 parses a private copy of the tree without external or automatic resolution. Treat parser diagnostics as errors. Keep the validated input tree for comparisons to preserve explicit fields and distinguish missing values from inferred defaults. This is conservative and can reject valid documents that trigger parser warnings.

Each input is limited to 1 MiB and 40 nesting levels. The engine supports local JSON Pointer fragments beginning with #/ and object targets. Limit pointers to 1,024 characters and 40 segments. Expansion across paths and security schemes is bounded to 24 references in a chain, depth 80, 50,000 visited nodes and 4,194,304 characters of expanded keys and scalar values. Invalid references and exceeded limits produce processing errors. Recursive schema edges stop expansion and require review.

Compare exact path templates and uppercase verbs. Operation parameters override path parameters by location and name. Header names are case-insensitive. Security alternatives inherit from the root unless the operation specifies security. Normalize alternatives, scheme order and scope order. Review ambiguous replacements.

Field paths separate nested properties with / and append [] for array items. Escape ~ as ~0, / as ~1 and [ as ~2. The deterministic finding ID is a name-based UUID over length-delimited version, rule, location and before/after strings. It identifies the same change across runs. Use structured locations for consumer matching.

Unsupported constructs can force review even when unchanged. Schema keyword findings list keyword names rather than copying arbitrary schema data. Global unsupported features can produce a contract-level review without a specific field. The engine does not attempt full schema equivalence or infer renamed paths. No contract is executed or fetched.
