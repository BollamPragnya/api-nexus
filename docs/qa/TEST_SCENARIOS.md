# Nexora scenario index

Run the entire serial spec. Each step consumes records created through earlier API calls or browser actions. See [execution results](TEST_EXECUTION_REPORT.md) for the outcome. IDs are the prefixes in [nexora.spec.ts](../../automation-tests/tests/nexora.spec.ts).

| ID | Action | Expected evidence |
|---|---|---|
|01|Bootstrap Platform Administrator and register and sign in six accounts|Seven authenticated profiles. Only the platform administrator in the admin check gets the account list.|
|02|Ananya creates Nexora Technologies and three workspaces. Vertex Administrator creates Vertex Labs and Vertex Engineering.|Creator holds organization admin. Platform role alone grants no membership.|
|03|Invite David Thomas, Rahul Verma, Priya Reddy and Sneha Patel|Workspace Admin, Developer, QA Engineer and Viewer respectively. Invalid or replayed invitation IDs fail.|
|04|Save Vertex only collection and vary actor and workspace|Resource isolation, denied Viewer writes and restricted invitation management.|
|05|Switch between Quality Assurance, Release Management and Backend Engineering. Search members.|URL changes with workspace. Empty search and restored results.|
|06|Submit parameterized Explorer request and compare to direct sandbox read. Run user, product, order and profile calls.|Actual bytes, headers, duration, history and product CRUD. HEAD has no body, OPTIONS succeeds and PATCH reaches the sandbox and returns 405.|
|07|Run User, Product, Order, Authentication and Negative Testing collections. Save Local, Development and QA environments.|Workspace 400, collection 401, environment 403 and request 404 identify the winning variable. Reject variable host with a secret.|
|08|Move second request up, save and retrieve. Export nested auth document and import under a different name.|Persisted reversed order. Export retains the vault reference without the bearer value.|
|09|Run Smoke, Functional, Regression, Negative, Authentication and Data-Driven suites.|Status, latency, size, header, body, JSONPath and local schema checks. JSON and CSV rows, deliberate failure, reason, attempts and retained history.|
|10|Compare two runs in browser|Failed check delta and explanation.|
|11|Register Product, User, Order and Authentication services. Promote original versions, add four Product candidates.|Independent SHA-256 checks, five Product versions, preserved baseline bytes, PATCH rejected, invalid source rejected.|
|12|Compare before and after mapping Customer Web Application, Mobile Application, Admin Portal and Inventory Service.|Unmapped coverage, exact priceCents dependency and possible endpoint dependency. Store name, email and quantity mappings. Verify compatible, warning and review severities and persisted result.|
|13|Open graph, select import and try wrong extension and oversized file|Four Product graph nodes including Mobile Application and clear upload errors.|
|14|Check three release decisions and record an admin exception|PASS, FAIL, REVIEW_REQUIRED. Block promotion, allow exception and retain audit entry.|
|15|Schedule success, 400/401/403/404/429/500, empty and malformed responses, plus delayed collection|Recorded statuses and duration. Zero alerts after two 500s and one after three.|
|16|Recalculate report from histories, switch scope and date range, download both formats|Counts, breaking findings, rates, interpolated percentiles and exported availability agree. Older empty range returns zero.|
|17|Open Roles, Activity, Settings, Monitoring, Explorer, Collections, Test Suites and Members. Switch theme and open mobile dashboard.|Correct role copy, notification, menu and 390 × 844 dashboard without page overflow.|
|18|Exercise isolated execution safeguards|Blocked origins, invalid oversized body, concurrency and rate limits. Sampled credentials absent from captured Java output.|
|19|Restart test JVM with the same database and keys. Log out Viewer.|History survives. Second recovery check starts at least 59 seconds after first. Viewer session rejected.|
|20|Inspect accumulated browser diagnostics and attempt public credential keys|No unexpected recorded browser errors. Each PUT returns 400 and the marker is absent on reread.|

Additional tests in workspaces.spec.ts exercise UI identity, invitations, access removal and admin flows. release.spec.ts runs the local CI client with compatible, malformed, breaking, ambiguous, unavailable and revoked-token inputs. Java integration tests cover time-dependent cases using controlled fixtures.
