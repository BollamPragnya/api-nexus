import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import {
  Line,
  LineChart,
  ResponsiveContainer,
  XAxis,
  YAxis,
  Legend,
  Tooltip,
} from "recharts";
import { api } from "../../services/api-client";
import { useData } from "../workspaces/Directory";
import { Problem, Busy } from "../../components/ui";
type Report = Record<string, Record<string, string | number | null>[]>;
const day = (offset: number) =>
  new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
export function Dashboard({ path }: { path: string }) {
  const [from, start] = useState(day(-29)),
    [to, end] = useState(day(0));
  const query = "?" + new URLSearchParams({ from, to });
  const url = path + "/reports";
  const result = useData<Report>(url + query, !!from && !!to);
  const data = result.data;
  const save = useMutation({
    mutationFn: async (type: "json" | "csv") => {
      const contents =
        type === "json"
          ? JSON.stringify(data, null, 2)
          : await api<string>(url + "/csv" + query);
      const link = document.createElement("a");
      link.href = URL.createObjectURL(
        new Blob([contents], {
          type: type === "json" ? "application/json" : "text/csv",
        }),
      );
      link.download = "nexus-" + from + "-" + to + "." + type;
      link.click();
      setTimeout(() => URL.revokeObjectURL(link.href), 1000);
    },
  });
  return (
    <div className="lab">
      <section className="card">
        <h3>Workspace report · UTC</h3>
        <div className="line wrap">
          <label>
            From
            <input
              type="date"
              value={from}
              onChange={(e) => start(e.target.value)}
            />
          </label>
          <label>
            Through
            <input
              type="date"
              value={to}
              onChange={(e) => end(e.target.value)}
            />
          </label>
          <button onClick={() => result.refetch()}>Refresh report</button>
          <button disabled={!data} onClick={() => save.mutate("json")}>
            Export JSON
          </button>
          <button disabled={!data} onClick={() => save.mutate("csv")}>
            Export CSV
          </button>
        </div>
        {save.error && <Problem error={save.error} />}
      </section>
      {result.isLoading && <Busy />}
      {result.error && <Problem error={result.error} />}
      {data && (
        <>
          <div
            style={{
              display: "grid",
              gridTemplateColumns: "repeat(auto-fit,minmax(145px,1fr))",
              gap: 10,
            }}
          >
            {["requests", "tests", "health"].flatMap((k) =>
              Object.entries(data[k][0]).map(([label, v]) => (
                <section key={label} className="card" data-testid={label}>
                  <small>{label.replaceAll("_", " ").toUpperCase()}</small>
                  <h2>
                    {v == null
                      ? "—"
                      : Number(Number(v).toFixed(2)) +
                        (["pass_rate", "availability"].includes(label)
                          ? "%"
                          : "")}
                  </h2>
                </section>
              )),
            )}
          </div>
          <section className="card">
            <h3>Request trend</h3>
            {data.trends.length ? (
              <ResponsiveContainer width="100%" height={230}>
                <LineChart data={data.trends}>
                  <XAxis dataKey="day" />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Legend />
                  <Line dataKey="requests" stroke="#0b947f" />
                  <Line dataKey="errors" stroke="#e07442" />
                </LineChart>
              </ResponsiveContainer>
            ) : (
              <p>No requests in this period.</p>
            )}
          </section>
          {["findings", "releases", "activity"].map((k) => (
            <section className="card" key={k}>
              <h3>{k.toUpperCase()}</h3>
              {data[k].length ? (
                data[k].map((r, i) => (
                  <p className="line wrap" key={i}>
                    {Object.entries(r).map(([label, value]) => (
                      <span key={label}>
                        {label.replaceAll("_", " ")} · {value}
                      </span>
                    ))}
                  </p>
                ))
              ) : (
                <p>No records in this period.</p>
              )}
            </section>
          ))}
        </>
      )}
    </div>
  );
}
