// Pages are loaded when they're first opened (or, once things are quiet, ahead
// of time), so the TV starts with only what the home screen needs.
import { LAYOUTS } from "../layouts";

const LOADERS = {
  ...Object.fromEntries(LAYOUTS.filter((l) => l.load).map((l) => [`home:${l.id}`, l.load])),
  livetv: () => import("../pages/LiveTV"),
  settings: () => import("../pages/Settings"),
  apps: () => import("../pages/Apps"),
  prayer: () => import("../pages/Prayer"),
  quran: () => import("../pages/Quran"),
  search: () => import("../pages/Search"),
  news: () => import("../pages/News"),
  cameras: () => import("../pages/Cameras"),
  games: () => import("../pages/Games"),
  setup: () => import("../components/SetupWizard"),
  updates: () => import("../components/UpdatePage"),
  player: () => import("../components/TvPlayer"),
  jellyfin: () => import("../jellyfin/JellyfinApp"),
};
const AHEAD = ["livetv", "settings", "apps", "prayer", "quran", "search"];
export const ready = new Map();
const waiting = new Map();

export function loadPage(name) {
  if (!LOADERS[name] || ready.has(name)) return Promise.resolve();
  if (!waiting.has(name)) {
    const p = LOADERS[name]().then((m) => void ready.set(name, m.default));
    p.catch(() => {}).finally(() => waiting.delete(name));
    waiting.set(name, p);
  }
  return waiting.get(name);
}

/** The pages most likely to be opened, one by one, while nothing else is going on. */
export function loadAhead(then) {
  let stop = false;
  const idle = () => new Promise((ok) => ("requestIdleCallback" in window ? requestIdleCallback(ok, { timeout: 4000 }) : setTimeout(ok, 500)));
  (async () => {
    await new Promise((ok) => setTimeout(ok, 3000));
    for (const name of AHEAD) {
      if (stop) return;
      await idle();
      await loadPage(name).catch(() => {});
      if (!stop && ready.has(name)) await then?.(name);
      await new Promise((ok) => setTimeout(ok, 400));
    }
  })();
  return () => {
    stop = true;
  };
}

