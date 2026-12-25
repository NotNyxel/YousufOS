// Simple mode: a home screen with a few big buttons (Settings -> Simple mode).
import { DEFAULT_REGIONS, loadCatalog } from "./catalog";
import { SAT_CATEGORIES, organise, satelliteGroups } from "./satellite";
import { playTuner, tunerChannels } from "./tuner";
import { playExternal } from "./platform";

export const DEFAULT_TILES = ["tv:news", "app:youtube", "tv:quran"];
export const MAX_TILES = 6;
const LABEL = Object.fromEntries(SAT_CATEGORIES);
const tvLabel = (cat) => (cat === "all" ? "All channels" : cat === "fav" ? "My channels" : cat === "quran" ? "Qur'an channels" : LABEL[cat] || cat);

/** What a big button can be: [{value, label}]. */
export function tileChoices(apps, t) {
  return [
    { value: "", label: t("Nothing") },
    ...["all", "fav", ...SAT_CATEGORIES.map((c) => c[0]).filter((c) => c !== "other")].map((c) => ({ value: `tv:${c}`, label: `${t("TV")}: ${t(tvLabel(c))}` })),
    { value: "page:quran", label: t("Read the Qur'an") },
    { value: "page:prayer", label: t("Prayer times") },
    ...apps.map((a) => ({ value: `app:${a.id}`, label: `${t("App")}: ${a.name}` })),
  ];
}

/** A tile id -> what to draw: {id, kind, label, app?, cat?} (null: nothing, or the app is gone). */
export function tileOf(id, apps) {
  const [kind, ...rest] = String(id || "").split(":");
  const v = rest.join(":");
  if (kind === "tv") return { id, kind, cat: v, label: v === "news" ? "News" : tvLabel(v) };
  if (kind === "page") return { id, kind, page: v, label: v === "quran" ? "Read the Qur'an" : "Prayer times" };
  if (kind === "app") {
    const app = apps.find((a) => a.id === v);
    return app ? { id, kind, app, label: app.name } : null;
  }
  return null;
}

const sorted = (settings, lang) => organise(tunerChannels().channels, { sorted: settings.iptv?.satOrder !== "tv", lang });

/**
 * Starts a TV button: its first channel, or the last one watched there.
 * Up / Down then stay inside that list. Returns false when it has no channels.
 */
export async function playCategory(cat, settings, t, lang) {
  const all = settings.iptv?.show === "net" ? [] : sorted(settings, lang);
  let list;
  if (cat === "fav") {
    list = (settings.iptv?.favorites || []).filter((c) => !c.web);
    const now = new Map(all.map((c) => [c.url, c])); // today's numbers and names
    list = list.map((c) => now.get(c.url) || c);
    // One player at a time: the dish's favourites, or the internet ones.
    const dish = list.filter((c) => c.tuner);
    list = dish.length ? dish : list;
  } else if (all.length) {
    const id = cat === "all" ? "sat:all" : `sat:${(LABEL[cat] || cat).toLowerCase()}`;
    list = satelliteGroups(all).find((g) => g.id === id)?.channels || [];
  } else {
    const groups = await loadCatalog("type", settings.iptv?.regions || DEFAULT_REGIONS, lang);
    list = cat === "all" ? groups.flatMap((g) => g.channels) : groups.find((g) => g.label === LABEL[cat])?.channels || [];
  }
  if (!list.length) return false;
  const last = settings.simple?.start === "last" ? settings.simple?.last?.[cat] : null;
  const i = Math.max(0, list.findIndex((c) => c.url === last));
  if (list[i].tuner) return playTuner(list, i, t, all, true);
  await playExternal(list, i);
  return true;
}

/** A number typed on the remote, like on a receiver. */
export function playNumber(n, settings, t, lang) {
  const all = sorted(settings, lang);
  const i = all.findIndex((c) => c.number === n);
  return i >= 0 && playTuner(all, i, t, all, true);
}
