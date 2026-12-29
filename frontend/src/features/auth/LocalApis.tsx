import { useChange, useData } from "../workspaces/Directory";
import { api } from "../../services/api-client";
import { Problem } from "../../components/ui";
import { useRef } from "react";

type Entry = { id: string | null; name: string; origin: string };
const path = "/admin/local-apis";

export function LocalApis() {
  const list = useData<{ enabled: boolean; entries: Entry[] }>(path);
  const form = useRef<HTMLFormElement>(null);
  const add = useChange(
    (data) =>
      api(path, "POST", {
        name: String(data.get("name")).trim(),
        origin: String(data.get("origin")).trim().replace(/\/$/, ""),
      }),
    () => form.current?.reset(),
  );
  const remove = useChange((data) =>
    api(path + "/" + data.get("id"), "DELETE"),
  );
  if (list.error) return <Problem error={list.error} retry={list.refetch} />;
  if (!list.data?.enabled) return null;
  return (
    <section className="card local-apis">
      <h2>Trusted local APIs</h2>
      <p>
        Development only. All workspaces can send requests to these services on
        the API Nexus server. Approve only test APIs.
      </p>
      {list.data.entries.map((entry) => (
        <div className="line wrap" key={entry.id ?? entry.origin}>
          <div className="grow">
            <strong>{entry.name}</strong>
            <p>{entry.origin}</p>
          </div>
          {entry.id ? (
            <button
              disabled={remove.isPending}
              onClick={() => {
                if (
                  !entry.id ||
                  !confirm(
                    "Remove approval for " +
                      entry.origin +
                      " across all workspaces?",
                  )
                )
                  return;
                const data = new FormData();
                data.set("id", entry.id);
                remove.mutate(data);
              }}
            >
              Remove approval
            </button>
          ) : (
            <span className="badge">Configured</span>
          )}
        </div>
      ))}
      <form
        ref={form}
        className="line wrap"
        onSubmit={(event) => {
          event.preventDefault();
          add.mutate(new FormData(event.currentTarget));
        }}
      >
        <label className="grow">
          API name
          <input
            name="name"
            required
            maxLength={80}
            placeholder="Products API"
          />
        </label>
        <label className="grow">
          Local origin
          <input
            name="origin"
            required
            type="url"
            placeholder="http://localhost:5000"
          />
        </label>
        <button className="primary" disabled={add.isPending}>
          Approve API
        </button>
      </form>
      {(add.error || remove.error) && (
        <Problem error={add.error || remove.error} />
      )}
    </section>
  );
}
