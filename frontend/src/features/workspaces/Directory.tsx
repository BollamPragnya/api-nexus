import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  Plus,
  UserPlus,
  UserMinus,
  Clock3,
  Mail,
  ShieldCheck,
  Search,
  Activity,
  ChevronRight,
} from "lucide-react";
import { api, type Profile } from "../../services/api-client";
import {
  Busy,
  Problem,
  Modal,
  date,
  initials,
  label,
} from "../../components/ui";

export type Space = { id: string; name: string; role: string };
type Member = Profile & { active: boolean };
type Pending = {
  id: string;
  email: string;
  role: string;
  status: string;
  expiresAt: string;
};
type Event = {
  id: number;
  actor: string;
  action: string;
  detail: string;
  occurredAt: string;
};
export function useData<T>(path: string, enabled = true) {
  return useQuery({ queryKey: [path], queryFn: () => api<T>(path), enabled });
}
export function useChange<T>(
  save: (data: FormData) => Promise<T>,
  done?: (value: T) => void,
) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: save,
    onSuccess: async (value) => {
      await client.invalidateQueries();
      done?.(value);
    },
  });
}
export function NameForm({
  path,
  space,
  done,
  title,
}: {
  path: string;
  space?: Space;
  done: (value: Space) => void;
  title: string;
}) {
  const change = useChange(
    (data) =>
      api<Space>(path, space ? "PATCH" : "POST", { name: data.get("name") }),
    done,
  );
  return (
    <form
      className="stack"
      onSubmit={(e) => {
        e.preventDefault();
        change.mutate(new FormData(e.currentTarget));
      }}
    >
      <label>
        {title} name
        <input
          name="name"
          autoFocus
          required
          pattern={".*\\S.*"}
          maxLength={80}
          defaultValue={space?.name}
        />
      </label>
      {change.error && <Problem error={change.error} />}
      <button disabled={change.isPending} className="primary">
        {space ? "Save changes" : "Create " + title.toLowerCase()}
      </button>
    </form>
  );
}
function roles(org: boolean, admin: boolean) {
  return org
    ? ["MEMBER", "ORGANIZATION_ADMIN"]
    : [
        "VIEWER",
        "DEVELOPER",
        "QA_ENGINEER",
        ...(admin ? ["WORKSPACE_ADMIN"] : []),
      ];
}
export function RoleTable({ org, admin }: { org: boolean; admin: boolean }) {
  const descriptions: Record<string, string> = {
    ORGANIZATION_ADMIN:
      "Manage this organization, its members and all workspaces.",
    MEMBER: "Access explicitly assigned workspaces only.",
    WORKSPACE_ADMIN:
      "Manage workspace settings, non-admin members, credentials and schedules. Approve releases and run tests.",
    DEVELOPER:
      "Register APIs, import versions, map consumers, compare contracts and run requests and suites. Cannot promote baselines.",
    QA_ENGINEER:
      "Manage collections and suites, execute requests and check releases. Cannot import versions or promote baselines.",
    VIEWER:
      "Read membership, activity, registered APIs, saved comparisons and reports. Cannot run requests or change data.",
  };
  return (
    <div className="card">
      {roles(org, admin || !org).map((r) => (
        <div key={r} className="line">
          <ShieldCheck />
          <div>
            <strong>{label(r)}</strong>
            <p>{descriptions[r]}</p>
          </div>
        </div>
      ))}
    </div>
  );
}
export function Directory({
  path,
  org,
  role,
  me,
}: {
  path: string;
  org: boolean;
  role: string;
  me: string;
}) {
  const owner = role === "ORGANIZATION_ADMIN",
    manage = owner || role === "WORKSPACE_ADMIN";
  const [invite, showInvite] = useState(false),
    [again, setAgain] = useState<Pending>(),
    [term, search] = useState("");
  const [target, setTarget] = useState<Member | null>(null);
  const members = useData<Member[]>(path + "/members");
  const pending = useQuery({
    queryKey: [path + "/invitations"],
    queryFn: () => api<Pending[]>(path + "/invitations"),
    enabled: manage,
    refetchInterval: 30000,
  });
  const waiting = pending.data?.filter((i) => i.status === "PENDING") ?? [];
  const history = pending.data?.filter((i) => i.status !== "PENDING") ?? [];
  const options = roles(org, owner);
  const send = useChange(
    (data) =>
      api<{ id: string }>(
        path + "/invitations",
        "POST",
        Object.fromEntries(data),
      ),
    () => showInvite(false),
  );
  const edit = useChange(
    (data) =>
      api(
        path + "/members/" + target?.id,
        data.has("remove") ? "DELETE" : "PATCH",
        data.has("remove") ? undefined : { role: data.get("role") },
      ),
    () => setTarget(null),
  );
  const cancel = useChange((data) =>
    api(path + "/invitations/" + data.get("id"), "DELETE"),
  );
  if (members.isPending) return <Busy />;
  if (members.error)
    return <Problem error={members.error} retry={members.refetch} />;
  const list = members.data.filter((m) =>
    (m.email + " " + m.displayName).toLowerCase().includes(term.toLowerCase()),
  );
  return (
    <>
      <div className="row between wrap toolbar">
        <div className="field search">
          <Search />
          <input
            aria-label="Search members"
            placeholder="Search members"
            value={term}
            onChange={(e) => search(e.target.value)}
          />
        </div>
        {manage && (
          <button
            className="primary"
            onClick={() => {
              send.reset();
              setAgain(undefined);
              showInvite(true);
            }}
          >
            <UserPlus /> Invite member
          </button>
        )}
      </div>
      <div className="card">
        <div className="line heading">
          Members <span className="count">{members.data.length}</span>
        </div>
        {!list.length && (
          <p className="feedback">No members match your search.</p>
        )}
        {list.map((m) => (
          <div className="line wrap" key={m.id}>
            <span className="avatar">{initials(m.displayName)}</span>
            <div className="grow">
              <strong>
                {m.displayName}
                {m.id === me ? " (you)" : ""}
              </strong>
              <p>
                {m.email}
                {m.active ? "" : " · Inactive"}
              </p>
            </div>
            <span className="badge">{label(m.role)}</span>
            {manage && m.id !== me && options.includes(m.role) && (
              <button
                className="link"
                aria-label={"Manage " + m.email}
                onClick={() => {
                  edit.reset();
                  setTarget(m);
                }}
              >
                Manage
              </button>
            )}
          </div>
        ))}
      </div>
      {manage && (
        <>
          {send.isSuccess && (
            <p role="status">
              Invitation sent. The recipient can respond in their inbox.
            </p>
          )}
          <h2 className="section">Pending invitations</h2>
          {pending.isPending ? (
            <Busy />
          ) : pending.error ? (
            <Problem error={pending.error} retry={pending.refetch} />
          ) : (
            <div className="card">
              {!waiting.length && (
                <p className="feedback">
                  <Mail />
                  No invitations awaiting acceptance.
                </p>
              )}
              {waiting.map((i) => (
                <div className="line wrap" key={i.id}>
                  <Clock3 />
                  <div className="grow">
                    <strong>{i.email}</strong>
                    <p>
                      {label(i.role)} · Expires {date(i.expiresAt)}
                    </p>
                  </div>
                  {options.includes(i.role) && (
                    <button
                      className="link"
                      disabled={cancel.isPending}
                      onClick={() => {
                        const data = new FormData();
                        data.set("id", i.id);
                        cancel.mutate(data);
                      }}
                    >
                      Revoke
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
          {history.length > 0 && (
            <details>
              <summary>Invitation history ({history.length})</summary>
              {history.map((i) => (
                <div key={i.id} className="line wrap">
                  <div className="grow">
                    <strong>{i.email}</strong>
                    <p>
                      {label(i.role)} &middot; {label(i.status)}
                    </p>
                  </div>
                  {i.status !== "ACCEPTED" &&
                    options.includes(i.role) &&
                    !waiting.some((j) => j.email === i.email) &&
                    !members.data?.some((m) => m.email === i.email) && (
                      <button
                        onClick={() => {
                          setAgain(i);
                          send.reset();
                          showInvite(true);
                        }}
                      >
                        Invite again
                      </button>
                    )}
                </div>
              ))}
            </details>
          )}
          {cancel.error && <Problem error={cancel.error} />}
        </>
      )}
      {invite && (
        <Modal title="Invite member" close={() => showInvite(false)}>
          <form
            className="stack"
            onSubmit={(e) => {
              e.preventDefault();
              send.mutate(new FormData(e.currentTarget));
            }}
          >
            <label>
              Email address
              <input
                name="email"
                defaultValue={again?.email}
                type="email"
                required
                maxLength={254}
                placeholder="team@example.com"
              />
            </label>
            <label>
              Role
              <select name="role" defaultValue={again?.role}>
                {options.map((r) => (
                  <option value={r} key={r}>
                    {label(r)}
                  </option>
                ))}
              </select>
            </label>
            <p>
              Use a registered account email. Invitations expire after 48 hours.
            </p>
            {send.error && <Problem error={send.error} />}
            <button className="primary" disabled={send.isPending}>
              <Plus />
              Send invitation
            </button>
          </form>
        </Modal>
      )}
      {target && (
        <Modal title="Manage member" close={() => setTarget(null)}>
          <p>{target.email}</p>
          <form
            className="stack"
            onSubmit={(e) => {
              e.preventDefault();
              edit.mutate(new FormData(e.currentTarget));
            }}
          >
            <label>
              Role
              <select name="role" defaultValue={target.role}>
                {options.map((r) => (
                  <option value={r} key={r}>
                    {label(r)}
                  </option>
                ))}
              </select>
            </label>
            {edit.error && <Problem error={edit.error} />}
            <button className="primary" disabled={edit.isPending}>
              Save role
            </button>
            <button
              type="button"
              className="danger"
              disabled={edit.isPending}
              onClick={() => {
                if (
                  confirm(
                    "Remove this member from " +
                      (org
                        ? "the organization and all its workspaces?"
                        : "this workspace?"),
                  )
                ) {
                  const f = new FormData();
                  f.set("remove", "1");
                  edit.mutate(f);
                }
              }}
            >
              <UserMinus />
              Remove member
            </button>
          </form>
        </Modal>
      )}
    </>
  );
}

export function History({
  path,
  platform = false,
}: {
  path: string;
  platform?: boolean;
}) {
  const [pages, set] = useState<number[]>([]);
  const events = useData<Event[]>(
    path +
      (platform
        ? "?size=30&page=" + pages.length
        : pages.length
          ? "?before=" + pages.at(-1)
          : ""),
  );
  if (events.isPending) return <Busy />;
  if (events.error)
    return <Problem error={events.error} retry={events.refetch} />;
  const rows = events.data as (Event & {
    atTime?: string;
    correlationId?: string;
  })[];
  return (
    <>
      <div className="card">
        {!rows.length && <p className="feedback">No activity to show.</p>}
        {rows.map((e) => (
          <div key={e.id} className="line wrap">
            <Activity />
            <div className="grow">
              <strong>{label(e.action)}</strong>
              <p>
                {platform
                  ? (e.actor || "System") + " · " + e.correlationId
                  : e.actor + " · " + e.detail}
              </p>
            </div>
            <time>{date(e.atTime || e.occurredAt)}</time>
          </div>
        ))}
      </div>
      <div className="row section">
        {pages.length > 0 && (
          <button onClick={() => set(pages.slice(0, -1))}>Newer</button>
        )}
        {rows.length === 30 && (
          <button onClick={() => set([...pages, rows[29].id])}>
            Older
            <ChevronRight />
          </button>
        )}
      </div>
    </>
  );
}
