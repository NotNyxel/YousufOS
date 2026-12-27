// What's going on with updates, for every screen that shows it: the update page,
// Settings and the update that comes by itself all look at the same one.
import { useSyncExternalStore } from "react";
import { fetchText, isTauri, listen } from "./platform";
import { checkUpdate, CURRENT, installUpdate, newer, repoName, DEFAULT_REPO } from "./updates";

/** phase: "" | checking | none | available | download | install | failed */
let now = { phase: "", latest: "", release: null, news: null, done: 0, total: 0, began: 0, heard: 0, error: "", at: 0 };
const ears = new Set();
const set = (what) => {
  now = { ...now, ...what };
  ears.forEach((f) => f());
};
export const updateNow = () => now;
/** One thing of it: draws again only when that changes. */
export const useUpdatePart = (k) => useSyncExternalStore((f) => (ears.add(f), () => ears.delete(f)), () => updateNow()[k]);
export const useUpdates = () => useSyncExternalStore((f) => (ears.add(f), () => ears.delete(f)), updateNow);

const plain = (s) => s.replace(/\*\*(.+?)\*\*/g, "$1").replace(/\*(.+?)\*/g, "$1").replace(/`(.+?)`/g, "$1").replace(/\[(.+?)\]\(.+?\)/g, "$1").trim();
/** The changelog as versions: [{version, date, groups: [{title, items}]}]. */
export function readNews(text) {
  const out = [];
  let group = null;
  for (const line of String(text || "").split(/\r?\n/)) {
    const head = /^## \[?v?(\d+\.\d+\.\d+)\]?(?:\s*[·-]\s*(.+))?/.exec(line);
    if (head) out.push({ version: head[1], date: head[2] || "", groups: [] }), (group = null);
    else if (!out.length || /^---/.test(line)) group = null;
    else if (/^\*\*[^*]+\*\*\s*$/.test(line)) out[out.length - 1].groups.push((group = { title: plain(line), items: [] }));
    else if (/^[-*] /.test(line)) {
      if (!group) out[out.length - 1].groups.push((group = { title: "", items: [] }));
      group.items.push(plain(line.slice(2)));
    } else if (/^\s{2,}\S/.test(line) && group?.items.length) group.items[group.items.length - 1] += ` ${plain(line)}`;
  }
  return out;
}

/** What came with the versions this TV doesn't have yet; if there are none, with the last few. */
async function loadNews(cfg, latest, notes) {
  let all = [];
  try {
    all = readNews(await fetchText(`https://raw.githubusercontent.com/${repoName(cfg?.repo) || DEFAULT_REPO}/main/CHANGELOG.md`));
  } catch {
    /* a private repository, or no internet: what the release itself says */
  }
  if (!all.length && notes) all = readNews(`## ${latest}\n${notes}`);
  const fresh = all.filter((v) => newer(v.version, CURRENT) && !newer(v.version, latest || v.version));
  set({ news: fresh.length ? fresh : all.filter((v) => !newer(v.version, CURRENT)).slice(0, 3) });
}

const BUSY = ["checking", "download", "install"];
export async function lookForUpdate(cfg) {
  if (BUSY.includes(now.phase)) return now;
  set({ phase: "checking", error: "" });
  const r = await checkUpdate(cfg);
  set(r.error ? { phase: "failed", error: r.error, at: Date.now(), done: 0, total: 0 } : { phase: r.available ? "available" : "none", latest: r.latest, release: r.release, at: Date.now(), done: 0, total: 0 });
  loadNews(cfg, r.available ? r.latest : CURRENT, r.available ? r.notes : "");
  return r;
}

/** Downloads and installs it. whenFree(step): may hold the install back (something is playing). */
export async function startUpdate(cfg, release, whenFree) {
  if (now.phase === "download" || now.phase === "install") return;
  set({ phase: "download", release, latest: release.version, done: 0, total: 0, began: Date.now(), error: "" });
  if (!now.news) loadNews(cfg, release.version, release.notes || "");
  try {
    await installUpdate(cfg, release, async (step) => {
      if (step !== "install") return;
      await whenFree?.(step);
      set({ phase: "install" });
    });
  } catch (e) {
    set({ phase: "failed", error: String(e?.message || e) });
    throw e;
  }
}

if (isTauri()) {
  let last = 0;
  listen("update-progress", (e) => {
    if (!e?.total || (e.done < e.total && Date.now() - last < 250)) return;
    last = Date.now();
    set({ done: e.done, total: e.total, heard: last });
  });
  // Android's answer, when it isn't "done".
  listen("update-failed", (e) => set({ phase: "failed", error: e?.error || "" }));
}
