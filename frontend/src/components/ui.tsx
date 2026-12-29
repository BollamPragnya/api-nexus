import { type ReactNode } from "react";
import { Dialog } from "@mui/material";
import {
  X,
  LoaderCircle,
  TriangleAlert,
  Layers3,
  Sun,
  Moon,
} from "lucide-react";
import { errorText } from "../services/api-client";
export function Brand() {
  return (
    <div className="brand">
      <span>
        <Layers3 size={24} />
      </span>
      API Nexus
    </div>
  );
}
export function ThemeButton({
  dark,
  toggle,
}: {
  dark: boolean;
  toggle: () => void;
}) {
  return (
    <button
      className="icon"
      aria-label={dark ? "Light mode" : "Dark mode"}
      onClick={toggle}
    >
      {dark ? <Sun /> : <Moon />}
    </button>
  );
}
export function Busy() {
  return (
    <p className="feedback" role="status">
      <LoaderCircle className="animate-spin" /> Loading…
    </p>
  );
}
export function Problem({
  error,
  retry,
}: {
  error: unknown;
  retry?: () => void;
}) {
  return (
    <div role="alert" className="problem">
      <TriangleAlert />
      {errorText(error)}
      {retry && <button onClick={retry}>Retry</button>}
    </div>
  );
}
export function Modal({
  title,
  close,
  children,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
}) {
  return (
    <Dialog
      open
      onClose={close}
      aria-labelledby="modal-heading"
      fullWidth
      maxWidth="xs"
      className="modal"
    >
      <div className="panel">
        <div className="row between">
          <h2 id="modal-heading">{title}</h2>
          <button className="icon" aria-label="Close" onClick={close}>
            <X />
          </button>
        </div>
        {children}
      </div>
    </Dialog>
  );
}
export function initials(name: string) {
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((w) => w[0])
    .join("")
    .toUpperCase();
}
export function label(v: string) {
  return v
    .toLowerCase()
    .split("_")
    .map((w) => (w === "qa" ? "QA" : w[0].toUpperCase() + w.slice(1)))
    .join(" ");
}
export function date(v: string) {
  return new Date(v).toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}
