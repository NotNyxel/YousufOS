// "Ask the TV": does what ask.js understood, and says what happened in the
// language it was asked in. Used by the Search page and by phones (panel.ask).
import { i18nFor } from "../i18n";
import { loadQuran } from "../quran/data";
import { settingsSchema } from "./admin-bridge";
import { isArabic, plain, understand } from "./ask";
import { birthdays } from "./board";
import { allChannels, quickChannels, score } from "./channels";
import { birthdayWords, whenWords } from "./family";
import { formatHijri, toHijri, upcomingEvents } from "./hijri";
import { matchName, teamName } from "./matches";
import { android, changeVolume, isAndroid } from "./platform";
import { formatCountdown, formatTime } from "./prayer";
import { programmes, watchChannel } from "./panel-actions";
import { satelliteChannels } from "./satellite";
import { tunerChannels } from "./tuner";
import { looseKey } from "./twins";
import { visible } from "./tv-tidy";
import { LABELS, fromCache, readCache } from "./weather";

// How people here write the apps' names.
const ALSO = { youtube: ["يوتيوب", "اليوتيوب", "يوتوب"], netflix: ["نتفلكس", "نتفليكس", "نيتفلكس", "نيتفليكس"], shahid: ["شاهد"], disneyplus: ["ديزني", "ديزني بلس", "disney", "disney plus"], primevideo: ["برايم", "برايم فيديو", "amazon prime", "prime", "امازون برايم"], osnplus: ["osn", "او اس ان"], starzplay: ["ستارزبلاي", "ستارز بلاي", "starz play", "starz"], tod: ["تود"], spotify: ["سبوتيفاي"], anghami: ["انغامي"], youtubekids: ["يوتيوب كيدز", "يوتيوب اطفال", "يوتيوب للاطفال"], youtubemusic: ["يوتيوب ميوزك"], browser: ["المتصفح", "internet", "الانترنت", "the browser"], jellyfin: ["جيلي فن", "جيليفن", "my films", "افلامي"], appletv: ["ابل تي في", "apple tv"], twitch: ["تويتش"], aj360: ["الجزيره 360"], quran: ["quran com"] };
// Changing these takes more than a sentence.
const NOT_BY_ASKING = /^(help|updates|admin|notify|kids|lock)\b/;
/** Questions are answered as they're typed; anything that changes something waits for OK. */
export const QUESTIONS = new Set(["prayer", "event", "weather", "time", "date", "birthday", "match", "list", "help"]);

let surahs = null;
const wantsQuran = (text) => /sura|soor|سور|سوره|read|recite|اقر|اتل|kursi|كرسي/i.test(plain(text));

/**
 * c: {settings, update, apps, tvLang, schedule, matches, acts: panelActions(...),
 * onLaunch, go, openQuran, setSleepTimer, setSimple, report, showBoard, locked}
 */
export function createAsk(c) {
  const s = c.settings;
  const voice = (text, code) => i18nFor(isArabic(text) ? "ar" : code === "ar" || code === "en" ? code : c.tvLang);

  async function read(text) {
    if (!surahs && wantsQuran(text)) surahs = await loadQuran().then((q) => q.surahs, () => null);
    const [en, ar] = [i18nFor("en").t, i18nFor("ar").t];
    const toggles = [en, ar].flatMap((t) => settingsSchema(s, t).flatMap((g) => g.items.filter((i) => i.type === "toggle" && !NOT_BY_ASKING.test(i.key)).map((i) => ({ key: i.key, label: i.label }))));
    return understand(text, {
      now: new Date(),
      prayers: c.schedule.today,
      surahs: surahs || [],
      teams: (s.matches?.teams || []).map((x) => ({ name: x.name, ar: teamName(x.name, "ar") })),
      people: (s.board?.birthdays || []).map((b) => b.name),
      toggles,
    });
  }

  const at = (w, { t, locale }) => {
    const [h, m] = w.time.split(":").map(Number);
    if (w.days) {
      const hour = formatTime(new Date(2026, 0, 1, h, m), s.clock24, locale);
      const names = w.days.length === 7 ? t("Every day") : w.days.map((d) => new Date(2026, 0, 4 + d).toLocaleDateString(locale, { weekday: "long" })).join(", ");
      return `${names} ${hour}`;
    }
    const [y, mo, d] = w.date.split("-").map(Number);
    return whenWords(new Date(y, mo - 1, d, h, m).getTime(), new Date(), t, locale, s.clock24);
  };
  const noteText = (x, t) => (x.text ? (x.who ? `${x.who}: ${x.text}` : x.text) : x.wake ? t("Good morning! Time to get up.") : x.who ? t("{name}, it's time!", { name: x.who }) : t("It's time!"));

  /** What OK will do, for the button: "Remind: …". Null when it's not something to do. */
  function describe(x, l) {
    const { t, lang } = l;
    if (x.kind === "reminder") return x.time ? { title: t("Set a reminder"), text: `${noteText(x, t)} · ${at(x, l)}` } : { title: t("When should the TV remind you?"), text: t("Add a time: “at 8”, “in 20 minutes”, “tomorrow”, “after Maghrib”"), wait: true };
    if (x.kind === "shopping") return { title: t("Add to the shopping list"), text: x.items.join(lang === "ar" ? "، " : ", ") };
    if (x.kind === "note") return { title: t("Write on the family board"), text: x.text };
    if (x.kind === "sleep") return { title: x.minutes === "off" ? t("Cancel the sleep timer") : t("Turn off the TV"), text: typeof x.minutes === "number" ? t("in {n} minutes", { n: x.minutes }) : x.minutes === "end" ? t("at the end of what's playing") : "" };
    if (x.kind === "setting") return { title: x.on ? t("Turn on") : t("Turn off"), text: x.label };
    if (x.kind === "quran") {
      const q = surahs?.[x.surah - 1];
      return { title: t("Open the Qur'an"), text: q ? `${lang === "ar" ? q.ar : q.en}${x.ayah > 1 ? ` ${x.ayah}` : ""}` : "" };
    }
    if (x.kind === "onNow") return { title: t("What's on now"), text: x.q };
    if (x.kind === "simple") return { title: t("Simple mode"), text: x.on ? t("Turn on") : t("Turn off") };
    if (x.kind === "volume") return { title: t("Volume"), text: { up: t("Louder"), down: t("Quieter"), mute: t("Mute"), unmute: t("Sound on") }[x.to] };
    if (x.kind === "bug") return { title: t("Report a bug"), text: "" };
    return null;
  }

  function answer(x, l) {
    const { t, lang, locale } = l;
    const now = new Date();
    const time = (d) => formatTime(d, s.clock24, locale);
    const { schedule } = c;
    if (x.kind === "prayer") {
      const p = schedule.list.find((y) => y.key === (x.key === "next" ? schedule.next.key : x.key));
      const nextDay = x.tomorrow || (x.key === "next" ? !!schedule.next.tomorrow : schedule.today[p.key] <= now);
      const d = nextDay ? schedule.tomorrow[p.key] : schedule.today[p.key];
      return `${t(p.en)}: ${nextDay ? `${t("Tomorrow")} ` : ""}${time(d)} · ${t("in {time}", { time: formatCountdown(d - now, t) })}`;
    }
    if (x.kind === "event") {
      const e = upcomingEvents(now, s.prayer.hijriOffset).find((y) => (x.event === "eid" ? ["fitr", "adha"].includes(y.key) : y.key === x.event));
      if (!e) return t("I don't know that one.");
      const name = lang === "ar" ? e.ar : t(e.en);
      return e.days === 0 ? `${name}: ${t("Today")}` : `${name}: ${t("in {n} days", { n: e.days })}${lang === "ar" ? "،" : ","} ${e.date.toLocaleDateString(locale, { weekday: "long", day: "numeric", month: "long" })} (${t("by calculation; the moon decides")})`;
    }
    if (x.kind === "weather") {
      const d = new Date(now);
      if (x.tomorrow) {
        d.setDate(d.getDate() + 1);
        d.setHours(14, 0, 0, 0);
      }
      const w = fromCache(readCache(s.location.lat, s.location.lng), d);
      if (!w) return t("There's no forecast yet. The TV gets it when it's online.");
      return `${x.tomorrow ? `${t("Tomorrow")}: ` : `${w.temp}°, `}${t(LABELS[w.code] || "Cloudy")}. ${t("High {hi}°, low {lo}°", { hi: w.hi, lo: w.lo })}`;
    }
    if (x.kind === "time") return time(now);
    if (x.kind === "date") return `${now.toLocaleDateString(locale, { weekday: "long", day: "numeric", month: "long", year: "numeric" })} · ${formatHijri(toHijri(now, s.prayer.hijriOffset), lang)}`;
    if (x.kind === "birthday") {
      const all = birthdays(s.board?.birthdays, now);
      const b = x.name ? all.find((y) => y.name === x.name) : all[0];
      if (!b) return t("No birthdays yet. Add them on a phone: Family.");
      return `${b.name}: ${birthdayWords(b, t, locale)}${b.in > 1 ? ` · ${t("in {n} days", { n: b.in })}` : ""}`;
    }
    if (x.kind === "match") {
      if (!(s.matches?.teams || []).length) return t("No team is followed yet. Choose some on a phone: Family.");
      const m = c.matches.find((y) => !x.team || [y.home.name, y.away.name].includes(x.team));
      return m ? `${matchName(m, lang)}: ${m.at <= now ? t("Playing now") : whenWords(m.at, now, t, locale, s.clock24, m.noTime)}` : t("No match is planned yet.");
    }
    if (x.kind === "list") {
      const buy = (s.board?.shopping || []).filter((y) => !y.done).map((y) => y.text);
      return buy.length ? `${t("Shopping list: {n}", { n: buy.length })}\n${buy.join(lang === "ar" ? "، " : ", ")}` : t("The shopping list is empty.");
    }
    return t("Ask for a channel, an app, a surah, a prayer time, the weather or a match. Or say “remind me at 8 to…”, “add milk to the list”, “turn off the TV in 30 minutes”.");
  }

  /** Channels by name: the dish and favourites at once, the big free lists only when those have nothing. */
  async function channelsFor(q, wide) {
    const sat = s.iptv?.show === "net" ? [] : satelliteChannels(tunerChannels().channels, s.iptv, c.tvLang);
    const words = plain(q).split(" ").length;
    const good = (list) => list.map((ch) => ({ ch, s: score(ch, q) })).filter((y) => y.s >= Math.max(10, 9 * words)).sort((a, b) => b.s - a.s);
    let hits = good([...sat, ...quickChannels(s)]);
    if (!hits.length && wide) hits = good(visible(await Promise.race([allChannels(s), new Promise((r) => setTimeout(() => r([]), 7000))]).catch(() => []), s.iptv));
    const seen = new Set();
    return hits.filter(({ ch }) => {
      const k = looseKey(ch.name);
      return !seen.has(k) && seen.add(k);
    });
  }
  const appFor = (q) => {
    const names = (a) => [a.name, i18nFor("ar").t(a.name), ...(ALSO[a.id] || [])].map(plain);
    const list = c.apps.filter((a) => !a.hidden);
    return { exact: list.find((a) => names(a).includes(q)), close: q.length >= 3 && list.find((a) => names(a).some((n) => n.startsWith(q))) };
  };
  const watch = async (ch, { t }) => ((await watchChannel(ch, s, c.tvT, c.tvLang)) ? { say: t("Opening {name}", { name: ch.name }), done: true } : { say: t("Channel not found") });
  const youtube = (q, { t }) => {
    const app = c.apps.find((a) => a.id === "youtube");
    if (!app) return { say: t("YouTube isn't here.") };
    c.onLaunch({ ...app, url: `https://www.youtube.com/tv#/search?q=${encodeURIComponent(q)}` });
    return { say: t("Searching YouTube for “{q}”", { q }), done: true };
  };

  async function run(text, { who = "", code, basic = false } = {}) {
    if (text.startsWith("@undo:")) {
      if (basic) return { say: "" };
      const id = text.slice(6);
      const l = voice("", code);
      c.update("notes.list", (list = []) => list.filter((n) => n.id !== id));
      return { say: l.t("Removed."), done: true };
    }
    const x = await read(text);
    const l = voice(text.startsWith("@") ? "" : text, code);
    const { t } = l;
    if (x.kind === "empty") return { say: "" };
    if (QUESTIONS.has(x.kind)) return { say: answer(x, l), done: true };
    const act = async (name, args) => {
      const r = await c.acts()[name](args, who);
      return r?.error ? { say: t(r.error) } : null;
    };
    const no = { say: t("This phone can't do that. A phone with full control can allow it: More, People.") };
    switch (x.kind) {
      case "reminder": {
        if (basic) return no;
        if (!x.time) return { say: `${t("When should the TV remind you?")} ${t("Add a time: “at 8”, “in 20 minutes”, “tomorrow”, “after Maghrib”")}` };
        const id = Date.now().toString(36);
        const note = { id, text: noteText(x, t).slice(0, 200), time: x.time, ...(x.days ? { days: x.days } : { date: x.date }), sound: true, on: true };
        c.update("notes.list", (list = []) => [...list, note]);
        return { say: `✓ ${note.text}\n${at(x, l)}`, done: true, choices: [{ label: t("Undo"), text: `@undo:${id}` }] };
      }
      case "shopping":
        return (await act("board.item", { text: x.items.join("\n") })) || { say: `✓ ${t("On the shopping list")}: ${x.items.join(l.lang === "ar" ? "، " : ", ")}`, done: true };
      case "note":
        return (await act("board.note", { text: x.text })) || { say: `✓ ${t("On the family board")}: ${x.text}`, done: true };
      case "sleep":
        if (x.minutes === null) return { say: t("When should it turn off?"), choices: [15, 30, 60, 120].map((n) => ({ label: t("in {n} minutes", { n }), text: `sleep timer ${n} minutes` })) };
        c.setSleepTimer(x.minutes);
        return { say: `✓ ${x.minutes === "off" ? t("Sleep timer off") : x.minutes === "end" ? t("Sleep timer: at the end of what's playing") : t("Sleep timer: {n} min", { n: x.minutes })}`, done: true };
      case "setting": {
        if (basic) return no;
        if (c.locked && !who) return { say: t("The settings are locked on this TV.") };
        c.update(x.key, x.on);
        return { say: `✓ ${x.label}: ${x.on ? t("On") : t("Off")}`, done: true };
      }
      case "simple":
        if (basic) return no;
        if (c.locked && !who) return { say: t("The settings are locked on this TV.") };
        c.setSimple(x.on);
        return { say: `✓ ${t("Simple mode")}: ${x.on ? t("On") : t("Off")}`, done: true };
      case "volume": {
        if ((x.to === "mute" || x.to === "unmute") && isAndroid()) android().mute(x.to === "mute");
        else for (let i = 0; i < 2; i++) await changeVolume(x.to === "down" || x.to === "mute" ? -1 : 1).catch(() => {});
        return { say: "✓", done: true };
      }
      case "quran":
        await c.openQuran(x.surah, x.ayah);
        return { say: `✓ ${describe(x, l).text}`, done: true };
      case "page":
        if (isAndroid() && who) android().toFront();
        c.go(x.page);
        return { say: "✓", done: true };
      case "board":
        if (isAndroid() && who) android().toFront();
        c.showBoard();
        return { say: "✓", done: true };
      case "fun":
        return (await act("panel.fun", { what: x.what })) || { say: "✓", done: true };
      case "bug":
        if (who) return { say: t("Tell what's wrong under More, Report a bug. The last 30 seconds go with it.") };
        c.report();
        return { say: "", done: true };
      case "youtube":
        return youtube(x.q, l);
      case "channel": {
        const ch = [...satelliteChannels(tunerChannels().channels, s.iptv, c.tvLang), ...quickChannels(s)].find((y) => y.url === x.id) || (await allChannels(s)).find((y) => y.url === x.id);
        return ch ? watch(ch, l) : { say: t("Channel not found") };
      }
      case "number": {
        const ch = satelliteChannels(tunerChannels().channels, s.iptv, c.tvLang).find((y) => y.number === x.n);
        return ch ? watch(ch, l) : { say: t("There's no channel {n}.", { n: x.n }) };
      }
      case "onNow": {
        const ch = (await channelsFor(x.q, false))[0]?.ch;
        if (!ch) return { say: t("Channel not found") };
        const p = ch.tuner ? (await programmes([ch.tuner.id]))[ch.tuner.id] : null;
        const open = [{ label: t("Watch {name}", { name: ch.name }), text: `@ch:${ch.url}` }];
        return p?.now ? { say: `${ch.name}: ${p.now}${p.next ? `\n${t("Next")}: ${p.next}` : ""}`, done: true, choices: open } : { say: t("{name} doesn't say what's on.", { name: ch.name }), choices: open };
      }
      default: {
        // A name: an app, or a channel.
        const app = appFor(x.q);
        if (app.exact) {
          c.onLaunch(app.exact);
          return { say: t("Opening {name}", { name: app.exact.name }), done: true };
        }
        const hits = await channelsFor(x.q, x.verb);
        const top = hits[0]?.s || 0;
        if (app.close && top < 90) {
          c.onLaunch(app.close);
          return { say: t("Opening {name}", { name: app.close.name }), done: true };
        }
        // Not asked to open anything, and nothing by that name: don't guess.
        if (hits.length && (x.verb || top >= 80)) {
          if (top === 100 || hits.length === 1 || (x.verb && hits[0].s >= 90 && (hits[1]?.s || 0) < 90)) return watch(hits[0].ch, l);
          return { say: t("Which one?"), choices: hits.slice(0, 6).map(({ ch }) => ({ label: `${ch.tuner && ch.number ? `${ch.number} · ` : ""}${ch.name}`, text: `@ch:${ch.url}` })) };
        }
        return { say: t("I didn't find “{q}”.", { q: x.name }), choices: c.apps.some((a) => a.id === "youtube") ? [{ label: t("Search YouTube for “{q}”", { q: x.name }), text: `@yt:${x.name}` }] : [] };
      }
    }
  }

  return {
    run,
    /** While typing: the answer to a question, or what OK would do. Null: leave it to the search. */
    async look(text) {
      const x = await read(text);
      const l = voice(text, "");
      if (QUESTIONS.has(x.kind)) return { say: answer(x, l) };
      const d = describe(x, l);
      return d && { do: d };
    },
  };
}
