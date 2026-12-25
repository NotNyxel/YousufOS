// Live TV -> Satellite: the channels the TV scanned, put in order.
//
// src/data/satellite.json is a hand-sorted Nilesat list (made with
// scripts/build-satellite-list.py). Each channel is recognised by its service,
// transport and network numbers, so it works whatever name or number the TV
// gave it. Channels that aren't in the list are sorted by their name.
import LIST from "../data/satellite.json";
import { guessType, displayName } from "./catalog";
import { isTest, mergeSame, visible } from "./tv-tidy";

// Categories, in the order the chips show them. Labels shared with the
// internet lists ("News", "Kids") are hidden and shown together.
export const SAT_CATEGORIES = [
  ["quran", "Religious"],
  ["kids", "Kids"],
  ["series", "Arabic Series"],
  ["movies", "Arabic Movies"],
  ["foreign_movies", "Foreign Movies"],
  ["foreign_series", "Foreign Series"],
  ["ent", "Entertainment"],
  ["news", "News"],
  ["sports", "Sports"],
  ["docs", "Documentary"],
  ["cooking", "Cooking"],
  ["music", "Music"],
  ["education", "Education"],
  ["lifestyle", "Lifestyle"],
  ["egypt", "Egypt"],
  ["gulf", "Gulf"],
  ["levant", "Levant"],
  ["iraq", "Iraq"],
  ["nafrica", "North Africa"],
  ["yemen", "Yemen"],
  ["sudan", "Sudan"],
  ["kurdish", "Kurdish"],
  ["world", "World"],
  ["other", "Other"],
];
export const satLabel = Object.fromEntries(SAT_CATEGORIES);
const OF_LABEL = new Map(SAT_CATEGORIES.map(([id, label]) => [label, id]));

const exact = new Map();
const loose = new Map(); // without the network number (some TVs don't keep it)
LIST.forEach(([sid, ts, on, name, cats, cc], i) => {
  const e = { i, name, cats, cc };
  exact.set(`${sid}.${ts}.${on}`, e);
  const k = `${sid}.${ts}`;
  loose.set(k, loose.has(k) ? null : e);
});
const find = (c) => exact.get(`${c.sid}.${c.ts}.${c.on}`) || (c.on > 0 ? null : loose.get(`${c.sid}.${c.ts}`)) || null;

/**
 * Sorts scanned channels. sorted: YousufOS's order and numbers (1, 2, 3...);
 * otherwise the TV's own. lang "ar" shows the list's Arabic names.
 * tidy: without test channels; merge: one of each channel (dead: which copies don't play).
 */
export function organise(channels, { sorted = true, lang = "en", tidy = false, merge = false, dead } = {}) {
  let out = channels.map((c) => {
    const e = find(c);
    const arabic = e && /[\u0600-\u06ff]/.test(e.name);
    return {
      ...c,
      raw: c.name,
      name: arabic && lang === "ar" ? e.name : c.name,
      // Search finds the channel by either name.
      alt: arabic ? (lang === "ar" ? c.name : e.name) : "",
      cats: c.radio ? ["radio"] : e ? e.cats : [OF_LABEL.get(guessType(c.name)) || "other"],
      cc: e?.cc || "",
      rank: e ? e.i : /^test\b/i.test(c.name) ? 1e6 : 1e5,
    };
  });
  if (tidy) out = out.filter((c) => !isTest(c.raw));
  if (!sorted) return merge ? mergeSame(out, dead) : out;
  // Array.sort keeps the TV's order between equals (channels not in the list).
  out.sort((a, b) => !!a.radio - !!b.radio || a.rank - b.rank);
  if (merge) out = mergeSame(out, dead);
  return out.map((c, i) => ({ ...c, number: String(i + 1) }));
}

/**
 * The dish's channels as Settings -> Live TV wants them. Numbers are given
 * before hidden channels go, so they don't change when one is hidden.
 */
export function satelliteChannels(scanned, iptv = {}, lang = "en") {
  const all = organise(scanned, { sorted: iptv.satOrder !== "tv", lang, tidy: iptv.noTest !== false, merge: iptv.merge !== false, dead: iptv.dead });
  return visible(all, iptv);
}

/** The chips: everything, radio, then the categories (or the countries). */
export function satelliteGroups(channels, { by = "type", lang = "en" } = {}) {
  const tv = channels.filter((c) => !c.radio);
  const radio = channels.filter((c) => c.radio);
  const out = [{ id: "sat:all", label: "Satellite", channels: tv }];
  if (by === "country") {
    const m = new Map();
    for (const c of tv) {
      const k = c.cc || "other";
      if (!m.has(k)) m.set(k, []);
      m.get(k).push(c);
    }
    for (const [k, l] of [...m].sort((a, b) => (a[0] === "other") - (b[0] === "other") || b[1].length - a[1].length))
      out.push({ id: `sat:${k}`, label: k === "other" ? "Other" : displayName("region", k, lang), channels: l });
  } else {
    for (const [id, label] of SAT_CATEGORIES) {
      const l = tv.filter((c) => c.cats.includes(id));
      if (l.length) out.push({ id: `sat:${label.toLowerCase()}`, label, channels: l });
    }
  }
  if (radio.length) out.push({ id: "sat:radio", label: "Radio", channels: radio });
  return out;
}
