// Simple mode: a home screen with a few big buttons (Settings -> Simple mode).
import { DEFAULT_REGIONS, loadCatalog } from "./catalog";
import { SAT_CATEGORIES, satLabel, satelliteChannels, satelliteGroups } from "./satellite";
import { customChannels, visible } from "./tv-tidy";
import { playTuner, playerWords, tunerChannels } from "./tuner";
import { playExternal } from "./platform";

export const DEFAULT_TILES = ["tv:news", "app:youtube", "tv:quran"];
export const MAX_TILES = 6;
const LABEL = Object.fromEntries(SAT_CATEGORIES);
const tvLabel = (cat) => (cat === "all" ? "All channels" : cat === "fav" ? "My channels" : cat === "quran" ? "Qur'an channels" : LABEL[cat] || cat);

const myId = (cat) => (String(cat).startsWith("my:") ? cat.slice(3) : "");

/** What a big button can be: [{value, label}]. */
export function tileChoices(apps, t, custom = []) {
  return [
    { value: "", label: t("Nothing") },
    ...["all", "fav", ...SAT_CATEGORIES.map((c) => c[0]).filter((c) => c !== "other")].map((c) => ({ value: `tv:${c}`, label: `${t("TV")}: ${t(tvLabel(c))}` })),
    ...custom.map((c) => ({ value: `tv:my:${c.id}`, label: `${t("TV")}: ${c.name}` })),
    { value: "help:call", label: t("Report a bug") },
    { value: "page:quran", label: t("Read the Qur'an") },
    { value: "page:prayer", label: t("Prayer times") },
    ...apps.map((a) => ({ value: `app:${a.id}`, label: `${t("App")}: ${a.name}` })),
  ];
}

/** A tile id -> what to draw: {id, kind, label, app?, cat?} (null: nothing, or the app is gone). */
export function tileOf(id, apps, custom = []) {
  const [kind, ...rest] = String(id || "").split(":");
  const v = rest.join(":");
  if (kind === "tv" && myId(v)) {
    const my = custom.find((c) => c.id === myId(v));
    return my ? { id, kind, cat: v, label: my.name } : null;
  }
  if (kind === "tv") return { id, kind, cat: v, label: v === "news" ? "News" : tvLabel(v) };
  if (kind === "help") return { id, kind, label: "Report a bug" };
  if (kind === "page") return { id, kind, page: v, label: v === "quran" ? "Read the Qur'an" : "Prayer times" };
  if (kind === "app") {
    const app = apps.find((a) => a.id === v);
    return app ? { id, kind, app, label: app.name } : null;
  }
  return null;
}

const sorted = (settings, lang) => satelliteChannels(tunerChannels().channels, settings.iptv, lang);
const favUrls = (settings) => (settings.iptv?.favorites || []).map((c) => c.url);

/**
 * Starts a TV button: its first channel, or the last one watched there.
 * Up / Down then stay inside that list. Returns false when it has no channels.
 */
export async function playCategory(cat, settings, t, lang, { big = true, start } = {}) {
  const all = settings.iptv?.show === "net" ? [] : sorted(settings, lang);
  let list;
  if (cat === "fav") {
    list = (settings.iptv?.favorites || []).filter((c) => !c.web);
    const now = new Map(all.map((c) => [c.url, c])); // today's numbers and names
    list = list.map((c) => now.get(c.url) || c);
    // One player at a time: the dish's favourites, or the internet ones.
    const dish = list.filter((c) => c.tuner);
    list = dish.length ? dish : list;
  } else if (myId(cat)) {
    const my = (settings.iptv?.custom || []).find((c) => c.id === myId(cat));
    const net = settings.iptv?.show === "sat" ? [] : await loadCatalog("type", settings.iptv?.regions || DEFAULT_REGIONS, lang).catch(() => []);
    list = my ? customChannels(my, all, net, (id) => satLabel[id]) : [];
    const dish = list.filter((c) => c.tuner);
    list = dish.length ? dish : visible(list, settings.iptv);
  } else if (all.length) {
    const id = cat === "all" ? "sat:all" : `sat:${(LABEL[cat] || cat).toLowerCase()}`;
    list = satelliteGroups(all).find((g) => g.id === id)?.channels || [];
  } else {
    const groups = await loadCatalog("type", settings.iptv?.regions || DEFAULT_REGIONS, lang);
    list = visible(cat === "all" ? groups.flatMap((g) => g.channels) : groups.find((g) => g.label === LABEL[cat])?.channels || [], settings.iptv);
  }
  if (!list.length) return false;
  const last = start || (settings.simple?.start === "last" ? settings.simple?.last?.[cat] : null);
  const i = Math.max(0, list.findIndex((c) => c.url === last));
  if (list[i].tuner) return playTuner(list, i, t, { every: all, big, full: cat === "all", groups: big && cat !== "all" ? [] : menuGroups(settings, all, t), label: cat === "all" ? t("Satellite") : myId(cat) ? settings.iptv.custom.find((c) => c.id === myId(cat)).name : t(LABEL[cat] || tvLabel(cat)), favs: favUrls(settings), skip: settings.iptv?.skipDead !== false });
  await playExternal(list, i, { big, favs: favUrls(settings), words: playerWords(t, myId(cat) ? "" : t(tvLabel(cat))) });
  return true;
}

/** The OK menu's categories: favourites, your own, then the dish's. */
const menuGroups = (settings, all, t) => [
  { label: t("Favourites"), channels: all.filter((c) => favUrls(settings).includes(c.url)) },
  ...(settings.iptv?.custom || []).map((c) => ({ label: c.name, channels: customChannels(c, all, [], (id) => satLabel[id]) })),
  ...satelliteGroups(all).map((g) => ({ label: t(g.label), channels: g.channels })),
];

/** "When the TV turns on": a kind of channel, or "last", the channel watched last. */
export async function playAtStart(what, settings, t, lang) {
  const big = !!settings.simple?.active;
  if (what !== "last") return playCategory(what, settings, t, lang, { big });
  const last = settings.iptv?.lastWatched;
  if (!last) return playCategory("all", settings, t, lang, { big });
  if (last.url.startsWith("tv:")) return playCategory("all", settings, t, lang, { big, start: last.url });
  await playExternal([last], 0, { big, favs: favUrls(settings), words: playerWords(t) });
  return true;
}

/** A number typed on the remote, like on a receiver. */
export function playNumber(n, settings, t, lang) {
  const all = sorted(settings, lang);
  const i = all.findIndex((c) => c.number === n);
  return i >= 0 && playTuner(all, i, t, { every: all, big: true, full: true, groups: menuGroups(settings, all, t), label: t("Satellite"), favs: favUrls(settings), skip: settings.iptv?.skipDead !== false });
}

/** What can open when the TV turns on. */
export function startupOptions(settings, t) {
  return [
    { value: "home", label: t("Home screen") },
    { value: "last", label: t("The last channel") },
    { value: "fav", label: t("My channels") },
    ...(settings.iptv?.custom || []).map((c) => ({ value: `my:${c.id}`, label: c.name })),
    ...SAT_CATEGORIES.filter((c) => c[0] !== "other").map(([id, label]) => ({ value: id, label: t(label) })),
  ];
}
