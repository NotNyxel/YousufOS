// Tug of war: everyone is in one of two teams, however many come.
import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { colorOf, live, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";

const TEAMS = [{ en: "Red", ar: "الأحمر", color: "#d8434c" }, { en: "Blue", ar: "الأزرق", color: "#2f74d0" }];
const [LONG, FAR, WINS] = [25, 26, 2]; // seconds, taps a head ahead to win at once, rounds to win

export default function Tug({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [seats] = useState(() => {
    const list = shuffle(party.players.filter((p) => p.here !== false));
    const seat = list.map((p, i) => ({ ...p, team: i % 2 }));
    // An odd one out, or alone: the TV pulls along on the smaller side.
    if (seat.length % 2) seat.push({ id: "bot0", name: lang === "ar" ? "برق" : "Barq", face: "🤖", color: 7, team: 1, bot: 5 + Math.random() * 2 });
    return seat;
  });
  const members = seats.map((m) => ({ ...m, ...party.players.find((p) => p.id === m.id) }));
  const [s, setS, get] = useLive({ i: 0, step: "ready", won: [0, 0], last: null });
  const run = useRef({ taps: {}, start: 0 });
  const [pull, setPull] = useState(0); // -1 (red has it) … 1 (blue has it)

  const ready = useClock(`r${s.i}${s.step}`, s.step === "ready" ? (s.i ? 4 : 1) : 0, paused, () => {
    sound("go");
    run.current = { taps: {}, start: performance.now() };
    setPull(0);
    live.frame({ p: 0 });
    setS({ ...get(), step: "go" });
  });
  const count = Math.ceil(ready) - 1;
  useEffect(() => {
    if (s.step === "ready" && count > 0) sound("ready");
  }, [count, s.step]);
  const lead = () => {
    const each = [0, 1].map((k) => {
      const l = members.filter((p) => p.team === k);
      return l.reduce((n, p) => n + (run.current.taps[p.id] || 0), 0) / l.length;
    });
    return each[1] - each[0];
  };
  const finish = (d) => {
    const now = get();
    if (now.step !== "go") return;
    const k = d === 0 ? Math.round(Math.random()) : d > 0 ? 1 : 0;
    sound("win");
    setPull(k ? 1 : -1);
    setS({ ...now, step: "won", last: k, won: now.won.map((n, i) => n + (i === k ? 1 : 0)) });
  };
  const left = useClock(`g${s.i}${s.step}`, s.step === "go" ? LONG : s.step === "won" ? 4 : 0, paused, () => {
    const now = get();
    if (now.step === "go") return finish(lead());
    if (Math.max(...now.won) >= WINS) {
      const k = now.won[0] > now.won[1] ? 0 : 1;
      return onOver(Object.fromEntries(members.map((p) => [p.id, p.team === k ? 2 : 1])), members.filter((p) => p.bot), { en: `${TEAMS[k].en} team won!`, ar: `فاز الفريق ${TEAMS[k].ar}!` });
    }
    setS({ ...now, i: now.i + 1, step: "ready", last: null });
  });
  useInput(party, ({ id, type, data }) => {
    if (type !== "pull" || data?.i !== get().i || get().step !== "go" || !members.some((p) => p.id === id)) return;
    // The total so far, so nothing hangs on one message; and no more than thumbs can do.
    const most = ((performance.now() - run.current.start) / 1000 + 0.6) * 14;
    run.current.taps[id] = Math.max(run.current.taps[id] || 0, Math.min(+data.n || 0, most));
  });
  const ending = useRef(finish);
  useEffect(() => {
    ending.current = finish;
  });
  const leading = useRef(lead);
  useEffect(() => {
    leading.current = lead;
  });
  useEffect(() => {
    if (s.step !== "go" || paused) return;
    const id = setInterval(() => {
      for (const b of seats) if (b.bot) run.current.taps[b.id] = (run.current.taps[b.id] || 0) + (b.bot + Math.random() * 3 - 1.5) * 0.12;
      const d = leading.current();
      if (Math.abs(d) >= FAR) return ending.current(d);
      setPull(d / FAR);
      live.frame({ p: Math.round((d / FAR) * 100) / 100 });
    }, 120);
    return () => clearInterval(id);
  }, [s.step, s.i, paused, seats]);

  usePush(party, { view: "wait", key: `t${s.i}`, rope: { won: s.won, sides: [0, 1].map((k) => members.filter((p) => p.team === k).slice(0, 5).map((p) => ({ face: p.face, color: colorOf(p) }))) }, en: "They're pulling! You're in the next one.", ar: "المنافسة جارية! ستشارك في القادمة." },
    Object.fromEntries(members.filter((p) => !p.bot).map((p) => [p.id, s.step === "won" ? { view: "note", good: s.last === p.team, emoji: s.last === p.team ? "💪" : "😅", en: s.last === p.team ? "Your team won the round!" : "They won this round", ar: s.last === p.team ? "فاز فريقك بالجولة!" : "فازوا بهذه الجولة" } : { view: "pull", i: s.i, team: { en: TEAMS[p.team].en, ar: TEAMS[p.team].ar }, color: TEAMS[p.team].color, go: s.step === "go", count: s.step === "ready" ? Math.max(0, count) : 0 }])));

  const side = (k) => (
    <div className={`flex min-w-0 flex-1 flex-col gap-[1rem] ${k ? "items-end" : "items-start"}`}>
      <div className="flex items-center gap-[1rem] text-[2.8rem] font-extrabold" style={{ color: k ? "#7db3ff" : "#ff8d95" }}>{say(TEAMS[k], lang)}<span className="text-[2.2rem]">{"★".repeat(s.won[k])}</span></div>
      <div className={`flex flex-wrap gap-[0.9rem] ${k ? "justify-end" : ""}`}>
        {members.filter((p) => p.team === k).map((p) => <span key={p.id} className="flex items-center gap-[0.7rem] rounded-full bg-white/10 py-[0.4rem] pe-[1.4rem] ps-[0.4rem] text-[1.5rem] font-semibold"><Face p={p} size={3.2} /><bdi>{p.name}</bdi></span>)}
      </div>
    </div>
  );
  return (
    <div dir="ltr" className="relative flex h-full flex-col justify-between">
      <div className="flex gap-[4rem]">{side(0)}<div className="tabular pt-[0.4rem] text-[3rem] font-bold text-accent">{s.step === "go" ? Math.ceil(left) : ""}</div>{side(1)}</div>
      <div className="relative h-[24rem] overflow-hidden rounded-[2rem]" style={{ background: "linear-gradient(#e9c48d,#cf9d5b)" }}>
        <div className="absolute inset-y-0 left-1/2 w-[0.5rem] -translate-x-1/2 bg-white/80" />
        {[18, 82].map((x) => <div key={x} className="absolute inset-y-[2rem] w-[0.35rem] bg-white/50" style={{ left: `${x}%` }} />)}
        <div data-rope={pull.toFixed(2)} className="absolute inset-x-[-40%] top-1/2" style={{ transform: `translateX(${Math.max(-1, Math.min(1, pull)) * 17.8}%)`, transition: "transform 230ms linear" }}>
          <div className="h-[1.1rem] -translate-y-1/2 rounded-full" style={{ background: "repeating-linear-gradient(60deg,#8a5a2b 0 1rem,#a9743d 1rem 2rem)" }} />
          <div className="absolute left-1/2 top-0 h-[7rem] w-[3.4rem] -translate-x-1/2 -translate-y-[1.2rem] bg-[#d8434c]" style={{ clipPath: "polygon(0 0,100% 0,100% 100%,50% 76%,0 100%)" }} />
          {[0, 1].map((k) => <div key={k} className={`absolute top-0 flex -translate-y-1/2 gap-[1rem] ${s.step === "go" ? "race-run" : ""}`} style={k ? { left: "60%" } : { right: "60%" }}>{members.filter((p) => p.team === k).slice(0, 4).map((p) => <Face key={p.id} p={p} size={6.4} className="ring-[0.3rem] ring-white/90" />)}</div>)}
        </div>
      </div>
      <div className="h-[7rem] text-center text-[3.4rem] font-extrabold" dir="auto">{s.step === "ready" ? (count > 0 ? count : t("Go!")) : s.step === "won" ? t("{team} wins the round!", { team: say(TEAMS[s.last], lang) }) : t("Tap as fast as you can")}</div>
    </div>
  );
}
