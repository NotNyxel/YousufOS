// What a paired phone can do on its TV and Watch tabs, and setting up the
// Discord bot. Everything a phone sends is checked here.
import { LAYOUTS } from "../layouts";
import { DRAW } from "../layouts/drawings";
import { allChannels, matchChannels, quickChannels } from "./channels";
import { inviteLink, readBot, sendDm } from "./discord";
import { discordUrl, enableCall } from "./help";
import { EVERY_DAY } from "./notes";
import { android, isAndroid, listen, playExternal } from "./platform";
import { satelliteChannels } from "./satellite";
import { DEFAULT_TILES, MAX_TILES, tileChoices } from "./simple";
import { THEMES, themeOf } from "./themes";
import { playTuner, playerWords, tunerChannels } from "./tuner";
import { deadList } from "./tuner-events";
import { chKey, visible } from "./tv-tidy";
import { ACCENTS } from "./settings-store";

const PAGES = ["home", "livetv", "apps", "prayer", "quran", "news", "search", "settings"];
const timeOk = (v) => /^([01]\d|2[0-3]):[0-5]\d$/.test(v);
const words = (v, max = 200) => String(v || "").trim().slice(0, max);

/** What's on now on these tuner channels, or {} when the TV takes too long to say. */
function programmes(ids) {
  if (!ids.length || !isAndroid() || !android().tvPrograms) return Promise.resolve({});
  return new Promise((done) => {
    const off = listen("tv-programs", (p) => finish(p));
    const timer = setTimeout(() => finish({}), 1500);
    const finish = (p) => {
      clearTimeout(timer);
      off.then((f) => f());
      done(p || {});
    };
    android().tvPrograms(`[${ids}]`);
  });
}

/** What's in front on Android, for the phone's "On the TV" line. Null: YousufOS itself. */
export function inFront(settings, lastApp, t) {
  const where = isAndroid() && android().front ? android().front() : "";
  if (where === "tuner") return { title: settings.iptv?.lastWatched?.name || t("Live TV"), detail: t("Satellite"), front: where };
  if (where === "player") return { title: t("Live TV or a video"), detail: t("Playing"), front: where };
  if (where === "other") return { title: lastApp?.name || t("Another app"), front: where, pressable: !!android().pressesElsewhere() };
  return null;
}

/** The accent colour in use, so the phone can wear the same one. */
function colours(s) {
  const theme = themeOf(s.theme);
  return { accent: (s.accent === "custom" ? s.customAccent : ACCENTS[s.accent]) || theme.accent, canvas: theme.scheme === "dark" ? theme.canvas : "#14161b" };
}

/** Actions for useAdminBridge's `extra`. */
export function panelActions({ settings: s, update, apps, t, lang, toast, showNote, setSimple, go, call }) {
  const dish = () => (s.iptv?.show === "net" ? [] : satelliteChannels(tunerChannels().channels, s.iptv, lang));
  const favs = s.iptv?.favorites || [];
  const favUrls = new Set(favs.map((c) => c.url));
  const find = async (id) => dish().find((c) => c.url === id) || favs.find((c) => c.url === id) || (await allChannels(s)).find((c) => c.url === id);
  const help = s.help || {};
  return {
    "panel.home": () => ({
      ...colours(s),
      android: isAndroid(),
      satellite: tunerChannels().channels.length > 0,
      canSee: isAndroid() && !!android().screenshot,
      layout: s.layout || "classic",
      layouts: LAYOUTS.map((l) => ({ id: l.id, name: t(l.label), hint: t(l.hint), draw: DRAW[l.id] })),
      theme: s.theme,
      themes: Object.entries(THEMES).map(([id, x]) => ({ id, name: t(x.label), canvas: x.canvas, accent: x.accent })),
      simple: {
        on: !!s.simple?.active,
        tiles: Array.from({ length: MAX_TILES }, (_, i) => (s.simple?.tiles || DEFAULT_TILES)[i] || ""),
        choices: tileChoices(apps, t, s.iptv?.custom).map((c) => [c.value, c.label]),
      },
      notes: (s.notes?.list || []).map((n) => ({ id: n.id, text: t(n.text), time: n.time, days: n.days || EVERY_DAY, on: n.on !== false })),
      hidden: [...(s.iptv?.hiddenChannels || []).map((h) => ({ key: h.key, name: h.name })), ...deadList(s.iptv).map((h) => ({ key: h.key, name: h.name, dead: true }))],
      lock: { on: !!s.lock?.on, pin: s.lock?.pin || "", simple: !!s.lock?.simple },
      call: { on: !!help.call, name: help.name || "", webhook: !!discordUrl(help.discord), topic: s.notify?.topic || "" },
    }),
    "panel.go": ({ page }) => {
      if (!PAGES.includes(page)) return { error: "No such page" };
      if (isAndroid()) android().toFront();
      go(page);
      return { ok: true };
    },
    "panel.screen": () => {
      if (!isAndroid() || !android().screenshot) return { error: "Only on the Android TV version." };
      const r = JSON.parse(android().screenshot());
      if (r.image) toast(t("Your phone is looking at the TV's screen"));
      return r;
    },
    "panel.message": ({ text }) => {
      const m = words(text);
      if (!m) return { error: "Write a message first." };
      showNote({ text: m, sound: true });
      return { ok: true };
    },
    "panel.callTest": () => {
      if (isAndroid()) android().toFront();
      call();
      return { ok: true };
    },

    // ---------------------------------------------------- Simple mode
    "panel.simple": ({ on }) => {
      setSimple(!!on);
      return { ok: true };
    },
    "panel.tile": ({ i, value }) => {
      if (!(Number.isInteger(i) && i >= 0 && i < MAX_TILES) || !tileChoices(apps, t, s.iptv?.custom).some((c) => c.value === value)) return { error: "Not possible" };
      update("simple.tiles", (l = DEFAULT_TILES) => Array.from({ length: MAX_TILES }, (_, k) => (k === i ? value : l[k] || "")));
      return { ok: true };
    },

    // ---------------------------------------------------- reminders
    "panel.noteSave": ({ id, text, time, days }) => {
      const m = words(text);
      if (!m || !timeOk(time)) return { error: "A reminder needs a message and a time." };
      const d = Array.isArray(days) ? EVERY_DAY.filter((x) => days.includes(x)) : EVERY_DAY;
      if (!d.length) return { error: "Choose at least one day." };
      update("notes.list", (l = []) =>
        // Unchanged words keep their translation on the TV.
        l.some((n) => n.id === id)
          ? l.map((n) => (n.id === id ? { ...n, text: m === t(n.text) ? n.text : m, time, days: d } : n))
          : [...l, { id: Date.now().toString(36), text: m, time, days: d, sound: true, on: true }],
      );
      return { ok: true };
    },
    "panel.noteOn": ({ id, on }) => {
      update("notes.list", (l = []) => l.map((n) => (n.id === id ? { ...n, on: !!on } : n)));
      return { ok: true };
    },
    "panel.noteDelete": ({ id }) => {
      update("notes.list", (l = []) => l.filter((n) => n.id !== id));
      return { ok: true };
    },

    // ---------------------------------------------------- the settings lock
    "panel.lock": ({ on, pin, simple }) => {
      const next = { ...(s.lock || {}) };
      if (pin !== undefined) {
        if (!/^\d{4}$/.test(pin)) return { error: "The PIN is 4 numbers." };
        next.pin = pin;
      }
      if (on !== undefined) next.on = !!on;
      if (simple !== undefined) next.simple = !!simple;
      if (next.on && !next.pin) return { error: "Choose a PIN first." };
      update("lock", () => next);
      return { ok: true };
    },

    // ---------------------------------------------------- channels
    "panel.channels": async ({ q, from }) => {
      const want = words(q, 60);
      const sat = dish();
      const byUrl = new Map(sat.map((c) => [c.url, c]));
      let list;
      if (from === "sat") list = sat;
      else if (from === "net") list = visible(want ? await allChannels(s) : quickChannels(s), s.iptv).filter((c) => !c.tuner);
      else list = favs.filter((c) => !c.web).map((c) => byUrl.get(c.url) || c);
      const found = want ? (/^\d+$/.test(want) && list.filter((c) => c.number === want).concat(matchChannels(list, want, 40))) || matchChannels(list, want, 40) : list;
      const shown = [...new Set(found)].slice(0, 40);
      const on = await programmes(shown.filter((c) => c.tuner && !c.radio).map((c) => c.tuner.id));
      const now = Date.now();
      return {
        total: list.length,
        channels: shown.map((c) => {
          const p = c.tuner && on[c.tuner.id];
          return { id: c.url, name: c.name, number: c.tuner ? c.number : "", group: c.group || "", dish: !!c.tuner, fav: favUrls.has(c.url), now: p?.now || "", next: p?.next || "", part: p?.end > p?.start ? Math.max(0, Math.min(100, Math.round((100 * (now - p.start)) / (p.end - p.start)))) : null };
        }),
      };
    },
    "panel.watch": async ({ id }) => {
      const sat = dish();
      const i = sat.findIndex((c) => c.url === id);
      const big = !!s.simple?.active;
      if (i >= 0) {
        playTuner(sat, i, t, { every: sat, big, label: t("Satellite"), favs: [...favUrls], skip: s.iptv?.skipDead !== false });
        return { ok: true };
      }
      const ch = await find(id);
      if (!ch || ch.tuner) return { error: "Channel not found" };
      await playExternal([ch], 0, { big, favs: [...favUrls], words: playerWords(t) });
      return { ok: true };
    },
    "panel.fav": async ({ id }) => {
      const ch = await find(id);
      if (!ch) return { error: "Channel not found" };
      update("iptv.favorites", (l = []) => (l.some((c) => c.url === id) ? l.filter((c) => c.url !== id) : [...l, ch]));
      return { ok: true };
    },
    "panel.hide": async ({ id }) => {
      const ch = await find(id);
      if (!ch) return { error: "Channel not found" };
      update("iptv.hiddenChannels", (l = []) => [...l.filter((h) => h.key !== chKey(ch)), { key: chKey(ch), name: ch.name }]);
      return { ok: true };
    },
    "panel.unhide": ({ key }) => {
      update("iptv.hiddenChannels", (l = []) => l.filter((h) => h.key !== key));
      update("iptv.dead", (d = {}) => Object.fromEntries(Object.entries(d).filter(([k]) => k !== key)));
      return { ok: true };
    },

    // ---------------------------------------------------- Discord messages
    "discord.get": () => (help.bot?.token ? { on: true, name: help.bot.name, to: help.bot.userName, invite: inviteLink(help.bot), works: !!help.bot.works } : { on: false }),
    "discord.set": async ({ token }) => {
      const r = await readBot(token);
      if (r.error) return r;
      enableCall(update, true);
      update("help.bot", () => r.bot);
      return { ok: true, name: r.bot.name, to: r.bot.userName, invite: inviteLink(r.bot) };
    },
    "discord.test": async () => {
      if (!help.bot?.token) return { error: "Add the bot first." };
      const r = await sendDm(help.bot, { content: `✅ ${t("Your TV can message you here now.")}` });
      update("help.bot", (b) => b && { ...b, works: !!r.ok });
      return r.ok ? { ok: true } : r;
    },
    "discord.off": () => {
      update("help.bot", () => null);
      return { ok: true };
    },
  };
}
