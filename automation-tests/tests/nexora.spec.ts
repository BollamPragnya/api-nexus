import { test, expect, sandbox } from "./nexora.fixture";
import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
test.describe.configure({ mode: "serial" });
let engineering: string, qa: string, release: string, vertex: string;
const input = (
  path: string,
  method = "GET",
  body = "",
  headers: Record<string, string> = {},
) => ({
  url: sandbox + path,
  method,
  body,
  headers,
  media: "application/json",
  timeout: 5000,
});
test("01 authenticated accounts and platform privileges", async ({
  team: { people: p },
}) => {
  expect((await p.Platform.call("/me")).role).toBe("SUPER_ADMIN");
  await p.Platform.call("/admin/accounts");
  await p.Ananya.call("/admin/accounts", "GET", undefined, 403);
  expect(Object.keys(p)).toHaveLength(7);
});
test("02 organization and workspace creation", async ({
  team: { people: p },
}) => {
  [engineering, qa, release] = await p.Ananya.workspace("Nexora Technologies", [
    "Backend Engineering",
    "Quality Assurance",
    "Release Management",
  ]);
  [vertex] = await p.Vertex.workspace("Vertex Labs", ["Vertex Engineering"]);
  expect((await p.Ananya.call("/organizations"))[0].role).toBe(
    "ORGANIZATION_ADMIN",
  );
  await p.Platform.call(engineering + "/members", "GET", undefined, 404);
});
test("03 invitations and role assignments", async ({ team: { people: p } }) => {
  for (const [person, role] of Object.entries({
    David: "WORKSPACE_ADMIN",
    Rahul: "DEVELOPER",
    Priya: "QA_ENGINEER",
    Sneha: "VIEWER",
  })) {
    const { id } = await p.Ananya.call(engineering + "/invitations", "POST", {
      email: p[person].email,
      role,
    });
    await p[person].call("/invitations/accept", "POST", { id });
    await p[person].call("/invitations/accept", "POST", { id }, 404);
    expect(
      (
        await p[person].call(
          engineering.split("/workspaces")[0] + "/workspaces",
        )
      )[0].role,
    ).toBe(role);
  }
  await p.Sneha.call("/invitations/accept", "POST", { id: "invalid" }, 400);
});
test("04 tenant and workspace boundaries", async ({ team: { people: p } }) => {
  const doc = {
    version: 1,
    name: "Vertex only",
    kind: "collection",
    items: [],
    variables: {},
  };
  await p.Vertex.call(vertex + "/library", "PUT", doc);
  for (const path of [vertex, qa, release])
    await p.Rahul.call(path + "/library", "GET", undefined, 404);
  await p.Vertex.call(engineering + "/members", "GET", undefined, 404);
  await p.Sneha.call(engineering + "/library", "PUT", doc, 403);
  await p.Sneha.call(engineering + "/executions", "POST", input("/users"), 403);
  await p.David.call(
    engineering + "/invitations",
    "POST",
    { role: "WORKSPACE_ADMIN", email: "other@example.com" },
    403,
  );
  await p.Priya.call(engineering + "/invitations", "GET", undefined, 403);
  await p.David.call(engineering + "/invitations");
});
test("05 switch workspaces and verify persisted membership", async ({
  team: { ui },
}) => {
  await ui.enter(engineering);
  const picker = ui.page.getByRole("combobox", {
    name: "Workspace",
    exact: true,
  });
  for (const target of [qa, release, engineering]) {
    await picker.selectOption(target.split("/").pop()!);
    await expect(ui.page).toHaveURL(
      new RegExp(target.split("/").pop() + "/members"),
    );
  }
  await expect(ui.page.getByText("Rahul Verma", { exact: true })).toBeVisible();
  await ui.page.getByLabel("Search members").fill("absent user");
  await expect(
    ui.page.getByText("No members match your search."),
  ).toBeVisible();
  await ui.page.getByLabel("Search members").fill("");
  await ui.capture("team");
});
let bearer: string;
test("06 Explorer request parameters and live CRUD", async ({
  team: { ui, people: p },
}) => {
  await ui.open("API Explorer");
  const page = ui.page;
  await page.getByLabel("Request URL").fill(sandbox + "/products/{id}");
  await page.getByText("Parameters and headers", { exact: true }).click();
  for (const [name, values] of Object.entries({
    params: { id: "1" },
    query: { mode: "qa" },
    headers: { "X-QA": "nexora" },
  }))
    await page.locator('[name="' + name + '"]').fill(JSON.stringify(values));
  const receipt = page.waitForResponse(
    (r) => r.url().endsWith("/executions") && r.request().method() === "POST",
  );
  await page.getByRole("button", { name: "Send request" }).click();
  const reply = await receipt,
    wire = reply.request().postDataJSON(),
    result = await reply.json();
  expect(wire.url).toBe(sandbox + "/products/1?mode=qa");
  expect(wire.headers["X-QA"]).toBe("nexora");
  expect(result.bytes).toBe(Buffer.byteLength(result.body));
  expect(result.durationMs).toBeGreaterThanOrEqual(0);
  expect(JSON.parse(result.body)).toEqual(
    await (await page.request.get(sandbox + "/products/1")).json(),
  );
  await expect(page.getByTestId("response-body")).toContainText(
    '"priceCents": 850',
  );
  await page.getByRole("button", { name: "View raw" }).click();
  await expect(page.getByTestId("response-body")).toHaveText(result.body);
  await ui.capture("explorer");
  const send = async (
    path: string,
    method: string,
    status: number,
    data?: unknown,
  ) => {
    const response = await p.Priya.call(
      engineering + "/executions",
      "POST",
      input(path, method, data ? JSON.stringify(data) : ""),
    );
    expect(response.status, method + " " + path).toBe(status);
    return response;
  };
  for (const name of ["users", "orders", "products"])
    await send("/" + name, "GET", 200);
  expect((await send("/users", "HEAD", 200)).bytes).toBe(0);
  await send("/products", "OPTIONS", 200);
  const created = JSON.parse(
    (
      await send("/products", "POST", 201, {
        name: "Nexora bag",
        priceCents: 700,
      })
    ).body,
  );
  const path = "/products/" + created.id;
  await send(path, "PUT", 200, { name: "Nexora bag", priceCents: 990 });
  expect(JSON.parse((await send(path, "GET", 200)).body).priceCents).toBe(990);
  await send(path, "PATCH", 405, { priceCents: 111 });
  await send(path, "DELETE", 204);
  await send(path, "GET", 404);
  await send("/profile", "GET", 401);
  bearer = JSON.parse(
    (
      await send("/login", "POST", 200, {
        email: "orbit@example.invalid",
        password: "demo-only",
      })
    ).body,
  ).accessToken;
  const profile = await p.Priya.call(
    engineering + "/executions",
    "POST",
    input("/profile", "GET", "", { Authorization: "Bearer " + bearer }),
  );
  expect(JSON.parse(profile.body).email).toBe("orbit@example.invalid");
  const history = await p.Priya.call(engineering + "/executions");
  expect(history.length).toBeGreaterThanOrEqual(14);
  expect(JSON.stringify(history).includes(bearer)).toBe(false);
});
const collections = [
  "User Management APIs",
  "Product Management APIs",
  "Order Management APIs",
  "Authentication APIs",
  "Negative Testing APIs",
];
const item = (
  name: string,
  path: string,
  variables: Record<string, string> = {},
  headers: Record<string, string> = {},
) => ({
  name,
  folder: "Commerce/REST/Details",
  variables,
  request: { ...input(path, "GET", "", headers), url: "{{base}}" + path },
});
test("07 library, three environments, secret references and precedence", async ({
  team: { people: p },
}) => {
  const library = engineering + "/library";
  const put = (
    kind: string,
    name: string,
    variables: Record<string, string>,
    items: unknown[] = [],
  ) =>
    p.Ananya.call(library, "PUT", { kind, name, variables, items, version: 1 });
  await put("workspace", "default", {
    base: sandbox,
    userId: "1",
    productId: "1",
    code: "400",
  });
  for (const env of ["Local", "Development", "QA"])
    await put("environment", env, { base: sandbox, code: "403" });
  await p.Ananya.call(library + "/secrets", "PUT", {
    name: "bearer",
    value: bearer,
  });
  for (const [index, path] of [
    "/users/{{userId}}",
    "/products/{{productId}}",
    "/orders/1",
    "/profile",
    "/simulate/400",
  ].entries()) {
    const saved = item(
      "Details",
      path,
      {},
      index === 3 ? { Authorization: "Bearer @secret:bearer" } : {},
    );
    if (index === 3) {
      await p.Ananya.call(
        library,
        "PUT",
        {
          kind: "collection",
          name: "Rejected secret host",
          variables: {},
          items: [saved],
          version: 1,
        },
        400,
      );
      saved.request.url = sandbox + path;
    }
    await put("collection", collections[index], {}, [saved]);
  }
  const run = (collection: string, environment = "") =>
    p.Ananya.call(library + "/run", "POST", { collection, environment });
  for (const [i, name] of collections.entries())
    expect((await run(name, "Local"))[0].status).toBe(i === 4 ? 400 : 200);
  const tests = [
    item("Default", "/simulate/{{code}}"),
    item("Request", "/simulate/{{code}}", { code: "404" }),
  ];
  const probe = "Precedence";
  await put("collection", probe, {}, tests);
  expect((await run(probe))[0].status).toBe(400);
  await put("collection", probe, { code: "401" }, tests);
  expect((await run(probe))[0].status).toBe(401);
  expect(
    (await run(probe, "QA")).map((r: { status: number }) => r.status),
  ).toEqual([403, 404]);
  for (const suffix of ["", "/history"])
    expect(
      JSON.stringify(await p.Ananya.call(library + suffix)).includes(bearer),
    ).toBe(false);
});
test("08 search, export and reimport a nested collection", async ({
  team: { ui, people: p },
}) => {
  await ui.open("Collections");
  const page = ui.page;
  await page.getByLabel("Search library").fill("Precedence");
  await page.getByText("collection · Precedence").click();
  await page.getByRole("button", { name: "Move up" }).last().click();
  const saved = page.waitForResponse(
    (r) => r.request().method() === "PUT" && r.url().endsWith("/library"),
  );
  await page.getByRole("button", { name: "Save", exact:true }).click();
  expect((await saved).status()).toBe(200);
  const docs = await p.Ananya.call(engineering + "/library");
  const ordered = docs.find((d: { name: string }) => d.name === "Precedence");
  expect(ordered.items.map((i: { name: string }) => i.name)).toEqual([
    "Request",
    "Default",
  ]);
  await page.getByLabel("Search library").fill("Authentication APIs");
  await page.getByText("collection · Authentication APIs").click();
  const href = await page.getByText("Export JSON").getAttribute("href");
  const text = decodeURIComponent(href!.split(",")[1]);
  expect(text.includes(bearer)).toBe(false);
  expect(text).toContain("@secret:bearer");
  const copy = { ...JSON.parse(text), name: "Auth round trip" };
  await page.locator('input[type="file"]').setInputFiles({
    name: "copy.json",
    mimeType: "application/json",
    buffer: Buffer.from(JSON.stringify(copy)),
  });
  await expect(page.getByLabel("Library document")).toHaveValue(
    /Auth round trip/,
  );
  await page.getByRole("button", { name: "Save", exact:true }).click();
  await expect(page.getByText("Document saved")).toBeVisible();
  await page.getByLabel("Search library").fill("Auth round trip");
  await expect(page.getByText("collection · Auth round trip")).toBeVisible();
});
const rule = (type: string, expected: string, path = "") => ({
  type,
  path,
  expected,
});
const all = [
  rule("STATUS", "200"),
  rule("TIME_MS", "5000"),
  rule("SIZE", "1024"),
  rule("HEADER", "application/json", "Content-Type"),
  rule("BODY", "Lunar notebook"),
  rule("JSON_PATH", "850", "$.priceCents"),
  rule("SCHEMA", JSON.stringify({ type: "object", required: ["priceCents"] })),
];
const suiteNames = [
  "Smoke",
  "Functional",
  "Regression",
  "Negative",
  "Authentication",
  "Data-Driven",
];
test("09 seven checks, six suites, JSON and CSV runs", async ({
  team: { people: p },
}) => {
  const url = engineering + "/suites";
  for (const [i, title] of suiteNames.entries()) {
    const name = title + " Test Suite";
    const target = {
      collection: collections[[0, 1, 2, 4, 3, 1][i]],
      environment: "Local",
    };
    const doc = {
      name,
      kind: [
        "smoke",
        "functional",
        "regression",
        "negative",
        "collection",
        "data-driven",
      ][i],
      tags: ["commerce"],
      target,
      retries: 1,
      assertions: i === 1 ? all : [rule("STATUS", i === 3 ? "400" : "200")],
      format: "JSON",
      dataset: i === 5 ? '[{"productId":"1"},{"productId":"1"}]' : "",
    };
    const run = async () => {
      await p.Ananya.call(url, "PUT", doc);
      return p.Ananya.call(
        url + "/run?name=" + encodeURIComponent(name),
        "POST",
        {},
      );
    };
    const good = await run();
    expect(
      good.entries.filter(
        (x: { check: { outcome: string } }) => x.check.outcome !== "PASSED",
      ),
    ).toEqual([]);
    expect(good.passed).toBe(i === 5 ? 2 : i === 1 ? 7 : 1);
    if (i === 5) {
      doc.format = "CSV";
      doc.dataset = "productId\n1\n9999";
      const bad = await run();
      expect([bad.passed, bad.failed, bad.entries[1].attempts]).toEqual([
        1, 1, 2,
      ]);
      expect(bad.entries[1].check.reason).toBeTruthy();
      expect(await p.Ananya.call(url + "/history/" + bad.id)).toEqual(
        bad.entries,
      );
    }
  }
});
test("10 compare persisted executions in the UI", async ({ team: { ui } }) => {
  await ui.open("Test Suites");
  const selects = ui.page.locator("main select");
  await selects.nth(0).selectOption({ index: 2 });
  await selects.nth(1).selectOption({ index: 1 });
  await expect(ui.page.getByText(/Second run minus first/)).toContainText(
    "1 failed",
  );
  await expect(ui.page.getByText(/Expectation unmet/).first()).toBeVisible();
  await ui.capture("runs");
});
const products: Record<string, string> = {};
let apiPath: string;
const sources: Record<string, string> = {};
const servicePaths: Record<string, string> = {};
test("11 four APIs, immutable baseline, checksums and invalid upload", async ({
  team: { people: p },
}) => {
  const root = engineering + "/apis";
  for (const name of ["Product", "User", "Order", "Authentication"]) {
    const metadata = {
      name: name + " Service",
      owner: "Backend Engineering",
      description: "Nexora commerce",
      baseUrl: sandbox,
      status: "ACTIVE",
    };
    const id = (await p.Rahul.call(root, "POST", metadata, 201)).id;
    const path = root + "/" + id;
    servicePaths[name] = path;
    await p.Vertex.call(path + "/versions", "GET", undefined, 404);
    const folder = (
      { Product: "products", User: "sandbox/users", Order: "orders" } as Record<
        string,
        string
      >
    )[name];
    const source = folder
      ? readFileSync("../mock-specifications/" + folder + "/v1.yaml", "utf8")
      : `openapi: 3.0.3
info: {title: Authentication, version: '1'}
paths:
  /api/v1/profile:
    get:
      responses:
        '200': {description: Current fictional profile}
        '401': {description: Missing sandbox session}
`;
    const upload = async (label: string, source: string) => {
      const version = await p.Rahul.call(
        path + "/versions",
        "POST",
        { label, notes: "QA", document: { source, format: "YAML" } },
        201,
      );
      expect(version.checksum).toBe(
        createHash("sha256").update(source).digest("hex"),
      );
      return version.id;
    };
    const base = await upload("v1", source);
    await p.Rahul.call(
      path + "/versions/" + base + "/promote",
      "POST",
      {},
      403,
    );
    await p.Ananya.call(path + "/versions/" + base + "/promote", "POST", {});
    if (name === "Product") {
      apiPath = path;
      products.v1 = base;
      sources.v1 = source;
      for (const v of [
        "v1-compatible",
        "v2-breaking",
        "v2-deprecated",
        "review",
      ]) {
        sources[v] =
          v === "review"
            ? source.replace(
                "name: {type: string}",
                "name: {type: string, maxLength: 20}",
              )
            : readFileSync(
                "../mock-specifications/products/" + v + ".yaml",
                "utf8",
              );
        products[v] = await upload(v, sources[v]);
      }
      await p.Rahul.call(
        path + "/versions",
        "POST",
        {
          label: "invalid",
          notes: "",
          document: { source: "{", format: "JSON" },
        },
        400,
      );
      expect(await p.Rahul.call(path + "/versions")).toHaveLength(5);
      expect((await p.Rahul.call(path + "/versions/" + base)).source).toBe(
        source,
      );
      await p.Rahul.call(
        path + "/versions/" + base,
        "PATCH",
        { label: "changed" },
        405,
      );
    }
  }
  expect(await p.Sneha.call(root)).toHaveLength(4);
});
test("12 exact, possible and unknown coverage with saved findings", async ({
  team: { people: p },
}) => {
  const compare = () =>
    p.Priya.call(apiPath + "/comparisons", "POST", {
      baseline: products.v1,
      candidate: products["v2-breaking"],
    });
  expect((await compare()).result.unknown).toHaveLength(1);
  const ids: Record<string, string> = {};
  for (const name of [
    "Customer Web Application",
    "Mobile Application",
    "Admin Portal",
    "Inventory Service",
  ]) {
    ids[name] = (
      await p.Rahul.call(engineering + "/apis/consumers", "POST", {
        name,
        owner: "Nexora",
      })
    ).id;
  }
  for (const [consumer, service, field] of [
    ["Customer Web Application", "Product", "priceCents"],
    ["Mobile Application", "Product", ""],
    ["Admin Portal", "Product", "name"],
    ["Admin Portal", "User", "email"],
    ["Inventory Service", "Order", "quantity"],
  ]) {
    const resource = service.toLowerCase() + "s";
    await p.Rahul.call(servicePaths[service] + "/dependencies", "POST", {
      consumerId: ids[consumer],
      path: "/api/v1/" + resource + "/{id}",
      kind: field ? "RESPONSE_FIELD" : "ENDPOINT",
      method: field ? "GET" : "",
      field,
      location: field ? "response" : "",
      status: field ? "200" : "",
    });
  }
  const report = await compare();
  expect(
    report.result.matches.map((m: { confidence: string }) => m.confidence),
  ).toEqual(["EXACT", "POSSIBLE"]);
  expect(report.result.matches[0].consumer).toBe("Customer Web Application");
  expect(await p.Sneha.call(apiPath + "/comparisons/" + report.id)).toEqual(
    report,
  );
  await p.Vertex.call(
    apiPath + "/comparisons/" + report.id,
    "GET",
    undefined,
    404,
  );
  for (const [candidate, severity] of [
    ["v1-compatible", "COMPATIBLE"],
    ["v2-deprecated", "WARNING"],
    ["review", "REVIEW_REQUIRED"],
  ]) {
    const saved = await p.Priya.call(apiPath + "/comparisons", "POST", {
      baseline: products.v1,
      candidate: products[candidate],
    });
    expect(saved.result.comparison.findings[0].severity).toBe(severity);
  }
});
test("13 persisted graph and version navigation", async ({ team: { ui } }) => {
  await ui.open("API Registry");
  await ui.page.getByRole("button", { name: /Product Service/ }).click();
  await ui.page.getByRole("button", { name: "Dependency Explorer" }).click();
  await expect(ui.page.locator(".react-flow__node")).toHaveCount(4);
  await expect(
    ui.page
      .locator(".react-flow__node")
      .filter({ hasText: "Mobile Application" }),
  ).toBeVisible();
  await ui.capture("dependencies");
  await ui.page.getByRole("button", { name: "Import version" }).click();
  const picker = ui.page.getByLabel("JSON or YAML");
  await picker.setInputFiles({
    name: "invalid.txt",
    mimeType: "text/plain",
    buffer: Buffer.from("invalid"),
  });
  await expect(ui.page.getByText("Choose JSON or YAML.")).toBeVisible();
  await picker.setInputFiles({
    name: "large.json",
    mimeType: "application/json",
    buffer: Buffer.alloc(1048577),
  });
  await expect(
    ui.page.getByText("Choose a nonempty file up to 1 MiB."),
  ).toBeVisible();
  await ui.page.getByRole("button", { name: "Close", exact: true }).click();
});
test("14 release authorization and exception", async ({
  team: { people: p },
}) => {
  const check = async (label: string) =>
    (
      await p.Priya.call(
        apiPath + "/versions/" + products[label] + "/check",
        "POST",
        {},
      )
    ).decision;
  expect(await check("v1-compatible")).toBe("PASS");
  expect(await check("v2-breaking")).toBe("FAIL");
  expect(await check("review")).toBe("REVIEW_REQUIRED");
  await p.Ananya.call(
    apiPath + "/versions/" + products["v2-breaking"] + "/promote",
    "POST",
    {},
    409,
  );
  await p.David.call(apiPath + "/evidence", "POST", {
    kind: "EXCEPTION",
    candidate: products["v2-breaking"],
    reason: "Temporary QA migration",
    days: 1,
  });
  expect(await check("v2-breaking")).toBe("PASS");
  expect(
    (await p.Ananya.call(apiPath + "/checks")).length,
  ).toBeGreaterThanOrEqual(5);
  expect(
    JSON.stringify(await p.Ananya.call(engineering + "/activity")),
  ).toContain("EXCEPTION_RECORDED");
});
const plan = (name: string, path: string) => ({
  name,
  kind: "HEALTH",
  target: sandbox + path,
  environment: "",
  intervalSeconds: 3600,
  expectedStatus: 200,
  timeout: 4000,
  latency: 3500,
  threshold: 3,
  retries: 0,
});
let recovery: string;
test("15 scheduled health, errors, empty, malformed and delayed", async ({
  team: { people: p },
}) => {
  test.setTimeout(130000);
  const root = release + "/jobs";
  const ids = new Map<string, number>();
  for (const [name, path, status] of [
    ["success", "/orders", 200],
    ...[400, 401, 403, 404, 429, 500].map((n) => [
      "error " + n,
      "/simulate/" + n,
      n,
    ]),
    ["empty", "/simulate/empty", 204],
    ["invalid", "/simulate/invalid-json", 200],
    ["slow", "/simulate/delay?ms=250", 200],
  ] as [string, string, number][]) {
    if (name === "slow") {
      await p.Ananya.call(root, "POST", plan(name, path), 400);
      const target = "Latency probe";
      await p.Ananya.call(release + "/library", "PUT", {
        version: 1,
        name: target,
        kind: "collection",
        variables: { base: sandbox },
        items: [item("Delay", path)],
      });
      const delayed = await p.Ananya.call(root, "POST", {
        ...plan(name, path),
        kind: "COLLECTION",
        target,
      });
      const latest = async () => p.Ananya.call(root + "/" + delayed);
      await expect
        .poll(async () => (await latest()).length, { timeout: 70000 })
        .toBe(1);
      const first = (await latest())[0];
      expect(first.ok).toBe(true);
      expect(first.duration_ms).toBeGreaterThanOrEqual(240);
      continue;
    }
    const id = await p.Ananya.call(root, "POST", plan(name, path));
    ids.set(id, status);
    if (status === 500) recovery = id;
  }
  for (const [id, status] of ids) {
    const get = () => p.Ananya.call(root + "/" + id);
    await expect
      .poll(async () => (await get()).length, { timeout: 70000 })
      .toBe(1);
    const [run] = await get();
    expect(run.status).toBe(status);
    expect(run.ok).toBe(status === 200);
  }
  const alerts = () => p.Ananya.call(root + "/notifications");
  const manual = root + "/" + recovery + "/run";
  await p.Ananya.call(manual, "POST", {});
  expect(await alerts()).toHaveLength(0);
  await p.Ananya.call(manual, "POST", {});
  expect(await alerts()).toHaveLength(1);
  expect((await alerts())[0].message).toContain("error 500");
  const send = (path: string) =>
    p.Ananya.call(release + "/executions", "POST", input("/simulate/" + path));
  expect((await send("empty")).bytes).toBe(0);
  const malformed = await send("invalid-json");
  expect(() => JSON.parse(malformed.body)).toThrow();
  expect((await send("delay?ms=250")).durationMs).toBeGreaterThanOrEqual(240);
});
test("16 dashboard arithmetic, workspace and date filters, JSON and CSV", async ({
  team: { people: p, ui },
}) => {
  const runs = await p.Ananya.call(engineering + "/suites/history");
  type Row = { passed: number; failed: number };
  const sum = (k: keyof Row) => runs.reduce((n: number, r: Row) => n + r[k], 0);
  expect([sum("passed"), sum("failed")]).toEqual([14, 1]);
  await ui.open("Dashboard");
  const metric = (name: string) => ui.page.getByTestId(name).locator("h2");
  await expect(metric("passed")).toHaveText("14");
  await expect(metric("failed")).toHaveText("1");
  await expect(
    ui.page.locator("p.line").filter({ hasText: "BREAKING" }),
  ).toContainText(/findings\s*·\s*2/);
  await expect(metric("pass_rate")).toHaveText(
    ((100 * sum("passed")) / (sum("passed") + sum("failed"))).toFixed(2) + "%",
  );
  await ui.enter(release);
  await ui.open("Dashboard");
  const history = await p.Ananya.call(release + "/executions");
  const latencies = history
    .map((x: { duration_ms: number }) => x.duration_ms)
    .sort((a: number, b: number) => a - b);
  const percentile = (f: number) => {
    const index = (latencies.length - 1) * f;
    return Number(
      (
        latencies[Math.floor(index)] +
        (latencies[Math.ceil(index)] - latencies[Math.floor(index)]) *
          (index % 1)
      ).toFixed(2),
    );
  };
  const availability = Number(((100 * 2) / 11).toFixed(2));
  await expect(metric("availability")).toHaveText(availability + "%");
  await expect(metric("requests")).toHaveText(String(history.length));
  await expect(metric("p50_ms")).toHaveText(String(percentile(0.5)));
  await expect(metric("p95_ms")).toHaveText(String(percentile(0.95)));
  await ui.capture("health-report");
  for (const format of ["JSON", "CSV"]) {
    const download = ui.page.waitForEvent("download");
    await ui.page.getByRole("button", { name: "Export " + format }).click();
    const content = readFileSync(await (await download).path(), "utf8");
    if (format === "JSON")
      expect(JSON.parse(content).health[0].availability).toBe(availability);
    else expect(content).toContain("health,1,availability," + availability);
  }
  const date = new Date(Date.now() - 35 * 86400000).toISOString().slice(0, 10);
  const stamp = new Date(Date.now() - 34 * 86400000).toISOString().slice(0, 10);
  await ui.page.getByLabel("From", { exact: true }).fill(date);
  await ui.page.getByLabel("Through").fill(stamp);
  await expect(metric("requests")).toHaveText("0");
});
test("17 UI navigation, theme, mobile and console", async ({
  team: { ui },
}) => {
  for (const tab of [
    "Roles",
    "Activity",
    "Settings",
    "Monitoring",
    "API Explorer",
    "Collections",
    "Test Suites",
    "Members",
  ]) {
    await ui.open(tab);
    if (tab === "Monitoring") {
      await expect(
        ui.page
          .locator("section")
          .filter({
            has: ui.page.getByRole("heading", { name: "Notifications" }),
          })
          .locator("p")
          .filter({ hasText: "error 500" }),
      ).toBeVisible();
      await ui.capture("monitoring");
    }
    if (tab === "Roles") {
      await expect(
        ui.page.getByText(/Register APIs, import versions/),
      ).toBeVisible();
      await expect(
        ui.page.getByText(/Manage collections and suites/),
      ).toBeVisible();
      await ui.capture("roles");
    }
  }
  await ui.page.getByRole("button", { name: "Dark mode" }).click();
  await ui.page.setViewportSize({ width: 390, height: 844 });
  await ui.page.getByRole("button", { name: "Open menu" }).click();
  await ui.page.getByRole("link", { name: "Dashboard" }).click();
  await expect(ui.page.getByTestId("availability")).toBeVisible();
  await ui.capture("mobile-dark");
  expect(
    await ui.page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
  console.log("QA browser diagnostics", ui.issues);
});
test("18 request bounds, concurrent requests, rate limit and redaction", async ({
  team: { people: p, logs },
}) => {
  const url = engineering + "/executions";
  const send = (data: unknown) => p.David.call(url, "POST", data);
  for (const dest of [
    "http://127.0.0.1:8080",
    "http://10.0.0.1",
    "https://example.invalid",
  ]) {
    expect((await send({ ...input("/"), url: dest })).error).toBe("BLOCKED");
  }
  expect((await send(input("/users", "POST", "x".repeat(1048577)))).error).toBe(
    "INVALID",
  );
  const concurrent = await Promise.all(
    Array.from({ length: 5 }, () =>
      p.David.context.post("http://127.0.0.1:8196/api/v1" + url, {
        headers: p.David.headers,
        data: input("/simulate/delay?ms=2000"),
      }),
    ),
  );
  expect(concurrent.map((r) => r.status()).sort()).toEqual([
    200, 200, 200, 200, 429,
  ]);
  for (let n = 8; n < 60; n++) await send(input("/simulate/empty"));
  await p.David.call(url, "POST", input("/users"), 429);
  expect(logs().includes(bearer)).toBe(false);
  expect(logs().includes(p.Ananya.headers.Authorization.split(" ")[1])).toBe(
    false,
  );
});
test("19 actual backend restart, persisted schedule and logout", async ({
  team: { people: p, restart },
}) => {
  test.setTimeout(190000);
  const root = release + "/jobs";
  const id = await p.Ananya.call(root, "POST", {
    ...plan("Recovery", "/products"),
    intervalSeconds: 60,
  });
  const history = () => p.Ananya.call(root + "/" + id);
  await expect
    .poll(async () => (await history()).length, { timeout: 30000 })
    .toBe(1);
  await restart();
  expect(await p.Ananya.call(root + "/" + recovery)).toHaveLength(3);
  await expect
    .poll(async () => (await history()).length, { timeout: 80000 })
    .toBe(2);
  const runs = await history();
  expect(runs[0].ok).toBe(true);
  expect(
    Date.parse(runs[0].started) - Date.parse(runs[1].started),
  ).toBeGreaterThanOrEqual(59000);
  await p.Sneha.call("/auth/logout", "POST", {}, 204);
  await p.Sneha.call("/me", "GET", undefined, 401);
});
test("20 browser diagnostics and secret field guards", async ({
  team: { people: p, ui },
}) => {
  expect.soft(ui.issues).toEqual([]);
  for (const key of ["bearer", "api-key", "Authorization"]) {
    const url = qa + "/library",
      data = {
        version: 1,
        kind: "environment",
        name: "Privacy check",
        variables: { [key]: "QA-MARKER-NOT-A-CREDENTIAL" },
        items: [],
      };
    const reply = await p.Ananya.context.put(
      "http://127.0.0.1:8196/api/v1" + url,
      { data, headers: p.Ananya.headers },
    );
    const visible = JSON.stringify(await p.Ananya.call(url)).includes(
      "QA-MARKER-NOT-A-CREDENTIAL",
    );
    expect
      .soft({ status: reply.status(), visible }, key)
      .toEqual({ status: 400, visible: false });
  }
});
