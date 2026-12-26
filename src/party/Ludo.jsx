import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { COLORS, colorOf, own, sound, useClock, useInput, useLive, usePush } from "./kit";
import { HOME, PATH, SAFE, START, choose, movable, move, placeOf, progress } from "./ludo-rules";

const PIPS = { 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8] };
function Die({ n, rolling, size = 9 }) {
  return (
    <span data-die={n || 0} className={`grid grid-cols-3 rounded-[22%] bg-white p-[1rem] shadow-xl ${rolling ? "die-roll" : ""}`} style={{ width: `${size}rem`, height: `${size}rem` }}>
      {Array.from({ length: 9 }, (_, i) => <i key={i} className="m-auto rounded-full" style={{ width: "62%", height: "62%", background: n && PIPS[n].includes(i) ? "#1b1b1f" : "transparent" }} />)}
    </span>
  );
}
const LANES = [[1, 7, 1, 0], [7, 1, 0, 1], [13, 7, -1, 0], [7, 13, 0, -1]];

export default function Ludo({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [places] = useState(() => {
    const list = party.players.filter((p) => p.here !== false).slice(0, 4).map((p) => ({ ...p }));
    const free = COLORS.map((_, i) => i).filter((c) => !list.some((p) => p.color === c));
    // Alone: two of the TV's own play along. Two people sit opposite each other.
    if (list.length === 1) for (const [i, [en, ar]] of [["Saqr", "صقر"], ["Reem", "ريم"]].entries()) list.push({ id: `bot${i}`, name: lang === "ar" ? ar : en, face: "🤖", color: free[i], bot: true });
    const at = list.length === 2 ? [0, 2] : [0, 1, 2, 3];
    return list.map((p, i) => ({ ...p, seat: at[i] }));
  });
  const seats = places.map((m) => ({ ...m, ...party.players.find((p) => p.id === m.id) }));
  const [s, setS, get] = useLive(() => ({ turn: 0, step: "roll", die: null, sixes: 0, n: 0, note: null, pieces: Object.fromEntries(seats.map((p) => [p.seat, [-1, -1]])) }));
  const who = seats[s.turn];
  const live = party.players.find((p) => p.id === who.id);
  const auto = who.bot || !live || live.here === false;
  const can = s.step === "choose" ? movable(s.pieces[who.seat], s.die) : [];
  // Two pieces on the same square are the same choice.
  const options = can.filter((n, i) => can.findIndex((m) => s.pieces[who.seat][m] === s.pieces[who.seat][n]) === i);
  const [walk, setWalk] = useState(null); // {seat, n, p}: a piece on its way

  const pass = (from, again) => setS({ ...from, turn: again ? from.turn : (from.turn + 1) % seats.length, step: "roll", sixes: again ? from.sixes : 0, n: from.n + 1 });
  const roll = () => {
    const s = get();
    if (s.step !== "roll") return;
    sound("roll");
    const b = new Uint32Array(1);
    crypto.getRandomValues(b);
    const die = 1 + (b[0] % 6);
    setS({ ...s, step: "rolling", die, sixes: die === 6 ? s.sixes + 1 : 0, note: null, n: s.n + 1 });
  };
  const play = (n) => {
    const s = get();
    const who = seats[s.turn];
    if (s.step !== "choose" || !movable(s.pieces[who.seat], s.die).includes(n)) return;
    setS({ ...s, step: "moving", piece: n, n: s.n + 1 });
  };
  const land = () => {
    const s = get();
    const r = move(s.pieces, who.seat, s.piece, s.die);
    setWalk(null);
    const next = { ...s, pieces: r.pieces };
    if (r.hit.length) {
      sound("hit");
      next.note = { who: who.name, other: seats.find((p) => p.seat === r.hit[0][0]).name };
    }
    if (r.pieces[who.seat].every((p) => p === HOME)) return setS({ ...next, step: "over", n: s.n + 1 });
    if (r.pieces[who.seat][s.piece] === HOME) sound("yes");
    pass(next, r.again);
  };
  // What each step waits for.
  const wait = { roll: auto ? 1 : 30, rolling: 0.75, choose: auto || options.length < 2 ? 0.45 : 25, stuck: 1.1, over: 1.5 }[s.step] || 0;
  const left = useClock(`${s.n}${s.step}${auto}`, wait, paused, () => {
    if (s.step === "roll") return roll();
    if (s.step === "rolling") return s.sixes === 3 || !movable(s.pieces[who.seat], s.die).length ? setS({ ...s, step: "stuck" }) : setS({ ...s, step: "choose" });
    if (s.step === "stuck") return pass(s, s.die === 6 && s.sixes < 3);
    if (s.step === "choose") return play(options.length < 2 ? options[0] : choose(s.pieces, who.seat, options, s.die));
    onOver(Object.fromEntries(seats.map((p) => [p.id, progress(s.pieces[p.seat])])), seats.filter((p) => p.bot));
  });
  const landing = useRef(land);
  useEffect(() => {
    landing.current = land;
  });
  const { step, piece, die, pieces } = s;
  const seat = who.seat;
  useEffect(() => {
    if (step !== "moving" || paused) return;
    const from = pieces[seat][piece];
    let p = from;
    const to = from < 0 ? 0 : from + die;
    const id = setInterval(() => {
      if (p === to) {
        clearInterval(id);
        return landing.current();
      }
      p++;
      setWalk({ seat, n: piece, p });
    }, 170);
    return () => clearInterval(id);
  }, [step, piece, die, pieces, seat, paused]);

  useInput(party, ({ id, type, data }) => {
    const s = get();
    // n: the moment it was asked, so a press that was held up can't act on a later turn.
    if (id !== seats[s.turn].id || data?.n !== s.n) return;
    if (type === "roll") roll();
    if (type === "piece") play(+data.piece);
  });
  const mine = !who.bot && (s.step === "roll" ? { view: "roll" } : s.step === "choose" && options.length > 1 ? { view: "piece", die: s.die, options, pieces: s.pieces[who.seat] } : { view: "die", die: s.die });
  usePush(party, { view: "wait", key: `l${s.turn}`, en: `${own(who.name)}'s turn`, ar: `دور ${own(who.name)}` }, mine ? { [who.id]: { key: `l${s.n}`, n: s.n, ...mine } } : {});

  // Pieces on the same square stand a little apart.
  const all = seats.flatMap((p) => s.pieces[p.seat].map((at, n) => ({ p, n, at: walk?.seat === p.seat && walk.n === n ? walk.p : at })));
  const spots = {};
  for (const x of all) {
    x.xy = placeOf(p4(x), x.at, x.n);
    const k = x.xy.join();
    (spots[k] ||= []).push(x);
  }
  return (
    <div className="flex h-full items-center justify-center gap-[5rem]" dir="ltr">
      <svg viewBox="-0.1 -0.1 15.2 15.2" className="h-full max-h-[52rem] rounded-[1.4rem]" style={{ background: "#fbf6ea" }}>
        {seats.map((p) => {
          const c = colorOf(p);
          const [bx, by] = [[0, 0], [9, 0], [9, 9], [0, 9]][p.seat];
          const [lx, ly, dx, dy] = LANES[p.seat];
          const [sx, sy] = PATH[START[p.seat]];
          return (
            <g key={p.id}>
              <rect x={bx + 0.15} y={by + 0.15} width="5.7" height="5.7" rx="0.8" fill={c} />
              <rect x={bx + 0.95} y={by + 0.95} width="4.1" height="4.1" rx="0.6" fill="#fff" opacity="0.92" />
              {Array.from({ length: 5 }, (_, i) => <rect key={i} x={lx + dx * i + 0.04} y={ly + dy * i + 0.04} width="0.92" height="0.92" rx="0.12" fill={c} />)}
              <rect x={sx + 0.04} y={sy + 0.04} width="0.92" height="0.92" rx="0.12" fill={c} />
              <path d={["M6 6L7.5 7.5L6 9Z", "M6 6L7.5 7.5L9 6Z", "M9 6L7.5 7.5L9 9Z", "M6 9L7.5 7.5L9 9Z"][p.seat]} fill={c} />
              <text x={bx + 3} y={by + 3.55} fontSize="1.7" textAnchor="middle" opacity="0.35">{p.face}</text>
            </g>
          );
        })}
        {PATH.map(([x, y], i) => <rect key={i} x={x + 0.04} y={y + 0.04} width="0.92" height="0.92" rx="0.12" fill="none" stroke="#c9b48c" strokeWidth="0.05" />)}
        {SAFE.map((i) => <text key={i} x={PATH[i][0] + 0.5} y={PATH[i][1] + 0.78} fontSize="0.72" textAnchor="middle" fill={seats.some((p) => START[p.seat] === i) ? "#fff" : "#c9b48c"}>★</text>)}
        {all.map((x) => {
          const same = spots[x.xy.join()];
          const k = same.indexOf(x);
          const off = same.length > 1 ? (k - (same.length - 1) / 2) * 0.3 : 0;
          const glow = x.p === who && s.step === "choose" && options.includes(x.n) && options.length > 1;
          return (
            <g key={`${x.p.id}${x.n}`} data-piece={`${x.p.seat}-${x.n}`} data-at={x.at} style={{ transform: `translate(${x.xy[0] + 0.5 + off}px, ${x.xy[1] + 0.5}px)`, transition: "transform 160ms ease-out" }}>
              <g className={glow ? "ludo-can" : undefined}>
                <circle r="0.44" fill="#0003" cy="0.07" />
                <circle r="0.42" fill={colorOf(x.p)} stroke="#fff" strokeWidth="0.09" />
                <text y="0.19" fontSize="0.5" fontWeight="800" textAnchor="middle" fill="#fff">{x.n + 1}</text>
              </g>
            </g>
          );
        })}
      </svg>
      <div className="flex w-[34rem] flex-col gap-[2rem]" dir={lang === "ar" ? "rtl" : "ltr"}>
        <div className="flex items-center gap-[2rem]">
          <Die n={s.step === "roll" ? null : s.die} rolling={s.step === "rolling"} />
          <div>
            <div className="text-[2.6rem] font-bold leading-tight">{t("{name}'s turn", { name: own(who.name) })}</div>
            <div className="mt-[0.4rem] text-[1.5rem] text-white/70">{s.sixes === 3 ? t("Three sixes: turn lost") : s.step === "roll" ? (auto ? "" : t("Roll on your phone")) : s.step === "stuck" ? t("No move") : s.step === "choose" && options.length > 1 ? t("Choose a piece on your phone") : ""}{!auto && wait > 10 && left < 10 ? ` · ${Math.ceil(left)}` : ""}</div>
          </div>
        </div>
        {seats.map((p, i) => (
          <div key={p.id} data-turn={i === s.turn || undefined} className={`flex items-center gap-[1.2rem] rounded-full py-[0.6rem] pe-[2rem] ps-[0.7rem] ${i === s.turn ? "bg-white/20 ring-[0.2rem] ring-white" : "bg-white/8"}`}>
            <Face p={p} size={3.8} />
            <span className="min-w-0 flex-1 truncate text-start text-[1.7rem] font-semibold"><bdi>{p.name}</bdi></span>
            <span className="text-[1.7rem] tracking-widest">{s.pieces[p.seat].map((x) => (x === HOME ? "★" : "·")).join("")}</span>
          </div>
        ))}
        <div className="min-h-[2.4rem] text-[1.6rem] font-semibold text-accent">{s.note && t("{name} sent {other} back!", { name: own(s.note.who), other: own(s.note.other) })}</div>
      </div>
    </div>
  );
}
const p4 = (x) => x.p.seat;
