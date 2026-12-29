# Browser and release automation

Build the server JAR, standalone sandbox JAR and frontend first. Leave sandbox port 8081 free. Install these dependencies with npm ci. The default Windows runner uses installed Chrome, otherwise install Chromium with npx playwright install chromium.

From the repository root run

```powershell
powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly
```

This starts a disposable PostgreSQL 18 cluster and runs Playwright against a packaged development server on 127.0.0.1:8196 and a production frontend preview on 127.0.0.1:5196. These ports must be free. The config generates test-only secrets and an initial Super Admin. Never use a populated database. The script stops its own cluster on completion.

Each account uses a separate browser context. The tests exercise actual registration, link activation, login, session restoration, workspace isolation, roles, revocation, mobile layout and Super Admin navigation. Failure screenshots and the members preview stay in ignored test-results. Do not share test artifacts containing private links.
