import { defineConfig } from "@playwright/test";
import { randomBytes } from "node:crypto";
import { existsSync } from "node:fs";

const url = process.env.NEXUS_TEST_URL;
if (
  !url?.startsWith("jdbc:postgresql://127.0.0.1:") ||
  !process.env.NEXUS_TEST_PASSWORD
)
  throw Error(
    "Start with the isolated database script or supply a dedicated loopback test database",
  );
const baseURL = "http://127.0.0.1:5196";
const backend = "http://127.0.0.1:8196";
const nexora = process.env.NEXUS_QA === "nexora";
const localIntegration = process.env.NEXUS_QA === "local-integration";
const sandbox = "http://127.0.0.1:8197";
process.env.NEXUS_E2E_PASS ??= randomBytes(24).toString("hex");
const chrome = "C:/Program Files/Google/Chrome/Application/chrome.exe";
export default defineConfig({
  testDir: "tests",
  testMatch: nexora
    ? "**/nexora.spec.ts"
    : localIntegration
      ? "**/local-integration.spec.ts"
      : "**/*.spec.ts",
  testIgnore:
    nexora || localIntegration
      ? []
      : ["**/nexora.spec.ts", "**/local-integration.spec.ts"],
  workers: 1,
  timeout: 90000,
  expect: { timeout: 15000 },
  use: {
    baseURL,
    channel: existsSync(chrome) ? "chrome" : undefined,
    screenshot: "only-on-failure",
  },
  webServer: [
    {
      command:
        "java -jar ../api-sandbox/target/nexus-sandbox-0.0.1-SNAPSHOT.jar",
      url: sandbox + "/api/v1/products/1",
      env: { SERVER_PORT: "8197" },
      timeout: 120000,
    },
    ...(nexora || localIntegration
      ? []
      : [
          {
            command:
              "java -jar ../backend/nexus-server/target/nexus-server-0.0.1-SNAPSHOT.jar",
            url: backend + "/actuator/health",
            timeout: 120000,
            env: {
              SPRING_PROFILES_ACTIVE: "dev",
              SERVER_PORT: "8196",
              SERVER_ADDRESS: "127.0.0.1",
              SPRING_DATASOURCE_URL: url,
              POSTGRES_USER: "nexus_test",
              POSTGRES_PASSWORD: process.env.NEXUS_TEST_PASSWORD,
              JWT_SIGNING_KEY: randomBytes(32).toString("base64"),
              NEXUS_VAULT_KEY: randomBytes(32).toString("base64"),
              NEXUS_SANDBOX_ORIGIN: sandbox,
              NEXUS_ADMIN_EMAIL: "owner@example.invalid",
              NEXUS_ADMIN_PASSWORD: process.env.NEXUS_E2E_PASS,
              APP_ALLOWED_ORIGIN: baseURL,
            },
          },
        ]),
    {
      command:
        "node ../frontend/node_modules/vite/bin/vite.js preview ../frontend --host 127.0.0.1 --port 5196 --strictPort",
      env: { NEXUS_API_TARGET: backend },
      url: baseURL,
    },
  ],
});
