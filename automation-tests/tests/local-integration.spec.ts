import { test, expect, sandbox } from "./nexora.fixture";

test("trusted local health and sandbox from an isolated workspace", async ({
  team: { people, ui },
}) => {
  const target = process.env.NEXUS_LOCAL_HEALTH_URL;
  if (!target || !target.startsWith("http://localhost:5000/"))
    throw Error("Explicit local health URL required");
  const [engineering, qa, governance] = await people.Ananya.workspace(
    "Integration QA",
    ["Backend API Testing", "Quality Assurance", "API Governance"],
  );
  expect(new Set([engineering, qa, governance]).size).toBe(3);
  for (const [actor, role] of Object.entries({
    David: "WORKSPACE_ADMIN",
    Rahul: "DEVELOPER",
    Priya: "QA_ENGINEER",
    Sneha: "VIEWER",
  })) {
    const invite = await people.Ananya.call(
      engineering + "/invitations",
      "POST",
      {
        email: people[actor].email,
        role,
      },
    );
    await people[actor].call("/invitations/accept", "POST", {
      id: invite.id,
    });
  }
  const request = (url: string) => ({
    method: "GET",
    url,
    headers: {},
    media: "application/json",
    body: "",
    timeout: 5000,
  });
  await people.Sneha.call(
    engineering + "/executions",
    "POST",
    request(target),
    403,
  );
  await people.Rahul.call(qa + "/executions", "GET", undefined, 404);
  await ui.enter(engineering);
  await ui.open("API Explorer");
  await ui.page.getByLabel("Request URL").fill(target);
  const response = ui.page.waitForResponse(
    (r) => r.url().endsWith("/executions") && r.request().method() === "POST",
  );
  await ui.page.getByRole("button", { name: "Send request" }).click();
  const result = await (await response).json();
  expect(result.status).toBe(200);
  expect(result.error).toBeNull();
  expect(result.bytes).toBe(Buffer.byteLength(result.body));
  expect(result.durationMs).toBeGreaterThanOrEqual(0);
  const actual = await (await ui.page.request.get(target)).json();
  const throughNexus = JSON.parse(result.body);
  expect(throughNexus.status).toEqual(actual.status);
  await expect(ui.page.getByTestId("response-body")).toBeVisible();
  const history = await people.Ananya.call(engineering + "/executions");
  expect(history.length).toBeGreaterThanOrEqual(1);
  const blocked = await people.Rahul.call(
    engineering + "/executions",
    "POST",
    request("http://localhost:5001/"),
  );
  expect(blocked.error).toBe("BLOCKED");
  const sandboxResult = await people.Rahul.call(
    engineering + "/executions",
    "POST",
    request(sandbox + "/products/1"),
  );
  expect(sandboxResult.status).toBe(200);
  const lib = engineering + "/library";
  await people.Ananya.call(lib, "PUT", {
    version: 1,
    kind: "environment",
    name: "Local Development",
    variables: { base_url: "http://localhost:5000" },
    items: [],
  });
  await people.Ananya.call(lib, "PUT", {
    version: 1,
    kind: "collection",
    name: "Health",
    variables: {},
    items: [
      {
        name: "Health",
        folder: "Read-only",
        variables: {},
        request: request(target),
      },
    ],
  });
  const runs = await people.Ananya.call(lib + "/run", "POST", {
    collection: "Health",
    environment: "Local Development",
  });
  expect(runs[0].status).toBe(200);
  const suites = engineering + "/suites";
  const suite = {
    name: "Smoke",
    kind: "smoke",
    tags: [],
    target: { collection: "Health", environment: "Local Development" },
    retries: 0,
    assertions: [{ type: "STATUS", path: "", expected: "200" }],
    format: "JSON",
    dataset: "",
  };
  await people.Ananya.call(suites, "PUT", suite);
  const passed = await people.Ananya.call(
    suites + "/run?name=Smoke",
    "POST",
    {},
  );
  expect(passed.passed).toBe(1);
  suite.assertions[0].expected = "404";
  await people.Ananya.call(suites, "PUT", suite);
  const failed = await people.Ananya.call(
    suites + "/run?name=Smoke",
    "POST",
    {},
  );
  expect(failed.failed).toBe(1);
  expect(failed.entries[0].check.reason).toBeTruthy();
});
