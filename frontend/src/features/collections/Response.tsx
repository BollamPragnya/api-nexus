import { Explanation } from "./RunResults";
import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { api } from "../../services/api-client";
import { Problem } from "../../components/ui";
import type { Doc } from "./LibraryEditor";

export type Outcome = {
  name: string;
  status: number;
  durationMs: number;
  error: string | null;
};
type ResponseData = Omit<Outcome, "name"> & {
  body: string;
  headers: Record<string, string>;
  bytes: number;
};

function pretty(body: string) {
  try {
    return JSON.stringify(JSON.parse(body), null, 2);
  } catch {
    return body;
  }
}

export function useSend(url: string) {
  return useMutation({
    mutationFn: ({
      doc,
      index,
      environment,
    }: {
      doc: Doc;
      index: number;
      environment: string;
    }) =>
      api<ResponseData>(url + "/send", "POST", {
        document: {
          ...doc,
          name: doc.name.trim() || "Preview",
          items: [doc.items[index]],
        },
        environment,
      }),
  });
}

export function Response({
  send,
  platform,
}: {
  platform: boolean;
  send: ReturnType<typeof useSend>;
}) {
  const [headers, show] = useState(false);
  if (send.error) return <Problem error={send.error} />;
  if (send.isPending) return <p role="status">Sending request...</p>;
  if (!send.data) return null;
  const { status, error, durationMs, bytes, body } = send.data;
  const { doc, index } = send.variables;
  const redacted = Object.values(doc.items[index].request.headers).some((v) =>
    v.includes("@secret:"),
  );
  return (
    <section className="response" aria-label="Response">
      <div className="builder-tools">
        <strong>Response</strong>
        <span className="badge">{status || error}</span>
        <span>{durationMs} ms</span>
        <span>{bytes} bytes</span>
      </div>
      {error ? (
        <Explanation error={error} platform={platform} />
      ) : redacted ? (
        <p>Response hidden because this request uses a workspace secret.</p>
      ) : (
        <>
          <button aria-pressed={!headers} onClick={() => show(false)}>
            Response body
          </button>
          <button aria-pressed={headers} onClick={() => show(true)}>
            Response headers
          </button>
          <pre>
            {headers
              ? JSON.stringify(send.data.headers, null, 2)
              : pretty(body) || "Empty response"}
          </pre>
        </>
      )}
    </section>
  );
}
