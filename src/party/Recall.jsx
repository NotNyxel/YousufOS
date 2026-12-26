// Colour memory: four colours light up one after another; everyone repeats it on their phone.
import { useEffect, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Scores } from "./Face";
import { GRACE, live, present, ranked, sound, useClock, useInput, useLive, usePush } from "./kit";

const [FIRST, ROUNDS, SHOW] = [3, 6, 4.5];
const PADS = ["#e5484d", "#2f7de1", "#23a26a", "#e3a51c"];
const more = (list, n) => {
  const out = [...list];
  while (out.length < n) out.push(Math.floor(Math.random() * 4));
  return out;
};
export default function Recall({ party, paused, onOver }) {
  const { t } = useI18n();
  const [s, setS, get] = useLive(() => ({ i: 0, step: "look", row: more([], FIRST), done: {}, points: {}, gain: {} }));
  const beat = Math.max(0.42, 0.72 - s.i * 0.05);
  const long = { look: 1 + s.row.length * beat + 0.4, play: 5 + s.row.length * 1.1, show: SHOW }[s.step];
  const [lit, setLit] = useState(-1); // which one of the row
  useEffect(() => {
    if (s.step !== "look" || paused) return;
    const ids = s.row.flatMap((c, n) => [
      setTimeout(() => { setLit(n); sound(`c${c}`); live.frame({ lit: c }); }, 1000 + n * beat * 1000),
      setTimeout(() => { setLit(-1); live.frame({ lit: -1 }); }, 1000 + (n + 0.72) * beat * 1000),
    ]);
    return () => {
      ids.forEach(clearTimeout);
      setLit(-1);
    };
  }, [s.step, s.row, beat, paused]);
  const score = () => {
    const now = get();
    if (now.step !== "play") return;
    const points = { ...now.points };
    const gain = {};
    const right = Object.entries(now.done).filter(([, d]) => d.ok).sort((a, b) => a[1].ms - b[1].ms).map(([id]) => id);
    for (const [id, d] of Object.entries(now.done)) {
      gain[id] = d.ok ? now.row.length * 20 + Math.max(0, 30 - right.indexOf(id) * 10) : d.n * 5;
      points[id] = (points[id] || 0) + gain[id];
    }
    sound(right.length ? "yes" : "no");
    setS({ ...now, step: "show", points, gain });
  };
  const clock = useClock(`${s.i}${s.step}`, long + (s.step === "play" ? GRACE : 0), paused, () => {
    const now = get();
    if (now.step === "look") {
      sound("go");
      return setS({ ...now, step: "play" });
    }
    if (now.step === "play") return score();
    if (now.i + 1 >= ROUNDS) return onOver(now.points);
    setS({ ...now, i: now.i + 1, step: "look", row: more([], now.row.length + 1), done: {}, gain: {} });
  });
  useInput(party, ({ id, type, data }) => {
    const now = get();
    if (type !== "row" || now.step !== "play" || data?.i !== now.i || now.done[id] || !Array.isArray(data.row)) return;
    const n = data.row.findIndex((c, k) => c !== now.row[k]);
    const ok = n < 0 && data.row.length === now.row.length;
    setS({ ...now, done: { ...now.done, [id]: { ok, n: ok ? now.row.length : Math.max(0, n), ms: +data.ms || 1e6 } } });
  });
  const here = present(party);
  const all = s.step === "play" && here.length > 0 && here.every((p) => s.done[p.id]);
  useClock(`all${s.i}${all}`, all ? 0.6 : 0, paused, score);
  const list = ranked(party.players, s.points);
  usePush(party, { view: s.step === "show" ? "note" : "pads", key: `r${s.i}`, i: s.i, colors: PADS, row: s.step === "look" ? null : s.row, many: s.row.length, go: s.step === "play", en: "", ar: "" },
    Object.fromEntries(party.players.map((p) => {
      const d = s.done[p.id];
      if (s.step !== "show") return [p.id, { done: !!d }];
      return [p.id, { good: !!d?.ok, emoji: d?.ok ? "🧠" : "🙈", en: d?.ok ? "Perfect!" : `${d?.n || 0} of ${s.row.length} right`, ar: d?.ok ? "ممتاز!" : `${d?.n || 0} من ${s.row.length} صحيحة`, points: s.points[p.id] || 0, place: list.findIndex((x) => x.id === p.id) + 1 }];
    })));
  return (
    <div className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col items-center justify-center">
        <div className="mb-[1.6rem] text-[2.6rem] font-bold">{s.step === "look" ? t("Watch and remember") : s.step === "play" ? t("Now repeat it on your phone! {n}", { n: Math.ceil(Math.max(0, clock - GRACE)) }) : t("It was")}</div>
        {s.step === "show" ? (
          <div className="flex max-w-[70rem] flex-wrap justify-center gap-[1.2rem]">{s.row.map((c, n) => <span key={n} className="party-pop h-[7rem] w-[7rem] rounded-[1.6rem]" style={{ background: PADS[c], animationDelay: `${n * 90}ms` }} />)}</div>
        ) : (
          <div dir="ltr" className="grid grid-cols-2 gap-[1.6rem]">
            {PADS.map((c, n) => {
              const on = lit >= 0 && s.row[lit] === n;
              return <span key={n} data-lit={on || undefined} className="h-[18rem] w-[26rem] rounded-[2.4rem]" style={{ background: c, opacity: on ? 1 : 0.28, transform: on ? "scale(1.05)" : "none", boxShadow: on ? `0 0 5rem ${c}, inset 0 0 0 .6rem #fff` : "none", transition: "opacity 90ms, transform 90ms" }} />;
            })}
          </div>
        )}
        <div className="mt-[1.8rem] flex gap-[0.8rem]">{s.row.map((_, n) => <span key={n} className="h-[1rem] w-[1rem] rounded-full" style={{ background: s.step !== "look" || n <= lit ? "#fff" : "rgb(255 255 255 / .25)" }} />)}</div>
      </div>
      <Scores list={list} mark={Object.fromEntries(party.players.map((p) => [p.id, s.step === "show" ? (s.gain[p.id] ? `+${s.gain[p.id]}` : "") : s.done[p.id] ? "👍" : ""]))} />
    </div>
  );
}
