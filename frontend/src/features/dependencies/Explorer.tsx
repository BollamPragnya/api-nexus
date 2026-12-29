import { useState } from "react";
import { ReactFlow, Background, Controls, Position } from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import { api } from "../../services/api-client";
import { Busy, Problem, Modal, label } from "../../components/ui";
import { useChange, useData } from "../workspaces/Directory";

type Consumer = { id: string; name: string; owner: string };
type Link = Consumer & {
  consumerId: string;
  kind: string;
  path: string;
  method: string;
  location: string;
  field: string;
  status: string;
};
function Graph({ name, links }: { name: string; links: Link[] }) {
  const consumers = [...new Map(links.map((l) => [l.consumerId, l])).values()];
  const nodes = [
    {
      id: "api",
      type: "input",
      sourcePosition: Position.Right,
      position: { x: 0, y: (consumers.length - 1) * 40 },
      data: { label: name },
      style: { background: "#086950", color: "white" },
    },
    ...consumers.map((c, i) => ({
      id: c.consumerId,
      type: "output",
      targetPosition: Position.Left,
      position: { x: 320, y: i * 80 },
      data: { label: c.name },
    })),
  ];
  const edges = consumers.map((c) => ({
    id: c.consumerId,
    source: "api",
    target: c.consumerId,
    label: String(links.filter((l) => l.consumerId === c.consumerId).length),
  }));
  return (
    <div className="card" style={{ height: 275, overflow: "hidden" }}>
      <ReactFlow
        fitView
        nodes={nodes.map((node) => ({
          ...node,
          initialWidth: 150,
          initialHeight: 48,
          measured: { width: 150, height: 48 },
        }))}
        edges={edges}
        nodesDraggable={false}
        nodesConnectable={false}
        colorMode={
          document.documentElement.dataset.theme === "dark" ? "dark" : "light"
        }
      >
        <Background />
        <Controls showInteractive={false} />
      </ReactFlow>
    </div>
  );
}
export default function Explorer({
  path,
  name,
  editor,
}: {
  path: string;
  name: string;
  editor: boolean;
}) {
  const directory = path.slice(0, path.lastIndexOf("/")) + "/consumers";
  const [modal, set] = useState("");
  const [kind, choose] = useState("API");
  const consumers = useData<Consumer[]>(directory),
    links = useData<Link[]>(path + "/dependencies");
  const close = () => {
    set("");
    choose("API");
  };
  const create = useChange(
    (data) => api(directory, "POST", Object.fromEntries(data)),
    close,
  );
  const add = useChange(
    (data) =>
      api(path + "/dependencies", "POST", {
        path: "",
        method: "",
        location: kind === "RESPONSE_FIELD" ? "response" : "",
        field: "",
        status: "",
        ...Object.fromEntries(data),
      }),
    close,
  );
  const remove = useChange((data) =>
    api(path + "/dependencies/" + data.get("id"), "DELETE"),
  );
  if (links.error || consumers.error)
    return (
      <Problem
        error={links.error || consumers.error}
        retry={() => {
          links.refetch();
          consumers.refetch();
        }}
      />
    );
  if (links.isPending || consumers.isPending) return <Busy />;
  return (
    <div className="stack">
      {editor && (
        <div className="row wrap">
          <button
            onClick={() => {
              create.reset();
              set("consumer");
            }}
          >
            New consumer
          </button>
          {!!consumers.data.length && (
            <button
              className="primary"
              onClick={() => {
                add.reset();
                set("link");
              }}
            >
              Map dependency
            </button>
          )}
        </div>
      )}
      {!links.data.length ? (
        <p className="card feedback">
          Coverage unknown · No dependencies registered.
        </p>
      ) : (
        <>
          <Graph
            key={links.data.map((l) => l.id).join()}
            name={name}
            links={links.data}
          />
          <div className="card">
            {links.data.map((l) => (
              <div className="line wrap" key={l.id}>
                <div className="grow">
                  <strong>
                    {l.name} · {l.owner}
                  </strong>
                  <p>
                    {label(l.kind)} {l.method} {l.path} {l.location} {l.status}{" "}
                    {l.field}
                  </p>
                </div>
                {editor && (
                  <button
                    disabled={remove.isPending}
                    onClick={() => {
                      if (confirm("Remove this mapping?")) {
                        const f = new FormData();
                        f.set("id", l.id);
                        remove.mutate(f);
                      }
                    }}
                  >
                    Remove
                  </button>
                )}
              </div>
            ))}
          </div>
        </>
      )}
      {remove.error && <Problem error={remove.error} />}
      <h2>Workspace consumers</h2>
      {!consumers.data.length ? (
        <p>No consumers yet.</p>
      ) : (
        consumers.data.map((c) => (
          <p key={c.id}>
            {c.name} · {c.owner}
          </p>
        ))
      )}
      {modal === "consumer" && (
        <Modal title="New consumer" close={close}>
          <form
            className="stack"
            onSubmit={(e) => {
              e.preventDefault();
              create.mutate(new FormData(e.currentTarget));
            }}
          >
            <label>
              Consumer name
              <input name="name" required maxLength={100} />
            </label>
            <label>
              Consumer owner
              <input name="owner" required maxLength={120} />
            </label>
            {create.error && <Problem error={create.error} />}
            <button disabled={create.isPending} className="primary">
              Save consumer
            </button>
          </form>
        </Modal>
      )}
      {modal === "link" && (
        <Modal title="Map dependency" close={close}>
          <form
            className="stack"
            onSubmit={(e) => {
              e.preventDefault();
              add.mutate(new FormData(e.currentTarget));
            }}
          >
            <label>
              Consumer
              <select name="consumerId">
                {consumers.data.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Dependency level
              <select
                name="kind"
                value={kind}
                onChange={(e) => choose(e.target.value)}
              >
                {[
                  "API",
                  "ENDPOINT",
                  "METHOD",
                  "PARAMETER",
                  "RESPONSE_FIELD",
                ].map((k) => (
                  <option value={k} key={k}>
                    {k === "API" ? k : label(k)}
                  </option>
                ))}
              </select>
            </label>
            {kind !== "API" && (
              <label>
                Endpoint path
                <input
                  required
                  name="path"
                  placeholder="/users/me"
                  maxLength={512}
                />
              </label>
            )}
            {!["API", "ENDPOINT"].includes(kind) && (
              <label>
                HTTP method
                <select name="method">
                  {[
                    "GET",
                    "POST",
                    "PUT",
                    "PATCH",
                    "DELETE",
                    "HEAD",
                    "OPTIONS",
                    "TRACE",
                  ].map((m) => (
                    <option key={m}>{m}</option>
                  ))}
                </select>
              </label>
            )}
            {kind === "PARAMETER" && (
              <label>
                Location
                <select name="location">
                  {["query", "path", "cookie", "header"].map((k) => (
                    <option key={k}>{k}</option>
                  ))}
                </select>
              </label>
            )}
            {kind === "RESPONSE_FIELD" && (
              <label>
                Response status
                <input required name="status" defaultValue="200" />
              </label>
            )}
            {["PARAMETER", "RESPONSE_FIELD"].includes(kind) && (
              <label>
                {kind === "PARAMETER" ? "Parameter name" : "Response field"}
                <input
                  required
                  name="field"
                  placeholder="email"
                  maxLength={500}
                />
              </label>
            )}
            {add.error && <Problem error={add.error} />}
            <button className="primary" disabled={add.isPending}>
              Save dependency
            </button>
          </form>
        </Modal>
      )}
    </div>
  );
}
