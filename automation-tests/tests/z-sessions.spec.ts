import { test, expect, type Page } from "@playwright/test";
import { randomUUID } from "node:crypto";

test("six roles in one Chrome context retain separate sessions", async ({ context, request }) => {
  test.setTimeout(150000);
  const api = request;
  const root = "/api/v1";
  const csrf = async () => (await (await api.get(root + "/auth/csrf")).json()).token;
  const roles = ["SUPER_ADMIN", "ORGANIZATION_ADMIN", "WORKSPACE_ADMIN", "DEVELOPER", "QA_ENGINEER", "VIEWER"];
  const tabs: Page[] = [];
  const emails: string[] = [];
  const sessions: {sessionId:string;accessToken:string}[] = [];
  async function post(path: string, data: object, index?: number) {
    const headers: Record<string,string> = {"X-XSRF-TOKEN":await csrf()};
    if (index !== undefined) headers.Authorization = "Bearer " + sessions[index].accessToken;
    const response = await api.post(root + path,{headers,data});
    expect(response.ok(), path + " " + response.status()).toBeTruthy();
    return response.status() === 204 ? null : response.json();
  }
  const active = (page:Page, i:number) => expect(page.locator(".foot")).toContainText(emails[i]);
  for (const [i, role] of roles.entries()) {
    const email = i ? randomUUID()+"@example.invalid" : "owner@example.invalid";
    const password = i ? randomUUID() : process.env.NEXUS_E2E_PASS!;
    emails.push(email);
    if(i){
      await post("/auth/register",{email,password,displayName:"Demo "+role});
    }
    const page = await context.newPage();
    page.on("response", r => {
      if(r.status()>=400) console.log("Tab",i,new URL(r.url()).pathname,r.status());
    });
    tabs.push(page);
    await page.goto("/login");
    await page.getByLabel("Email address").fill(email);
    await page.getByPlaceholder("Enter your password").fill(password);
    const login = page.waitForResponse(r=>r.url().endsWith("/auth/login"));
    await page.getByRole("button",{name:"Sign in",exact:true}).click();
    sessions.push(await (await login).json());
    await active(page,i);
  }
  const startup = tabs[1];
  await startup.route("**/auth/csrf?*", route => route.fulfill({ status: 502 }), { times: 1 });
  await startup.reload();
  await expect(startup.getByText(/Waiting for the backend/)).toBeVisible();
  await active(startup,1);
  const org = (await post("/organizations",{name:"Tab team"},1)).id;
  const orgPath = "/organizations/"+org+"/workspaces";
  const space = (await post(orgPath,{name:"Shared space"},1)).id;
  const privateId = (await post(orgPath,{name:"Private space"},1)).id;
  const path = orgPath+"/"+space;
  for(let i=2;i<6;i++){
    const invite = await post(path+"/invitations",{email:emails[i],role:roles[i]},1);
    await post("/invitations/accept",{id: invite.id},i);
  }
  const getAs = (path:string,i:number) => api.get(root+path,{headers:{Authorization:"Bearer "+sessions[i].accessToken}});
  for(const i of [0,2,3,4,5]) expect((await getAs(orgPath+"/"+privateId+"/members",i)).status()).toBe(404);
  const denied = await api.post(root+path+"/executions",{
    headers:{"X-XSRF-TOKEN":await csrf(),Authorization:"Bearer "+sessions[5].accessToken},
    data:{method:"GET",url:"http://127.0.0.1:8197/api/v1/products/1",headers:{},media:"application/json",body:"",timeout:1000}
  });
  expect(denied.status()).toBe(403);
  expect((await getAs("/admin/accounts",3)).status()).toBe(403);
  await Promise.all(tabs.map(async(page,i)=>{
    if(i) await page.goto("/workspaces/"+org+"/"+space+"/members");
    await active(page,i);
    await page.reload();
    await active(page,i);
    await expect(page.getByRole("link",{name:"API Explorer"})).toHaveCount(i && i<5 ? 1:0);
    if(i) await expect(page.locator(".foot")).toContainText(["","Organization Admin","Workspace Admin","Developer","QA Engineer","Viewer"][i]);
  }));
  const [admin,owner,manager,dev,qa,viewer] = tabs;
  await owner.setViewportSize({ width: 1280, height: 580 });
  const footer = owner.locator(".foot");
  await expect(footer.locator("dd")).toHaveCount(2);
  await expect(footer).not.toContainText("?");
  await expect(footer.locator("p")).toHaveAttribute("title", emails[1]);
  await expect(footer.locator("p")).toHaveCSS("white-space", "nowrap");
  await expect(footer).toBeInViewport({ ratio: 1 });
  await owner.getByRole("link",{name:"My profile"}).scrollIntoViewIfNeeded();
  await expect(footer).toBeInViewport({ ratio: 1 });
  await owner.setViewportSize({ width: 1280, height: 720 });
  await owner.getByRole("link",{name:"Collections"}).click();
  await owner.getByRole("button",{name:"Advanced JSON"}).click();
  await owner.getByLabel("Library document").fill("private unsaved draft");
  await owner.getByText("Switch account",{exact:true}).click();
  await owner.getByRole("button",{name:new RegExp(emails[5])}).click();
  await active(owner,5);
  await expect(owner.getByText("Private space")).toHaveCount(0);
  await expect(owner.getByRole("link",{name:"Collections"})).toHaveCount(0);
  await Promise.all([viewer.reload(),owner.reload()]);
  await active(owner,5);
  await active(viewer,5);
  await dev.getByText("Switch account",{exact:true}).click();
  await dev.getByText("Add account",{exact:true}).click();
  await expect(dev.getByLabel("Email address")).toBeVisible();
  await expect(dev.getByRole("button",{name:"Switch account"})).toHaveCount(0);
  await qa.getByRole("button",{name:"Sign out",exact:true}).click();
  await expect(qa.getByLabel("Email address")).toBeVisible();
  expect((await getAs("/me",4)).status()).toBe(401);
  await manager.reload();
  await active(manager,2);
  const revoked = await api.delete(root+"/me/sessions/"+sessions[2].sessionId,{
    headers:{"X-XSRF-TOKEN":await csrf(),Authorization:"Bearer "+sessions[2].accessToken}
  });
  expect(revoked.status()).toBe(204);
  await manager.reload();
  await expect(manager.getByLabel("Email address")).toBeVisible();
  await active(admin,0);
  await admin.getByText("Switch account",{exact:true}).click();
  admin.once("dialog", d=>d.accept());
  await admin.getByText("Sign out of all accounts").click();
  for(const [i,page] of tabs.entries()){
    await expect(page.getByLabel("Email address")).toBeVisible();
    expect((await getAs("/me",i)).status()).toBe(401);
  }
});
