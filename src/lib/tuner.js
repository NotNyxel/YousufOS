// The TV's own tuner (satellite dish, cable, aerial) on Android TV: the
// channels it scanned, played full screen by YousufOS (TunerActivity).
import { android, isAndroid } from "./platform";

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
export const playerWords = (t, label) => ({ list: label || t("Channels"), fav: t("Favourite"), subs: t("Subtitles"), sound: t("Sound") });

/**
 * Plays channels[index] with the TV's tuner; Up/Down move through the same list.
 * every: all channels (typing a number, the menu); groups: [{label, channels}] for
 * the menu's categories; label: this list's name; favs: favourite links;
 * big: Simple mode; skip: go past channels that don't play; check: try them all.
 */
export function playTuner(channels, index, t, { every = [], groups = [], label = "", favs = [], big = false, skip = true, check = false } = {}) {
  const list = [];
  let start = 0;
  channels.forEach((c, i) => {
    if (!c.tuner) return;
    if (i === index) start = list.length;
    list.push({ id: c.tuner.id, input: c.tuner.input, number: c.number || "", name: c.name, radio: !!c.radio });
  });
  if (!list.length) return false;
  const labels = {
    big, // Simple mode: larger names
    skip,
    check,
    list: label || t("Channels"),
    allLabel: t("Satellite"),
    favs: favs.filter((u) => /^tv:\d+$/.test(u)).map((u) => +u.slice(3)),
    fav: t("Favourite"),
    subs: t("Subtitles"),
    sound: t("Sound"),
    hide: t("Hide"),
    hide_again: t("Press blue again to hide"),
    hidden: t("Hidden:"),
    checking: t("Checking the channels"),
    next: t("Next"),
    tuning: t("Tuning…"),
    no_signal: t("No signal. Check the dish cable, or scan again in the TV's settings."),
    no_cable: t("The dish cable isn't connected to the TV."),
    encrypted: t("This channel is encrypted (it needs an active card)."),
    unavailable: t("This channel isn't available right now."),
    blocked: t("Blocked by the TV's parental controls."),
    failed: t("Couldn't open the TV's tuner."),
  };
  // Every channel, for typing a number that isn't in this list.
  const all = every.map((c) => ({ id: c.tuner.id, input: c.tuner.input, number: c.number || "", name: c.name, radio: !!c.radio }));
  const menu = groups.map((g) => ({ label: g.label, ids: g.channels.filter((c) => c.tuner).map((c) => c.tuner.id) })).filter((g) => g.ids.length);
  android().tunerPlay(JSON.stringify(list), start, JSON.stringify(labels), JSON.stringify(all), JSON.stringify(menu));
  return true;
}
