// Quick tap: every phone changes colour at the same moment of the TV's clock,
// and each measures its own finger. The Wi-Fi plays no part in who wins.
import { useEffect, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Scores } from "./Face";
import { present, ranked, sound, useClock, useInput, useLive, usePush } from "./kit";

const [MANY, WAIT, LATE, SHOW] = [7, [2.2, 6], 3.2, 4.5];
const PRIZE = [100, 80, 65, 55, 45, 35, 30, 25];
const pickAt = () => Date.now() + (WAIT[0] + Math.random() * (WAIT[1] - WAIT[0])) * 1000;

export default function Tap({ party, paused, onOver }) {
  const { t } = useI18n();
  const [s, setS, get] = useLive(() => ({ i: 0, at: pickAt(), show: false, hits: {}, points: {}, gain: {} }));
  const [lit, setLit] = useState(false);
  // The Adhan came in between: this one again, from the start.
  const [was, setWas] = useState(paused);
  useEffect(() => {
    if (was === paused) return;
    const id = setTimeout(() => {
      setWas(paused);
      const now = get();
      if (!paused && !now.show) setS({ ...now, i: now.i + 1000, at: pickAt(), hits: {} });
    }, 0);
    return () => clearTimeout(id);
  }, [paused, was, get, setS]);
  useEffect(() => {
    if (paused || s.show) return;
    const id = setTimeout(() => {
      setLit(true);
      sound("go");
    }, Math.max(0, s.at - Date.now()));
    return () => {
      clearTimeout(id);
      setLit(false);
    };
  }, [s.at, s.show, paused]);
  const [first] = useState(() => performance.now());
  const [length, setLength] = useState({ key: "", s: 0 });
  const key = `${s.i}${s.show}`;
  if (length.key !== key) setLength({ key, s: s.show ? SHOW : WAIT[1] + LATE });
  const score = () => {
    const now = get();
    if (now.show) return;
    const good = Object.entries(now.hits).filter(([, ms]) => ms > 0).sort((a, b) => a[1] - b[1]);
    const gain = Object.fromEntries([...good.map(([id], n) => [id, PRIZE[n] || 20]), ...Object.entries(now.hits).filter(([, ms]) => ms < 0).map(([id]) => [id, -30])]);
    const points = { ...now.points };
    for (const [id, n] of Object.entries(gain)) points[id] = Math.max(0, (points[id] || 0) + n);
    sound(good.length ? "yes" : "no");
    setS({ ...now, show: true, gain, points });
  };
  useClock(key, length.s, paused, () => {
    const now = get();
    if (!now.show) return score();
    if ((now.i % 1000) + 1 >= MANY) return onOver(now.points);
    setS({ ...now, i: (now.i % 1000) + 1, at: pickAt(), show: false, hits: {}, gain: {} });
  });
  useInput(party, ({ id, type, data }) => {
    const now = get();
    if (type !== "hit" || now.show || data?.i !== now.i || now.hits[id] != null || !party.players.some((p) => p.id === id)) return;
    // Nobody reacts in under a tenth of a second: that was a guess.
    const ms = data.ms > 0 && data.ms < 100 ? -1 : Math.min(+data.ms || -1, LATE * 1000);
    setS({ ...now, hits: { ...now.hits, [id]: ms } });
  });
  const here = present(party);
  const all = !s.show && here.length > 0 && here.every((p) => s.hits[p.id] != null);
  useClock(`all${key}${all}`, all ? 0.6 : 0, paused, score);

  const list = ranked(party.players, s.points);
  const order = here.filter((p) => s.hits[p.id] != null).sort((a, b) => (s.hits[a.id] < 0 ? 1e9 : s.hits[a.id]) - (s.hits[b.id] < 0 ? 1e9 : s.hits[b.id]));
  usePush(party, { view: s.show ? "note" : "tap", key: `z${s.i}`, i: s.i, at: s.at, en: "", ar: "" },
    Object.fromEntries(party.players.map((p) => {
      const ms = s.hits[p.id];
      if (!s.show) return [p.id, { done: ms != null }];
      return [p.id, { good: ms > 0, emoji: ms > 0 ? "⚡" : ms < 0 ? "🙈" : "😴", en: ms > 0 ? `${ms} ms` : ms < 0 ? "Too early!" : "Too slow", ar: ms > 0 ? `${ms} ملّي ثانية` : ms < 0 ? "مبكر جداً!" : "بطيء جداً", points: s.points[p.id] || 0, place: list.findIndex((x) => x.id === p.id) + 1 }];
    })));
  return (
    <div data-first={Math.round(first)} className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="text-[1.6rem] font-semibold text-white/75">{t("{n} of {all}", { n: (s.i % 1000) + 1, all: MANY })}</div>
        <div data-lit={lit || undefined} className="mt-[1.4rem] flex flex-1 flex-col items-center justify-center rounded-[2.4rem] text-center" style={{ background: s.show ? "rgb(255 255 255 / .08)" : lit ? "#1fae5b" : "#8c2431" }}>
          {s.show ? (
            <div className="flex w-full max-w-[50rem] flex-col gap-[0.8rem]">
              {order.slice(0, 7).map((p, n) => <div key={p.id} className="party-rise flex items-center gap-[1.4rem] text-[2.2rem] font-bold" style={{ animationDelay: `${n * 90}ms` }}><span className="w-[4rem] text-end">{s.hits[p.id] < 0 ? "🙈" : ["🥇", "🥈", "🥉"][n] || n + 1}</span><bdi className="min-w-0 flex-1 truncate text-start">{p.name}</bdi><span dir="ltr" className="tabular text-accent">{s.hits[p.id] < 0 ? t("Too early!") : `${s.hits[p.id]} ms`}</span></div>)}
              {!order.length && <div className="text-[2.6rem] font-bold">{t("Nobody tapped")}</div>}
            </div>
          ) : <span key={String(lit)} className={`text-[7rem] font-black ${lit ? "party-pop" : ""}`}>{lit ? t("NOW!") : t("Wait for it…")}</span>}
        </div>
      </div>
      <Scores list={list} mark={Object.fromEntries(party.players.map((p) => [p.id, s.show && s.gain[p.id] ? `${s.gain[p.id] > 0 ? "+" : ""}${s.gain[p.id]}` : s.hits[p.id] != null ? "👍" : ""]))} />
    </div>
  );
}
