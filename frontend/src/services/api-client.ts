import axios from "axios";
import { QueryClient } from "@tanstack/react-query";
export const cache = new QueryClient({
  defaultOptions: { queries: { retry: false, refetchOnWindowFocus: true } },
});
export type Profile = {
  id: string;
  displayName: string;
  email: string;
  role: string;
};
const http = axios.create({
  baseURL: "/api/v1",
  timeout: 15000,
  withCredentials: true,
});
let access = "";
let csrf: Promise<string> | undefined;
let refresh: Promise<void> | undefined;
let generation = 0;
export const errorText = (err: unknown) =>
  axios.isAxiosError(err)
    ? err.response?.data?.message ||
      (err.response?.status === 403
        ? "Access denied"
        : "Could not reach the API. Please try again.")
    : err instanceof Error
      ? err.message
      : "Request failed";
const selectorKey = "nexus-session";
const events = new BroadcastChannel("nexus-revocations");
export const selectedSession = () => sessionStorage.getItem(selectorKey);

function reset() {
  generation++;
  access = "";
  csrf = undefined;
  void cache.cancelQueries();
  cache.clear();
  sessionStorage.removeItem(selectorKey);
}

export function selectAccount(sessionId?: string) {
  reset();
  if (sessionId) sessionStorage.setItem(selectorKey, sessionId);
  location.replace(sessionId ? "/" : "/login");
}

export function clearSession() {
  events.postMessage(selectedSession());
  reset();
  window.dispatchEvent(new Event("signed-out"));
}

events.onmessage = ({ data }) => {
  if (selectedSession() && (data === "*" || data === selectedSession()))
    selectAccount();
};
window.addEventListener("pageshow", (event) => {
  if (event.persisted) location.reload();
});

// Cookies are shared by all tabs. Serialize cookie rotation and browser logout.
async function exclusive<T>(fn: () => Promise<T>, name = "nexus-browser-sessions"): Promise<T> {
  return await navigator.locks.request(name, fn);
}

export type BrowserAccount = Profile & { sessionId: string };
export const browserAccounts = () =>
  exclusive(() => send<BrowserAccount[]>("/auth/accounts", "GET"));

export async function logoutAll() {
  await exclusive(() => send("/auth/logout-all", "POST"));
  events.postMessage("*");
  selectAccount();
}

async function send<T>(
  path: string,
  method: string,
  data?: unknown,
  bearer = "",
) {
  const headers: Record<string, string> = {};
  if (method !== "GET") {
    csrf ??= exclusive(() => http
      .get("/auth/csrf", { params: { nonce: crypto.randomUUID() } })
      .then((r) => r.data.token as string), "nexus-csrf")
      .catch((error) => {
        csrf = undefined;
        throw error;
      });
    headers["X-XSRF-TOKEN"] = await csrf;
  }
  if (bearer) headers.Authorization = "Bearer " + bearer;
  try {
    return (
      await http.request<T>({
        url: path,
        data,
        method,
        headers,
        timeout: path.split("?")[0].endsWith("/run") ? 450000 : 15000,
      })
    ).data;
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 403)
      csrf = undefined;
    throw error;
  }
}
async function renew() {
  const version = generation;
  const id = selectedSession();
  refresh ??= exclusive(async () => {
    if (!id || version !== generation || id !== selectedSession())
      throw Error("Signed out");
    const rotate = () => send<{ accessToken: string }>(
      "/auth/refresh?sessionId=" + encodeURIComponent(id), "POST",
    );
    // Spring rejects invalid CSRF before consuming the refresh credential.
    // Only this pre-rotation rejection may be retried, never a 401 or lost response.
    const token = await rotate().catch((error) => {
      if (!axios.isAxiosError(error) || error.response?.status !== 403 ||
          generation !== version || selectedSession() !== id) throw error;
      return rotate();
    });
    if (version === generation) access = token.accessToken;
  }).finally(() => { refresh = undefined; });
  return refresh;
}
export async function api<T>(
  path: string,
  method = "GET",
  data?: unknown,
): Promise<T> {
  const original = access,
    version = generation;
  try {
    const result = await send<T>(path, method, data, original);
    if (version !== generation) throw Error("Session changed");
    return result;
  } catch (err) {
    if (
      !axios.isAxiosError(err) ||
      err.response?.status !== 401 ||
      !original ||
      version !== generation
    )
      throw err;
    try {
      if (original === access) await renew();
    } catch (e) {
      if (
        version === generation &&
        axios.isAxiosError(e) &&
        e.response?.status === 401
      )
        clearSession();
      throw e;
    }
    if (version !== generation) throw err;
    const result = await send<T>(path, method, data, access);
    if (version !== generation) throw Error("Session changed", { cause: err });
    return result;
  }
}
export async function restore() {
  const id = selectedSession();
  localStorage.removeItem("nexus-session");
  if (!id) return null;
  if (!/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(id)) {
    reset();
    return null;
  }
  try {
    await renew();
    return await api<Profile>("/me");
  } catch (err) {
    if (axios.isAxiosError(err) && err.response?.status === 401) {
      clearSession();
      return null;
    }
    throw err;
  }
}
export async function login(email: string, password: string) {
  const result = await exclusive(() => send<{ accessToken: string; sessionId: string }>("/auth/login", "POST", {
    email,
    password,
  }));
  generation++;
  cache.clear();
  access = result.accessToken;
  sessionStorage.setItem(selectorKey, result.sessionId);
  return api<Profile>("/me");
}
