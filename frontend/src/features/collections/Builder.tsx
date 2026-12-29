import { useState } from "react";
import { Plus, Trash2, ArrowUp, Copy } from "lucide-react";
import type { Doc, Item } from "./LibraryEditor";

type Fields = Record<string, string>;
export function Pairs({
  value,
  change,
  title,
}: {
  value: Fields;
  change: (next: Fields) => void;
  title: string;
}) {
  const rows = Object.entries(value);
  function update(i: number, key: string, v: string) {
    rows[i] = [key, v];
    change(Object.fromEntries(rows));
  }
  return (
    <div>
      {rows.map(([k, v], i) => (
        <div className="pair" key={i}>
          <input
            aria-label={title + " key " + (i + 1)}
            placeholder="Key"
            value={k}
            onChange={(e) => {
              const key = e.target.value;
              if (key === k || !Object.hasOwn(value, key)) update(i, key, v);
            }}
          />
          <input
            aria-label={title + " value " + (i + 1)}
            placeholder="Value"
            value={v}
            onChange={(e) => update(i, k, e.target.value)}
          />
          <button
            aria-label={"Remove " + title + " " + (i + 1)}
            onClick={() =>
              change(Object.fromEntries(rows.filter((_, j) => i !== j)))
            }
          >
            <Trash2 />
          </button>
        </div>
      ))}
      <button
        disabled={Object.hasOwn(value, "")}
        onClick={() => change({ ...value, "": "" })}
      >
        <Plus />
        Add {title}
      </button>
    </div>
  );
}

function Params({
  url,
  change,
}: {
  url: string;
  change: (url: string) => void;
}) {
  const [path, ...query] = url.split("?");
  const parts = query.join("?").split("&");
  const rows = query.length ? parts : [];
  function write(next: string[]) {
    change(path + (next.length ? "?" + next.join("&") : ""));
  }
  return (
    <>
      <p>Use URL-encoded keys and values. Repeated keys are supported.</p>
      {rows.map((part, i) => {
        const [key, ...rest] = part.split("=");
        function set(v: string) {
          rows[i] = v;
          write(rows);
        }
        return (
          <div key={i} className="pair">
            <input
              aria-label={"Parameter key " + (i + 1)}
              placeholder="Key"
              value={key}
              onChange={(e) => set(e.target.value + "=" + rest.join("="))}
            />
            <input
              aria-label={"Parameter value " + (i + 1)}
              placeholder="Value"
              value={rest.join("=")}
              onChange={(e) => set(key + "=" + e.target.value)}
            />
            <button
              aria-label="Remove parameter"
              onClick={() => write(rows.filter((_, j) => j !== i))}
            >
              <Trash2 />
            </button>
          </div>
        );
      })}
      <button onClick={() => write([...rows, "="])}>
        <Plus />
        Add parameter
      </button>
    </>
  );
}

export function Builder({
  doc,
  index,
  select,
  update,
  admin,
  send,
  busy,
  response,
  resolvedBase,
}: {
  doc: Doc;
  index: number;
  select: (i: number) => void;
  update: (d: Doc) => void;
  admin: boolean;
  send: () => void;
  busy: boolean;
  response: React.ReactNode;
  resolvedBase: string;
}) {
  const [tab, pick] = useState("Params");
  const item = doc.items[index];
  const req = item?.request;
  const vars = doc.variables;
  const base = vars.baseUrl ?? "";
  function setItem(patch: Partial<Item>) {
    update({
      ...doc,
      items: doc.items.map((x, i) => (i === index ? { ...x, ...patch } : x)),
    });
  }
  function set(patch: Partial<Item["request"]>) {
    setItem({ request: { ...req, ...patch } });
  }
  function insert(copy?: Item) {
    const next: Item = copy
      ? { ...structuredClone(copy), name: copy.name.slice(0, 74) + " copy" }
      : {
          name: "Request " + (doc.items.length + 1),
          folder: "",
          variables: {},
          request: {
            method: "GET",
            url: base ? "{{baseUrl}}/" : "",
            headers: {},
            media: "application/json",
            timeout: 5000,
            body: "",
          },
        };
    select(doc.items.length);
    update({ ...doc, items: [...doc.items, next] });
    pick("Params");
  }
  const auth =
    Object.keys(req?.headers ?? {}).find(
      (k) => k.toLowerCase() === "authorization",
    ) ?? "Authorization";
  const current = req?.headers[auth] ?? "";
  const mode = current.startsWith("Bearer ")
    ? "Bearer"
    : current.startsWith("Basic ")
      ? "Basic"
      : current
        ? "Custom"
        : "None";
  function authorize(scheme: string, name: string) {
    const headers = { ...req.headers };
    if (scheme === "None") delete headers[auth];
    else
      headers[auth] =
        (scheme === "Custom" ? "" : scheme + " ") + "@secret:" + name;
    set({ headers });
  }
  const endpoint = req?.url.startsWith("{{baseUrl}}")
    ? req.url.slice(11)
    : req?.url;
  return (
    <>
      <div className="fields">
        {doc.kind !== "workspace" && (
          <label>
            {doc.kind === "environment"
              ? "Environment name"
              : "Collection name"}
            <input
              value={doc.name}
              maxLength={80}
              onChange={(e) => update({ ...doc, name: e.target.value })}
            />
          </label>
        )}
        {doc.kind !== "workspace" && (
          <label>
            Base URL
            <input
              placeholder="http://localhost:5000"
              value={base}
              onBlur={() => {
                if (base.endsWith("/"))
                  update({
                    ...doc,
                    variables: { ...vars, baseUrl: base.slice(0, -1) },
                  });
              }}
              onChange={(e) => {
                const variables = { ...vars };
                const value = e.target.value;
                if (value) variables.baseUrl = value;
                else delete variables.baseUrl;
                update({ ...doc, variables });
              }}
            />
          </label>
        )}
      </div>
      {doc.kind === "collection" && (
        <>
          <label>
            Description (optional)
            <input
              value={vars.collectionDescription ?? ""}
              onChange={(e) =>
                update({
                  ...doc,
                  variables: { ...vars, collectionDescription: e.target.value },
                })
              }
            />
          </label>
          <p>
            Enter a base URL once and use paths like /users, or enter a full
            request URL.
          </p>
        </>
      )}
      <details open={doc.kind !== "collection"}>
        <summary>Variables</summary>
        <Pairs
          title="variable"
          value={vars}
          change={(variables) => update({ ...doc, variables })}
        />
      </details>
      {doc.kind === "collection" && (
        <>
          <div className="builder-grid">
            <div className="request-list">
              <div className="eyebrow">Requests ({doc.items.length})</div>
              {doc.items.map((it, i) => (
                <button
                  key={i}
                  aria-pressed={i === index}
                  onClick={() => select(i)}
                >
                  <b>{it.request.method}</b>
                  <span>
                    {it.folder ? it.folder + " / " : ""}
                    {it.name || "Untitled"}
                  </span>
                </button>
              ))}
              <button
                disabled={doc.items.length >= 40}
                onClick={() => insert()}
              >
                <Plus />
                Add request
              </button>
            </div>
            {!item ? (
              <p>Add your first request to get started.</p>
            ) : (
              <div className="request-form">
                <div className="fields">
                  <label>
                    Request name
                    <input
                      value={item.name}
                      maxLength={80}
                      onChange={(e) => setItem({ name: e.target.value })}
                    />
                  </label>
                  <label>
                    Folder
                    <input
                      placeholder="Optional"
                      value={item.folder}
                      onChange={(e) => setItem({ folder: e.target.value })}
                    />
                  </label>
                </div>
                <div className="requestLine">
                  <select
                    aria-label="HTTP method"
                    value={req.method}
                    onChange={(e) => set({ method: e.target.value })}
                  >
                    {[
                      "GET",
                      "POST",
                      "PUT",
                      "PATCH",
                      "DELETE",
                      "HEAD",
                      "OPTIONS",
                    ].map((m) => (
                      <option key={m}>{m}</option>
                    ))}
                  </select>
                  <input
                    aria-label="Endpoint"
                    placeholder="/users or full URL"
                    value={endpoint}
                    onChange={(e) =>
                      set({
                        url:
                          (e.target.value.startsWith("/")
                            ? "{{baseUrl}}"
                            : "") + e.target.value,
                      })
                    }
                  />
                  <button
                    className="primary"
                    disabled={busy || !req.url || !item.name.trim()}
                    onClick={send}
                  >
                    Send
                  </button>
                </div>
                {req.url.startsWith("{{baseUrl}}") && (
                  <p>
                    {resolvedBase
                      ? "Target: " + resolvedBase + endpoint
                      : "Set a base URL or choose an environment before sending."}
                  </p>
                )}
                {response}
                <div className="builder-tabs">
                  {[
                    "Params",
                    "Headers",
                    "Body",
                    "Authorization",
                    "Options",
                  ].map((t) => (
                    <button
                      key={t}
                      aria-pressed={tab === t}
                      onClick={() => pick(t)}
                    >
                      {t}
                    </button>
                  ))}
                </div>
                {tab === "Params" ? (
                  <Params url={req.url} change={(url) => set({ url })} />
                ) : tab === "Headers" ? (
                  <>
                    <p>Headers are shared. Use @secret:name for credentials.</p>
                    <Pairs
                      title="header"
                      value={req.headers}
                      change={(headers) => set({ headers })}
                    />
                  </>
                ) : tab === "Body" ? (
                  <>
                    <label>
                      Content type
                      <select
                        value={req.media}
                        onChange={(e) => set({ media: e.target.value })}
                      >
                        {[
                          "application/json",
                          "text/plain",
                          "application/xml",
                          "application/x-www-form-urlencoded",
                        ].map((m) => (
                          <option key={m}>{m}</option>
                        ))}
                      </select>
                    </label>
                    <textarea
                      rows={6}
                      aria-label="Request body"
                      value={req.body}
                      onChange={(e) => set({ body: e.target.value })}
                    />
                  </>
                ) : tab === "Authorization" ? (
                  <>
                    <p>
                      Use a workspace secret name and a full URL with a fixed
                      host. Never paste credentials here.
                    </p>
                    <label>
                      Authorization type
                      <select
                        disabled={!admin}
                        value={mode}
                        onChange={(e) =>
                          authorize(
                            e.target.value,
                            current.split("@secret:")[1] ?? "",
                          )
                        }
                      >
                        {["None", "Bearer", "Basic", "Custom"].map((m) => (
                          <option key={m}>{m}</option>
                        ))}
                      </select>
                    </label>
                    {mode !== "None" && (
                      <label>
                        Secret reference
                        <input
                          disabled={!admin}
                          value={current.split("@secret:")[1] ?? ""}
                          onChange={(e) => authorize(mode, e.target.value)}
                        />
                      </label>
                    )}
                    {!admin && (
                      <p>Only workspace administrators can use secrets.</p>
                    )}
                  </>
                ) : (
                  <>
                    <label>
                      Timeout (ms)
                      <input
                        type="number"
                        min={1}
                        max={10000}
                        value={req.timeout}
                        onChange={(e) =>
                          set({ timeout: Number(e.target.value) })
                        }
                      />
                    </label>
                    <Pairs
                      title="request variable"
                      value={item.variables}
                      change={(variables) => setItem({ variables })}
                    />
                  </>
                )}
                <div className="builder-tools">
                  <button
                    disabled={!index}
                    onClick={() => {
                      const items = [...doc.items];
                      items.splice(index - 1, 0, ...items.splice(index, 1));
                      select(index - 1);
                      update({ ...doc, items });
                    }}
                  >
                    <ArrowUp />
                    Move earlier
                  </button>
                  <button
                    disabled={doc.items.length >= 40}
                    onClick={() => insert(item)}
                  >
                    <Copy />
                    Duplicate request
                  </button>
                  <button
                    onClick={() => {
                      if (confirm("Remove request from this draft?")) {
                        select(Math.max(0, index - 1));
                        update({
                          ...doc,
                          items: doc.items.filter((_, i) => i !== index),
                        });
                      }
                    }}
                  >
                    <Trash2 />
                    Remove request
                  </button>
                </div>
              </div>
            )}
          </div>
        </>
      )}
    </>
  );
}
