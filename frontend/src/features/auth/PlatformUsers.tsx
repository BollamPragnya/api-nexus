import { LocalApis } from "./LocalApis";
import { useState } from "react";
import { useChange, useData } from "../workspaces/Directory";
import { api, type Profile } from "../../services/api-client";
import { Busy, Problem, label, initials } from "../../components/ui";
export function PlatformUsers() {
  const [page, setPage] = useState(0);
  const users = useData<(Profile & { active: boolean })[]>(
    "/admin/accounts?page=" + page,
  );
  const change = useChange((data) =>
    api("/admin/accounts/" + data.get("id"), "PATCH", {
      active: data.has("active"),
    }),
  );
  if (users.isPending) return <Busy />;
  if (users.error) return <Problem error={users.error} retry={users.refetch} />;
  return (
    <>
      <LocalApis />
      <div className="card">
        {!users.data.length && <p className="feedback">No more accounts.</p>}
        {users.data.map((u) => (
          <div key={u.id} className="line wrap">
            <span className="avatar">{initials(u.displayName)}</span>
            <div className="grow">
              <strong>{u.displayName}</strong>
              <p>
                {u.email} · {label(u.role)}
              </p>
            </div>
            <span className="badge">{u.active ? "Active" : "Inactive"}</span>
            {u.role !== "SUPER_ADMIN" && (
              <button
                disabled={change.isPending}
                onClick={() => {
                  if (
                    !confirm(
                      (u.active ? "Deactivate " : "Activate ") + u.email + "?",
                    )
                  )
                    return;
                  const d = new FormData();
                  d.set("id", u.id);
                  if (!u.active) d.set("active", "yes");
                  change.mutate(d);
                }}
              >
                {u.active ? "Deactivate" : "Activate"}
              </button>
            )}
          </div>
        ))}
      </div>
      {change.error && <Problem error={change.error} />}
      <div className="row section">
        {page > 0 && (
          <button onClick={() => setPage(page - 1)}>Previous</button>
        )}
        {users.data.length === 20 && (
          <button onClick={() => setPage(page + 1)}>Next</button>
        )}
      </div>
    </>
  );
}
