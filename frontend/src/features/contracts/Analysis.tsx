import { lazy, Suspense, useState } from "react";
import { api } from "../../services/api-client";
import { Busy, Problem, label, date } from "../../components/ui";
import { useData, useChange } from "../workspaces/Directory";
import type { Entry, Version, Source } from "../api-registry/Registry";
const Diff = lazy(() => import("./Diff"));
type Finding = {
  id: string;
  rule: string;
  method: string;
  path: string;
  field: string;
  severity: string;
  explanation: string;
  before: string;
  after: string;
  status: string;
  location: string;
};
type Match = {
  findingId: string;
  consumerId: string;
  consumer: string;
  owner: string;
  confidence: string;
  advice: string;
};
type History = {
  id: string;
  baseline: string;
  candidate: string;
  createdAt: string;
};
export type Impact = {
  comparison: { decision: string; findings: Finding[] };
  matches: Match[];
  unknown: string[];
};
type Report = History & { result: Impact };

export function Findings({ result }: { result: Impact }) {
  const [filter, set] = useState("");
  const findings = result.comparison.findings.filter(
    (f) => !filter || f.severity === filter,
  );
  return (
    <div className="stack">
      <div className="row between wrap">
        <h2>Findings · {result.comparison.decision}</h2>
        <label>
          Severity
          <select value={filter} onChange={(e) => set(e.target.value)}>
            <option value="">All severities</option>
            {[
              "BREAKING",
              "REVIEW_REQUIRED",
              "WARNING",
              "COMPATIBLE",
              "INFORMATIONAL",
            ].map((x) => (
              <option key={x} value={x}>
                {label(x)}
              </option>
            ))}
          </select>
        </label>
      </div>
      {!findings.length && <p>No findings for this selection.</p>}
      {findings.map((f) => (
        <article className="card panel" key={f.id}>
          <div className="row wrap">
            <span
              className="badge"
              style={{
                color: f.severity === "BREAKING" ? "var(--red)" : undefined,
              }}
            >
              {label(f.severity)}
            </span>
            <strong>
              {f.method} {f.path} {f.status} {f.location} {f.field}
            </strong>
          </div>
          <p>
            {f.rule} · {f.explanation}
          </p>
          <code>
            {f.before || "∅"} → {f.after || "∅"}
          </code>
          {result.unknown.includes(f.id) && (
            <p>Coverage unknown · No matching dependency registered.</p>
          )}
          {result.matches
            .filter((m) => m.findingId === f.id)
            .map((m) => (
              <div className="line wrap" key={m.consumerId}>
                <span className="badge">{label(m.confidence)}</span>
                <div className="grow">
                  <strong>
                    {m.consumer} · {m.owner}
                  </strong>
                  <p>{m.advice}</p>
                </div>
              </div>
            ))}
        </article>
      ))}
    </div>
  );
}
function Result({ report, path }: { report: Report; path: string }) {
  const left = useData<Source>(path + "/versions/" + report.baseline),
    right = useData<Source>(path + "/versions/" + report.candidate);
  return (
    <>
      {left.error || right.error ? (
        <Problem
          error={left.error || right.error}
          retry={() => {
            left.refetch();
            right.refetch();
          }}
        />
      ) : left.data && right.data ? (
        <Suspense fallback={<Busy />}>
          <Diff a={left.data} b={right.data} />
        </Suspense>
      ) : (
        <Busy />
      )}
      <Findings result={report.result} />
    </>
  );
}
export default function Analysis({
  path,
  versions,
  entry,
  canCompare,
}: {
  path: string;
  versions: Version[];
  entry: Entry;
  canCompare: boolean;
}) {
  const [selected, set] = useState("");
  const history = useData<History[]>(path + "/comparisons");
  const report = useData<Report>(path + "/comparisons/" + selected, !!selected);
  const compare = useChange(
    (data) =>
      api<Report>(path + "/comparisons", "POST", Object.fromEntries(data)),
    (r) => set(r.id),
  );
  const baseline = entry.baselineId || versions.at(-1)?.id;
  const version = (id: string) => versions.find((v) => v.id === id)?.label;
  return (
    <div className="stack">
      {versions.length < 2 ? (
        <p>Import two versions to compare contracts.</p>
      ) : (
        canCompare && (
          <form
            className="card panel row wrap"
            onSubmit={(e) => {
              e.preventDefault();
              compare.mutate(new FormData(e.currentTarget));
            }}
          >
            {["baseline", "candidate"].map((k) => (
              <label className="grow" key={k}>
                {label(k)}
                <select
                  name={k}
                  defaultValue={
                    k === "baseline"
                      ? baseline
                      : versions.find((v) => v.id !== baseline)?.id
                  }
                >
                  {versions.map((v) => (
                    <option key={v.id} value={v.id}>
                      {v.label}
                    </option>
                  ))}
                </select>
              </label>
            ))}
            <button className="primary" disabled={compare.isPending}>
              {compare.isPending ? "Comparing…" : "Compare versions"}
            </button>
          </form>
        )
      )}
      {compare.error && <Problem error={compare.error} />}
      {history.error ? (
        <Problem error={history.error} retry={history.refetch} />
      ) : history.isPending ? (
        <Busy />
      ) : history.data.length ? (
        <label>
          Saved reports
          <select value={selected} onChange={(e) => set(e.target.value)}>
            <option value="">Select a comparison</option>
            {history.data.map((h) => (
              <option key={h.id} value={h.id}>
                {version(h.baseline)} → {version(h.candidate)} ·{" "}
                {date(h.createdAt)} · {h.id.slice(0, 6)}
              </option>
            ))}
          </select>
        </label>
      ) : (
        <p>No saved reports.</p>
      )}
      {selected &&
        (report.error ? (
          <Problem error={report.error} retry={report.refetch} />
        ) : report.data ? (
          <Result key={selected} report={report.data} path={path} />
        ) : (
          <Busy />
        ))}
    </div>
  );
}
