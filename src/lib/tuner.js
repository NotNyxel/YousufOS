// The TV's own tuner (satellite dish, cable, aerial) on Android TV: the
// channels it scanned, played full screen by YousufOS (TunerActivity).
import { android, isAndroid } from "./platform";
import { nestWanted } from "./nest";

/** This TV has a tuner YousufOS can use. */
export const hasTuner = () => isAndroid() && typeof android().tvChannels === "function";

/**
 * { status: "ok" | "permission" | "empty" | "none", channels: [{name, number, url, tuner, radio, kind}] }
 * permission: YousufOS hasn't been allowed to read the TV's channel list yet;
 * empty: allowed, but the TV hasn't scanned any channels.
 */
export function tunerChannels() {
  if (!hasTuner()) return { status: "none", channels: [] };
  let data;
  try {
    data = JSON.parse(android().tvChannels());
  } catch {
    return { status: "none", channels: [] };
  }
  if (!Array.isArray(data)) return { status: data?.error === "permission" ? "permission" : "none", channels: [] };
  const num = (n) => {
    const [a, b] = String(n || "").split(/[.-]/);
    return (parseInt(a, 10) || 1e6) * 1000 + (parseInt(b, 10) || 0);
  };
  const channels = data
    .filter((c) => c.name && !c.data)
    .sort((a, b) => num(a.number) - num(b.number))
    .map((c) => ({
      name: c.name,
      number: c.number,
      url: `tv:${c.id}`,
      tuner: { id: c.id, input: c.input },
      radio: !!c.radio,
      kind: c.kind,
      sid: c.sid,
      ts: c.ts,
      on: c.on,
      logo: "",
    }));
  return { status: channels.length ? "ok" : "empty", channels };
}

/** The internet player's channel menu, in the interface's language. */
export const playerWords = (t, label) => ({ list: label || t("Channels"), fav: t("Favourite"), subs: t("Subtitles"), sound: t("Sound"), search: t("Search"), none: t("No channels found."), ...fitWords(t), lang: document.documentElement.lang });

const dish = (c) => ({ id: c.tuner.id, input: c.tuner.input, number: c.number || "", name: c.name, radio: !!c.radio });
/** The ways to fill black bars at the sides (Fit.kt). */
const fitWords = (t) => ({ fit_fill: t("Fills the screen"), fit_stretch: t("Wider, nothing cut off"), fit_zoom: t("Zoomed in"), fit_plain: t("As it's sent"), fit_hint: t("Hold OK: picture size") });
const words = (t) => ({
  allLabel: t("Satellite"),
  lang: document.documentElement.lang,
  search: t("Search"),
  none: t("No channels found."),
  fav: t("Favourite"),
  subs: t("Subtitles"),
  sound: t("Sound"),
  hide: t("Hide"),
  hide_again: t("Press blue again to hide"),
  hidden: t("Hidden:"),
  checking: t("Checking the channels"),
  next: t("Next"),
  tuning: t("Tuning…"),
  ...fitWords(t),
  no_signal: t("No signal. Check the dish cable, or scan again in the TV's settings."),
  no_cable: t("The dish cable isn't connected to the TV."),
  encrypted: t("This channel is encrypted (it needs an active card)."),
  unavailable: t("This channel isn't available right now."),
  net_unavailable: t("This channel isn't working right now. Try another."),
  no_number: t("There's no channel {n}", { n: "{n}" }),
  blocked: t("Blocked by the TV's parental controls."),
  failed: t("Couldn't open the TV's tuner."),
});
const menuOf = (groups) => groups.map((g) => ({ label: g.label, ids: g.channels.filter((c) => c.tuner).map((c) => c.tuner.id) })).filter((g) => g.ids.length);

/** Live TV as a native screen (Browse.kt): there on Android TV, unless switched off in Settings (nativeOff: it got stuck in that version). */
export const nativeLive = (settings) => isAndroid() && typeof android().tvBrowse === "function" && nestWanted(settings) && settings.iptv?.nativeOff !== __APP_VERSION__;

const hex = (rgb) => "#" + rgb.trim().split(/[\s,]+/).slice(0, 3).map((n) => (+n || 0).toString(16).padStart(2, "0")).join("");
/** A channel as the native list wants it. */
const row = (c) => ({ ...(c.tuner ? dish(c) : { number: "", name: c.name, radio: !!c.radio, ...(c.ua ? { ua: c.ua } : {}), ...(c.group ? { group: c.group } : {}) }), url: c.url, ...(c.logo ? { logo: c.logo, light: !!c.light } : {}) });

const kind = (s) => ({ id: s.id, label: s.label, icon: s.icon || "", ...(s.channels ? { ids: s.channels.map((c) => c.tuner.id) } : {}) });
/** More categories, or logos, than when it was opened. */
export const browseSources = (sources, every) => android().tvBrowseSources(JSON.stringify({ sources: sources.map(kind), all: every.map(row) }));

/**
 * Opens it. sources: [{id, label, channels?}] (channels: only the dish's, known already);
 * custom: your own categories [{id, name, urls}].
 */
export function openBrowse({ settings, t, lang, dir, locale, sources, source, every, groups, custom, proxy, keys, at, ground }) {
  const css = getComputedStyle(document.documentElement);
  const v = (k) => css.getPropertyValue(k).trim();
  const iptv = settings.iptv || {};
  android().tvBrowse(JSON.stringify({
    u: parseFloat(css.fontSize) * (window.devicePixelRatio || 1),
    dir, lang, locale, at, ground,
    colors: { canvas: v("--canvas"), ink: hex(v("--ink-rgb")), accent: v("--accent") },
    ourFont: !settings.uiFont || settings.uiFont === "manrope",
    clock24: !!settings.clock24,
    preview: iptv.preview || "picture",
    hold: iptv.holdOk || "fav",
    proxy,
    sources: sources.map(kind),
    source,
    favs: (iptv.favorites || []).map((c) => c.url),
    cats: custom,
    all: every.map(row),
    groups: menuOf(groups),
    labels: { ...words(t), skip: iptv.skipDead !== false },
    words: {
      title: t("Live TV"), search: t("Search"), loading: t("Loading channels…"), radio: t("Radio"), internet: t("Internet"), onNow: t("On now"), next: t("Next"),
      ok: `${keys.ok}: ${t("Watch")}`, holdOk: `${keys.hold}: ${iptv.holdOk === "menu" ? t("Options") : t("Favourite")}`,
      watch: t("Watch"), addfav: t("Add to favourites"), unfav: t("Remove from favourites"), hide: t("Hide this channel"),
      hideAgain: t("Press again to hide {name}", { name: "{name}" }), hidden: t("“{name}” is hidden. Bring it back in Settings → Live TV.", { name: "{name}" }),
    },
  }));
}
/** channels null: still loading. text: why there are none; action: what OK does then (search, scan, allow). */
export const browseList = (id, channels, text = "", action = "") => android().tvBrowseList(JSON.stringify({ id, channels: channels && channels.map(row), text, action }));

/**
 * Plays channels[index] with the TV's tuner; Up/Down move through the same list.
 * every: all channels (typing a number, the menu); groups: [{label, channels}] for
 * the menu's categories; label: this list's name; favs: favourite links;
 * big: Simple mode; full: with the whole menu even so ("All channels"); skip: go past channels that don't play; check: try them all.
 */
export function playTuner(channels, index, t, { every = [], groups = [], label = "", favs = [], big = false, full = false, skip = true, check = false } = {}) {
  const list = [];
  let start = 0;
  channels.forEach((c, i) => {
    if (!c.tuner) return;
    if (i === index) start = list.length;
    list.push(dish(c));
  });
  if (!list.length) return false;
  const labels = {
    big, // Simple mode: larger names
    full, // ...with every category and button all the same
    skip,
    check,
    list: label || t("Channels"),
    favs: favs.filter((u) => /^tv:\d+$/.test(u)).map((u) => +u.slice(3)),
    ...words(t),
  };
  // Every channel, for typing a number that isn't in this list.
  const all = every.map(dish);
  const menu = menuOf(groups);
  android().tunerPlay(JSON.stringify(list), start, JSON.stringify(labels), JSON.stringify(all), JSON.stringify(menu));
  return true;
}
