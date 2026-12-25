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

/** Plays channels[index] with the TV's tuner; Up/Down move through the same list. */
export function playTuner(channels, index, t, every = [], big = false) {
  const list = [];
  let start = 0;
  channels.forEach((c, i) => {
    if (!c.tuner) return;
    if (i === index) start = list.length;
    list.push({ id: c.tuner.id, input: c.tuner.input, number: c.number || "", name: c.name });
  });
  if (!list.length) return false;
  const labels = {
    big, // Simple mode: larger names
    tuning: t("Tuning…"),
    no_signal: t("No signal. Check the dish cable, or scan again in the TV's settings."),
    no_cable: t("The dish cable isn't connected to the TV."),
    encrypted: t("This channel is encrypted (it needs an active card)."),
    unavailable: t("This channel isn't available right now."),
    blocked: t("Blocked by the TV's parental controls."),
    failed: t("Couldn't open the TV's tuner."),
  };
  // Every channel, for typing a number that isn't in this list.
  const all = every.map((c) => ({ id: c.tuner.id, input: c.tuner.input, number: c.number || "", name: c.name }));
  android().tunerPlay(JSON.stringify(list), start, JSON.stringify(labels), JSON.stringify(all));
  return true;
}
