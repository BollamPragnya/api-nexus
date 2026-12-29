import { useState } from "react";
import { LogOut, Monitor } from "lucide-react";
import { api, clearSession, type Profile } from "../../services/api-client";
import { useChange, useData } from "../workspaces/Directory";
import { Busy, Problem, date, label } from "../../components/ui";
export function Account({
  user,
  update,
}: {
  user: Profile;
  update: (user: Profile) => void;
}) {
  const [page, setPage] = useState(0);
  const sessions = useData<
    { id: string; createdAt: string; expiresAt: string }[]
  >("/me/sessions?size=10&page=" + page);
  const name = useChange(
    (data) => api<Profile>("/me", "PATCH", Object.fromEntries(data)),
    update,
  );
  const password = useChange(
    (data) => api("/me/password", "POST", Object.fromEntries(data)),
    clearSession,
  );
  const revoke = useChange(async (data) => {
    await api("/me/sessions/" + data.get("id"), "DELETE");
    await api("/me");
  });
  return (
    <div className="stack">
      <section className="card panel">
        <h2>Personal information</h2>
        <p>
          {user.email} · {label(user.role)}
        </p>
        <form
          className="stack"
          onSubmit={(e) => {
            e.preventDefault();
            name.mutate(new FormData(e.currentTarget));
          }}
        >
          <label>
            Display name
            <input
              name="displayName"
              required
              maxLength={80}
              defaultValue={user.displayName}
            />
          </label>
          {name.error && <Problem error={name.error} />}
          {name.isSuccess && <p role="status">Profile updated.</p>}
          <button disabled={name.isPending} className="primary">
            Save profile
          </button>
        </form>
      </section>
      <section className="card panel">
        <h2>Change password</h2>
        <p>This signs you out of every session.</p>
        <form
          className="stack"
          onSubmit={(e) => {
            e.preventDefault();
            password.mutate(new FormData(e.currentTarget));
          }}
        >
          <label>
            Current password
            <input
              type="password"
              name="currentPassword"
              required
              autoComplete="current-password"
            />
          </label>
          <label>
            New password
            <input
              type="password"
              name="newPassword"
              required
              minLength={12}
              maxLength={72}
              autoComplete="new-password"
            />
          </label>
          {password.error && <Problem error={password.error} />}
          <button disabled={password.isPending}>Update password</button>
        </form>
      </section>
      <section className="card">
        <div className="line heading">Active sessions</div>
        {sessions.isPending ? (
          <Busy />
        ) : sessions.error ? (
          <Problem error={sessions.error} retry={sessions.refetch} />
        ) : (
          sessions.data.map((s) => (
            <div key={s.id} className="line wrap">
              <Monitor />
              <div className="grow">
                Started {date(s.createdAt)}
                <p>Expires {date(s.expiresAt)}</p>
              </div>
              <button
                disabled={revoke.isPending}
                onClick={() => {
                  const d = new FormData();
                  d.set("id", s.id);
                  revoke.mutate(d);
                }}
              >
                <LogOut />
                Revoke
              </button>
            </div>
          ))
        )}
        {revoke.error && <Problem error={revoke.error} />}
        <div className="row">
          {page > 0 && (
            <button onClick={() => setPage(page - 1)}>Previous</button>
          )}
          {sessions.data?.length === 10 && (
            <button onClick={() => setPage(page + 1)}>Next</button>
          )}
        </div>
      </section>
    </div>
  );
}
