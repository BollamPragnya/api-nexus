import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Modal, Problem, Busy, label } from "../../components/ui";
import { browserAccounts, logoutAll, selectAccount, selectedSession } from "../../services/api-client";

export function AccountPicker() {
  const [open, setOpen] = useState(false);
  const accounts = useQuery({
    queryKey: ["browser-accounts"],
    queryFn: browserAccounts,
    enabled: open,
    gcTime: 0,
  });
  const logout = useMutation({ mutationFn: logoutAll });
  return (
    <>
      <button onClick={() => setOpen(true)}>Switch account</button>
      {open && (
        <Modal title="Switch account" close={() => setOpen(false)}>
          <div className="stack">
            {accounts.isFetching ? <Busy /> : accounts.error ? (
              <Problem error={accounts.error} retry={accounts.refetch} />
            ) : accounts.data?.length ? accounts.data.map((a) => (
              <button key={a.sessionId} disabled={logout.isPending || selectedSession() === a.sessionId}
                onClick={() => selectAccount(a.sessionId)}>
                {a.displayName} &middot; {a.email} &middot; {label(a.role)}
                {selectedSession() === a.sessionId && " (current)"}
              </button>
            )) : <p>No signed-in accounts in this browser.</p>}
            <button className="primary" disabled={logout.isPending}
              onClick={() => selectAccount()}>Add account</button>
            {logout.error && <Problem error={logout.error} />}
            <button disabled={logout.isPending} onClick={() => {
              if (confirm("Sign out of all API Nexus accounts in this browser?")) logout.mutate();
            }}>Sign out of all accounts</button>
          </div>
        </Modal>
      )}
    </>
  );
}
