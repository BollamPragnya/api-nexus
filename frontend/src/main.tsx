import { useEffect, useState } from "react";
import axios from "axios";
import { createRoot } from "react-dom/client";
import {
  BrowserRouter,
  Routes,
  Route,
  Navigate,
  useLocation,
} from "react-router-dom";
import { QueryClientProvider } from "@tanstack/react-query";
import { createTheme, ThemeProvider } from "@mui/material";
import { cache, restore, type Profile } from "./services/api-client";
import { Inbox } from "./features/workspaces/Inbox";
import { Busy, Problem, ThemeButton } from "./components/ui";
import { Shell } from "./app/Shell";
import { Auth } from "./features/auth/Auth";
import "@fontsource-variable/inter";
import "./styles.css";

function App() {
  const { pathname } = useLocation();
  const [dark, setDark] = useState(localStorage.getItem("theme") === "dark");
  const [user, setUser] = useState<Profile | null>(),
    [error, setError] = useState<unknown>();
  const [waiting, setWaiting] = useState(false);
  useEffect(() => {
    let stopped = false;
    let timer: number | undefined;
    const signedOut = () => {
      stopped = true;
      window.clearTimeout(timer);
      setError(undefined);
      setUser(null);
    };
    async function connect(attempt = 0) {
      try {
        const profile = await restore();
        if (!stopped) setUser(profile);
      } catch (err) {
        if (stopped) return;
        // Only retry the initial GET, before any refresh credential was sent.
        if (
          axios.isAxiosError(err) &&
          err.config?.method === "get" &&
          err.config.url === "/auth/csrf" &&
          (!err.response || err.response.status >= 500) &&
          attempt < 40
        ) {
          setWaiting(true);
          timer = window.setTimeout(() => void connect(attempt + 1), 3000);
          return;
        }
        setError(err);
      }
    }
    window.addEventListener("signed-out", signedOut);
    void connect();
    return () => {
      stopped = true;
      window.clearTimeout(timer);
      window.removeEventListener("signed-out", signedOut);
    };
  }, []);
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? "dark" : "light";
    localStorage.setItem("theme", dark ? "dark" : "light");
  }, [dark]);
  useEffect(() => {
    cache.removeQueries({ type: "inactive" });
    window.scrollTo(0, 0);
  }, [pathname]);
  const shell = user && <Shell user={user} update={setUser} key={pathname} />;
  return (
    <ThemeProvider
      theme={createTheme({ palette: { mode: dark ? "dark" : "light" } })}
    >
      <div className="toggle">
        {user && <Inbox key={user.id} account={user.id} />}
        <ThemeButton dark={dark} toggle={() => setDark(!dark)} />
      </div>
      {error ? (
        <Problem error={error} retry={() => location.reload()} />
      ) : user === undefined ? (
        waiting ? (
          <p className="feedback" role="status">
            Waiting for the backend on port 8080. Retrying automatically…
          </p>
        ) : (
          <Busy />
        )
      ) : !user ? (
        <Routes>
          {["/login", "/register"].map((path) => (
            <Route
              key={path}
              path={path}
              element={
                <Auth
                  key={path}
                  registering={path === "/register"}
                  onLogin={setUser}
                />
              }
            />
          ))}
          <Route path="*" element={<Navigate replace to="/login" />} />
        </Routes>
      ) : (
        <Routes>
          {[
            "/",
            "/profile",
            "/users",
            "/audit",
            "/org/:org/:tab",
            "/workspaces/:org/:workspace/:tab",
          ].map((path) => (
            <Route key={path} path={path} element={shell} />
          ))}
          <Route path="*" element={<Navigate replace to="/" />} />
        </Routes>
      )}
    </ThemeProvider>
  );
}
createRoot(document.getElementById("root")!).render(
  <QueryClientProvider client={cache}>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </QueryClientProvider>,
);
