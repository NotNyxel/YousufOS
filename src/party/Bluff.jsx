// Bluff: a strange but true fact with a gap. Everyone makes up an answer, then
// everyone looks for the true one among them.
import { useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { FACTS } from "./facts";
import { GRACE, present, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";
import { judge, plain } from "./words";

const [MANY, WRITE, PICK, SHOW] = [6, 60, 30, 9];
const [MOST, LEAST] = [8, 4]; // answers to choose from
const SHADES = ["#b3363f", "#2f74d0", "#a9740f", "#23875d", "#7b4bc0", "#c2571d", "#0f8585", "#b03a68"];
const KEY = "yousufos.bluff";
const lately = () => {
  try {
    return JSON.parse(localStorage.getItem(KEY)) || [];
  } catch {
    return [];
  }
};

export default function Bluff({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [facts] = useState(() => {
    const old = lately();
    const fresh = shuffle(FACTS.filter((f) => !old.includes(f.i)));
    const list = [...fresh, ...shuffle(FACTS.filter((f) => old.includes(f.i)))].slice(0, MANY);
    try {
      localStorage.setItem(KEY, JSON.stringify([...list.map((f) => f.i), ...old].slice(0, FACTS.length - MANY)));
    } catch {
      /* the same ones sooner */
    }
    return list;
  });
  const [s, setS, get] = useLive({ i: 0, step: "write", lies: {}, options: [], picks: {}, points: {} });
  const f = facts[s.i];
  const choose = () => {
    const now = get();
    if (now.step !== "write") return;
    // The same lie from two people is one answer that belongs to both.
    const byText = new Map();
    for (const [id, text] of shuffle(Object.entries(now.lies))) {
      const k = plain(text);
      if (byText.has(k)) byText.get(k).by.push(id);
      else byText.set(k, { text: { en: text, ar: text }, by: [id] });
    }
    const lies = [...byText.values()].slice(0, MOST - 1);
    for (const l of shuffle(facts[now.i].lies)) if (lies.length < LEAST - 1 && !byText.has(plain(l.en)) && !byText.has(plain(l.ar))) lies.push({ text: l, by: [] });
    sound("go");
    setS({ ...now, step: "pick", options: shuffle([...lies, { text: facts[now.i].truth, truth: true, by: [] }]) });
  };
  const reveal = () => {
    const now = get();
    if (now.step !== "pick") return;
    const points = { ...now.points };
    const add = (id, n) => (points[id] = (points[id] || 0) + n);
    let good = 0;
    for (const [id, n] of Object.entries(now.picks)) {
      if (now.options[n].truth) {
        add(id, 500);
        good++;
      } else for (const by of now.options[n].by) add(by, 250);
    }
    sound(good ? "yes" : "no");
    setS({ ...now, step: "show", points });
  };
  const long = { write: WRITE, pick: PICK, show: SHOW }[s.step];
  const clock = useClock(`${s.i}${s.step}`, s.step === "show" ? SHOW : long + GRACE, paused, () => {
    const now = get();
    if (now.step === "write") return choose();
    if (now.step === "pick") return reveal();
    if (now.i + 1 >= facts.length) return onOver(now.points);
    setS({ ...now, i: now.i + 1, step: "write", lies: {}, options: [], picks: {} });
  });
  useInput(party, ({ id, type, data }) => {
    const now = get();
    if (data?.i !== now.i || !party.players.some((p) => p.id === id)) return;
    if (type === "write" && now.step === "write") {
      const text = String(data.text || "").replace(/\s+/g, " ").trim().slice(0, 40);
      if (!text) return;
      const truth = facts[now.i].truth;
      if (judge({ all: [truth.en, truth.ar] }, text) !== "no") return party.tell(id, { said: "true", n: Date.now() });
      setS({ ...now, lies: { ...now.lies, [id]: text } });
    }
    if (type === "answer" && now.step === "pick" && now.picks[id] == null && now.options[data.n] && !now.options[data.n].by.includes(id)) setS({ ...now, picks: { ...now.picks, [id]: +data.n } });
  });
  const here = present(party);
  const done = here.length > 0 && here.every((p) => (s.step === "write" ? s.lies[p.id] : s.picks[p.id] != null));
  useClock(`all${s.i}${s.step}${done}`, done && s.step !== "show" ? 0.8 : 0, paused, () => (get().step === "write" ? choose() : reveal()));

  const list = ranked(party.players, s.points);
  const fooled = (id) => Object.values(s.picks).filter((n) => s.options[n].by.includes(id)).length;
  usePush(party, { view: { write: "write", pick: "choice", show: "note" }[s.step], key: `b${s.i}`, i: s.i, q: f.q, seconds: long, colors: SHADES, options: [], en: "", ar: "" },
    Object.fromEntries(party.players.map((p) => {
      if (s.step === "write") return [p.id, {}];
      if (s.step === "pick") return [p.id, { options: s.options.map((o, n) => ({ ...o.text, n, own: o.by.includes(p.id) })).filter((o) => !o.own).map(({ en, ar, n }) => ({ en, ar, n })), picked: s.picks[p.id] == null ? null : s.options.map((o, n) => ({ o, n })).filter(({ o }) => !o.by.includes(p.id)).findIndex(({ n }) => n === s.picks[p.id]) }];
      const right = s.options[s.picks[p.id]]?.truth;
      const n = fooled(p.id);
      return [p.id, { good: right, emoji: right ? "✅" : n ? "🤥" : "❌", en: right ? "You found the truth!" : "Fooled!", ar: right ? "عرفت الحقيقة!" : "انطلت عليك الكذبة!", sub: n ? { en: `You fooled ${n}!`, ar: `خدعت ${n}!` } : null, points: s.points[p.id] || 0, place: list.findIndex((x) => x.id === p.id) + 1 }];
    })));
  const left = s.step === "show" ? clock : Math.max(0, clock - GRACE);
  const [before, after] = say(f.q, lang).split("___");
  return (
    <div className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex text-[1.6rem] font-semibold text-white/75">{s.step === "write" ? t("Make up an answer on your phone") : s.step === "pick" ? t("Which one is true?") : t("The truth")}<span className="ms-auto tabular">{t("{n} of {all}", { n: s.i + 1, all: facts.length })}</span></div>
        <div className="mt-[1rem] h-[0.7rem] overflow-hidden rounded-full bg-white/15"><div className="h-full rounded-full bg-accent" style={{ width: s.step === "show" ? "0%" : `${(left / long) * 100}%`, transition: "width 200ms linear" }} /></div>
        <div key={s.i} className={`party-rise flex items-center text-[3.9rem] font-bold leading-[1.3] ${s.step === "write" ? "flex-1" : "min-h-[15rem]"}`}><span>{before}<span className="mx-[0.6rem] border-b-[0.4rem] border-accent px-[1rem] text-accent">{s.step === "show" ? say(f.truth, lang) : "\u2003\u2003"}</span>{after}</span></div>
        {s.step !== "write" && (
          <div className="grid flex-1 grid-cols-2 content-center gap-[1.2rem]">
            {s.options.map((o, n) => {
              const who = s.step === "show" ? party.players.filter((p) => s.picks[p.id] === n) : [];
              const by = s.step === "show" ? party.players.filter((p) => o.by.includes(p.id)) : [];
              return (
                <div key={`${s.i}-${n}`} data-true={(s.step === "show" && o.truth) || undefined} className={`${s.step === "show" ? (o.truth ? "party-right" : "") : "party-rise"} flex min-h-[7rem] items-center gap-[1.2rem] rounded-[1.3rem] px-[1.8rem] py-[0.7rem] text-[2rem] font-bold leading-tight`} style={{ animationDelay: s.step === "show" ? undefined : `${n * 80}ms`, background: s.step === "show" && o.truth ? "#1f9a55" : SHADES[n], opacity: s.step === "show" && !o.truth && !who.length ? 0.35 : 1 }}>
                  <span className="min-w-0 flex-1"><span dir="auto" className="block">{say(o.text, lang)}</span>{by.length > 0 && <span className="block text-[1.2rem] font-semibold text-white/80">🤥 <bdi>{by.map((p) => p.name).join(" + ")}</bdi></span>}</span>
                  <span className="flex">{who.map((p) => <Face key={p.id} p={p} size={3.2} className="party-pop -ms-[0.8rem] ring-[0.2rem] ring-white" />)}</span>
                </div>
              );
            })}
          </div>
        )}
      </div>
      <Scores list={list} mark={Object.fromEntries(party.players.map((p) => [p.id, s.step === "write" ? (s.lies[p.id] ? "👍" : "✍️") : s.step === "pick" ? (s.picks[p.id] != null ? "👍" : "") : s.options[s.picks[p.id]]?.truth ? "✅" : ""]))} />
    </div>
  );
}
