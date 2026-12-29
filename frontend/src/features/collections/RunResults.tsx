import type { Outcome } from "./Response";

const reasons: Record<string, string> = {
  BLOCKED:
    "Request blocked. Check the URL, headers and redirects. For a local API, a Super Admin must approve the exact HTTP host and port under Accounts > Trusted local APIs.",
  CONNECTION:
    "Connection failed. Check that the API is running on the backend machine and that the address and port match.",
  TIMEOUT:
    "The API did not respond in time. Check the service or adjust the request timeout in Options.",
  TLS: "Secure connection failed. Check the server certificate and hostname.",
  INVALID:
    "Invalid request. Check the method, URL, timeout, media type and body size.",
  BUSY: "The executor is busy. Try again later.",
  TOO_LARGE:
    "Response exceeds the 2 MiB limit. Request a smaller page of results.",
};
export function Explanation({
  error,
  platform,
}: {
  error: string;
  platform: boolean;
}) {
  return (
    <div className="request-error">
      <p>{reasons[error] ?? error}</p>
      {platform && error === "BLOCKED" && (
        <a href="/users" target="_blank" rel="noreferrer">
          Manage trusted APIs
        </a>
      )}
    </div>
  );
}
function ok(row: Outcome) {
  return !row.error && row.status >= 200 && row.status < 300;
}

export function RunResults({
  rows,
  platform,
}: {
  rows: Outcome[];
  platform: boolean;
}) {
  const passed = rows.filter(ok).length;
  const duration = rows.reduce((sum, row) => sum + row.durationMs, 0);
  return (
    <section className="run-results" aria-label="Run results">
      <div className="run-stats" role="status">
        <span>
          <b>{rows.length}</b> Requests
        </span>
        <span>
          <b>{passed}</b> Successful
        </span>
        <span>
          <b>{rows.length - passed}</b> Failed
        </span>
        <span>
          <b>{duration} ms</b> Request time
        </span>
      </div>
      {rows.map((row, i) => (
        <div key={i}>
          <div className="line wrap">
            <strong className="grow">
              {i + 1}. {row.name}
            </strong>
            <span className={ok(row) ? "badge" : "run-failed"}>
              {row.error || "HTTP " + row.status}
            </span>
            <span>{row.durationMs} ms</span>
          </div>
          {row.error && <Explanation error={row.error} platform={platform} />}
        </div>
      ))}
    </section>
  );
}
