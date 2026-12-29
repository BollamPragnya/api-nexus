import { RunResults } from "./RunResults";
import type { Outcome } from "./Response";
import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api } from "../../services/api-client";
import { useData } from "../workspaces/Directory";
import { Problem } from "../../components/ui";

import { useSend, Response } from "./Response";
import { Builder } from "./Builder";
import "./collections.css";
export type Item = {
  name: string;
  folder: string;
  request: {
    method: string;
    url: string;
    headers: Record<string, string>;
    media: string;
    body: string;
    timeout: number;
  };
  variables: Record<string, string>;
};
export type Doc = {
  version: number;
  kind: string;
  name: string;
  variables: Record<string, string>;
  items: Item[];
};
const example: Item = {
  name: "Product",
  folder: "Demo/Products",
  variables: { id: "1" },
  request: {
    method: "GET",
    url: "http://127.0.0.1:8081/api/v1/products/{{id}}",
    headers: {},
    media: "application/json",
    body: "",
    timeout: 5000,
  },
};
const fresh = (kind = "collection"): Doc => ({
  version: 1,
  kind,
  name:
    kind === "workspace"
      ? "default"
      : kind === "collection"
        ? "Sandbox"
        : "Local",
  variables: {},
  items: kind === "collection" ? [example] : [],
});
function canonical(doc: Doc) {
  return JSON.stringify(doc, (_, v) =>
    v && typeof v === "object" && !Array.isArray(v)
      ? Object.fromEntries(
          Object.entries(v).sort(([a], [b]) => a.localeCompare(b)),
        )
      : v,
  );
}
const format = (x: unknown) => JSON.stringify(x, null, 2);
export function LibraryEditor({
  path,
  admin,
  platform,
}: {
  path: string;
  admin: boolean;
  platform: boolean;
}) {
  const url = path + "/library";
  const send = useSend(url);
  const docs = useData<Doc[]>(url);
  const history = useData<
    { started: string; name: string; environment: string; results: string }[]
  >(url + "/history");
  const cache = useQueryClient();
  const [text, setText] = useState(format(fresh()));
  const [results, setResults] = useState<Outcome[]>();
  const [index, select] = useState(0);
  const [modified, mark] = useState(false);
  const [advanced, advancedMode] = useState(false);
  function edit(value: string) {
    if (
      modified &&
      !clean &&
      !confirm("Discard unsaved changes to this draft?")
    )
      return;
    mark(false);
    send.reset();
    action.reset();
    document
      .querySelector(".collection-studio")
      ?.scrollIntoView({ block: "start" });
    setText(value);
    select(0);
    setResults(undefined);
    show("");
    advancedMode(false);
  }
  function update(doc: Doc) {
    mark(true);
    send.reset();
    action.reset();
    setText(format(doc));
    setResults(undefined);
    show("");
  }
  const [search, filter] = useState("");
  const [environment, choose] = useState("");
  const [message, show] = useState("");
  const action = useMutation({
    mutationFn: async (fn: () => Promise<unknown>) => fn(),
    onSuccess: async (value) => {
      setResults(Array.isArray(value) ? value : undefined);
      show(typeof value === "string" ? value : "");
      await cache.invalidateQueries();
    },
  });
  function parse(): Doc {
    const doc = JSON.parse(text);
    if (!doc || !Array.isArray(doc.items) || doc.version !== 1)
      throw Error("Expected a version 1 document");
    return doc;
  }
  function current(): Doc | undefined {
    try {
      const doc = parse();
      const fields = (v: unknown) =>
        v &&
        typeof v === "object" &&
        !Array.isArray(v) &&
        Object.values(v).every((x) => typeof x === "string");
      if (
        !["workspace", "environment", "collection"].includes(doc.kind) ||
        typeof doc.name !== "string" ||
        !fields(doc.variables)
      )
        return;
      if (
        doc.items.every(
          (i) =>
            typeof i.name === "string" &&
            typeof i.folder === "string" &&
            fields(i.variables) &&
            fields(i.request.headers) &&
            typeof i.request.url === "string" &&
            typeof i.request.method === "string" &&
            typeof i.request.body === "string" &&
            typeof i.request.media === "string" &&
            typeof i.request.timeout === "number",
        )
      )
        return doc;
    } catch {
      return;
    }
  }
  const draft = current();
  const stored = docs.data?.find(
    (d) => d.kind === draft?.kind && d.name === draft.name,
  );
  const clean = !!(draft && stored && canonical(draft) === canonical(stored));
  const base =
    draft?.items[index]?.variables.baseUrl ??
    docs.data?.find((d) => d.kind === "environment" && d.name === environment)
      ?.variables.baseUrl ??
    draft?.variables.baseUrl ??
    docs.data?.find((d) => d.kind === "workspace")?.variables.baseUrl ??
    "";
  const saved = docs.data?.filter(
    (d) =>
      d.name.toLowerCase().includes(search.toLowerCase()) ||
      d.items.some((i) =>
        (i.folder + "/" + i.name).toLowerCase().includes(search.toLowerCase()),
      ),
  );
  return (
    <div className="lab collection-studio">
      <section className="card builder">
        <fieldset
          disabled={action.isPending || send.isPending}
          className="draft-fields"
        >
          <div className="fields">
            <label>
              Open saved document
              <select
                value=""
                onChange={(e) => {
                  const doc = docs.data?.[Number(e.target.value)];
                  if (doc) edit(format(doc));
                }}
              >
                <option value="" disabled>
                  Choose a collection or environment
                </option>
                {docs.data?.map((d, i) => (
                  <option key={i} value={i}>
                    {d.name} ({d.kind})
                  </option>
                ))}
              </select>
            </label>
            {draft?.kind === "collection" && (
              <label>
                Environment
                <select
                  value={environment}
                  onChange={(e) => {
                    choose(e.target.value);
                    action.reset();
                    send.reset();
                    setResults(undefined);
                    show("");
                  }}
                >
                  <option value="">Collection defaults</option>
                  {docs.data
                    ?.filter((d) => d.kind === "environment")
                    .map((d) => (
                      <option key={d.name}>{d.name}</option>
                    ))}
                </select>
              </label>
            )}
          </div>
          <div className="builder-tools">
            <button
              className="primary"
              onClick={() => edit(format({ ...fresh(), name: "", items: [] }))}
            >
              New collection
            </button>
            <button
              onClick={() =>
                edit(format({ ...fresh("environment"), name: "" }))
              }
            >
              New environment
            </button>
            <button
              onClick={() =>
                edit(
                  format(
                    docs.data?.find((d) => d.kind === "workspace") ??
                      fresh("workspace"),
                  ),
                )
              }
            >
              Workspace variables
            </button>
            <button onClick={() => edit(format(fresh()))}>
              Sandbox example
            </button>
          </div>
          <p>
            {draft?.kind === "collection"
              ? "Send tests the selected request using your draft. Save to run all requests in order."
              : "Variables are shared with workspace editors. Save, then reopen your collection above. Use Workspace secrets for credentials."}
          </p>
          {draft && !advanced && (
            <Builder
              admin={admin}
              doc={draft}
              index={index}
              select={(i) => {
                send.reset();
                select(i);
              }}
              send={() => {
                setResults(undefined);
                show("");
                action.reset();
                send.mutate({ doc: draft, index, environment });
              }}
              busy={send.isPending || action.isPending}
              response={<Response send={send} platform={platform} />}
              resolvedBase={base}
              update={update}
            />
          )}
          <button
            aria-expanded={advanced}
            onClick={() => advancedMode(!advanced)}
          >
            Advanced JSON
          </button>
          {(advanced || !draft) && (
            <label>
              Library document
              <textarea
                rows={12}
                aria-label="Library document"
                value={text}
                onChange={(e) => {
                  send.reset();
                  action.reset();
                  mark(true);
                  setText(e.target.value);
                  advancedMode(true);
                  select(0);
                  setResults(undefined);
                  show("");
                }}
              />
            </label>
          )}
          {!draft && (
            <p role="alert">
              Check the version 1 JSON structure before continuing.
            </p>
          )}
          <div className="builder-tools">
            <button
              className="primary"
              disabled={action.isPending || !draft?.name.trim()}
              onClick={() =>
                action.mutate(async () => {
                  await api(url, "PUT", parse());
                  mark(false);
                  if (draft?.kind === "environment") choose(draft.name);
                  return "Document saved";
                })
              }
            >
              Save
            </button>
            {draft?.kind === "collection" && (
              <>
                <button
                  disabled={
                    !clean ||
                    action.isPending ||
                    send.isPending ||
                    !draft.items.length
                  }
                  onClick={() =>
                    action.mutate(() =>
                      api(url + "/run", "POST", {
                        collection: draft.name,
                        environment,
                      }),
                    )
                  }
                >
                  Run collection
                </button>
              </>
            )}
          </div>
          {draft && !clean && (
            <p>
              {draft.kind === "collection"
                ? "Unsaved draft. Save before running the collection."
                : "Save these variables to use them in your collections."}
            </p>
          )}
        </fieldset>
        {action.error && <Problem error={action.error} />}
        {action.isPending && <p role="status">Working...</p>}
        {message && <p role="status">{message}</p>}
        {results && <RunResults rows={results} platform={platform} />}
      </section>
      <section className="card">
        <h3>Workspace library</h3>
        <input
          aria-label="Search library"
          placeholder="Find collections, folders or requests"
          onChange={(e) => filter(e.target.value)}
        />
        {docs.error && <Problem error={docs.error} />}
        {saved?.map((d) => (
          <details key={d.kind + d.name}>
            <summary>
              {d.kind} · {d.name}
            </summary>
            <button onClick={() => edit(format(d))}>Open</button>
            <a
              download={d.name + ".json"}
              href={
                "data:application/json;charset=utf-8," +
                encodeURIComponent(format(d))
              }
            >
              Export JSON
            </a>
            <button
              onClick={() => {
                if (confirm("Delete " + d.name + "?"))
                  action.mutate(async () => {
                    await api(
                      url +
                        "?" +
                        new URLSearchParams({ kind: d.kind, name: d.name }),
                      "DELETE",
                    );
                    return "Deleted";
                  });
              }}
            >
              Delete
            </button>
            {d.items.map((item, i) => (
              <p key={i}>
                {item.folder} / {item.name}
                <button
                  onClick={() => {
                    const copy = structuredClone(d);
                    copy.items.splice(i + 1, 0, {
                      ...item,
                      name: item.name + " copy",
                    });
                    edit(format(copy));
                  }}
                >
                  Duplicate
                </button>
                <button
                  onClick={() => {
                    const folder = prompt("Folder path", item.folder);
                    if (folder !== null) {
                      const copy = structuredClone(d);
                      copy.items[i].folder = folder;
                      edit(format(copy));
                    }
                  }}
                >
                  Move
                </button>
                <button
                  disabled={!i}
                  onClick={() => {
                    const copy = structuredClone(d);
                    copy.items.splice(i - 1, 0, ...copy.items.splice(i, 1));
                    edit(format(copy));
                  }}
                >
                  Move up
                </button>
              </p>
            ))}
          </details>
        ))}
      </section>
      <section className="card">
        <label>
          Import JSON
          <input
            type="file"
            accept=".json"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file)
                action.mutate(async () => {
                  if (file.size > 1048576) throw Error("Maximum 1 MiB");
                  edit(await file.text());
                  advancedMode(true);
                  return "Review before saving.";
                });
            }}
          />
        </label>
      </section>
      {admin && (
        <section className="card">
          <h3>Workspace secrets</h3>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const data = Object.fromEntries(new FormData(e.currentTarget));
              e.currentTarget.reset();
              action.mutate(async () => {
                await api(url + "/secrets", "PUT", data);
                return "Credential stored";
              });
            }}
          >
            <input placeholder="Secret name" name="name" required />
            <input
              type="password"
              aria-label="Secret value"
              autoComplete="off"
              name="value"
              required
            />
            <button>Store or replace</button>
          </form>
        </section>
      )}
      <section className="card">
        <h3>Run history</h3>
        {history.error && (
          <Problem error={history.error} retry={history.refetch} />
        )}
        {history.data?.length === 0 && (
          <p>Run a saved collection to see results here.</p>
        )}
        {history.data?.map((r) => (
          <details key={r.started}>
            <summary>
              {r.name} {r.environment && " / " + r.environment} ·{" "}
              {new Date(r.started).toLocaleString()}
            </summary>
            <RunResults rows={JSON.parse(r.results)} platform={platform} />
          </details>
        ))}
      </section>
    </div>
  );
}
