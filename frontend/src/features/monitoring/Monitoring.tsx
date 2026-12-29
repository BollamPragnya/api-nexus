import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import {
  LineChart,
  Line,
  Tooltip,
  XAxis,
  YAxis,
  ResponsiveContainer,
} from "recharts";
import { api } from "../../services/api-client";
import { useData } from "../workspaces/Directory";
import { Problem } from "../../components/ui";
type Job = {
  id: string;
  name: string;
  next_due: string;
  failures: number;
  enabled: boolean;
  definition: string;
};
type Alert = { id: string; message: string; created: string };
type Run = {
  id: string;
  started: string;
  duration_ms: number;
  ok: boolean;
  status: number;
  reason: string;
  attempts: number;
};
const sample = {
  name: "Product health",
  kind: "HEALTH",
  target: "http://127.0.0.1:8081/api/v1/products/1",
  environment: "",
  intervalSeconds: 300,
  expectedStatus: 200,
  timeout: 5000,
  latency: 3000,
  threshold: 3,
  retries: 0,
};
function Chart({
  data,
  field,
  title,
}: {
  data: Run[];
  field: string;
  title: string;
}) {
  const plot = [...data].reverse().map((r) => ({
    ...r,
    availability: r.ok ? 100 : 0,
    time: new Date(r.started).toISOString().slice(11, 19),
  }));
  return (
    <div>
      <h4>{title}</h4>
      <ResponsiveContainer width="100%" height={185}>
        <LineChart data={plot}>
          <XAxis dataKey="time" />
          <YAxis />
          <Tooltip />
          <Line
            dataKey={field}
            type="stepAfter"
            stroke="#118974"
            isAnimationActive={false}
          />
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}
export function Monitoring({ path, admin }: { path: string; admin: boolean }) {
  const url = path + "/jobs";
  const cache = useQueryClient();
  const jobs = useData<Job[]>(url);
  const alerts = useData<Alert[]>(url + "/notifications");
  const [id, select] = useState("");
  const history = useData<Run[]>(url + "/" + id, !!id);
  const [text, edit] = useState(JSON.stringify(sample, null, 2));
  const act = useMutation({
    mutationFn: (fn: () => Promise<unknown>) => fn(),
    onSuccess: async () => {
      await cache.invalidateQueries();
    },
  });
  return (
    <div className="lab">
      <section className="card">
        <h3>Notifications</h3>
        {alerts.data?.map((a) => (
          <p key={a.id}>
            {new Date(a.created).toLocaleString()} · {a.message}
          </p>
        ))}
        {alerts.error && <Problem error={alerts.error} />}
        {alerts.data?.length === 0 && <p>No alerts recorded.</p>}
      </section>
      <section className="card">
        <h3>Scheduled jobs</h3>
        <button onClick={() => cache.invalidateQueries()}>
          Refresh history
        </button>
        {jobs.error && <Problem error={jobs.error} />}
        {jobs.data?.map((j) => (
          <div key={j.id}>
            <button onClick={() => select(j.id)}>{j.name}</button>
            {j.enabled
              ? "Next due " + new Date(j.next_due).toISOString()
              : "Paused"}{" "}
            · {j.failures} consecutive failures
            {admin && (
              <>
                <button
                  onClick={() =>
                    act.mutate(() =>
                      api(
                        url + "/" + j.id + "?enabled=" + !j.enabled,
                        "PATCH",
                        {},
                      ),
                    )
                  }
                >
                  {j.enabled ? "Pause" : "Resume"}
                </button>
                <button
                  disabled={!j.enabled || act.isPending}
                  onClick={() => {
                    select(j.id);
                    act.mutate(() =>
                      api(url + "/" + j.id + "/run", "POST", {}),
                    );
                  }}
                >
                  Run now
                </button>
              </>
            )}
            <details>
              <summary>Configuration</summary>
              <pre>{JSON.stringify(JSON.parse(j.definition), null, 2)}</pre>
            </details>
          </div>
        ))}
        {act.error && <Problem error={act.error} />}
      </section>
      {id && (
        <section className="card">
          <h3>Last 100 checks · UTC</h3>
          {history.error && <Problem error={history.error} />}
          {history.data?.length ? (
            <>
              <Chart
                data={history.data}
                field="availability"
                title="Availability (%)"
              />
              <Chart
                data={history.data}
                field="duration_ms"
                title="Response time (ms)"
              />
              {history.data.map((r) => (
                <p key={r.id}>
                  {new Date(r.started).toISOString()} · {r.reason} ·{" "}
                  {r.status || "—"} · {r.duration_ms} ms · attempts {r.attempts}
                </p>
              ))}
            </>
          ) : (
            <p>No checks recorded.</p>
          )}
        </section>
      )}
      {admin && (
        <section className="card">
          <h3>New schedule</h3>
          <p>
            Use HEALTH with a URL, SUITE or COLLECTION with a saved name, or
            DEPRECATION with a workspace label. Minimum interval 60 seconds.
          </p>
          <textarea
            aria-label="Schedule definition"
            value={text}
            onChange={(e) => edit(e.target.value)}
            rows={14}
          />
          <button
            className="primary"
            disabled={act.isPending}
            onClick={() =>
              act.mutate(async () =>
                select(await api<string>(url, "POST", JSON.parse(text))),
              )
            }
          >
            Create schedule
          </button>
        </section>
      )}
    </div>
  );
}
