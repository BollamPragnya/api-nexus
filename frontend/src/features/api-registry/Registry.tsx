import { useState, lazy, Suspense } from "react";
const Explorer = lazy(() => import("../dependencies/Explorer"));
const Analysis = lazy(() => import("../contracts/Analysis"));
import { useSearchParams } from "react-router-dom";
import { Plus, ArrowLeft, FileCode2, Upload, CheckCircle2 } from "lucide-react";
import { useMutation } from "@tanstack/react-query";
import { api } from "../../services/api-client";
import { useChange, useData } from "../workspaces/Directory";
import { Busy, Problem, Modal, date, label } from "../../components/ui";
import "./registry.css";
const Governance = lazy(() => import("../governance/Governance"));

export type Entry = {
  id: string;
  name: string;
  owner: string;
  description: string;
  baseUrl: string;
  status: string;
  baselineId: string | null;
  deprecatedAt: string | null;
};
export type Version = {
  id: string;
  label: string;
  notes: string;
  checksum: string;
  uploadedAt: string;
  format: string;
};
export type Source = { source: string; format: string };
type Preview = {
  title: string;
  version: string;
  operations: { method: string; path: string; deprecated: boolean }[];
  reviewRequired: boolean;
  schemas: unknown;
  securitySchemes: unknown;
};

function Editor({
  path,
  entry,
  done,
}: {
  path: string;
  entry?: Entry;
  done: () => void;
}) {
  const save = useChange(
    (data) => api(path, entry ? "PATCH" : "POST", Object.fromEntries(data)),
    done,
  );
  return (
    <Modal title={entry ? "Edit API" : "Register API"} close={done}>
      <form
        className="stack"
        onSubmit={(e) => {
          e.preventDefault();
          save.mutate(new FormData(e.currentTarget));
        }}
      >
        <label>
          API name
          <input
            name="name"
            maxLength={100}
            required
            defaultValue={entry?.name}
          />
        </label>
        <label>
          Owner
          <input
            name="owner"
            required
            maxLength={120}
            defaultValue={entry?.owner}
          />
        </label>
        <label>
          Base URL
          <input
            type="url"
            name="baseUrl"
            placeholder="https://api.example.com"
            required
            maxLength={500}
            defaultValue={entry?.baseUrl}
          />
        </label>
        <label>
          Description
          <textarea
            name="description"
            maxLength={1000}
            defaultValue={entry?.description}
          />
        </label>
        <label>
          Lifecycle
          <select name="status" defaultValue={entry?.status}>
            {["DRAFT", "ACTIVE", "DEPRECATED", "RETIRED"].map((s) => (
              <option key={s} value={s}>
                {label(s)}
              </option>
            ))}
          </select>
        </label>
        {save.error && <Problem error={save.error} />}
        <button className="primary" disabled={save.isPending}>
          Save API
        </button>
      </form>
    </Modal>
  );
}
function Importer({ path, close }: { path: string; close: () => void }) {
  const preview = useMutation({
    mutationFn: async (file: File) => {
      if (file.size > 1048576 || !file.size)
        throw Error("Choose a nonempty file up to 1 MiB.");
      if (!/\.(json|ya?ml)$/i.test(file.name))
        throw Error("Choose JSON or YAML.");
      const document = {
        source: new TextDecoder("utf-8", {
          fatal: true,
          ignoreBOM: true,
        }).decode(await file.arrayBuffer()),
        format: file.name.toLowerCase().endsWith(".json") ? "JSON" : "YAML",
      };
      return {
        document,
        result: await api<Preview>(path + "/preview", "POST", document),
      };
    },
  });
  const save = useChange(
    (data) =>
      api(path + "/versions", "POST", {
        ...Object.fromEntries(data),
        document: preview.data?.document,
      }),
    close,
  );
  const p = preview.data?.result;
  return (
    <Modal title="Import OpenAPI" close={close}>
      <p>
        Choose a local OpenAPI 3.0 file. Imports never replace the baseline.
      </p>
      <label>
        JSON or YAML
        <input
          type="file"
          disabled={preview.isPending || save.isPending}
          accept=".yaml,.yml,.json"
          onChange={(e) => {
            preview.reset();
            save.reset();
            const f = e.target.files?.[0];
            if (f) preview.mutate(f);
          }}
        />
      </label>
      {preview.error && <Problem error={preview.error} />}
      {preview.isPending && <Busy />}
      {p && (
        <form
          className="stack"
          onSubmit={(e) => {
            e.preventDefault();
            save.mutate(new FormData(e.currentTarget));
          }}
        >
          <section className="preview">
            <strong>
              {p.title} · {p.operations.length} operations
            </strong>
            {p.reviewRequired && (
              <p>Includes constructs that may require review.</p>
            )}
            {p.operations.map((op) => (
              <details key={op.method + op.path}>
                <summary>
                  {op.method} {op.path} {op.deprecated ? "· Deprecated" : ""}
                </summary>
                <pre>{JSON.stringify(op, null, 2)}</pre>
              </details>
            ))}
            <details>
              <summary>Schemas and authentication</summary>
              <pre>
                {JSON.stringify(
                  { schemas: p.schemas, security: p.securitySchemes },
                  null,
                  2,
                )}
              </pre>
            </details>
          </section>
          <label>
            Version label
            <input
              required
              name="label"
              maxLength={64}
              defaultValue={p.version}
            />
          </label>
          <label>
            Change notes
            <textarea name="notes" maxLength={2000} />
          </label>
          {save.error && <Problem error={save.error} />}
          <button className="primary" disabled={save.isPending}>
            Save candidate
          </button>
        </form>
      )}
    </Modal>
  );
}
function Versions({
  canCompare,
  entry,
  path,
  admin,
  editor,
  back,
}: {
  entry: Entry;
  path: string;
  admin: boolean;
  canCompare: boolean;
  editor: boolean;
  back: () => void;
}) {
  const [modal, set] = useState("");
  const [tab, show] = useState("API Versions");
  const history = useData<Version[]>(path + "/versions");
  const source = useData<Source>(
    path + "/versions/" + modal,
    modal.length === 36,
  );
  const promote = useChange((data) =>
    api(path + "/versions/" + data.get("id") + "/promote", "POST"),
  );
  return (
    <div className="stack">
      <div className="row between wrap">
        <button onClick={back}>
          <ArrowLeft />
          All APIs
        </button>
        {editor && (
          <div className="row wrap">
            <button onClick={() => set("edit")}>Edit API</button>
            <button className="primary" onClick={() => set("import")}>
              <Upload />
              Import version
            </button>
          </div>
        )}
      </div>
      <section className="card panel">
        <div className="row between wrap">
          <h2>{entry.name}</h2>
          <span className="badge">{label(entry.status)}</span>
        </div>
        <p>
          {entry.owner} · {entry.baseUrl}
        </p>
        <p>{entry.description}</p>
        {entry.deprecatedAt && (
          <p>
            Deprecated on {new Date(entry.deprecatedAt).toLocaleDateString()}
          </p>
        )}
      </section>
      <div className="row wrap">
        {[
          "API Versions",
          "Dependency Explorer",
          "Contract Analysis",
          "Governance",
        ].map((t) => (
          <button
            aria-pressed={tab === t}
            key={t}
            className={tab === t ? "primary" : ""}
            onClick={() => show(t)}
          >
            {t}
          </button>
        ))}
      </div>
      {tab === "Governance" ? (
        <Suspense fallback={<Busy />}>
          {history.error ? (
            <Problem error={history.error} retry={history.refetch} />
          ) : history.isPending ? (
            <Busy />
          ) : (
            <Governance
              key={entry.baselineId + ":" + history.data.length}
              path={path}
              versions={history.data}
              entry={entry}
              admin={admin}
              canCompare={canCompare}
            />
          )}
        </Suspense>
      ) : tab === "Dependency Explorer" ? (
        <Suspense fallback={<Busy />}>
          <Explorer path={path} name={entry.name} editor={editor} />
        </Suspense>
      ) : tab === "Contract Analysis" ? (
        <Suspense fallback={<Busy />}>
          {history.error ? (
            <Problem error={history.error} retry={history.refetch} />
          ) : history.isPending ? (
            <Busy />
          ) : (
            <Analysis
              path={path}
              versions={history.data}
              entry={entry}
              canCompare={canCompare}
            />
          )}
        </Suspense>
      ) : (
        <>
          <h2>API Versions</h2>
          {promote.error && <Problem error={promote.error} />}
          {history.isPending ? (
            <Busy />
          ) : history.error ? (
            <Problem error={history.error} retry={history.refetch} />
          ) : !history.data.length ? (
            <p className="feedback card">No versions imported yet.</p>
          ) : (
            history.data.map((v) => (
              <article key={v.id} className="card panel">
                <div className="row between wrap">
                  <div className="row wrap">
                    <strong>{v.label}</strong>
                    <span className="badge">
                      {v.id === entry.baselineId
                        ? "Approved baseline"
                        : "Candidate"}
                    </span>
                  </div>
                  <time>{date(v.uploadedAt)}</time>
                </div>
                <p>{v.notes}</p>
                <p className="checksum">SHA-256 · {v.checksum}</p>
                <div className="row wrap">
                  <button onClick={() => set(v.id)}>
                    <FileCode2 />
                    View source
                  </button>
                  {admin && v.id !== entry.baselineId && (
                    <button
                      disabled={promote.isPending}
                      onClick={() => {
                        if (
                          confirm("Approve " + v.label + " as the baseline?")
                        ) {
                          const f = new FormData();
                          f.set("id", v.id);
                          promote.mutate(f);
                        }
                      }}
                    >
                      <CheckCircle2 />
                      Promote
                    </button>
                  )}
                </div>
              </article>
            ))
          )}
        </>
      )}
      {modal === "edit" && (
        <Editor entry={entry} path={path} done={() => set("")} />
      )}
      {modal === "import" && <Importer path={path} close={() => set("")} />}
      {modal.length === 36 && (
        <Modal title="Version source" close={() => set("")}>
          {source.isPending ? (
            <Busy />
          ) : source.error ? (
            <Problem error={source.error} />
          ) : (
            <pre>{source.data.source}</pre>
          )}
        </Modal>
      )}
    </div>
  );
}

export function Registry({ path, role }: { path: string; role: string }) {
  const [params, setParams] = useSearchParams();
  const [creating, create] = useState(false);
  const list = useData<Entry[]>(path);
  const admin = ["WORKSPACE_ADMIN", "ORGANIZATION_ADMIN"].includes(role),
    editor = admin || role === "DEVELOPER";
  if (list.isPending) return <Busy />;
  if (list.error) return <Problem error={list.error} retry={list.refetch} />;
  const selected = list.data.find((e) => e.id === params.get("api"));
  if (selected)
    return (
      <Versions
        canCompare={role !== "VIEWER"}
        entry={selected}
        key={selected.id}
        path={path + "/" + selected.id}
        admin={admin}
        editor={editor}
        back={() => setParams({})}
      />
    );
  return (
    <div className="stack">
      <div className="row between wrap">
        <p>{list.data.length} registered in this workspace</p>
        {editor && (
          <button className="primary" onClick={() => create(true)}>
            <Plus />
            Register API
          </button>
        )}
      </div>
      {!list.data.length ? (
        <div className="empty card">
          <FileCode2 />
          <h2>No registered APIs yet</h2>
          <p>Register an API to track its contracts and approved baseline.</p>
        </div>
      ) : (
        <div className="gridCards">
          {list.data.map((e) => (
            <button
              className="card space apiCard"
              key={e.id}
              onClick={() => setParams({ api: e.id })}
            >
              <span className="badge">{label(e.status)}</span>
              <h2>{e.name}</h2>
              <p>{e.owner}</p>
              <p>{e.baselineId ? "Baseline approved" : "No baseline"}</p>
            </button>
          ))}
        </div>
      )}
      {creating && <Editor path={path} done={() => create(false)} />}
    </div>
  );
}
