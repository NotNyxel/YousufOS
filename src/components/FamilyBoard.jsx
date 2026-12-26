import { Cake, Check, Circle, ShoppingCart, StickyNote, Trash2, Trophy } from "lucide-react";
import Sheet from "./Sheet";
import { birthdays } from "../lib/board";
import { birthdayWords, whenWords } from "../lib/family";
import { matchName, usualChannel } from "../lib/matches";
import { useI18n } from "../lib/settings-store";

const COL = "flex min-w-0 flex-col";

// Everything on the family board. Written on the phones; here OK ticks off
// the shopping and takes notes down (it starts on Close, so nothing goes by accident).
export default function FamilyBoard({ settings, update, matches, now, onWatch, onClose }) {
  const { t, lang, locale } = useI18n();
  const { notes = [], shopping = [], birthdays: born = [] } = settings.board || {};
  const change = (key, fn) => update("board", (b = {}) => ({ ...b, [key]: fn(b[key] || []) }));
  const head = (Icon, label) => (
    <h3 className="mb-[0.6rem] flex items-center gap-[0.8rem] px-[0.8rem] text-[1.5rem] font-bold"><Icon className="h-[1.7rem] w-[1.7rem] text-accent" strokeWidth={1.8} />{t(label)}</h3>
  );
  const none = (text) => <p className="px-[0.8rem] text-[1.15rem] text-ink-dim">{t(text)}</p>;
  const row = "focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[0.8rem] py-[0.65rem] text-start";
  const next = birthdays(born, now).slice(0, 5);
  const list = matches.slice(0, 5);
  return (
    <Sheet title={t("Family board")} hint={t("Anyone can add to it from their phone: the Family tab of the phone panel")} width="112rem" onClose={onClose}>
      <div data-board className="grid grid-cols-2 gap-x-[3rem] gap-y-[2rem] pb-[0.6rem]">
        <section className={COL}>
          {head(StickyNote, "Notes")}
          {notes.length ? [...notes].reverse().slice(0, 6).map((n) => (
            <button key={n.id} data-nav aria-label={`${n.text}. ${t("Press OK to take it down")}`} onClick={() => change("notes", (l) => l.filter((x) => x.id !== n.id))} className={`group ${row}`}>
              <span className="min-w-0 flex-1"><span dir="auto" className="line-clamp-2 text-[1.35rem] font-semibold">{n.text}</span><span dir="auto" className="block text-[1rem] opacity-65">{n.by}</span></span>
              <Trash2 className="h-[1.4rem] w-[1.4rem] opacity-0 group-focus:opacity-70" />
            </button>
          )) : none("No notes")}
        </section>
        <section className={COL}>
          {head(ShoppingCart, "Shopping list")}
          {shopping.length ? <div className="grid grid-cols-2 gap-x-[0.8rem]">{shopping.slice(0, 16).map((x) => (
            <button key={x.id} data-nav aria-pressed={x.done} onClick={() => change("shopping", (l) => l.map((o) => (o.id === x.id ? { ...o, done: !o.done } : o)))} className={row}>
              {x.done ? <Check className="h-[1.5rem] w-[1.5rem] shrink-0 text-accent" strokeWidth={3} /> : <Circle className="h-[1.5rem] w-[1.5rem] shrink-0 opacity-50" />}
              <span dir="auto" className={`truncate text-[1.3rem] font-semibold ${x.done ? "line-through opacity-50" : ""}`}>{x.text}</span>
            </button>
          ))}</div> : none("Nothing to buy")}
        </section>
        <section className={COL}>
          {head(Cake, "Birthdays")}
          {next.length ? next.map((b) => (
            <div key={b.id} className="flex items-baseline justify-between gap-[1rem] px-[0.8rem] py-[0.45rem]"><span dir="auto" className="truncate text-[1.35rem] font-semibold">{b.name}</span><span className={`shrink-0 text-[1.15rem] ${b.in < 8 ? "font-bold text-accent" : "text-ink-dim"}`}>{birthdayWords(b, t, locale)}</span></div>
          )) : none("No birthdays yet")}
        </section>
        <section className={COL}>
          {head(Trophy, "Matches")}
          {list.length ? list.map((m) => {
            const own = settings.matches?.channels?.[m.league];
            const usual = usualChannel(m.league);
            const inside = (
              <>
                <span className="min-w-0 flex-1">
                  <span dir="auto" className="block truncate text-[1.35rem] font-semibold">{matchName(m, lang)}</span>
                  <span dir="auto" className="block truncate text-[1rem] opacity-65">{[t(m.league), own ? own.name : usual && t("Usually on {name}", { name: usual })].filter(Boolean).join(" · ")}</span>
                </span>
                <span className="shrink-0 text-[1.15rem] font-bold text-accent">{m.at <= now ? t("Playing now") : whenWords(m.at, now, t, locale, settings.clock24, m.noTime)}</span>
              </>
            );
            return own ? <button key={m.id} data-nav onClick={() => onWatch(own)} className={row}>{inside}</button> : <div key={m.id} className={`${row} !cursor-default`}>{inside}</div>;
          }) : none(settings.matches?.teams?.length ? "No matches soon" : "Choose your teams on the phone panel")}
        </section>
      </div>
      <button data-nav data-nav-default onClick={onClose} className="focus-row mt-[1.2rem] rounded-full bg-ink/10 px-[2rem] py-[0.8rem] text-[1.25rem] font-semibold">{t("Close")}</button>
    </Sheet>
  );
}
