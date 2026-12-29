import { test, expect, type Page } from "@playwright/test";
import { randomUUID } from "node:crypto";
const password = randomUUID();
async function capture(page: Page, name: string) {
  if (process.env.NEXUS_CAPTURE_DEMO !== "yes") return;
  const focus =
    name === "01-explorer"
      ? page.getByTestId("response-body")
      : name === "03-comparison"
        ? page.getByText("Web Portal · Portal Team")
        : name === "04-governance"
          ? page.getByRole("status")
          : page.getByTestId("pass_rate");
  await focus.evaluate((element) =>
    element.scrollIntoView({ block: "center", behavior: "instant" }),
  );
  await page.screenshot({
    path: "test-results/demo/" + name + ".png",
    animations: "disabled",
    mask: [page.locator("aside footer")],
  });
}
async function register(page: Page, email: string, name: string) {
  await page.goto("/register");
  await page.getByLabel("Display name").fill(name);
  await page.getByLabel("Email address").fill(email);
  await page.getByPlaceholder("At least 12 characters").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("status")).toHaveText("Account created. Sign in to continue.");
  await page.getByLabel("Email address").fill(email);
  await page.getByPlaceholder("Enter your password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(
    page.getByRole("heading", { name: "Create your organization" }),
  ).toBeVisible();
}
async function create(page: Page, type: string, name: string) {
  await page
    .getByRole("button", {
      name: type === "workspace" ? "New workspace" : "Create organization",
    })
    .click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox").fill(name);
  await expect(dialog.locator("input:invalid")).toHaveCount(0);
  await dialog.getByRole("button", { name: "Create " + type }).click();
  await expect(dialog).toBeHidden();
}
test("isolate a private workspace, invite a viewer and revoke access", async ({
  page,
  browser,
}) => {
  const email = "theo." + randomUUID().slice(0, 6) + "@example.invalid";
  await register(
    page,
    "mina." + randomUUID().slice(0, 6) + "@example.invalid",
    "Mina Patel",
  );
  await create(page, "organization", "Orbit");
  await create(page, "workspace", "Private");
  await expect(page.getByText("Mina Patel (you)")).toBeVisible();
  const hidden = page.url();
  await page.getByRole("link", { name: "Workspaces" }).click();
  await create(page, "workspace", "Shared");
  await page.getByRole("link", { name: "API Explorer" }).click();
  await page
    .getByLabel("Request URL")
    .fill("http://127.0.0.1:8197/api/v1/products/1");
  await page.getByRole("button", { name: "Send request" }).click();
  await expect(page.getByTestId("response-body")).toContainText(
    "Lunar notebook",
  );
  await capture(page, "01-explorer");
  await page.getByRole("link", { name: "Collections" }).click();
  await page.getByRole("button", {name:"New collection"}).click();
  await page.getByLabel("Collection name").fill("Sandbox");
  await page.getByLabel("Base URL").fill("http://127.0.0.1:8197");
  await page.getByRole("button", {name:"Add request"}).click();
  await page.getByLabel("Request name").fill("Product");
  await page.getByLabel("Endpoint").fill("/api/v1/products/1");
  await page.getByRole("button", {name:"Add parameter"}).click();
  await page.getByLabel("Parameter key 1").fill("demo");
  await page.getByLabel("Parameter value 1").fill("1");
  await expect(page.getByLabel("Endpoint")).toHaveValue("/api/v1/products/1?demo=1");
  await page.getByRole("button", {name:"Remove parameter"}).click();
  await page.getByLabel("Base URL").fill("http://localhost:54321");
  await page.getByRole("button",{name:"Send",exact:true}).click();
  await expect(page.getByText(/Request blocked/)).toBeVisible();
  await page.getByLabel("Base URL").fill("http://127.0.0.1:8197");
  await page.getByRole("button",{name:"Send",exact:true}).click();
  await expect(page.getByRole("region",{name:"Response"})).toContainText("Lunar notebook");
  await expect(page.getByRole("button",{name:"Run collection"})).toBeDisabled();
  await page.getByRole("button", { name: "Save", exact:true }).click();
  await expect(page.getByText("Document saved")).toBeVisible();
  await page.getByRole("button", { name: "Run collection" }).click();
  await expect(page.getByRole("region",{name:"Run results"}).first()).toContainText("HTTP 200");
  await page.getByRole("button",{name:"New environment"}).click();
  await page.getByLabel("Environment name").fill("Isolated");
  await page.getByLabel("Base URL").fill("http://localhost:54321");
  await page.getByRole("button",{name:"Save",exact:true}).click();
  await expect(page.getByText("Document saved")).toBeVisible();
  await page.getByLabel("Open saved document").selectOption({label:"Sandbox (collection)"});
  await expect(page.getByText("Target: http://localhost:54321/api/v1/products/1")).toBeVisible();
  await page.getByRole("combobox",{name:"Environment",exact:true}).selectOption("");
  await expect(page.getByText("Target: http://127.0.0.1:8197/api/v1/products/1")).toBeVisible();
  await page.getByRole("link", { name: "Test Suites" }).click();
  await page.getByRole("button", { name: "Save suite" }).click();
  await expect(page.getByText("Suite saved")).toBeVisible();
  await page.getByRole("button", { name: "Run saved suite" }).click();
  await expect(page.getByText("2 passed · 0 failed · 0 skipped")).toBeVisible();
  await page.getByRole("link", { name: "Monitoring" }).click();
  const schedule = page.getByLabel("Schedule definition");
  await schedule.fill(
    (await schedule.inputValue()).replace(":8081/", ":8197/"),
  );
  await page.getByRole("button", { name: "Create schedule" }).click();
  await expect(
    page.getByRole("button", { name: "Product health" }),
  ).toBeVisible();
  await expect(async () => {
    await page.getByRole("button", { name: "Refresh history" }).click();
    await expect(page.getByText(/Healthy · 200/).first()).toBeVisible({
      timeout: 1500,
    });
  }).toPass({ timeout: 25000 });
  await page.getByRole("link", { name: "Dashboard" }).click();
  await expect(page.getByTestId("pass_rate")).toContainText("100%");
  await expect(page.getByTestId("availability")).toContainText("100%");
  await capture(page, "02-dashboard");
  const download = page.waitForEvent("download");
  await page.getByRole("button", { name: "Export CSV" }).click();
  expect((await download).suggestedFilename()).toContain(".csv");
  await page.getByRole("link", { name: "API Registry" }).click();
  await page.getByRole("button", { name: "Register API" }).click();
  await page.getByLabel("API name").fill("Users");
  await page.getByLabel("Owner").fill("Team Orbit");
  await page.getByLabel("Base URL").fill("https://example.invalid");
  await page.getByRole("button", { name: "Save API" }).click();
  await page.getByRole("button", { name: /Users.*Team Orbit/ }).click();
  for (const version of ["v1", "v2-breaking"]) {
    await page.getByRole("button", { name: "Import version" }).click();
    await page
      .getByLabel("JSON or YAML")
      .setInputFiles("../mock-specifications/users/" + version + ".yaml");
    await expect(page.getByText("GET /users/me")).toBeVisible();
    await page.getByRole("button", { name: "Save candidate" }).click();
    await expect(page.getByRole("dialog")).toBeHidden();
    if (version === "v1") {
      page.once("dialog", (d) => d.accept());
      await page.getByRole("button", { name: "Promote" }).click();
      await expect(page.getByText("Approved baseline")).toBeVisible();
    }
  }
  await expect(
    page.getByRole("article").filter({ hasText: "v1" }),
  ).toContainText("Approved baseline");
  await page.getByRole("button", { name: "Dependency Explorer" }).click();
  await page.getByRole("button", { name: "New consumer" }).click();
  await page.getByLabel("Consumer name").fill("Web Portal");
  await page.getByLabel("Consumer owner").fill("Portal Team");
  await page.getByRole("button", { name: "Save consumer" }).click();
  await page.getByRole("button", { name: "Map dependency" }).click();
  await page.getByLabel("Dependency level").selectOption("RESPONSE_FIELD");
  await page.getByLabel("Endpoint path").fill("/users/me");
  await page
    .getByRole("textbox", { name: "Response field", exact: true })
    .fill("email");
  await page.getByRole("button", { name: "Save dependency" }).click();
  await expect(
    page.locator(".react-flow__node").filter({ hasText: "Web Portal" }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Contract Analysis" }).click();
  await page.getByRole("button", { name: "Compare versions" }).click();
  await expect(page.getByText("Web Portal · Portal Team")).toBeVisible();
  await expect(page.getByText("Exact", { exact: true })).toBeVisible();
  await expect(page.locator(".monaco-diff-editor")).toBeVisible();
  await capture(page, "03-comparison");
  await page.getByLabel("Severity").selectOption("COMPATIBLE");
  await expect(page.getByText("No findings for this selection.")).toBeVisible();
  await page.getByRole("button", { name: "Governance" }).click();
  await page.getByRole("button", { name: "Run release check" }).click();
  await expect(page.getByRole("status")).toContainText("FAIL");
  await capture(page, "04-governance");
  await page.getByText("Record exception or migration plan").click();
  await page.getByLabel("Reason or plan").fill("Synthetic consumer migrated");
  await page.getByRole("button", { name: "Record evidence" }).click();
  await expect(
    page.getByText("Recorded. Run a fresh release check."),
  ).toBeVisible();
  await page.getByRole("button", { name: "Run release check" }).click();
  await expect(
    page.getByText("PASS · Covered by a time-limited exception"),
  ).toBeVisible();
  await page.getByLabel("Token name").fill("Local build");
  await page.getByRole("button", { name: "Issue token" }).click();
  await expect(page.getByLabel("New CI token")).toHaveValue(/^nx_/);
  await page.getByRole("button", { name: "Close", exact: true }).click();
  page.once("dialog", (d) => d.accept());
  await page.getByRole("button", { name: "Revoke token" }).click();
  await expect(page.getByText("Revoked", { exact: true })).toBeVisible();
  await page.getByRole("link", { name: "Members", exact: true }).click();
  const other = await browser.newPage({ baseURL: new URL(page.url()).origin });
  await register(other, email, "Theo Park");
  await page.getByRole("button", { name: "Invite member" }).click();
  await page.getByLabel("Email address").fill(email);
  await page.getByRole("button", { name: "Send invitation" }).click();
  await expect(page.getByText(/Invitation sent/)).toBeVisible();
  await other.reload();
  await expect(other.getByRole("button",{name:"Accept invitation"})).toBeVisible();
  await other.getByRole("button",{name:"Close",exact:true}).click();
  await other.getByRole("button",{name:"Invitations (1)"}).click();
  await other.getByRole("button", { name: "Decline" }).click();
  await expect(other.getByRole("button", { name: "Invitations (0)" })).toBeVisible();
  await page.reload();
  await page.getByText(/Invitation history/).click();
  await expect(page.getByText(/Declined/)).toBeVisible();
  await page.getByRole("button", { name: "Invite again" }).click();
  await expect(page.getByLabel("Email address")).toHaveValue(email);
  await page.getByRole("button", { name: "Send invitation" }).click();
  await expect(page.getByText(/Invitation sent/)).toBeVisible();
  await other.reload();
  await other.getByRole("button", { name: "Accept invitation" }).click();
  await expect(other.getByText("Theo Park (you)")).toBeVisible();
  await expect(
    other.getByRole("button", { name: "Invite member" }),
  ).toHaveCount(0);
  await other.goto(hidden);
  await expect(
    other.getByRole("heading", { name: "Workspaces" }),
  ).toBeVisible();
  await expect(other.getByRole("link", { name: /Private/ })).toHaveCount(0);
  await page.reload();
  await page.getByRole("button", { name: "Manage " + email }).click();
  await page.getByRole("combobox", { name: "Role" }).selectOption("DEVELOPER");
  await page.getByRole("button", { name: "Save role" }).click();
  await expect(page.locator(".badge").filter({hasText: /^Developer$/})).toBeVisible();
  await page.screenshot({ path: test.info().outputPath("members.png") });
  await page.getByRole("button", { name: "Manage " + email }).click();
  page.once("dialog", (d) => d.accept());
  await page.getByRole("button", { name: "Remove member" }).click();
  await expect(page.getByText("Theo Park")).toHaveCount(0);
  await other.reload();
  await expect(other.getByText("No workspaces yet")).toBeVisible();
  await other.close();
  await page.getByRole("link", { name: "Activity" }).click();
  await expect(page.getByText("Member Removed")).toBeVisible();
  await page.getByRole("button", { name: "Dark mode" }).click();
  await page.setViewportSize({ width: 390, height: 844 });
  await page.getByRole("button", { name: "Open menu" }).click();
  await page.getByRole("link", { name: "My profile" }).click();
  await page.getByLabel("Display name").fill("Mina P");
  await page.getByRole("button", { name: "Save profile" }).click();
  await expect(page.getByText("Profile updated.")).toBeVisible();
  await page.getByRole("button", { name: "Open menu" }).click();
  await page.getByRole("button", { name: "Sign out" }).click();
  await expect(
    page.getByRole("heading", { name: "Welcome back" }),
  ).toBeVisible();
});

test("platform admin reviews accounts without implicit workspace access", async ({
  page,
}) => {
  await page.goto("/login");
  await page.getByLabel("Email address").fill("owner@example.invalid");
  await page
    .getByPlaceholder("Enter your password")
    .fill(process.env.NEXUS_E2E_PASS!);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(
    page.getByRole("heading", { name: "Create your organization" }),
  ).toBeVisible();
  await page.getByRole("link", { name: "Accounts" }).click();
  await expect(
    page.getByText("owner@example.invalid · Super Admin"),
  ).toBeVisible();
  await page.getByLabel("API name").fill("Local test API");
  await page.getByLabel("Local origin").fill("http://localhost:54321");
  await page.getByRole("button", { name: "Approve API" }).click();
  await expect(page.getByText("Local test API")).toBeVisible();
  page.once("dialog", dialog => dialog.accept());
  await page.getByRole("button", { name: "Remove approval" }).click();
  await expect(page.getByText("Local test API")).toHaveCount(0);
  await page.getByRole("link", { name: "Platform audit" }).click();
  await expect(page.getByText("Bootstrap", { exact: true })).toBeVisible();
});
