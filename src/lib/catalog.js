// The full Live TV catalogue: every free channel from iptv-org (about 12,000)
// plus the Free-TV project's checked list (it has the MBC channels iptv-org
// files under other countries), grouped by type, country or language, and
// narrowed to the regions picked in Settings → Live TV.
import { fetchText } from "./platform";

const IPTV_ORG = "https://iptv-org.github.io/iptv";
const FREE_TV = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8";
const PER_GROUP = 600;

// ------------------------------------------------------------ regions
export const REGIONS = [
  { id: "gulf", label: "Gulf", countries: ["ae", "sa", "kw", "qa", "bh", "om"] },
  { id: "levant", label: "Middle East", countries: ["jo", "lb", "sy", "iq", "ps", "ye", "ir", "tr", "il", "cy"] },
  { id: "nafrica", label: "North Africa", countries: ["eg", "ly", "tn", "dz", "ma", "sd", "mr", "eh"] },
  { id: "intl", label: "International", countries: ["int", ""] },
  { id: "uk_us", label: "UK & North America", countries: ["uk", "gb", "us", "ca", "ie"] },
  { id: "europe", label: "Europe", countries: ["fr", "de", "it", "es", "pt", "nl", "be", "lu", "ch", "at", "dk", "se", "no", "fi", "is", "pl", "cz", "sk", "hu", "ro", "bg", "gr", "hr", "si", "rs", "ba", "me", "mk", "al", "xk", "ua", "by", "ru", "md", "lt", "lv", "ee", "mt", "ad", "mc", "sm", "va", "li", "fo", "gi", "ge", "am", "az"] },
  { id: "sasia", label: "South Asia", countries: ["in", "pk", "bd", "lk", "np", "af", "mv", "bt"] },
  { id: "asia", label: "East & Southeast Asia", countries: ["cn", "jp", "kr", "kp", "tw", "hk", "mo", "mn", "id", "my", "sg", "th", "vn", "ph", "kh", "la", "mm", "bn", "tl", "kz", "uz", "kg", "tj", "tm"] },
  { id: "africa", label: "Rest of Africa", countries: [] }, // every other African country (see AFRICA)
  { id: "latam", label: "Latin America", countries: ["mx", "br", "ar", "cl", "co", "pe", "ve", "ec", "bo", "py", "uy", "cr", "pa", "gt", "hn", "sv", "ni", "cu", "do", "pr", "ht", "jm", "tt", "bs", "bb", "gy", "sr"] },
  { id: "oceania", label: "Oceania", countries: ["au", "nz", "fj", "pg", "ws", "to"] },
  { id: "other", label: "Rest of the world", countries: [] }, // anything not listed above
];
const AFRICA = "ng gh ke za et tz ug rw so dj er ss cm ci sn ml bf ne td cf cg cd ga gq ao zm zw mw mz mg mu sc km bw na ls sz lr sl gn gw gm cv st bi tg bj".split(" ");
// Arabic-speaking and nearby to start with; everything can be ticked in Settings.
export const DEFAULT_REGIONS = ["gulf", "levant", "nafrica", "intl", "uk_us"];

const regionOf = new Map();
for (const r of REGIONS) for (const c of r.countries) regionOf.set(c, r.id);
for (const c of AFRICA) regionOf.set(c, "africa");
/** Region id of a country code ("" / unknown = International; unlisted = the nearest catch-all). */
export function countryRegion(code) {
  const c = String(code || "").toLowerCase();
  return regionOf.get(c) || (c ? "other" : "intl");
}

// iptv-org's country list names countries in English ("United Arab Emirates").
let byName = null;
function codeOfCountry(name) {
  if (/^international$/i.test(name)) return "int";
  if (!byName) {
    byName = new Map();
    try {
      const en = new Intl.DisplayNames(["en"], { type: "region" });
      for (let a = 65; a <= 90; a++)
        for (let b = 65; b <= 90; b++) {
          const code = String.fromCharCode(a, b);
          const n = en.of(code);
          if (n && n !== code) byName.set(n.toLowerCase(), code.toLowerCase());
        }
    } catch {
      /* no Intl data: countries keep their English names */
    }
    byName.set("united kingdom", "uk");
    byName.set("korea", "kr");
    byName.set("south korea", "kr");
    byName.set("north korea", "kp");
    byName.set("russia", "ru");
    byName.set("palestine", "ps");
    byName.set("turkey", "tr");
    byName.set("czech republic", "cz");
    byName.set("vietnam", "vn");
  }
  return byName.get(String(name).toLowerCase()) || "";
}

// ------------------------------------------------------------ names
const display = new Map();
/** A country's or language's name in the interface language. */
export function displayName(kind, code, lang = "en") {
  const key = `${kind}:${lang}`;
  if (!display.has(key)) {
    try {
      display.set(key, new Intl.DisplayNames([lang, "en"], { type: kind }));
    } catch {
      display.set(key, null);
    }
  }
  const d = display.get(key);
  const c = kind === "region" ? String(code).toUpperCase().replace(/^UK$/, "GB") : code;
  try {
    return (d && d.of(c)) || code;
  } catch {
    return code;
  }
}

// Kinds of channel, in the order the chips show them.
export const TYPE_ORDER = ["News", "Religious", "Kids", "Arabic Series", "Arabic Movies", "Foreign Movies", "Foreign Series", "Music", "Entertainment", "Documentary", "Sports", "Cooking", "Lifestyle", "Education", "Culture", "Family", "Comedy", "Classic", "Animation", "Travel", "Science", "Business", "Weather", "Outdoor", "Auto", "Legislative", "Relax", "Shop", "General", "Other"];
// Free-TV's channels have no kind: guessed from the name.
export function guessType(name) {
  const k = guessKind(name);
  return k === "Movies" || k === "Series" ? splitFilms(k, name, true) : k;
}
// Channels of Arab broadcasters that show foreign films and series.
const FOREIGN = /mbc ?2\b|mbc ?(max|action|bollywood|persia|\+)|bollywood|\bzee|\bfox\b|\bstar\b|hollywood|dubai one|one tv|rotana\+|top movies|netflix|b4u|turk|korea|ifilm/i;
/** "Movies" -> "Arabic Movies" or "Foreign Movies"; the same for "Series". */
function splitFilms(kind, name, arab) {
  return `${arab && !FOREIGN.test(name) ? "Arabic" : "Foreign"} ${kind}`;
}
const NOT_ARAB = new Set(["ir", "tr", "il", "cy"]);
const isArab = (code) => ["gulf", "levant", "nafrica"].includes(countryRegion(code)) && !NOT_ARAB.has(code);

function guessKind(name) {
  const n = name.toLowerCase();
  if (/قرآن|القران|سنة|إسلام|اسلام/.test(n)) return "Religious";
  if (/أخبار|اخبار|نيوز/.test(n)) return "News";
  if (/أطفال|اطفال|كرتون/.test(n)) return "Kids";
  if (/رياض|سبورت/.test(n)) return "Sports";
  if (/أفلام|افلام|سينما/.test(n)) return "Movies";
  if (/دراما|مسلسلات|حكايات/.test(n)) return "Series";
  if (/quran|qur'an|sunnah|islam|iqraa|azhari|majd|huda|resalah|noor|karma|aghapy|ctv coptic|miracle/.test(n)) return "Religious";
  if (/news|akhbar|ekhbari|jazeera|arabiya|hadath|asharq|cnbc|bloomberg|france 24|dw|trt|bbc|cnn|sky/.test(n)) return "News";
  if (/kid|cartoon|spacetoon|baraem|jeem|majid|toyor|cbeebies|nick|disney junior|3 ?s/.test(n)) return "Kids";
  if (/sport|ksa sports|ad sports|dubai racing|alkass|bein|ssc|yas/.test(n)) return "Sports";
  if (/music|clip|mazzika|melody|wanasah|mtv|rotana (clip|music|khalijia)|aghani/.test(n)) return "Music";
  if (/movie|cinema|film|aflam|action|max|bollywood|zee aflam|rotana cinema|rotana classic/.test(n)) return "Movies";
  if (/drama|series|musalsal|hekayat|masrawy/.test(n)) return "Series";
  if (/docu|wild|nat geo|history|discovery|wanasa/.test(n)) return "Documentary";
  if (/cook|food|fatafeat|samira/.test(n)) return "Cooking";
  return "General";
}

// ------------------------------------------------------------ playlists
// Thousands of lines at a time freeze a TV: work in short slices, and let
// the remote's buttons through in between.
const breathe = () => new Promise((ok) => setTimeout(ok, 0));
const SLICE = 10; // ms
async function parse(text, source) {
  let since = performance.now();
  let n = 0;
  const out = [];
  let cur = null;
  let opts = {};
  for (const raw of text.split(/\r?\n/)) {
    if (++n % 64 === 0 && performance.now() - since > SLICE) {
      await breathe();
      since = performance.now();
    }
    const line = raw.trim();
    if (!line) continue;
    if (line.startsWith("#EXTINF")) {
      const attrs = {};
      line.replace(/([\w-]+)="([^"]*)"/g, (m, k, v) => (attrs[k] = v));
      const title = line.slice(line.lastIndexOf(",") + 1).trim();
      const tvgId = attrs["tvg-id"] || "";
      const fromId = (tvgId.split("@")[0].match(/\.([a-z]{2,3})$/i) || [])[1] || "";
      cur = {
        name: title.replace(/\s*\(\d+p\)|\s*\[[^\]]*\]|\s*[ⓈⓎⒼ]\s*/gi, " ").replace(/\s+/g, " ").trim() || title,
        notAlways: /not 24\/7/i.test(title),
        geo: /geo-blocked|Ⓖ/i.test(title),
        logo: attrs["tvg-logo"] || "",
        id: tvgId.split("@")[0],
        country: (attrs["tvg-country"] || fromId || "").toLowerCase(),
        group: (attrs["group-title"] || "").split(";")[0].trim(),
        src: source,
      };
      opts = {};
    } else if (line.startsWith("#EXTVLCOPT:")) {
      const [k, ...v] = line.slice(11).split("=");
      if (k === "http-user-agent") opts.ua = v.join("=");
      if (k === "http-referrer") opts.ref = v.join("=");
    } else if (!line.startsWith("#") && cur) {
      // YouTube / web pages aren't streams the players can open.
      if (/^https?:\/\//i.test(line) && !/youtube\.com|youtu\.be|twitch\.tv|dailymotion\.com\/video/i.test(line)) out.push({ ...cur, ...opts, url: line });
      cur = null;
    }
  }
  return out;
}

const loaded = new Map();
function load(url, source) {
  if (!loaded.has(url)) {
    const p = fetchText(url).then((t) => parse(t, source));
    p.catch(() => loaded.delete(url)); // try again next time
    loaded.set(url, p);
  }
  return loaded.get(url);
}

/**
 * The catalogue grouped one way: [{ key, label, channels }].
 * by: "type" | "country" | "language"; regions: region ids to keep; lang: interface language.
 */
export async function loadCatalog(by, regions = DEFAULT_REGIONS, lang = "en") {
  const index = by === "country" ? "index.country.m3u" : by === "language" ? "index.language.m3u" : "index.category.m3u";
  const [org, free] = await Promise.all([load(`${IPTV_ORG}/${index}`, "iptv-org"), load(FREE_TV, "free-tv").catch(() => [])]);
  if (!org.length && !free.length) throw new Error("empty");
  const keep = new Set(regions);
  // Country lists file a channel under every country it's shown in (iptv-org's group).
  const countryOf = (c) => (by === "country" && c.src === "iptv-org" ? codeOfCountry(c.group) || c.country : c.country);
  const inRegion = (c) => keep.has(countryRegion(countryOf(c)));

  // iptv-org's own grouping (a channel can be in several), keyed by channel id for Free-TV's.
  const groupsById = new Map();
  for (const c of org) {
    if (!c.id) continue;
    const g = groupsById.get(c.id) || new Set();
    g.add(c.group === "Undefined" ? "General" : c.group);
    groupsById.set(c.id, g);
  }

  const groups = new Map();
  const seenUrl = new Set();
  const add = (key, label, c) => {
    if (!groups.has(key)) groups.set(key, { key, label, channels: [] });
    const g = groups.get(key);
    if (g.channels.length < PER_GROUP * 3) g.channels.push(c);
  };
  const groupFor = (c) => {
    if (by === "country") return [countryOf(c) || "int"];
    if (c.src === "iptv-org") return [c.group && c.group !== "Undefined" ? c.group : by === "type" ? "General" : "Other"];
    const known = c.id && groupsById.get(c.id);
    if (known) return [...known];
    if (by === "type") return [guessKind(c.name)];
    // Language of a Free-TV channel nobody listed: Arabic for the Arab world, else "Other".
    return [isArab(c.country) ? "Arabic" : "Other"];
  };
  // Free-TV first: its streams are checked by hand, so they win when both list a channel.
  let since = performance.now();
  let n = 0;
  for (const c of [...free, ...org]) {
    if (++n % 64 === 0 && performance.now() - since > SLICE) {
      await breathe();
      since = performance.now();
    }
    if (!c.url || !inRegion(c)) continue;
    for (let g of groupFor(c)) {
      if (by === "type" && (g === "Movies" || g === "Series")) g = splitFilms(g, c.name, isArab(c.country));
      // The same link listed twice in one group (both lists, or two categories) is kept once.
      if (!g || seenUrl.has(`${g}|${c.url}`)) continue;
      seenUrl.add(`${g}|${c.url}`);
      const label = by === "country" ? (g === "int" ? "International" : displayName("region", g, lang)) : g;
      add(`${by}:${g.toLowerCase()}`, label, c);
    }
  }

  const list = [...groups.values()].map((g) => {
    // Always-on, not geo-blocked channels first; the same channel twice (two links) is kept once by name.
    const names = new Set();
    const channels = g.channels
      .sort((a, b) => a.geo - b.geo || a.notAlways - b.notAlways)
      .filter((c) => {
        const k = `${c.name.toLowerCase()}|${c.country}`;
        if (names.has(k)) return false;
        names.add(k);
        return true;
      })
      .slice(0, PER_GROUP);
    return { ...g, channels };
  });
  const rank = (g) => {
    if (by === "type") {
      const i = TYPE_ORDER.indexOf(g.label);
      return i < 0 ? 900 : i;
    }
    if (by === "language") return g.label === "Arabic" ? 0 : g.label === "English" ? 1 : 10;
    // Countries: region order, then name.
    const r = REGIONS.findIndex((x) => x.id === countryRegion(g.key.slice(8)));
    return r < 0 ? 99 : r;
  };
  // Languages with only a channel or two go under "Other" (fewer chips to pass).
  let pool = list.filter((g) => g.channels.length);
  if (by === "language") {
    const small = pool.filter((g) => g.channels.length < 4 && g.label !== "Other");
    if (small.length) {
      pool = pool.filter((g) => !small.includes(g));
      let other = pool.find((g) => g.label === "Other");
      if (!other) pool.push((other = { key: "language:other", label: "Other", channels: [] }));
      other.channels = [...other.channels, ...small.flatMap((g) => g.channels)].slice(0, PER_GROUP);
    }
  }
  return pool
    .sort((a, b) => rank(a) - rank(b) || (by === "language" ? b.channels.length - a.channels.length : 0) || a.label.localeCompare(b.label));
}

/** Every channel in the catalogue (for search), within the chosen regions. */
export async function catalogChannels(regions = DEFAULT_REGIONS) {
  const groups = await loadCatalog("country", regions);
  return groups.flatMap((g) => g.channels);
}
