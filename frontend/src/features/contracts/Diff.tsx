import { useEffect, useRef } from "react";
import { editor } from "monaco-editor/esm/vs/editor/editor.api.js";
import Worker from "monaco-editor/esm/vs/editor/editor.worker.js?worker";
import type { Source } from "../api-registry/Registry";

Object.assign(self, { MonacoEnvironment: { getWorker: () => new Worker() } });
export default function Diff({ a, b }: { a: Source; b: Source }) {
  const host = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const original = editor.createModel(a.source, "plaintext"),
      modified = editor.createModel(b.source, "plaintext");
    const theme = () =>
      editor.setTheme(
        document.documentElement.dataset.theme === "dark" ? "vs-dark" : "vs",
      );
    const watch = new MutationObserver(theme);
    watch.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["data-theme"],
    });
    const view = editor.createDiffEditor(host.current!, {
      automaticLayout: true,
      readOnly: true,
      originalEditable: false,
      renderSideBySide: true,
      minimap: { enabled: false },
      scrollBeyondLastLine: false,
      wordWrap: "on",
    });
    theme();
    view.setModel({ original, modified });
    return () => {
      watch.disconnect();
      view.dispose();
      original.dispose();
      modified.dispose();
    };
  }, [a, b]);
  return (
    <div
      aria-label="Contract diff"
      style={{ height: 380, overflow: "hidden" }}
      ref={host}
    />
  );
}
