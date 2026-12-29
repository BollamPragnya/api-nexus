import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api } from "../../services/api-client";
import { useData } from "../workspaces/Directory";
import { Problem } from "../../components/ui";
const sample = {
  name: "Product smoke",
  kind: "smoke",
  tags: ["sandbox"],
  target: { collection: "Sandbox", environment: "" },
  retries: 0,
  assertions: [
    { type: "STATUS", path: "", expected: "200" },
    { type: "JSON_PATH", path: "$.priceCents", expected: "850" },
  ],
  format: "JSON",
  dataset: "",
};
type Run = {
  id: string;
  name: string;
  started: string;
  passed: number;
  failed: number;
  skipped: number;
  duration_ms: number;
};
const format = (x: unknown) => JSON.stringify(x, null, 2);
function Details({ url, id }: { url: string; id: string }) {
  const details = useData<unknown[]>(url + "/history/" + id, !!id);
  return details.error ? (
    <Problem error={details.error} />
  ) : (
    <pre>{format(details.data)}</pre>
  );
}
export function SuiteEditor({ path }: { path: string; admin: boolean }) {
  const url = path + "/suites";
  const cache = useQueryClient();
  const definitions = useData<(typeof sample)[]>(url);
  const history = useData<Run[]>(url + "/history");
  const [text, edit] = useState(format(sample));
  const [pair, choose] = useState(["", ""]);
  const [message, show] = useState("");
  const action = useMutation({
    mutationFn: async (fn: () => Promise<string>) => fn(),
    onSuccess: async (msg) => {
      show(msg);
      await cache.invalidateQueries();
    },
  });
  const left = history.data?.find((r) => r.id === pair[0]);
  const right = history.data?.find((r) => r.id === pair[1]);
  return (
    <div className="lab">
      <section className="card">
        <h3>Test Suites</h3>
        {definitions.error && <Problem error={definitions.error} />}
        {definitions.data?.map((d) => (
          <button key={d.name} onClick={() => edit(format(d))}>
            {d.name} · {d.tags.join(", ")}
          </button>
        ))}
        <p>
          Apply checks to each request in the saved collection. The example uses
          the Sandbox collection. Use STATUS, TIME_MS, SIZE, HEADER, BODY,
          JSON_PATH or SCHEMA.
        </p>
        <textarea
          rows={17}
          aria-label="Suite definition"
          value={text}
          onChange={(e) => edit(e.target.value)}
        />
        <label>
          Dataset · CSV or JSON
          <input
            type="file"
            accept=".csv,.json"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file)
                action.mutate(async () => {
                  if (file.size > 65536) throw Error("Maximum 64 KiB");
                  edit(
                    format({
                      ...JSON.parse(text),
                      format: file.name.toLowerCase().endsWith(".csv")
                        ? "CSV"
                        : "JSON",
                      dataset: await file.text(),
                    }),
                  );
                  return "Review data before saving.";
                });
            }}
          />
        </label>
        <button
          onClick={() =>
            action.mutate(async () => {
              await api(url, "PUT", JSON.parse(text));
              return "Suite saved";
            })
          }
        >
          Save suite
        </button>
        <button
          className="primary"
          disabled={action.isPending}
          onClick={() =>
            action.mutate(async () => {
              const r = await api<Run>(
                url + "/run?name=" + encodeURIComponent(JSON.parse(text).name),
                "POST",
                {},
              );
              choose([r.id, pair[0]]);
              return (
                r.passed +
                " passed · " +
                r.failed +
                " failed · " +
                r.skipped +
                " skipped"
              );
            })
          }
        >
          Run saved suite
        </button>
        {action.error && <Problem error={action.error} />}
        <p role="status">{message}</p>
      </section>
      <section className="card">
        <h3>Test Executions</h3>
        {history.error && <Problem error={history.error} />}
        {left && right && (
          <p>
            Second run minus first · {right.passed - left.passed} passed ·{" "}
            {right.failed - left.failed} failed ·{" "}
            {right.duration_ms - left.duration_ms} ms
          </p>
        )}
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit,minmax(min(100%,290px),1fr))",
            gap: 12,
          }}
        >
          {pair.map((id, i) => (
            <div key={i}>
              <label>
                Run {i + 1}
                <select
                  value={id}
                  onChange={(e) =>
                    choose(pair.map((v, j) => (i === j ? e.target.value : v)))
                  }
                >
                  <option value="">Select an execution</option>
                  {history.data?.map((r) => (
                    <option value={r.id} key={r.id}>
                      {r.name} · {new Date(r.started).toLocaleString()} ·{" "}
                      {r.passed} passed · {r.failed} failed
                    </option>
                  ))}
                </select>
              </label>
              {id && <Details id={id} url={url} />}
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
