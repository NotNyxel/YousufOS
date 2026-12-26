import { useMemo } from "react";
import { birthdays, recentNotes } from "./board";
import { coming, matchName, useMatches } from "./matches";
import { formatTime } from "./prayer";

/** "today at 8:00 PM", "Friday, 8:00 PM". */
export function whenWords(at, now, t, locale, clock24, noTime) {
  const d = new Date(at);
  const days = Math.round((new Date(d.getFullYear(), d.getMonth(), d.getDate()) - new Date(now.getFullYear(), now.getMonth(), now.getDate())) / 86400e3);
  const day = days === 0 ? t("Today") : days === 1 ? t("Tomorrow") : d.toLocaleDateString(locale, days < 7 ? { weekday: "long" } : { weekday: "short", day: "numeric", month: "short" });
  return noTime ? day : `${day} ${formatTime(d, clock24, locale)}`;
}
export const birthdayWords = (b, t, locale) => (b.in === 0 ? t("Today") : b.in === 1 ? t("Tomorrow") : b.date.toLocaleDateString(locale, b.in < 7 ? { weekday: "long" } : { day: "numeric", month: "long" }));

/** {matches, items}: the followed teams' matches, and what the home screen shows (the most pressing first). */
export function useFamily(settings, minute, { t, lang, locale }) {
  const all = useMatches(settings);
  return useMemo(() => {
    const now = new Date(minute * 60000);
    const board = settings.board || {};
    const matches = coming(all, settings.matches?.teams, now.getTime());
    const items = [];
    const m = matches[0];
    if (m && m.at - now < 36 * 3600e3) items.push({ id: m.id, kind: "match", title: matchName(m, lang), sub: m.at <= now ? t("Playing now") : whenWords(m.at, now, t, locale, settings.clock24, m.noTime) });
    const b = birthdays(board.birthdays, now)[0];
    if (b && b.in <= 7) items.push({ id: b.id, kind: "birthday", title: b.in === 0 ? t("Happy birthday, {name}!", { name: b.name }) : t("{name}'s birthday", { name: b.name }), sub: b.in === 0 ? "" : birthdayWords(b, t, locale) });
    const n = recentNotes(board.notes, now.getTime()).at(-1);
    if (n) items.push({ id: n.id, kind: "note", title: n.text, sub: n.by });
    const buy = (board.shopping || []).filter((x) => !x.done);
    if (buy.length) items.push({ id: "shopping", kind: "shopping", title: buy.map((x) => x.text).join(lang === "ar" ? "، " : ", "), sub: t("Shopping list: {n}", { n: buy.length }) });
    return { matches, items };
  }, [all, settings.board, settings.matches?.teams, settings.clock24, minute, t, lang, locale]);
}
