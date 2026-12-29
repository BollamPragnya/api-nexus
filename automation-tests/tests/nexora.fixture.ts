import {
  test as base,
  expect,
  type APIRequestContext,
  type Page,
} from "@playwright/test";
import { randomUUID, randomBytes } from "node:crypto";
import { spawn, type ChildProcess } from "node:child_process";
import { once } from "node:events";
import { createServer } from "node:net";
export const sandbox = "http://127.0.0.1:8197/api/v1";
export class Client {
  sessionId = "";
  headers: Record<string, string> = {};
  constructor(
    readonly context: APIRequestContext,
    readonly email: string,
  ) {}
  async call(path: string, method = "GET", data?: unknown, status = 200) {
    const response = await this.context.fetch(
      "http://127.0.0.1:8196/api/v1" + path,
      { headers: this.headers, method, data },
    );
    expect(response.status(), method + " " + path.split("?")[0]).toBe(status);
    return (await response.body()).length ? response.json() : null;
  }
  async session(displayName: string, bootstrap = false) {
    const password = bootstrap ? process.env.NEXUS_E2E_PASS! : randomUUID();
    this.headers["X-XSRF-TOKEN"] = (await this.call("/auth/csrf")).token;
    const login = { email: this.email, password };
    if (!bootstrap) {
      await this.call(
        "/auth/register",
        "POST",
        { ...login, displayName },
        201,
      );
    }
    const result = await this.call("/auth/login", "POST", login);
    this.sessionId = result.sessionId;
    this.headers.Authorization = "Bearer " + result.accessToken;
    if (bootstrap) await this.call("/me", "PATCH", { displayName });
    expect((await this.call("/me")).displayName).toBe(displayName);
  }
  async workspace(company: string, names: string[]) {
    const org =
      "/organizations/" +
      (await this.call("/organizations", "POST", { name: company }, 201)).id;
    const paths: string[] = [];
    for (const name of names)
      paths.push(
        org +
          "/workspaces/" +
          (await this.call(org + "/workspaces", "POST", { name }, 201)).id,
      );
    return paths;
  }
}
export class WorkspacePage {
  issues: string[] = [];
  constructor(readonly page: Page) {
    page.on("pageerror", (e) => this.issues.push(e.name));
    page.on("console", (m) => {
      if (m.type() === "error")
        this.issues.push(
          m.location().url.split("?")[0].split("#")[0].slice(0, 120) +
            " " +
            m
              .text()
              .replace(/[a-zA-Z0-9_-]{30,}/g, "[redacted]")
              .slice(0, 140),
        );
    });
    page.on("response", (r) => {
      if (r.status() >= 400)
        this.issues.push(r.status() + " " + new URL(r.url()).pathname);
    });
    page.on("requestfailed", (r) => {
      if (r.failure()?.errorText !== "net::ERR_ABORTED")
        this.issues.push(new URL(r.url()).pathname);
    });
  }
  async enter(root: string) {
    const [, , org, , space] = root.split("/");
    await this.page.goto("/workspaces/" + org + "/" + space + "/members");
    await expect(
      this.page.getByRole("heading", { name: "Members", exact: true }),
    ).toBeVisible();
  }
  async open(name: string) {
    await this.page.getByRole("link", { name, exact: true }).click();
    await expect(
      this.page.getByRole("heading", { name, exact: true }).first(),
    ).toBeVisible();
  }
  async capture(name: string) {
    if (process.env.NEXUS_QA_CAPTURE === "yes")
      await this.page.screenshot({
        path: "test-results/nexora/" + name + ".png",
        animations: "disabled",
      });
  }
}
type Team = {
  people: Record<string, Client>;
  ui: WorkspacePage;
  restart: () => Promise<void>;
  logs: () => string;
};
type Server = Pick<Team, "restart" | "logs">;
export const test = base.extend<{}, { team: Team; server: Server }>({
  server: [
    async ({}, use) => {
      const env = {
        ...process.env,
        SPRING_PROFILES_ACTIVE: "dev",
        SERVER_PORT: "8196",
        SERVER_ADDRESS: "127.0.0.1",
        SPRING_DATASOURCE_URL: process.env.NEXUS_TEST_URL,
        POSTGRES_USER: "nexus_test",
        POSTGRES_PASSWORD: process.env.NEXUS_TEST_PASSWORD,
        NEXUS_ADMIN_EMAIL: "platform.nexora@example.com",
        NEXUS_ADMIN_PASSWORD: process.env.NEXUS_E2E_PASS,
        JWT_SIGNING_KEY: randomBytes(32).toString("base64"),
        NEXUS_VAULT_KEY: randomBytes(32).toString("base64"),
        APP_ALLOWED_ORIGIN: "http://127.0.0.1:5196",
        NEXUS_SANDBOX_ORIGIN: "http://127.0.0.1:8197",
        NEXUS_TRUSTED_LOCAL_ORIGINS:
          process.env.NEXUS_QA === "local-integration"
            ? process.env.NEXUS_TRUSTED_LOCAL_ORIGINS
            : "",
      };
      if (
        !/^jdbc:postgresql:\/\/127\.0\.0\.1:\d+\/postgres$/.test(
          env.SPRING_DATASOURCE_URL || "",
        ) ||
        !env.POSTGRES_PASSWORD
      )
        throw Error("Isolated PostgreSQL required");
      let child: ChildProcess | undefined,
        output = "";
      async function stop() {
        if (child && child.exitCode === null && child.signalCode === null) {
          const done = once(child, "exit");
          child.kill();
          await done;
        }
      }
      async function restart() {
        await stop();
        const probe = createServer();
        probe.listen(8196, "127.0.0.1");
        await once(probe, "listening");
        probe.close();
        await once(probe, "close");
        child = spawn(
          "java",
          [
            "-jar",
            "../backend/nexus-server/target/nexus-server-0.0.1-SNAPSHOT.jar",
          ],
          { env, windowsHide: true },
        );
        for (const stream of [child.stdout, child.stderr])
          stream?.on("data", (chunk) => (output += chunk));
        await expect
          .poll(
            async () => {
              try {
                return (await fetch("http://127.0.0.1:8196/actuator/health"))
                  .status;
              } catch {
                return 0;
              }
            },
            { timeout: 110000 },
          )
          .toBe(200);
      }
      try {
        await restart();
        await use({ restart, logs: () => output });
      } finally {
        await stop();
      }
    },
    { scope: "worker", timeout: 140000 },
  ],
  team: [
    async ({ browser, playwright, server }, use) => {
      const people: Record<string, Client> = {};
      const actors = [
        "Platform Administrator",
        "Ananya Sharma",
        "David Thomas",
        "Rahul Verma",
        "Priya Reddy",
        "Sneha Patel",
        "Vertex Administrator",
      ];
      for (const [i, name] of actors.entries()) {
        const client = new Client(
          await playwright.request.newContext(),
          i === 0
            ? "platform.nexora@example.com"
            : name.split(" ")[0].toLowerCase() +
                "." +
                randomUUID().slice(0, 8) +
                "@example.com",
        );
        await client.session(name, i === 0);
        people[name.split(" ")[0]] = client;
      }
      const context = await browser.newContext({
        baseURL: "http://127.0.0.1:5196",
        storageState: await people.Ananya.context.storageState(),
      });
      await context.addInitScript((id) =>
        sessionStorage.setItem("nexus-session", id), people.Ananya.sessionId,
      );
      const ui = new WorkspacePage(await context.newPage());
      await use({ people, ui, ...server });
      await context.close();
      for (const c of Object.values(people)) await c.context.dispose();
    },
    { scope: "worker", timeout: 90000 },
  ],
});
export { expect };
