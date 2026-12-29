# Nexora end-to-end test plan

From a clean source copy in Windows PowerShell, run the following commands. The first script builds the packages, runs Java verification and runs the standard browser suite. The second uses another disposable cluster and restarts its own backend. Run serially because the tests share ports. Chrome screenshots are optional and replaced on the next Playwright run.

```powershell
powershell.exe -NoProfile -File infra/scripts/verify-local.ps1
if ($LASTEXITCODE) { throw "Standard verification failed" }
try {
    $env:NEXUS_QA = 'nexora'
    $env:NEXUS_QA_CAPTURE = 'yes'
    powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly
    if ($LASTEXITCODE) { throw "Nexora verification failed" }
} finally {
    Remove-Item Env:NEXUS_QA, Env:NEXUS_QA_CAPTURE -ErrorAction SilentlyContinue
}
```

Use disposable PostgreSQL 18 and packaged loopback services. Do not seed or reset the developer database. Use only example.com identities for Nexora Technologies, a fictional software company developing and maintaining e-commerce applications, and a separate Vertex Labs tenant. The organization model accepts a name only. Keep the description here.

1. Verify health, migrations, automatic local activation, bootstrap, invitation lifecycle, permissions and tenant boundaries.
2. Execute real sandbox requests. Check method semantics, masking, variable precedence, datasets, assertion outcomes and histories.
3. Import deterministic fixtures, verify impact and release decisions, run the local CI client.
4. Exercise monitoring, persistence, restart and reports. Compare dashboard numbers with independently derived expected values.
5. Inspect desktop and mobile workflow evidence. Retest corrections and run the regression suite.

Prerequisites are Java 21, Maven, Node 22, PostgreSQL 18 binaries, Chrome or Playwright Chromium, built frontend, sandbox and backend. Keep ports 5196, 8196 and 8197 free. Use only the temporary database harness. Stop on an unexpected external destination or a data isolation failure. Keep secrets and raw failure artifacts out of the report. Report unsupported requirements separately from failed checks.
