import { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { useI18n } from "../lib/settings-store";
import { formatTime } from "../lib/prayer";
import { BADGES } from "./badges";
import Confetti from "./Confetti";
import { topOf, useStats } from "./stats";

const WASH = ["linear-gradient(135deg,#1c2f6b,#7a2f7d)", "linear-gradient(135deg,#0f5a4d,#123a63)", "linear-gradient(135deg,#a23a2b,#d98a2b)", "linear-gradient(135deg,#2b1b52,#0c1330)", "linear-gradient(135deg,#145c86,#3aa08d)", "linear-gradient(135deg,#8a2f5b,#c96b3b)", "linear-gradient(135deg,#6b5317,#c79a35)"];
const EACH = 7000;

/** The year so far as a short story, one big fact at a time. */
export default function YearStory({ clock24, onClose }) {
  const { t, locale } = useI18n();
  const s = useStats();
  const slides = useMemo(() => {
    const hours = (m) => (m >= 90 ? t("{n} hours", { n: Math.round(m / 60).toLocaleString(locale) }) : t("{n} minutes", { n: m }));
    const watched = Object.values(s.channels).reduce((a, b) => a + b, 0) + Object.values(s.apps).reduce((a, b) => a + b, 0);
    const out = [{ small: t("Your family's year on YousufOS"), big: String(s.year), under: t("since {date}", { date: new Date(`${s.since || s.last || `${s.year}-01-01`}T12:00`).toLocaleDateString(locale, { day: "numeric", month: "long" }) }) }];
    if (watched) out.push({ small: t("You watched"), big: hours(watched), under: t("over {n} days", { n: s.days }) });
    const ch = topOf(s.channels).slice(0, 5);
    if (ch.length) out.push({ small: t("The channel of the year"), big: ch[0][0], under: hours(ch[0][1]), list: ch.slice(1).map(([n]) => n) });
    const ap = topOf(s.apps);
    if (ap.length) out.push({ small: t("The favourite app"), big: ap[0][0], under: hours(ap[0][1]) });
    if (s.late) out.push({ small: t("The latest night"), big: formatTime(new Date(2026, 0, 1, Math.floor(s.late.m / 60), s.late.m % 60), clock24, locale), under: new Date(`${s.late.day}T12:00`).toLocaleDateString(locale, { weekday: "long", day: "numeric", month: "long" }) });
    if (s.longest?.m >= 60) out.push({ small: t("The longest sitting"), big: hours(s.longest.m), under: s.longest.name });
    const best = (kind) => topOf(Object.fromEntries(Object.entries(s.people).map(([n, v]) => [n, v[kind] || 0]))).find(([, v]) => v > 0);
    for (const [kind, small, unit] of [["item", "The shopping list champion", "{n} things added"], ["react", "The loudest fan", "{n} reactions sent"], ["win", "The player of the year", "{n} games won"]]) {
      const b = best(kind);
      if (b) out.push({ small: t(small), big: b[0], under: t(unit, { n: b[1] }) });
    }
    const got = BADGES.filter((b) => s.got[b.id]);
    if (got.length) out.push({ small: t("Badges earned"), big: `${got.length} / ${BADGES.length}`, under: got.map((b) => b.icon).join(" ") });
    out.push({ small: t("Thank you for watching together"), big: "❤️", under: "YousufOS", party: true });
    return out;
  }, [s, t, locale, clock24]);
  const [i, setI] = useState(0);
  const at = Math.min(i, slides.length - 1);
  const act = useRef({});
  useLayoutEffect(() => {
    act.current = { next: () => (at + 1 < slides.length ? setI(at + 1) : onClose()), prev: () => setI(Math.max(0, at - 1)), onClose };
  });
  useEffect(() => {
    const id = setTimeout(() => act.current.next(), EACH);
    return () => clearTimeout(id);
  }, [at]);
  useEffect(() => {
    const key = (e) => {
      e.preventDefault();
      e.stopImmediatePropagation();
      const rtl = document.documentElement.dir === "rtl";
      if (["Escape", "Backspace", "GoBack", "BrowserBack"].includes(e.key)) act.current.onClose();
      else if (e.key === (rtl ? "ArrowRight" : "ArrowLeft") || e.key === "ArrowUp") act.current.prev();
      else act.current.next();
    };
    window.addEventListener("keydown", key, true);
    return () => window.removeEventListener("keydown", key, true);
  }, []);
  const x = slides[at];
  return createPortal(
    <div data-nav-scope data-story className="fixed inset-0 z-[89] flex flex-col items-center justify-center px-[10rem] text-center text-white" style={{ background: WASH[at % WASH.length] }}>
      <div className="absolute inset-x-[4rem] top-[2.4rem] flex gap-[0.6rem]">{slides.map((_, n) => <span key={n} className="h-[0.4rem] flex-1 overflow-hidden rounded-full bg-white/25"><span className="block h-full bg-white" style={{ width: n <= at ? "100%" : 0 }} /></span>)}</div>
      {x.party && <Confetti />}
      <div key={at} className="fade-up flex flex-col items-center">
        <div className="text-[2.8rem] font-semibold opacity-85">{x.small}</div>
        <div dir="auto" className="mt-[1.4rem] max-w-[100rem] text-[9rem] font-extrabold leading-[1.08] tracking-tight" style={{ overflowWrap: "anywhere" }}>{x.big}</div>
        <div dir="auto" className="mt-[1.6rem] text-[2.8rem] font-medium opacity-90">{x.under}</div>
        {x.list?.length > 0 && <div className="mt-[2.4rem] flex flex-wrap justify-center gap-[1rem]">{x.list.map((n, k) => <span key={n} dir="auto" className="rounded-full bg-white/15 px-[1.8rem] py-[0.6rem] text-[1.7rem] font-semibold">{k + 2}. {n}</span>)}</div>}
      </div>
    </div>,
    document.body,
  );
}
