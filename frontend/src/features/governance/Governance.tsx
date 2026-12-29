import { useState } from "react";
import { api } from "../../services/api-client";
import { Busy, Problem, Modal, date, label } from "../../components/ui";
import { useData, useChange } from "../workspaces/Directory";
import { Findings, type Impact } from "../contracts/Analysis";
import type { Entry, Version } from "../api-registry/Registry";

type Check = { decision: string; reason: string; impact: Impact | null };
type Log = {
  id: string;
  baseline: string | null;
  candidate: string | null;
  decision: string;
  reason: string;
  action: string;
  checkedAt: string;
  checksum: string;
  actor: string;
  tokenId: string | null;
};
type Evidence = {
  baseline: string;
  candidate: string;
  kind: string;
  reason: string;
  expiresAt: string | null;
  actor: string;
};
type Token = {
  id: string;
  name: string;
  expiresAt: string;
  revokedAt: string | null;
};

function Credentials({ path }: { path: string }) {
  const tokens = useData<Token[]>(path + "/tokens");
  const [secret, set] = useState("");
  const create = useChange(
    (data) =>
      api<{ token: string }>(path + "/tokens", "POST", {
        name: data.get("name"),
        days: Number(data.get("days")),
      }),
    (r) => set(r.token),
  );
  const revoke = useChange((data) =>
    api(path + "/tokens/" + data.get("id"), "DELETE"),
  );
  const [workspace, id] = [path.split("/")[4], path.split("/").at(-1)];
  return (
    <section className="card panel">
      <h2>CI tokens</h2>
      <p>Check-only access to this API. Send the token in X-Nexus-Token.</p>
      <code>
        /api/v1/ci/workspaces/{workspace}/apis/{id}/check
      </code>
      <form
        className="row wrap"
        style={{ marginBlock: 15 }}
        onSubmit={(e) => {
          e.preventDefault();
          create.mutate(new FormData(e.currentTarget));
        }}
      >
        <label className="grow">
          Token name
          <input required name="name" maxLength={80} />
        </label>
        <label>
          Valid days
          <input
            name="days"
            type="number"
            required
            min={1}
            max={90}
            defaultValue={7}
          />
        </label>
        <button disabled={create.isPending}>Issue token</button>
      </form>
      {secret && (
        <Modal
          title="Save your token"
          close={() => {
            create.reset();
            set("");
          }}
        >
          <p>
            This secret is shown only once. Save it in your CI secret store.
          </p>
          <input
            type="password"
            readOnly
            aria-label="New CI token"
            value={secret}
            onFocus={(e) => e.target.select()}
          />
          <button
            onClick={async () => {
              try {
                await navigator.clipboard.writeText(secret);
                set("");
                create.reset();
              } catch {
                alert("Select the token and copy it manually.");
              }
            }}
          >
            Copy and close
          </button>
        </Modal>
      )}
      {(create.error || revoke.error) && (
        <Problem error={create.error || revoke.error} />
      )}
      {tokens.isPending ? (
        <Busy />
      ) : tokens.error ? (
        <Problem error={tokens.error} retry={tokens.refetch} />
      ) : !tokens.data.length ? (
        <p>No tokens issued.</p>
      ) : (
        tokens.data.map((t) => (
          <div className="line wrap" key={t.id}>
            <div className="grow">
              {t.name}
              <p>
                {t.revokedAt
                  ? "Revoked"
                  : new Date(t.expiresAt) < new Date()
                    ? "Expired"
                    : "Expires " + date(t.expiresAt)}
              </p>
            </div>
            {!t.revokedAt && new Date(t.expiresAt) > new Date() && (
              <button
                disabled={revoke.isPending}
                onClick={() => {
                  if (confirm("Revoke this token?")) {
                    const f = new FormData();
                    f.set("id", t.id);
                    revoke.mutate(f);
                  }
                }}
              >
                Revoke token
              </button>
            )}
          </div>
        ))
      )}
    </section>
  );
}

export default function Governance({
  path,
  entry,
  versions,
  admin,
  canCompare,
}: {
  path: string;
  entry: Entry;
  versions: Version[];
  admin: boolean;
  canCompare: boolean;
}) {
  const candidates = versions.filter((v) => v.id !== entry.baselineId);
  const [id, choose] = useState(candidates[0]?.id || "");
  const [kind, setKind] = useState("EXCEPTION");
  const logs = useData<Log[]>(path + "/checks"),
    evidence = useData<Evidence[]>(path + "/evidence");
  const check = useChange(() =>
    api<Check>(path + "/versions/" + id + "/check", "POST"),
  );
  const record = useChange(
    (data) =>
      api(path + "/evidence", "POST", {
        candidate: id,
        kind,
        reason: data.get("reason"),
        days: kind === "EXCEPTION" ? Number(data.get("days")) : null,
      }),
    () => check.reset(),
  );
  const version = (key: string | null) =>
    versions.find((v) => v.id === key)?.label || "—";
  return (
    <div className="stack">
      <section className="card panel">
        <h2>Release governance</h2>
        <p>
          Baseline: {version(entry.baselineId)}. Breaking changes need a
          temporary exception. Ambiguous changes block approval. Deprecations
          require a migration plan.
        </p>
        {!entry.baselineId ? (
          <p>Approve the first baseline under API Versions.</p>
        ) : !candidates.length ? (
          <p>Import another version to run a release check.</p>
        ) : (
          canCompare && (
            <>
              <form
                className="row wrap"
                onSubmit={(e) => {
                  e.preventDefault();
                  check.mutate(new FormData());
                }}
              >
                <label className="grow">
                  Release candidate
                  <select
                    value={id}
                    onChange={(e) => {
                      choose(e.target.value);
                      check.reset();
                      record.reset();
                    }}
                  >
                    {candidates.map((v) => (
                      <option key={v.id} value={v.id}>
                        {v.label}
                      </option>
                    ))}
                  </select>
                </label>
                <button className="primary" disabled={check.isPending}>
                  Run release check
                </button>
              </form>
              {check.error && <Problem error={check.error} />}
              {check.data && (
                <div className="section">
                  <strong role="status">
                    {check.data.decision} · {check.data.reason}
                  </strong>
                  {check.data.impact && <Findings result={check.data.impact} />}
                </div>
              )}
              {admin && (
                <details className="section">
                  <summary>Record exception or migration plan</summary>
                  <form
                    key={id}
                    className="stack"
                    onSubmit={(e) => {
                      e.preventDefault();
                      record.mutate(new FormData(e.currentTarget));
                    }}
                  >
                    <label>
                      Evidence type
                      <select
                        value={kind}
                        onChange={(e) => {
                          setKind(e.target.value);
                          record.reset();
                        }}
                      >
                        <option value="EXCEPTION">Exception</option>
                        <option value="MIGRATION_PLAN">Migration plan</option>
                      </select>
                    </label>
                    <label>
                      Reason or plan
                      <textarea name="reason" required maxLength={1500} />
                    </label>
                    {kind === "EXCEPTION" && (
                      <label>
                        Exception days
                        <input
                          type="number"
                          name="days"
                          defaultValue={1}
                          required
                          min={1}
                          max={30}
                        />
                      </label>
                    )}
                    {record.error && <Problem error={record.error} />}
                    {record.isSuccess && (
                      <p role="status">Recorded. Run a fresh release check.</p>
                    )}
                    <button disabled={record.isPending}>Record evidence</button>
                  </form>
                </details>
              )}
            </>
          )
        )}
      </section>
      <section className="card panel">
        <h2>Approval evidence</h2>
        {evidence.isPending ? (
          <Busy />
        ) : evidence.error ? (
          <Problem error={evidence.error} retry={evidence.refetch} />
        ) : !evidence.data.length ? (
          <p>No evidence recorded.</p>
        ) : (
          evidence.data.map((e, i) => (
            <div className="line" key={i}>
              <div>
                <strong>
                  {label(e.kind)} · {version(e.baseline)} →{" "}
                  {version(e.candidate)}
                </strong>
                <p>{e.reason}</p>
                <p>
                  {e.expiresAt
                    ? "Expires " + date(e.expiresAt)
                    : "Migration plan"}{" "}
                  · {e.actor}
                </p>
              </div>
            </div>
          ))
        )}
      </section>
      <section className="card panel">
        <h2>Decision history</h2>
        {logs.isPending ? (
          <Busy />
        ) : logs.error ? (
          <Problem error={logs.error} retry={logs.refetch} />
        ) : !logs.data.length ? (
          <p>No decisions yet.</p>
        ) : (
          logs.data.map((l) => (
            <details key={l.id}>
              <summary>
                {l.decision} · {l.action} · {date(l.checkedAt)} ·{" "}
                {version(l.baseline)} →{" "}
                {l.candidate ? version(l.candidate) : l.checksum.slice(0, 10)}
              </summary>
              <p>{l.reason}</p>
              <p>
                Actor {l.actor} {l.tokenId && "· CI token " + l.tokenId}
              </p>
              <p className="checksum">{l.checksum}</p>
            </details>
          ))
        )}
      </section>
      {admin && <Credentials path={path} />}
    </div>
  );
}
