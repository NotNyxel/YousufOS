// What the Kotlin and Rust versions share with the web one: themes, words, apps, icons, first settings.
// node scripts/native-data.mjs  ->  native/  (pics/ isn't kept in git)
import { createServer } from "vite";
import { cpSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import * as lucide from "lucide-react";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";

const OUT = "native";
rmSync(`${OUT}/pics`, { recursive: true, force: true });
mkdirSync(`${OUT}/pics`, { recursive: true });
mkdirSync(`${OUT}/words`, { recursive: true });
const vite = await createServer({ server: { middlewareMode: true, hmr: false, watch: null }, appType: "custom", logLevel: "error" });
const load = (p) => vite.ssrLoadModule(`/src/${p}`);
const [{ THEMES }, { ACCENTS, DEFAULTS }, { DEFAULT_APPS, CATEGORIES }, { LANGUAGES }, { AYAT }, { WALLPAPERS, COLLECTIONS }, { OFFICIAL }, icons, sat, loc, { HADITH }, { onTheWord }, cat, lay, draw, fonts, amb, pr, notes, dv, rec, rmd, mat] = await Promise.all(
  ["lib/themes.js", "lib/settings-store.js", "lib/apps.js", "i18n/languages.js", "data/quran.js", "lib/wallpapers.js", "lib/iptv.js", "components/icons.jsx", "lib/satellite.js", "lib/locations.js", "data/hadith.js", "lib/waqf.js", "lib/catalog.js", "layouts/index.js", "layouts/drawings.js", "lib/fonts.js", "lib/ambient.js", "lib/prayer.js", "lib/notes.js", "lib/dua-voice.js", "quran/reciters.js", "lib/ramadan.js", "lib/matches.js"].map(load));

// Icons: only those the native code asks for by name (icon("play", …)).
const code = [];
const walk = (d) => { for (const f of readdirSync(d, { withFileTypes: true })) f.isDirectory() ? walk(`${d}/${f.name}`) : /\.(kt|rs)$/.test(f.name) && code.push(readFileSync(`${d}/${f.name}`, "utf8")); };
walk("src-tauri/gen/android/app/src/main/java/com/nyxel/yousufos/nest");
try { walk("desktop/src"); } catch { /* not there yet */ }
const names = new Set(code.join("\n").match(/"i:[a-z0-9-]+"/g)?.map((x) => x.slice(3, -1)));
const own = { mosque: icons.MosqueIcon, logo: icons.LogoMark };
// "a2 2 0 0022 17": the two flags of an arc stand apart, for readers that don't know they needn't.
const apart = (d) => d.replace(/([aA])([^a-zA-Z]*)/g, (_, c, rest) => {
  const n = [];
  const re = /\s*,?\s*([+-]?(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?)/y;
  let i = 0;
  while (i < rest.length) {
    if (n.length % 7 === 3 || n.length % 7 === 4) { const m = /\s*,?\s*([01])/y; m.lastIndex = i; const f = m.exec(rest); if (!f) break; n.push(f[1]); i = m.lastIndex; continue; }
    re.lastIndex = i; const f = re.exec(rest); if (!f) break; n.push(f[1]); i = re.lastIndex;
  }
  return `${c}${n.join(" ")} `;
});
const shapes = {};
for (const n of names) {
  const C = own[n] || lucide[n.split("-").map((w) => w[0].toUpperCase() + w.slice(1)).join("")];
  if (!C) throw new Error(`no icon ${n}`);
  const svg = renderToStaticMarkup(createElement(C, {}));
  const at = (t, k) => +(new RegExp(`\\s${k}="([^"]*)"`).exec(t)?.[1] ?? 0);
  const parts = [];
  for (const [t, kind] of [...svg.matchAll(/<(path|circle|ellipse|line|rect|polyline|polygon)\b[^>]*>/g)].map((m) => [m[0], m[1]])) {
    let d = /\sd="([^"]*)"/.exec(t)?.[1];
    if (kind === "circle" || kind === "ellipse") { const [x, y, a, b] = [at(t, "cx"), at(t, "cy"), at(t, "rx") || at(t, "r"), at(t, "ry") || at(t, "r")]; d = `M${x - a} ${y}a${a} ${b} 0 1 0 ${2 * a} 0a${a} ${b} 0 1 0 ${-2 * a} 0z`; }
    if (kind === "line") d = `M${at(t, "x1")} ${at(t, "y1")}L${at(t, "x2")} ${at(t, "y2")}`;
    if (kind === "rect") { const [x, y, w, h, r] = [at(t, "x"), at(t, "y"), at(t, "width"), at(t, "height"), at(t, "rx")]; d = r ? `M${x + r} ${y}h${w - 2 * r}a${r} ${r} 0 0 1 ${r} ${r}v${h - 2 * r}a${r} ${r} 0 0 1 ${-r} ${r}h${2 * r - w}a${r} ${r} 0 0 1 ${-r} ${-r}v${2 * r - h}a${r} ${r} 0 0 1 ${r} ${-r}z` : `M${x} ${y}h${w}v${h}h${-w}z`; }
    if (kind.startsWith("poly")) d = `M${/points="([^"]*)"/.exec(t)[1].trim().split(/[\s,]+/).join(" ")}${kind === "polygon" ? "z" : ""}`;
    parts.push({ d: apart(d), ...(/fill="(?!none)/.test(t) ? { f: 1 } : {}), ...(/stroke="none"/.test(t) ? { s: 0 } : {}) });
  }
  const [, , w, h] = /viewBox="([^"]*)"/.exec(svg)[1].split(" ").map(Number);
  shapes[n] = { w, h, sw: at(svg, "stroke-width"), line: !/^<svg[^>]*stroke="none"/.test(svg) && /stroke=/.test(svg), solid: /^<svg[^>]*fill="(?!none)/.test(svg) ? 1 : 0, parts };
}

// The Umm al-Qura calendar: how long each month is (0: 29 days, 1: 30), 1440 to 1500.
const umm = new Intl.DateTimeFormat("en-u-ca-islamic-umalqura-nu-latn", { day: "numeric", month: "numeric", year: "numeric", timeZone: "UTC" });
const hij = (d) => Object.fromEntries(umm.formatToParts(new Date(d * 864e5 + 432e5)).map((p) => [p.type, parseInt(p.value, 10)]));
let day = Math.floor(Date.UTC(2018, 8, 1) / 864e5);
while (!(hij(day).year === 1440 && hij(day).month === 1 && hij(day).day === 1)) day++;
const hijri = { from: 1440, day, months: "" };
for (let d = day; hijri.months.length < 61 * 12; ) { const n = hij(d + 29).day === 1 ? 29 : 30; hijri.months += n - 29; d += n; }

// Dates as each language writes them, for Rust (Android knows them itself).
const DATES = { EEEEMMMMd: { weekday: "long", month: "long", day: "numeric" }, EEEEdMMMMyyyy: { weekday: "long", month: "long", day: "numeric", year: "numeric" }, EEEdMMMyyyy: { weekday: "short", month: "short", day: "numeric", year: "numeric" } };
const dates = Object.fromEntries(LANGUAGES.map(({ code, locale }) => {
  const at = (y, m, d, h = 12) => new Date(Date.UTC(y, m, d, h));
  const part = (f, d, type) => f.formatToParts(d).find((p) => p.type === type)?.value ?? "";
  const out = Object.fromEntries(Object.entries(DATES).map(([k, o]) => {
    const f = new Intl.DateTimeFormat(locale, { ...o, timeZone: "UTC", numberingSystem: "latn", calendar: "gregory" });
    return [k, {
      p: f.formatToParts(at(2026, 0, 4)).map((x) => ({ weekday: "{w}", month: "{m}", day: "{d}", year: "{y}" })[x.type] ?? (x.type === "era" ? "" : x.value)).join("").trim(),
      w: [4, 5, 6, 7, 8, 9, 10].map((d) => part(f, at(2026, 0, d), "weekday")), m: [...Array(12).keys()].map((m) => part(f, at(2026, m, 4), "month")),
    }];
  }));
  const f = new Intl.DateTimeFormat(locale, { hour: "numeric", minute: "2-digit", hour12: true, timeZone: "UTC", numberingSystem: "latn" });
  out.time = f.formatToParts(at(2026, 0, 4, 9)).map((x) => ({ hour: "{h}", minute: "{mm}", dayPeriod: "{a}" })[x.type] ?? x.value).join("").replace(/\u202f/g, " ");
  out.half = [9, 21].map((h) => part(f, at(2026, 0, 4, h), "dayPeriod"));
  return [code, out];
}));

// What the languages of the Qur'an's translations are called in each language (for Rust, too).
const TONGUES = "am ar az ba ber bg bm bn bs cs da de dv en es fa fi fr gu ha he hi hr hu id it ja ka kk km kn ko ku ky lt ml mr ms my ne nl no om pl ps pt ro ru rw sd si sk so sq sv sw ta te tg th tl tr tt ug uk ur uz vi yo zh".split(" ");
const tongues = Object.fromEntries(LANGUAGES.map(({ code, locale }) => {
  const f = new Intl.DisplayNames([locale || code], { type: "language" });
  return [code, Object.fromEntries(TONGUES.map((c) => [c, f.of(c)]))];
}));

const wall = WALLPAPERS.map((w) => ({ src: `pics/${w.url.split("/").pop()}`, category: w.category, title: w.title, night: w.night }));
const { effects, ...defaults } = DEFAULTS;
// Which part of the world a country is in, for the channel lists.
const AZ = [...Array(26).keys()].map((i) => String.fromCharCode(97 + i));
const regionOf = Object.fromEntries(["int", ...AZ.flatMap((a) => AZ.map((b) => a + b))].map((c) => [c, cat.countryRegion(c)]).filter(([, r]) => r !== "other"));
writeFileSync(`${OUT}/data.json`, JSON.stringify({ hijri, dates, themes: THEMES, accents: ACCENTS, defaults, apps: DEFAULT_APPS, categories: CATEGORIES, languages: LANGUAGES, ayat: AYAT.map((a) => ({ ...a, ar: onTheWord(a.ar) })), hadith: HADITH, walls: wall, official: OFFICIAL.map((c) => ({ ...c, logo: c.logo ? `pics/ch-${c.logo.split("/").pop()}` : undefined })), satCategories: sat.SAT_CATEGORIES, regions: cat.REGIONS.map(({ id, label }) => ({ id, label })), regionOf, someRegions: cat.DEFAULT_REGIONS, typeOrder: cat.TYPE_ORDER,
  layouts: lay.LAYOUTS.map((l) => ({ id: l.id, label: l.label, hint: l.hint, draw: draw.DRAW[l.id].map(([x, y, w, h, c, r]) => [x, y, w, h, /accent/.test(c) ? "accent" : /ink-rgb/.test(c) ? `ink/${Math.round(+/\/ ([\d.]+)/.exec(c)[1] * 100)}` : c, r]) })),
  uiFonts: Object.entries(fonts.UI_FONTS).map(([k, f]) => [k, f.label]), arabicFonts: Object.entries(fonts.ARABIC_FONTS).map(([k, f]) => [k, f.label]), ambient: amb.AMBIENT.map((a) => [a.id, a.label]),
  methods: Object.entries(pr.METHODS).map(([k, m]) => [k, m.label]), collections: COLLECTIONS.map((c) => [c.value, c.label]), noteTexts: notes.NOTE_TEXTS, duaVoices: dv.BUILTIN_VOICES.map((v) => [v.id, v.label]),
  tongues, reciters: rec.RECITERS, teamNames: mat.AR,
  ramadan: { iftar: rmd.IFTAR_DUA, qadr: rmd.QADR_DUA, suhoor: rmd.SUHOOR_HADITH },
  photoCountries: Object.entries(JSON.parse(readFileSync("src/data/world-wallpapers.json", "utf8"))).filter(([, l]) => l.length).map(([c]) => c), countries: loc.COUNTRIES }));
writeFileSync(`${OUT}/icons.json`, JSON.stringify(shapes));
for (const f of readdirSync("src/i18n/locales")) writeFileSync(`${OUT}/words/${f}`, JSON.stringify(JSON.parse(readFileSync(`src/i18n/locales/${f}`, "utf8"))));
mkdirSync(`${OUT}/quran`, { recursive: true });
const book = JSON.parse(readFileSync("public/quran/quran.json", "utf8"));
writeFileSync(`${OUT}/quran/quran.json`, JSON.stringify({ ...book, ayahs: book.ayahs.map(([text, ...rest]) => [onTheWord(text), ...rest]) }));
cpSync("public/quran/en.sahih.json", `${OUT}/quran/en.sahih.json`);
cpSync("src/data/world-wallpapers.json", `${OUT}/world.json`);
for (const d of ["adhan", "dua"]) cpSync(`public/${d}`, `${OUT}/${d}`, { recursive: true });
// The phone panel and the games' pages, served by the TV itself.
mkdirSync(`${OUT}/phone`, { recursive: true });
for (const f of ["index.html", "app.js", "style.css", "ar.json", "manifest.json"]) cpSync(`src-tauri/admin/${f}`, `${OUT}/phone/${f}`);
cpSync("node_modules/hls.js/dist/hls.light.min.js", `${OUT}/phone/hls.js`);
cpSync("src-tauri/icons/128x128@2x.png", `${OUT}/phone/icon.png`);
cpSync("src-tauri/play", `${OUT}/play`, { recursive: true });
cpSync("src/party/dice.css", `${OUT}/play/dice.css`);
// What the games ask, draw and tell.
const [{ PLAY }, { QUIZ, KINDS }, { WORDS }, { FACTS, SECRETS }, { LIKELY }] = await Promise.all(["games", "questions", "words", "facts", "likely-list"].map((f) => load(`party/${f}.js`)));
writeFileSync(`${OUT}/play/games.json`, JSON.stringify({ games: PLAY.map(({ Icon, ...g }) => g), quiz: QUIZ, kinds: KINDS, words: WORDS, facts: FACTS, secrets: SECRETS, likely: LIKELY }));
cpSync("src/data/satellite.json", `${OUT}/satellite.json`);
cpSync("src/assets/wallpapers-tv", `${OUT}/pics`, { recursive: true });
for (const f of readdirSync("src/assets/apps")) cpSync(`src/assets/apps/${f}`, `${OUT}/pics/app-${f}`);
for (const f of readdirSync("src/assets/channels")) cpSync(`src/assets/channels/${f}`, `${OUT}/pics/ch-${f}`);
await vite.close();
console.log(`native/: ${Object.keys(shapes).length} icons, ${wall.length} wallpapers`);
process.exit(0);
