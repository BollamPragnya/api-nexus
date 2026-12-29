import { test, expect } from "@playwright/test";
import { spawnSync } from "node:child_process";
import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { createServer, type AddressInfo } from "node:net";

test("CI client allows compatible input and fails closed on errors and blocked changes", async ({
  request,
}) => {
  const root = "http://127.0.0.1:8196/api/v1";
  const csrf = await (await request.get(root + "/auth/csrf")).json();
  const headers: Record<string, string> = { "X-XSRF-TOKEN": csrf.token };
  const post = async (path: string, data: unknown) => {
    const result = await request.post(root + path, { data, headers });
    expect(result.ok(), path).toBeTruthy();
    return result.status() === 204 ? null : result.json();
  };
  const credentials = {
    email: randomUUID() + "@example.invalid",
    password: randomUUID(),
  };
  await post("/auth/register", {
    ...credentials,
    displayName: "CI demo",
  });
  headers.Authorization =
    "Bearer " + (await post("/auth/login", credentials)).accessToken;
  const org = await post("/organizations", { name: "Release suite" });
  const spaces = "/organizations/" + org.id + "/workspaces";
  const workspace = await post(spaces, { name: "CI" });
  const registry = spaces + "/" + workspace.id + "/apis";
  const api = await post(registry, {
    name: "Users",
    description: "Synthetic",
    baseUrl: "https://example.invalid",
    status: "ACTIVE",
    owner: "CI",
  });
  const path = registry + "/" + api.id;
  const fixtures = "../mock-specifications/";
  const v = await post(path + "/versions", {
    label: "v1",
    notes: "First baseline",
    document: {
      source: readFileSync(fixtures + "users/v1.yaml", "utf8"),
      format: "YAML",
    },
  });
  await post(path + "/versions/" + v.id + "/promote", {});
  const issued = await post(path + "/tokens", {
    name: "Synthetic build",
    days: 1,
  });
  const endpoint =
    root + "/ci/workspaces/" + workspace.id + "/apis/" + api.id + "/check";
  function run(
    candidate: string,
    expected: number,
    decision: string,
    url = endpoint,
  ) {
    const p = spawnSync(
      process.execPath,
      ["../infra/scripts/check-release.mjs", fixtures + candidate],
      {
        encoding: "utf8",
        timeout: 25000,
        env: {
          NEXUS_CHECK_URL: url,
          NEXUS_CI_TOKEN: issued.token,
          SystemRoot: process.env.SystemRoot,
        },
      },
    );
    expect(p.status, candidate).toBe(expected);
    expect(p.stdout.trim()).toBe(decision);
    expect((p.stdout + p.stderr).includes(issued.token)).toBe(false);
  }
  run("users/v1-compatible.yaml", 0, "PASS");
  run("invalid/malformed.json", 1, "");
  run("users/v2-breaking.yaml", 2, "FAIL");
  run("users/v1-review.yaml", 2, "REVIEW_REQUIRED");
  const socket = createServer();
  await new Promise<void>((resolve) => socket.listen(0, "127.0.0.1", resolve));
  const port = (socket.address() as AddressInfo).port;
  await new Promise<void>((resolve) => socket.close(() => resolve()));
  run("users/v1.yaml", 1, "", "http://127.0.0.1:" + port + "/unavailable");
  const revoked = await request.delete(root + path + "/tokens/" + issued.id, {
    headers,
  });
  expect(revoked.ok()).toBeTruthy();
  run("users/v1-compatible.yaml", 1, "");
});
