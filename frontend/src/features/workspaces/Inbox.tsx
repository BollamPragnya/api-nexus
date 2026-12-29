import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { Bell } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { api, cache } from "../../services/api-client";
import { Modal, Busy, Problem, label, date } from "../../components/ui";

type Invitation = {
  id: string;
  organization: string;
  workspace: string | null;
  sender: string;
  role: string;
  expiresAt: string;
};
type Destination = { organizationId: string; workspaceId: string | null };

export function Inbox({ account }: { account: string }) {
  const navigate = useNavigate();
  const [open, setOpen] = useState<boolean>();
  const key = ["invitations", account];
  const inbox = useQuery({
    queryKey: key,
    queryFn: () => api<Invitation[]>("/invitations"),
    refetchInterval: 30000,
  });
  const items = inbox.data ?? [];
  const decision = useMutation({
    mutationFn: ({
      id,
      action,
    }: {
      id: string;
      action: "accept" | "decline";
    }) =>
      api<Destination | undefined>("/invitations/" + action, "POST", { id }),
    onSuccess: (dest, { id }) => {
      cache.setQueryData<Invitation[]>(key, (old) =>
        old?.filter((i) => i.id !== id),
      );
      if (dest) {
        setOpen(false);
        // The destination guard must not read a pre-acceptance membership list.
        cache.removeQueries({ queryKey: ["/organizations"] });
        cache.removeQueries({
          queryKey: ["/organizations/" + dest.organizationId + "/workspaces"],
        });
        navigate(
          dest.workspaceId
            ? "/workspaces/" +
                dest.organizationId +
                "/" +
                dest.workspaceId +
                "/members"
            : "/org/" + dest.organizationId + "/workspaces",
        );
        void cache.invalidateQueries();
      } else if (items.length === 1) setOpen(false);
    },
    onError: () => {
      void inbox.refetch();
    },
  });
  return (
    <>
      <button
        className="icon inbox-bell"
        aria-label={"Invitations (" + items.length + ")"}
        onClick={() => {
          decision.reset();
          setOpen(true);
          void inbox.refetch();
        }}
      >
        <Bell />
        {items.length > 0 && <span>{items.length}</span>}
      </button>
      {(open ?? items.length > 0) && (
        <Modal title="Invitations" close={() => setOpen(false)}>
          <div className="stack">
            {inbox.isPending ? (
              <Busy />
            ) : inbox.error ? (
              <Problem error={inbox.error} retry={inbox.refetch} />
            ) : !items.length ? (
              <p>No pending invitations.</p>
            ) : (
              items.map((i) => (
                <section key={i.id} className="stack invite-entry">
                  <h3>{i.workspace ?? i.organization}</h3>
                  <p>
                    <strong>{i.sender}</strong> invited you to join{" "}
                    {i.workspace
                      ? "a workspace in " + i.organization
                      : "this organization"}{" "}
                    as {label(i.role)}.
                  </p>
                  <p>Expires {date(i.expiresAt)}</p>
                  <div className="invite-actions">
                    <button
                      disabled={decision.isPending}
                      onClick={() =>
                        decision.mutate({ id: i.id, action: "decline" })
                      }
                    >
                      Decline
                    </button>
                    <button
                      className="primary"
                      disabled={decision.isPending}
                      onClick={() =>
                        decision.mutate({ id: i.id, action: "accept" })
                      }
                    >
                      Accept invitation
                    </button>
                  </div>
                </section>
              ))
            )}
            {decision.error && <Problem error={decision.error} />}
          </div>
        </Modal>
      )}
    </>
  );
}
