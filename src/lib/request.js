import { invoke, isTauri } from "./platform";

/** An HTTP request that isn't held back by the browser's rules: {ok, status, text}. */
export async function request(method, url, headers = [], body) {
  if (isTauri()) {
    const [status, text] = await invoke("http_request", { method, url, headers, body: body ?? null, timeoutMs: 12000 });
    return { ok: status >= 200 && status < 300, status, text };
  }
  const r = await fetch(url, { method, headers: Object.fromEntries(headers), body });
  return { ok: r.ok, status: r.status, text: await r.text() };
}
