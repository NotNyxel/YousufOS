import { useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { GRACE, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { KINDS, QUIZ, pickQuestions } from "./questions";

const [MANY, ASK, SHOW] = [10, 18, 6];
const SHAPES = ["#d8434c", "#2f74d0", "#c98a12", "#23875d"];
const lately = () => {
  try {
    return JSON.parse(localStorage.getItem("yousufos.quiz")) || [];
  } catch {
    return [];
  }
};

export default function Trivia({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [questions] = useState(() => {
    const list = pickQuestions(MANY, lately());
    try {
      localStorage.setItem("yousufos.quiz", JSON.stringify([...new Set([...list.map((q) => q.i), ...lately()])].slice(0, QUIZ.length)));
    } catch {
      /* asked again sooner */
    }
    return list;
  });
  const [s, setS, get] = useLive({ i: 0, show: false, answers: {}, points: {} });
  const q = questions[s.i];
  const kind = KINDS[q.kind];
  const reveal = () => {
    const s = get();
    if (s.show) return;
    const points = { ...s.points };
    let good = 0;
    for (const [id, a] of Object.entries(s.answers))
      if (a.n === q.right) {
        points[id] = (points[id] || 0) + 500 + Math.round((a.left / ASK) * 50) * 10;
        good++;
      }
    sound(good ? "yes" : "no");
    setS({ ...s, show: true, points });
  };
  const clock = useClock(`${s.i}${s.show}`, s.show ? SHOW : ASK + GRACE, paused, () => {
    const s = get();
    if (!s.show) return reveal();
    if (s.i + 1 >= questions.length) return onOver(s.points);
    setS({ ...s, i: s.i + 1, show: false, answers: {} });
  });
  const left = s.show ? clock : Math.max(0, clock - GRACE);
  useInput(party, ({ id, type, data }) => {
    const s = get();
    if (type !== "answer" || s.show || data?.i !== s.i || s.answers[id] || !(data.n >= 0 && data.n < 4)) return;
    // The phone knows when it was pressed; the way here takes a while (never more than it can have taken).
    const at = Number.isFinite(data.left) ? Math.max(left, Math.min(data.left, left + 2.5, ASK)) : left;
    const answers = { ...s.answers, [id]: { n: data.n, left: at } };
    setS({ ...s, answers });
  });
  // Everyone has answered: no need to wait for the clock.
  const here = party.players.filter((p) => p.here !== false);
  const all = !s.show && here.length > 0 && here.every((p) => s.answers[p.id]);
  useClock(`all${s.i}${all}`, all ? 0.7 : 0, paused, reveal);

  const list = ranked(party.players, s.points);
  usePush(party, { view: s.show ? "answer" : "choice", key: `q${s.i}`, i: s.i, of: questions.length, q: q.q, options: q.options, colors: SHAPES, seconds: ASK, right: s.show ? q.right : undefined },
    Object.fromEntries(party.players.map((p) => [p.id, { picked: s.answers[p.id]?.n ?? null, ...(s.show ? { points: s.points[p.id] || 0, place: list.findIndex((x) => x.id === p.id) + 1 } : {}) }])));

  return (
    <div className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex items-center gap-[1.2rem] text-[1.6rem] font-semibold text-white/75">
          <span className="text-[2.2rem]">{kind[2]}</span>{kind[lang === "ar" ? 1 : 0]}<span className="ms-auto tabular">{t("{n} of {all}", { n: s.i + 1, all: questions.length })}</span>
        </div>
        <div className="mt-[1rem] h-[0.7rem] overflow-hidden rounded-full bg-white/15"><div className="h-full rounded-full bg-accent" style={{ width: s.show ? "0%" : `${(left / ASK) * 100}%`, transition: "width 200ms linear" }} /></div>
        <div key={s.i} className="party-rise flex flex-1 items-center text-[4.2rem] font-bold leading-[1.2]">{say(q.q, lang)}</div>
        <div className="grid grid-cols-2 gap-[1.4rem]">
          {q.options.map((o, n) => {
            const who = s.show ? party.players.filter((p) => s.answers[p.id]?.n === n) : [];
            return (
              <div key={`${s.i}-${n}`} data-right={(s.show && n === q.right) || undefined} className={`${s.show ? (n === q.right ? "party-right" : "") : "party-rise"} flex min-h-[9rem] items-center gap-[1.4rem] rounded-[1.4rem] px-[2rem] py-[1rem] text-[2.3rem] font-bold leading-tight`} style={{ animationDelay: s.show ? undefined : `${120 + n * 90}ms`, background: SHAPES[n], opacity: s.show && n !== q.right ? 0.28 : 1, transition: "opacity 300ms" }}>
                <span dir="auto" className="flex-1">{say(o, lang)}</span>
                <span className="flex">{who.map((p) => <Face key={p.id} p={p} size={3.4} className="party-pop -ms-[0.8rem] ring-[0.2rem] ring-white" />)}</span>
              </div>
            );
          })}
        </div>
      </div>
      <Scores list={list} mark={Object.fromEntries(party.players.map((p) => [p.id, s.show ? (s.answers[p.id] ? (s.answers[p.id].n === q.right ? "✅" : "❌") : "") : s.answers[p.id] ? "👍" : ""]))} />
    </div>
  );
}
