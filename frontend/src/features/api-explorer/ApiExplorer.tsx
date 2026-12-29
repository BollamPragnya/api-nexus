import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { api } from "../../services/api-client";
import { useData } from "../workspaces/Directory";
import { Problem } from "../../components/ui";
import "./explorer.css";

type Result = {
  status: number;
  durationMs: number;
  bytes: number;
  body: string;
  headers: Record<string, string>;
  error: string | null;
};
type History = {
  id: string;
  method: string;
  status: number;
  duration_ms: number;
  started: string;
  error: string | null;
};
function object(text: string): Record<string, string> {
  const value = JSON.parse(text || "{}");
  if (
    !value ||
    typeof value !== "object" ||
    Array.isArray(value) ||
    Object.values(value).some((x) => typeof x !== "string")
  )
    throw Error("Enter an object with string values.");
  return value;
}
function pretty(text: string) {
  try {
    return JSON.stringify(JSON.parse(text), null, 2);
  } catch {
    return text;
  }
}
export function ApiExplorer({ path }: { path: string }) {
  const history = useData<History[]>(path + "/executions");
  const [auth, setAuth] = useState("None");
  const [raw, setRaw] = useState(false);
  const send = useMutation({
    mutationFn: async (data: FormData) => {
      const field = (name: string) => String(data.get(name) || "");
      let url = field("url");
      for (const [key, value] of Object.entries(object(field("params"))))
        url = url.replaceAll("{" + key + "}", encodeURIComponent(value));
      const target = new URL(url);
      for (const [key, value] of Object.entries(object(field("query"))))
        target.searchParams.append(key, value);
      const headers = object(field("headers"));
      if (auth === "Basic")
        headers.Authorization =
          "Basic " + btoa(field("username") + ":" + field("secret"));
      if (auth === "Bearer")
        headers.Authorization = "Bearer " + field("secret");
      if (auth === "API key") headers[field("key")] = field("secret");
      return api<Result>(path + "/executions", "POST", {
        method: field("method"),
        url: target.href,
        headers,
        media: field("media"),
        body: field("body"),
        timeout: Number(field("timeout")),
      });
    },
    onSuccess: () => history.refetch(),
  });
  const result = send.data;
  return (
    <div className="lab">
      <section className="card">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            send.mutate(new FormData(e.currentTarget));
          }}
        >
          <div className="requestLine">
            <select aria-label="Method" name="method">
              {["GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"].map(
                (m) => (
                  <option key={m}>{m}</option>
                ),
              )}
            </select>
            <input
              aria-label="Request URL"
              name="url"
              defaultValue="http://127.0.0.1:8081/api/v1/products/1"
              required
            />
            <button className="primary" disabled={send.isPending}>
              Send request
            </button>
          </div>
          <details>
            <summary>Parameters and headers</summary>
            {["params", "query", "headers"].map((name, i) => (
              <label key={name}>
                {["Path parameters", "Query parameters", "Headers"][i]} · JSON
                object
                <input name={name} placeholder='{"key":"value"}' />
              </label>
            ))}
          </details>
          <details>
            <summary>Authentication and timeout</summary>
            <label>
              Authentication
              <select value={auth} onChange={(e) => setAuth(e.target.value)}>
                {["None", "Basic", "Bearer", "API key"].map((a) => (
                  <option key={a}>{a}</option>
                ))}
              </select>
            </label>
            {auth === "Basic" && (
              <label>
                Username
                <input name="username" required />
              </label>
            )}
            {auth === "API key" && (
              <label>
                Header name
                <input name="key" required />
              </label>
            )}
            {auth !== "None" && (
              <label>
                Credential
                <input
                  type="password"
                  name="secret"
                  required
                  autoComplete="off"
                />
              </label>
            )}
            <label>
              Timeout (ms)
              <input
                name="timeout"
                type="number"
                defaultValue={10000}
                min={1}
                max={10000}
                required
              />
            </label>
          </details>
          <details>
            <summary>Request body</summary>
            <select aria-label="Content type" name="media">
              {[
                "application/json",
                "text/plain",
                "application/xml",
                "application/x-www-form-urlencoded",
              ].map((m) => (
                <option key={m}>{m}</option>
              ))}
            </select>
            <textarea aria-label="Body" name="body" rows={6} />
          </details>
        </form>
      </section>
      {send.error && <Problem error={send.error} />}
      {result && (
        <section className="card">
          <h3>
            {result.error || "HTTP " + result.status} · {result.durationMs} ms ·{" "}
            {result.bytes} bytes
          </h3>
          <details>
            <summary>Response headers</summary>
            <pre>{JSON.stringify(result.headers, null, 2)}</pre>
          </details>
          <button onClick={() => setRaw(!raw)}>
            {raw ? "Format body" : "View raw"}
          </button>
          <pre data-testid="response-body">
            {raw ? result.body : pretty(result.body)}
          </pre>
        </section>
      )}
      <section className="card">
        <h3>Execution history</h3>
        {history.error && <Problem error={history.error} />}
        {history.data?.map((x) => (
          <p key={x.id}>
            {new Date(x.started).toLocaleString()} · {x.method} ·{" "}
            {x.error || x.status} · {x.duration_ms} ms
          </p>
        ))}
        {!history.data?.length && (
          <p>Send a request to record its status and timing.</p>
        )}
      </section>
    </div>
  );
}
