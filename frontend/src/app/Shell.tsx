import { AccountPicker } from "../features/auth/AccountPicker";
import { useState } from "react";
import {
  Link,
  useLocation,
  useNavigate,
  useParams,
  Navigate,
} from "react-router-dom";
import { useMutation } from "@tanstack/react-query";
import {
  Building2,
  Boxes,
  ChevronRight,
  Users,
  Plus,
  Activity,
  ShieldCheck,
  Settings,
  UserRound,
  LogOut,
  ScrollText,
  Menu,
  X,
} from "lucide-react";
import { api, clearSession, type Profile } from "../services/api-client";
import { Busy, Problem, Modal, Brand, initials, label } from "../components/ui";
import {
  Directory,
  History,
  RoleTable,
  NameForm,
  useData,
  type Space,
} from "../features/workspaces/Directory";
import { Account } from "../features/auth/Profile";
import { PlatformUsers } from "../features/auth/PlatformUsers";
import { Registry } from "../features/api-registry/Registry";
import { Library, Send } from "lucide-react";
import { LibraryEditor } from "../features/collections/LibraryEditor";
import { FolderTree } from "lucide-react";
import { SuiteEditor } from "../features/suites/SuiteEditor";
import { ListChecks } from "lucide-react";
import { Monitoring } from "../features/monitoring/Monitoring";
import { HeartPulse } from "lucide-react";
import { Dashboard } from "../features/dashboard/Dashboard";
import { LayoutDashboard } from "lucide-react";
import { ApiExplorer } from "../features/api-explorer/ApiExplorer";

export function Shell({
  user,
  update,
}: {
  user: Profile;
  update: (u: Profile) => void;
}) {
  const [creating, create] = useState(""),
    [mobile, open] = useState(false),
    [saved, save] = useState(false);
  const { org, workspace, tab } = useParams();
  const nav = useNavigate(),
    here = useLocation().pathname;
  const logout = useMutation({
    mutationFn: () => api("/auth/logout", "POST"),
    onSuccess: clearSession,
  });
  const orgs = useData<Space[]>("/organizations");
  const current = orgs.data?.find((o) => o.id === org);
  const orgApi = "/organizations/" + org;
  const spaces = useData<Space[]>(orgApi + "/workspaces", !!current);
  const work = spaces.data?.find((s) => s.id === workspace);
  const scope = work || current;
  const manage =
    scope?.role === "ORGANIZATION_ADMIN" || scope?.role === "WORKSPACE_ADMIN";
  const owner = current?.role === "ORGANIZATION_ADMIN";
  const path = orgApi + (work ? "/workspaces/" + work.id : "");
  const orgUrl = "/org/" + org;
  const base = work ? "/workspaces/" + org + "/" + work.id : orgUrl;
  const inOrg = (id: string) => "/org/" + id + "/workspaces";
  const inSpace = (id: string) => "/workspaces/" + org + "/" + id + "/members";
  const go = (url: string) => {
    open(false);
    nav(url);
  };
  const admin = user.role === "SUPER_ADMIN";
  const section = tab || here.slice(1);
  const pages: Record<string, string> = {
    workspaces: "Workspaces",
    members: "Members",
    activity: "Activity",
    roles: "Roles",
    settings: "Settings",
    profile: "My profile",
    audit: "Platform audit",
    users: "Accounts",
    apis: "API Registry",
    collections: "Collections",
    suites: "Test Suites",
    monitors: "Monitoring",
    dashboard: "Dashboard",
    explorer: "API Explorer",
  };
  const account =
    !org &&
    (section === "profile" || (admin && ["audit", "users"].includes(section)));
  if (orgs.isPending) return <Busy />;
  if (orgs.error) return <Problem error={orgs.error} retry={orgs.refetch} />;
  if (here === "/" && orgs.data.length)
    return <Navigate to={inOrg(orgs.data[0].id)} replace />;
  if (
    (org && !current) ||
    (workspace && !spaces.isPending && !spaces.error && !work)
  )
    return <Navigate to="/" replace />;
  const nodes = [
    ...(work && work.role !== "VIEWER"
      ? [{ key: "collections", icon: FolderTree }]
      : []),
    ...(work && work.role !== "VIEWER"
      ? [{ key: "suites", icon: ListChecks }]
      : []),
    ...(work && work.role !== "VIEWER"
      ? [{ key: "monitors", icon: HeartPulse }]
      : []),
    ...(work ? [{ key: "dashboard", icon: LayoutDashboard }] : []),
    ...(work ? [{ key: "apis", icon: Library }] : []),
    ...(work && work.role !== "VIEWER"
      ? [{ key: "explorer", icon: Send }]
      : []),
    { key: "members", icon: Users },
    { key: "roles", icon: ShieldCheck },
    { key: "activity", icon: Activity },
    ...(manage ? [{ key: "settings", icon: Settings }] : []),
  ];
  const canRead = !!work || owner;
  if (
    !account &&
    here !== "/" &&
    !(workspace && spaces.isPending) &&
    !(section === "workspaces" && !workspace) &&
    (!canRead || !nodes.some((n) => n.key === section))
  )
    return <Navigate to="/" replace />;
  const navItem = (url: string, text: string, icon: React.ReactNode) => (
    <Link
      to={url}
      key={url}
      onClick={() => open(false)}
      className={url === here ? "active" : ""}
    >
      {icon}
      {text}
    </Link>
  );
  return (
    <div className="layout">
      {mobile && (
        <button
          className="scrim"
          aria-label="Dismiss menu"
          onClick={() => open(false)}
        />
      )}
      <aside className={"sidebar " + (mobile ? "visible" : "")}>
        <div className="row between">
          <Link to="/">
            <Brand />
          </Link>
          <button
            className="mobile icon"
            onClick={() => open(false)}
            aria-label="Close menu"
          >
            <X />
          </button>
        </div>
        <nav aria-label="Main">
          <div className="scope">
            <div className="row between">
              <h3>Organization</h3>
              <button
                title="New organization"
                aria-label="New organization"
                className="icon"
                onClick={() => create("Organization")}
              >
                <Plus />
              </button>
            </div>
            {orgs.data.length > 0 && (
              <select
                aria-label="Organization"
                value={org || ""}
                onChange={(e) => go(inOrg(e.target.value))}
              >
                <option disabled value="">
                  Select organization
                </option>
                {orgs.data.map((o) => (
                  <option key={o.id} value={o.id}>
                    {o.name}
                  </option>
                ))}
              </select>
            )}
          </div>
          {current && (
            <>
              {navItem(inOrg(current.id), "Workspaces", <Boxes />)}
              {owner &&
                !work &&
                nodes.map((n) =>
                  navItem(
                    orgUrl + "/" + n.key,
                    n.key === "members" ? "Organization members" : pages[n.key],
                    <n.icon />,
                  ),
                )}
              {spaces.data && spaces.data.length > 0 && (
                <div className="scope">
                  <h3>Workspace</h3>
                  <select
                    aria-label="Workspace"
                    value={workspace || ""}
                    onChange={(e) => go(inSpace(e.target.value))}
                  >
                    <option disabled value="">
                      Open workspace
                    </option>
                    {spaces.data.map((w) => (
                      <option key={w.id} value={w.id}>
                        {w.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}
              {work &&
                nodes.map((n) =>
                  navItem(base + "/" + n.key, pages[n.key], <n.icon />),
                )}
            </>
          )}
          {admin && (
            <>
              <h3>Administration</h3>
              {navItem("/users", "Accounts", <Users />)}
              {navItem("/audit", "Platform audit", <ScrollText />)}
            </>
          )}
          <h3>Account</h3>
          {navItem("/profile", "My profile", <UserRound />)}
        </nav>
        <div className="foot">
          <span className="avatar">{initials(user.displayName)}</span>
          <div className="grow">
            <div title={user.displayName}>{user.displayName}</div>
            <p title={user.email}>{user.email}</p>
          </div>
          <dl>
            <dt>Platform</dt>
            <dd>{label(user.role)}</dd>
            {scope && (
              <>
                <dt>{work ? "Workspace" : "Organization"}</dt>
                <dd>{label(scope.role)}</dd>
              </>
            )}
          </dl>
          <AccountPicker />
          <button
            className="icon"
            title="Sign out"
            aria-label="Sign out"
            disabled={logout.isPending}
            onClick={() => logout.mutate()}
          >
            <LogOut />
          </button>
        </div>
      </aside>
      <div className="page">
        <header>
          <button
            className="mobile icon"
            aria-label="Open menu"
            onClick={() => open(true)}
          >
            <Menu />
          </button>
          {current ? (
            <>
              <Building2 />
              <Link to={inOrg(current.id)}>{current.name}</Link>
              {work && (
                <>
                  <ChevronRight />
                  <span>{work.name}</span>
                </>
              )}
            </>
          ) : (
            <strong>API Nexus</strong>
          )}
        </header>
        <main className="content">
          {logout.error && <Problem error={logout.error} />}
          {here === "/" ? (
            <div className="empty">
              <span className="art">
                <Building2 />
              </span>
              <h1>Create your organization</h1>
              <p>
                Give your team a home for shared workspaces. If you have an
                invitation, open the notification bell to review it.
              </p>
              <button
                className="primary"
                onClick={() => create("Organization")}
              >
                <Plus />
                Create organization
              </button>
            </div>
          ) : (
            <>
              <div className="row between wrap title">
                <div>
                  <span className="eyebrow">
                    {account ? "Account" : work ? "Workspace" : "Organization"}
                  </span>
                  <h1>{pages[section]}</h1>
                </div>
                {section === "workspaces" && owner && (
                  <button
                    className="primary"
                    onClick={() => create("Workspace")}
                  >
                    <Plus />
                    New workspace
                  </button>
                )}
              </div>
              {section === "profile" ? (
                <Account user={user} update={update} />
              ) : admin && section === "audit" ? (
                <History path="/admin/audit" platform />
              ) : admin && section === "users" ? (
                <PlatformUsers />
              ) : spaces.error ? (
                <Problem error={spaces.error} retry={spaces.refetch} />
              ) : spaces.isPending ? (
                <Busy />
              ) : section === "workspaces" ? (
                spaces.data.length ? (
                  <div className="gridCards">
                    {spaces.data.map((s) => (
                      <Link
                        key={s.id}
                        className="card space"
                        to={inSpace(s.id)}
                      >
                        <div className="row between">
                          <span className="art">
                            <Boxes />
                          </span>
                          <ChevronRight />
                        </div>
                        <h2>{s.name}</h2>
                        <p>{label(s.role)}</p>
                      </Link>
                    ))}
                  </div>
                ) : (
                  <div className="empty card">
                    <span className="art">
                      <Boxes />
                    </span>
                    <h2>No workspaces yet</h2>
                    <p>
                      {owner
                        ? "Create your first workspace to start inviting members."
                        : "Ask an administrator for a workspace invitation."}
                    </p>
                  </div>
                )
              ) : work &&
                section === "collections" &&
                work.role !== "VIEWER" ? (
                <LibraryEditor key={path} path={path} admin={manage} platform={admin} />
              ) : work && section === "suites" && work.role !== "VIEWER" ? (
                <SuiteEditor key={path} path={path} admin={manage} />
              ) : work && section === "monitors" && work.role !== "VIEWER" ? (
                <Monitoring key={path} path={path} admin={manage} />
              ) : work && section === "dashboard" ? (
                <Dashboard key={path} path={path} />
              ) : work && section === "explorer" && work.role !== "VIEWER" ? (
                <ApiExplorer key={path} path={path} />
              ) : work && section === "apis" ? (
                <Registry path={path + "/apis"} role={work.role} />
              ) : scope && section === "members" ? (
                <Directory
                  path={path}
                  org={!work}
                  role={scope.role}
                  me={user.id}
                />
              ) : section === "activity" ? (
                <History path={path + "/activity"} />
              ) : section === "roles" ? (
                <RoleTable org={!work} admin={owner} />
              ) : (
                scope &&
                manage && (
                  <section className="panel card">
                    <NameForm
                      path={path}
                      space={scope}
                      title={work ? "Workspace" : "Organization"}
                      done={() => save(true)}
                    />
                    {saved && <p role="status">Changes saved.</p>}
                  </section>
                )
              )}
            </>
          )}
        </main>
      </div>
      {creating && (
        <Modal title={"New " + creating.toLowerCase()} close={() => create("")}>
          <NameForm
            path={
              creating === "Workspace"
                ? orgApi + "/workspaces"
                : "/organizations"
            }
            title={creating}
            done={(s) => {
              create("");
              go(creating === "Workspace" ? inSpace(s.id) : inOrg(s.id));
            }}
          />
        </Modal>
      )}
    </div>
  );
}
