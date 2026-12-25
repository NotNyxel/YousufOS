// Live TV housekeeping: test channels, the same channel broadcast twice,
// channels that don't play, hidden ones, and your own categories.

// ------------------------------------------------------------ test channels
const TEST = /(^|[^a-z])t[._]?e[._]?s[._]?t(s|e|es|er|ing|card|channel|ch|tv|hd|sd)?[\d_]*([^a-z]|$)/;
const LIKE_TEST = /\b(demo|barker|colou?r ?bars?)\b/;
const TEST_AR = /(^|[\s\d_-])(ال)?(تجريبي|تجريبية|تجربة|تجربه|اختبار|إختبار|تست|تيست)([\s\d_-]|$)/;
/** "TEST", "Test 5", "HD_TEST1", "testing", "قناة تجريبية"... but not "Contest" or "Greatest". */
export function isTest(name) {
  const n = String(name || "").normalize("NFKC").toLowerCase();
  return TEST.test(n) || LIKE_TEST.test(n) || TEST_AR.test(n);
}

// ------------------------------------------------------------ one channel, many copies
/** Names that mean the same channel give the same key ("MBC 1 HD" = "mbc1"); "" when the name says too little. */
export function sameKey(name) {
  const k = String(name || "")
    .normalize("NFKC")
    .toLowerCase()
    .replace(/\+/g, " plus ")
    .replace(/[([](hd|fhd|uhd|sd|4k)[)\]]/g, " ")
    .replace(/(^|[^a-z])(hd|fhd|uhd|sd|4k|hevc|h ?265)(?=[^a-z]|$)/g, "$1 ")
    .replace(/[^\p{L}\p{N}]+/gu, "");
  if (k.replace(/\p{N}/gu, "").length < 3 || /^(ch|channel|service|program|programme|prog|noname|unknown|tv|radio|test|data|قناة)\d*$/.test(k)) return "";
  return k;
}

/** A channel's identity: its broadcast numbers (the same after a new scan), or its link. */
export const chKey = (c) => (c.tuner && c.sid ? `s${c.sid}.${c.ts}.${c.on}` : c.url);

/** Doesn't play, as far as we know (see countFailure). */
export function isDead(key, dead) {
  const d = dead?.[key];
  return !!d && d.n >= (d.why === "encrypted" ? 2 : 3);
}

/**
 * Keeps one of each channel, where the first copy stood. The copy that plays
 * wins, then HD. lists of copies: c.copies.
 */
export function mergeSame(channels, dead) {
  const groups = new Map();
  const out = [];
  for (const c of channels) {
    const k = sameKey(c.raw || c.name);
    // Same name in another country: a different channel.
    const id = k && `${k}|${c.radio ? "r" : ""}`;
    const g = id && (groups.get(id) || []).find((x) => !x[0].cc || !c.cc || x[0].cc === c.cc);
    if (g) {
      g.push(c);
      continue;
    }
    const list = [c];
    out.push(list);
    if (id) groups.set(id, [...(groups.get(id) || []), list]);
  }
  const better = (a, b) => isDead(chKey(a), dead) - isDead(chKey(b), dead) || /\b(hd|fhd|uhd|4k)\b/i.test(b.raw || b.name) - /\b(hd|fhd|uhd|4k)\b/i.test(a.raw || a.name);
  return out.map((l) => {
    if (l.length === 1) return l[0];
    const best = [...l].sort(better)[0];
    // Name, place and categories of the first copy (the one in the hand-sorted list).
    return { ...best, name: l[0].name, alt: l[0].alt, cats: l[0].cats, cc: l[0].cc, copies: l.length, copyKeys: l.map(chKey) };
  });
}

// ------------------------------------------------------------ channels that don't play
/** After a failure: the new "dead" list, or the same one when it says nothing about the channel. */
export function countFailure(dead = {}, ch, why, dishWorks) {
  // Rain or a loose cable takes every channel out: only counted while others work.
  if (why !== "encrypted" && !dishWorks) return dead;
  const k = chKey(ch);
  const old = dead[k];
  return { ...dead, [k]: { n: Math.min(9, (old?.n || 0) + 1), why, name: ch.name } };
}
export function countSuccess(dead = {}, ch) {
  const k = chKey(ch);
  if (!dead[k]) return dead;
  const next = { ...dead };
  delete next[k];
  return next;
}

/** Without the channels hidden by hand, the test ones and (satellite) the ones that don't play. */
export function visible(channels, iptv = {}) {
  const hidden = new Set((iptv.hiddenChannels || []).map((h) => h.key));
  return channels.filter((c) => {
    if (iptv.noTest !== false && isTest(c.raw || c.name)) return false;
    const k = chKey(c);
    return !hidden.has(k) && !(hidden.size && c.copyKeys?.some((x) => hidden.has(x))) && !(iptv.skipDead !== false && c.tuner && isDead(k, iptv.dead));
  });
}

// ------------------------------------------------------------ your own categories
const code = (c) => String(c || "").toLowerCase().replace(/^gb$/, "uk");
/**
 * The channels of one of your categories: {types: [labels], countries: [codes], channels: [{key, ch}]}.
 * sat: satellite channels (with cats and cc); net: the internet lists by type; labelOf: category id -> label.
 */
export function customChannels(my, sat, net, labelOf) {
  const types = my.types || [];
  const countries = (my.countries || []).map(code);
  const out = [];
  const seen = new Set();
  const add = (c) => {
    if (seen.has(c.url)) return;
    seen.add(c.url);
    out.push(c);
  };
  // Chosen one by one: first, with today's name and number.
  const now = new Map(sat.map((c) => [chKey(c), c]));
  for (const { key, ch } of my.channels || []) {
    const c = now.get(key) || (ch && !ch.tuner ? ch : null);
    if (c) add(c);
  }
  if (types.length || countries.length) {
    const inCountry = (c) => !countries.length || countries.includes(code(c));
    for (const c of sat) if (!c.radio && inCountry(c.cc) && (!types.length || c.cats.some((x) => types.includes(labelOf(x))))) add(c);
    for (const g of net) if (!types.length || types.includes(g.label)) for (const c of g.channels) if (inCountry(c.country)) add(c);
  }
  return out;
}

/** Channels watched lately, newest first (for the home screens). */
export const addRecent = (list = [], c) => [{ name: c.name, url: c.url, logo: c.logo || "", ...(c.ua ? { ua: c.ua } : {}), ...(c.light ? { light: true } : {}), ...(c.tuner ? { tuner: c.tuner } : {}) }, ...(list || []).filter((x) => x.url !== c.url)].slice(0, 8);
