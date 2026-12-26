// What a paired phone can do on its TV and Watch tabs, and setting up the
// Discord bot. Everything a phone sends is checked here.
import { LAYOUTS } from "../layouts";
import { DRAW } from "../layouts/drawings";
import { allChannels, matchChannels, quickChannels } from "./channels";
import { inviteLink, readBot, sendDm } from "./discord";
import { canReport, discordUrl, enableReports, freezeClip, sendReport } from "./help";
import { EVERY_DAY } from "./notes";
import { did } from "../fun/stats";
import { boardActions } from "./board";
import { LEAGUES, coming, matchName, teamName, teamsOf, usualChannel } from "./matches";
import { makeT } from "../i18n";
import { android, invoke, isAndroid, listen, playExternal, playerCommand } from "./platform";
import { satelliteChannels } from "./satellite";
import { DEFAULT_TILES, MAX_TILES, tileChoices } from "./simple";
import { THEMES, themeOf } from "./themes";
import { playTuner, playerWords, tunerChannels } from "./tuner";
import { deadList } from "./tuner-events";
import { chKey, visible } from "./tv-tidy";
import { twinOf } from "./twins";
import { personOf } from "./admin-bridge";
import { kindOf } from "./documents";
import { ACCENTS } from "./settings-store";

const REACTIONS = ["😂", "❤️", "👏", "😮", "🔥", "⚽", "🤲", "😴"];
const PAGES = ["home", "livetv", "apps", "prayer", "quran", "news", "search", "settings"];
const timeOk = (v) => /^([01]\d|2[0-3]):[0-5]\d$/.test(v);
const words = (v, max = 200) => String(v || "").trim().slice(0, max);

/** What's on now on these tuner channels, or {} when the TV takes too long to say. */
export function programmes(ids) {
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

/** Opens a channel on the TV: a dish one among all the dish's, so Up and Down go on from there. */
export async function watchChannel(ch, s, t, lang) {
  const sat = s.iptv?.show === "net" ? [] : satelliteChannels(tunerChannels().channels, s.iptv, lang);
  const i = sat.findIndex((c) => c.url === ch.url);
  const big = !!s.simple?.active;
  const favs = (s.iptv?.favorites || []).map((c) => c.url);
  if (i >= 0) return playTuner(sat, i, t, { every: sat, big, label: t("Satellite"), favs, skip: s.iptv?.skipDead !== false });
  if (ch.tuner) return false;
  await playExternal([ch], 0, { big, favs, words: playerWords(t) });
  return true;
}

/** Only what's needed to find a channel again. */
const kept = (ch) => ({ name: ch.name, url: ch.url, ...(ch.ua ? { ua: ch.ua } : {}), ...(ch.ref ? { ref: ch.ref } : {}), ...(ch.tuner ? { tuner: ch.tuner, number: ch.number } : {}) });

/** The accent colour in use, so the phone can wear the same one. */
function colours(s) {
  const theme = themeOf(s.theme);
  return { accent: (s.accent === "custom" ? s.customAccent : ACCENTS[s.accent]) || theme.accent, canvas: theme.scheme === "dark" ? theme.canvas : "#14161b" };
}

/** Actions for useAdminBridge's `extra`. */
export function panelActions({ settings: s, update, apps, t, lang, toast, showNote, setSimple, go, report, where, share, media, family, onNote, ask }) {
  const dish = () => (s.iptv?.show === "net" ? [] : satelliteChannels(tunerChannels().channels, s.iptv, lang));
  const favs = s.iptv?.favorites || [];
  const favUrls = new Set(favs.map((c) => c.url));
  // Each phone has its own channels; it starts with a copy of the TV's.
  const mine = (who) => personOf(s.admin, who).favs || favs.filter((c) => !c.web);
  const changePerson = (id, change) => update("admin.devices", (l = []) => l.map((d) => (d.token.slice(0, 10) === id ? { ...d, ...change(d) } : d)));
  const find = async (id) => dish().find((c) => c.url === id) || (s.admin?.devices || []).flatMap((d) => d.favs || []).find((c) => c.url === id) || favs.find((c) => c.url === id) || (await allChannels(s)).find((c) => c.url === id);
  const help = s.help || {};
  const me = (who) => {
    const p = personOf(s.admin, who);
    return { id: p.id, name: p.name || "", color: p.color || "", basic: p.basic };
  };
  // Words for a phone are in the phone's language (args.lang), not the TV's.
  const words4 = (code) => (code === "ar" || code === "en" ? makeT(code) : t);
  const followed = s.matches?.teams || [];
  const matchSet = (patch) => update("matches", (m = {}) => ({ ...m, ...patch(m) }));
  return {
    ...boardActions({ settings: s, update, words, person: (who) => personOf(s.admin, who), onNote, did }),
    // ---------------------------------------------------- football
    "match.get": ({ lang: code }) => {
      const pt = words4(code);
      const l = code || lang;
      const next = coming(family(), followed, Date.now());
      // Every competition coming up, to say which channel shows it here.
      const names = [...new Set([...next.map((m) => m.league), ...Object.keys(s.matches?.channels || {})])].filter(Boolean);
      return {
        teams: followed.map((x) => ({ ...x, name: teamName(x.name, l) })),
        leagues: LEAGUES.map((x) => ({ id: x.id, name: pt(x.name) })),
        before: s.matches?.before ?? 15,
        phones: !!s.matches?.phones,
        ntfy: !!s.notify?.enabled,
        next: next.slice(0, 12).map((m) => ({ id: m.id, name: matchName(m, l), at: m.at, noTime: !!m.noTime, league: pt(m.league) })),
        channels: names.map((n) => ({ league: n, name: pt(n), channel: s.matches?.channels?.[n]?.name || "", usual: usualChannel(n) })),
      };
    },
    "match.teams": async ({ league, lang: code }) => ({ teams: (await teamsOf(String(league))).map((x) => ({ ...x, label: teamName(x.name, code || lang), on: followed.some((f) => f.id === x.id) })) }),
    "match.follow": ({ team, on }) => {
      const x = { id: String(team?.id || ""), name: words(team?.name, 60), logo: /^https:\/\/(a\.espncdn\.com|r2\.thesportsdb\.com)\//.test(team?.logo || "") ? String(team.logo).slice(0, 200) : "" };
      if (!/^[et]\d+$/.test(x.id) || !x.name) return { error: "Not possible" };
      if (on && followed.length >= 12) return { error: "Twelve teams is the most." };
      matchSet((m) => ({ teams: [...(m.teams || []).filter((o) => o.id !== x.id), ...(on ? [x] : [])] }));
      return { ok: true };
    },
    "match.set": ({ before, phones }) => {
      matchSet(() => ({ ...([0, 5, 15, 30, 60].includes(before) ? { before } : {}), ...(typeof phones === "boolean" ? { phones } : {}) }));
      return { ok: true };
    },
    "match.channel": async ({ league, id }) => {
      const name = words(league, 80);
      const ch = id ? await find(id) : null;
      if (!name || (id && !ch)) return { error: "Channel not found" };
      matchSet((m) => {
        const rest = Object.fromEntries(Object.entries(m.channels || {}).filter(([k]) => k !== name));
        return { channels: ch ? { ...rest, [name]: kept(ch) } : rest };
      });
      return { ok: true };
    },

    "panel.home": ({ lang: code }, who) => { const pt = words4(code); return personOf(s.admin, who).basic ? { ...colours(s), android: isAndroid(), satellite: tunerChannels().channels.length > 0, basic: true, me: me(who) } : ({
      me: me(who),
      ...colours(s),
      android: isAndroid(),
      satellite: tunerChannels().channels.length > 0,
      canSee: isAndroid() && !!android().screenshot,
      layout: s.layout || "classic",
      layouts: LAYOUTS.map((l) => ({ id: l.id, name: pt(l.label), hint: pt(l.hint), draw: DRAW[l.id] })),
      theme: s.theme,
      themes: Object.entries(THEMES).map(([id, x]) => ({ id, name: pt(x.label), canvas: x.canvas, accent: x.accent })),
      simple: {
        on: !!s.simple?.active,
        tiles: Array.from({ length: MAX_TILES }, (_, i) => (s.simple?.tiles || DEFAULT_TILES)[i] || ""),
        choices: tileChoices(apps, pt, s.iptv?.custom).map((c) => [c.value, c.label]),
      },
      notes: (s.notes?.list || []).map((n) => ({ id: n.id, text: pt(n.text), time: n.time, days: n.days || EVERY_DAY, date: n.date || "", on: n.on !== false })),
      hidden: [...(s.iptv?.hiddenChannels || []).map((h) => ({ key: h.key, name: h.name })), ...deadList(s.iptv).map((h) => ({ key: h.key, name: h.name, dead: true }))],
      lock: { on: !!s.lock?.on, pin: s.lock?.pin || "", simple: !!s.lock?.simple },
      call: { on: !!help.call, clips: help.clips !== false, name: help.name || "", webhook: !!discordUrl(help.discord), topic: s.notify?.topic || "" },
    }); },
    "panel.react": ({ emoji }, who) => {
      if (s.fun?.reactions === false) return { error: "Reactions are off. They're in Settings, Fun." };
      if (!REACTIONS.includes(emoji)) return { error: "Not possible" };
      const name = personOf(s.admin, who).name || "";
      const where = isAndroid() && android().front ? android().front() : "main";
      if (where === "other") return { error: "Reactions show over YousufOS and what it plays, not over other apps." };
      if (where !== "main" && android().react) android().react(emoji, name);
      else window.dispatchEvent(new CustomEvent("yos-react", { detail: { emoji, name } }));
      did("react", name);
      return { ok: true };
    },
    "panel.ask": ({ text, lang: code }, who) => ask(words(text, 300), { who, code, basic: personOf(s.admin, who).basic }),
    "panel.fun": ({ what }) => {
      if (!["badges", "story"].includes(what)) return { error: "No such page" };
      if (isAndroid()) android().toFront();
      window.dispatchEvent(new CustomEvent("yos-fun", { detail: what }));
      return { ok: true };
    },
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
    "panel.reportTest": () => {
      if (isAndroid()) android().toFront();
      report();
      return { ok: true };
    },
    // Someone reports from their phone: with the TV's last 30 seconds.
    "panel.report": async ({ text, clip }, who) => {
      const m = words(text, 300);
      if (!m) return { error: "Write what happened first." };
      if (!canReport(s)) return { error: "Bug reports are off. Someone with full control can turn them on: Settings, Bug reports." };
      const before = freezeClip();
      // Answered straight away: the clip takes longer than a phone waits.
      sendReport(s, { problem: m, where: where(), before, clip: clip !== false && s.help.clips !== false && before.seconds > 0, by: personOf(s.admin, who).name }, t).then((r) => !r.sent && !r.saved && toast(t("It couldn't be sent")));
      return { ok: true, seconds: before.seconds };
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
          ? l.map((n) => (n.id === id ? { ...n, text: [t(n.text), makeT("ar")(n.text), n.text].includes(m) ? n.text : m, time, days: d } : n))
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
    "panel.channels": async ({ q, from }, who) => {
      const own = mine(who);
      const ownUrls = new Set(own.map((c) => c.url));
      const want = words(q, 60);
      const sat = dish();
      const byUrl = new Map(sat.map((c) => [c.url, c]));
      let list;
      if (from === "sat") list = sat;
      else if (from === "net") list = visible(want ? await allChannels(s) : quickChannels(s), s.iptv).filter((c) => !c.tuner);
      else list = own.map((c) => byUrl.get(c.url) || c);
      const found = want ? (/^\d+$/.test(want) && list.filter((c) => c.number === want).concat(matchChannels(list, want, 40))) || matchChannels(list, want, 40) : list;
      const shown = [...new Set(found)].slice(0, 40);
      const on = await programmes(shown.filter((c) => c.tuner && !c.radio).map((c) => c.tuner.id));
      const now = Date.now();
      return {
        total: list.length,
        channels: shown.map((c) => {
          const p = c.tuner && on[c.tuner.id];
          return { id: c.url, name: c.name, number: c.tuner ? c.number : "", group: c.group || "", dish: !!c.tuner, fav: ownUrls.has(c.url), tvFav: favUrls.has(c.url), now: p?.now || "", next: p?.next || "", part: p?.end > p?.start ? Math.max(0, Math.min(100, Math.round((100 * (now - p.start)) / (p.end - p.start)))) : null };
        }),
      };
    },
    "panel.watch": async ({ id }) => {
      const ch = await find(id);
      if (!ch) return { error: "Channel not found" };
      return (await watchChannel(ch, s, t, lang)) ? { ok: true } : { error: "Channel not found" };
    },
    "panel.fav": async ({ id }, who) => {
      const ch = await find(id);
      if (!ch) return { error: "Channel not found" };
      const keep = kept(ch);
      changePerson(who, () => ({ favs: mine(who).some((c) => c.url === id) ? mine(who).filter((c) => c.url !== id) : [...mine(who), keep] }));
      return { ok: true };
    },
    "panel.tvFav": async ({ id }) => {
      const ch = await find(id);
      if (!ch) return { error: "Channel not found" };
      update("iptv.favorites", (l = []) => (l.some((c) => c.url === id) ? l.filter((c) => c.url !== id) : [...l, ch]));
      return { ok: true };
    },
    // Watching on the phone itself. The dish can't be sent on (Android keeps the
    // tuner's picture to itself), so the same channel on the internet is used.
    "panel.here": async ({ id }) => {
      let ch = await find(id);
      if (!ch) return { error: "Channel not found" };
      let swapped = false;
      if (ch.tuner) {
        const twin = twinOf(ch, visible(await allChannels(s), s.iptv));
        if (!twin) return { error: `${ch.name} only comes from the dish, and that can't be sent to a phone.` };
        ch = twin;
        swapped = true;
      }
      return { id, name: ch.name, url: ch.url, swapped, headers: { ...(ch.ua ? { "User-Agent": ch.ua } : {}), ...(ch.ref ? { Referer: ch.ref } : {}) } };
    },

    // ---------------------------------------------------- files from a phone
    "panel.share": async ({ items, kind }, who) => {
      const list = (Array.isArray(items) ? items : []).slice(0, 200).map((x) => ({ id: String(x?.id || ""), name: words(x?.name, 120) })).filter((x) => /^[0-9a-f]{32}$/.test(x.id));
      if (!list.length) return { error: "Nothing was sent." };
      const by = personOf(s.admin, who).name || "";
      did("file", by, list.length);
      if (kind === "photos") share.show({ key: list[0].id, kind, items: list, by });
      else if (kind === "video" || kind === "audio") {
        const files = [];
        for (const x of list) {
          const f = await invoke("share_info", { id: x.id });
          if (f) files.push({ url: f.url, title: x.name, start: 0, aid: null, sid: null, sub_files: [] });
        }
        if (!files.length) return { error: "Nothing was sent." };
        await share.play(list.map((x) => x.id), () => invoke("play_media", { entries: files, headers: [], audioOnly: kind === "audio" }));
      } else {
        const k = kindOf(list[0].name);
        if (!k) return { error: "The TV can't open this kind of file. Try a PDF." };
        share.show({ key: list[0].id, kind: k, items: list.slice(0, 1), by });
      }
      return { ok: true };
    },
    "panel.shareDo": ({ act, i }) => (share.act(String(act), +i || 0) ? { ok: true } : { error: "Nothing from a phone is showing." }),
    "panel.media": async ({ act, to }) => {
      if (!media()) return { error: "Nothing is playing." };
      if (act === "seek") await playerCommand("seek", String(Math.max(0, +to || 0)), "absolute");
      else if (act === "pause") await playerCommand("cycle", "pause");
      else if (act === "stop") await playerCommand("quit");
      return { ok: true };
    },

    // ---------------------------------------------------- people
    "people.list": (_, who) => ({ me: me(who), people: (s.admin?.devices || []).map((d) => ({ id: d.token.slice(0, 10), name: d.name, color: d.color || "", basic: d.role === "basic", added: d.added })) }),
    "people.me": ({ name, color }, who) => {
      const n = words(name, 40);
      if (name !== undefined && !n) return { error: "Write a name first." };
      if (color !== undefined && !/^#[0-9a-f]{6}$/i.test(color)) return { error: "Not a colour" };
      changePerson(who, () => ({ ...(n ? { name: n } : {}), ...(color ? { color } : {}) }));
      return { ok: true };
    },
    "people.role": ({ id, basic }, who) => {
      const all = s.admin?.devices || [];
      if (basic && !all.some((d) => d.role !== "basic" && d.token.slice(0, 10) !== id)) return { error: "One phone has to keep full control." };
      if (basic && id === who) return { error: "Ask someone else with full control to change yours." };
      changePerson(id, () => ({ role: basic ? "basic" : "full" }));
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
      enableReports(update, true);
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
