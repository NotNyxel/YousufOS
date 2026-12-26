// What the family did with the TV this year, for the badges and the year's
// story. It stays on this TV: in the page's own storage, not in the settings,
// backups or bug reports.
import { useEffect, useRef, useSyncExternalStore } from "react";

const KEY = "yousufos.stats";
const NEW = { year: 0, days: 0, last: "", minutes: 0, channels: {}, apps: {}, hours: Array(24).fill(0), late: null, run: null, longest: null, zaps: 0, codes: [], pokes: 0, people: {}, done: {}, got: {} };
const pad = (n) => String(n).padStart(2, "0");
export const dayKey = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

function read() {
  try {
    const s = JSON.parse(localStorage.getItem(KEY));
    return s?.year ? { ...NEW, ...s } : null;
  } catch {
    return null;
  }
}
const fresh = (old) => ({ ...structuredClone(NEW), year: new Date().getFullYear(), since: dayKey(new Date()), got: old?.got || {} });
let stats = read() || fresh();
let saved = 0;
const hear = new Set();
function put(next, now = false) {
  stats = next;
  hear.forEach((f) => f());
  if (!now && Date.now() - saved < 5 * 60000) return;
  saved = Date.now();
  try {
    localStorage.setItem(KEY, JSON.stringify(stats));
  } catch {
    /* not kept */
  }
}
if (typeof window !== "undefined") window.addEventListener("pagehide", () => put(stats, true));

export const useStats = () => useSyncExternalStore((f) => (hear.add(f), () => hear.delete(f)), () => stats);

/** The most used names only, so a year of zapping stays small. */
const bump = (o, name, by = 1) => {
  const next = { ...o, [name]: (o[name] || 0) + by };
  const names = Object.keys(next);
  return names.length <= 200 ? next : Object.fromEntries(Object.entries(next).sort((a, b) => b[1] - a[1]).slice(0, 150));
};

/** One more minute. what: {channel, app}: what's on, if anything. */
export function minutePassed(s, now, { channel, app }) {
  if (s.year !== now.getFullYear()) s = fresh(s);
  const day = dayKey(now);
  const n = { ...s, minutes: s.minutes + 1, days: s.last === day ? s.days : s.days + 1, last: day };
  if (channel || app) n.hours = s.hours.map((x, i) => (i === now.getHours() ? x + 1 : x));
  if (channel) n.channels = bump(s.channels, channel);
  if (app) n.apps = bump(s.apps, app);
  // The latest night: up to five in the morning.
  const m = now.getHours() * 60 + now.getMinutes();
  if ((channel || app) && m < 300 && m > (s.late?.m ?? -1)) n.late = { m, day };
  n.run = channel ? { name: channel, m: s.run?.name === channel ? s.run.m + 1 : 1 } : null;
  if (n.run && n.run.m > (s.longest?.m || 0)) n.longest = n.run;
  return n;
}

/** Something someone did: kind "note" | "item" | "file" | "react" | "message" | "game" | "win". */
export function did(kind, who, by = 1) {
  const p = who ? { ...stats.people, [who]: bump(stats.people[who] || {}, kind, by) } : stats.people;
  put({ ...stats, people: p, done: bump(stats.done, kind, by) });
}
export const found = (code) => stats.codes.includes(code) || put({ ...stats, codes: [...stats.codes, code] }, true);
export const poked = () => put({ ...stats, pokes: stats.pokes + 1 });
export const zapped = () => put({ ...stats, zaps: stats.zaps + 1 });
export const unlock = (ids) => put({ ...stats, got: { ...stats.got, ...Object.fromEntries(ids.map((id) => [id, dayKey(new Date())])) } }, true);

/** Counts a minute at a time. on(): {channel, app} now, or null when nobody is watching. */
export function useCounting(minute, on) {
  const ref = useRef(on);
  useEffect(() => {
    ref.current = on;
  });
  const first = useRef(minute);
  useEffect(() => {
    if (first.current === minute) return;
    const what = ref.current();
    if (what) put(minutePassed(stats, new Date(minute * 60000), what));
  }, [minute]);
}

export const topOf = (o) => Object.entries(o || {}).sort((a, b) => b[1] - a[1]);
