// Push off: a round platform that keeps getting smaller. Charge into the others; the last one on it wins.
import { useEffect, useRef } from "react";
import { useI18n } from "../lib/settings-store";
import { Field, Puck } from "./Arena";
import { H, W, aim, fieldOf, ring, sizeFor, useArena, useSeats } from "./engine";
import { Scores } from "./Face";
import { ranked, sound, useClock, useInput, useLive, usePush } from "./kit";

const [ROUNDS, BIG, SMALL, SHRINK] = [3, 25.5, 8, 45];
const dare = () => Math.random() < 0.015;
export default function Bumpers({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const seats = useSeats(party, lang);
  const r = sizeFor(seats.length);
  const [s, setS, get] = useLive({ i: 0, step: "go", out: [], points: {} });
  const floor = useRef(null);
  const wide = useRef(BIG);
  const place = ring(15, 15);

  const fall = (id) => {
    const now = get();
    if (now.step !== "go" || now.out.includes(id)) return;
    sound("no");
    const out = [...now.out, id];
    if (seats.length - out.length > 1) return setS({ ...now, out });
    // The later you fall, the more you get.
    const order = [...out, ...seats.map((p) => p.id).filter((x) => !out.includes(x))];
    const points = { ...now.points };
    order.forEach((x, n) => (points[x] = (points[x] || 0) + Math.round((100 * n) / Math.max(1, order.length - 1))));
    sound("win");
    setS({ ...now, out, points, step: "won", last: order.at(-1) });
  };
  const { put, body, refs } = useArena({
    party, paused, on: s.step === "go", seats, place, r, speed: 19, grip: 2.6, bounce: 1.1,
    onFrame: () => ({ floor: Math.round(wide.current * 100) / 100 }),
    onAct: (b, w) => {
      if (b.out || w.t < (b.next || 0)) return;
      const d = Math.hypot(b.jx, b.jy);
      if (d < 0.2) return;
      b.next = w.t + 1.6;
      b.vx += (b.jx / d) * 34;
      b.vy += (b.jy / d) * 34;
    },
    think: (b, w) => {
      const [x, y] = [b.x - W / 2, b.y - H / 2];
      if (Math.hypot(x, y) > wide.current - 5) return aim(b, W / 2, H / 2);
      const near = Object.values(w.bodies).filter((o) => o !== b && !o.out).sort((a, c) => Math.hypot(a.x - b.x, a.y - b.y) - Math.hypot(c.x - b.x, c.y - b.y))[0];
      if (!near) return;
      aim(b, near.x, near.y, 0.8);
      if (Math.hypot(near.x - b.x, near.y - b.y) < 9 && dare() && w.t > (b.next || 0)) {
        b.next = w.t + 2;
        b.vx += b.jx * 30;
        b.vy += b.jy * 30;
      }
    },
    onTick: (w, dt) => {
      if (get().step !== "go") return;
      wide.current = Math.max(SMALL, wide.current - ((BIG - SMALL) / SHRINK) * dt);
      if (floor.current) floor.current.style.transform = `scale(${(wide.current / BIG).toFixed(4)})`;
      for (const b of Object.values(w.bodies))
        if (!b.out && Math.hypot(b.x - W / 2, b.y - H / 2) > wide.current + b.r * 0.35) {
          b.out = true;
          fall(b.id);
        }
    },
  });
  useInput(party, ({ id, type }) => type === "leave" && body(id) && !body(id).out && (put(id, { out: true }), fall(id)));
  useClock(`${s.i}${s.step}`, s.step === "won" ? 3.5 : 0, paused, () => {
    const now = get();
    if (now.i + 1 >= ROUNDS) return onOver(now.points, seats.filter((p) => p.bot));
    wide.current = BIG;
    seats.forEach((p, i) => put(p.id, { vx: 0, vy: 0, out: false, next: 0 }, place(p, i, seats.length)));
    sound("go");
    setS({ ...now, i: now.i + 1, step: "go", out: [], last: null });
  });
  // Nobody dares: the platform ends up tiny, and after a while the round just ends.
  useClock(`long${s.i}${s.step}`, s.step === "go" ? SHRINK + 30 : 0, paused, () => {
    const left = seats.filter((p) => !get().out.includes(p.id));
    for (const p of left.slice(1)) fall(p.id);
  });
  useEffect(() => sound("go"), []);

  const list = ranked(seats, s.points);
  usePush(party, { view: "wait", key: "bumpers", field: fieldOf("bumpers", seats, r, { speed: 19, grip: 2.6 }), en: "They're pushing each other off! You're in the next game.", ar: "يدفعون بعضهم! ستشارك في اللعبة القادمة." },
    Object.fromEntries(seats.filter((p) => !p.bot).map((p) => [p.id, { view: "joy", key: `p${s.i}`, act: { en: "Charge!", ar: "اندفع!" }, wait: 1.6, out: s.out.includes(p.id) || s.step === "won", en: s.last === p.id ? "You won the round!" : s.out.includes(p.id) ? "You're off! Next round soon." : "Push the others off", ar: s.last === p.id ? "فزت بالجولة!" : s.out.includes(p.id) ? "سقطت! الجولة التالية قريباً." : "ادفع الآخرين خارج الحلبة" }])));
  return (
    <div className="flex h-full items-center gap-[2rem]">
      <div className="relative min-w-0 flex-1 overflow-visible" style={{ height: `${H}rem` }}>
        <div className="absolute left-1/2 top-0" style={{ transform: "translateX(-50%)" }}>
          <Field>
            <div ref={floor} data-glide className="absolute rounded-full" style={{ left: `${W / 2 - BIG}rem`, top: `${H / 2 - BIG}rem`, width: `${BIG * 2}rem`, height: `${BIG * 2}rem`, background: "radial-gradient(#f0cd92, #d59f58)", boxShadow: "0 0 0 1rem #8d5a2b, 0 1.6rem 0 1rem #5e3a19" }} />
            {seats.map((p) => <Puck key={p.id} p={p} r={r} refs={refs} out={s.out.includes(p.id)} gone="translateY(9rem) scale(.2)" />)}
          </Field>
        </div>
        <div className="absolute start-0 top-0 text-[1.6rem] font-semibold text-white/75">{t("{n} of {all}", { n: s.i + 1, all: ROUNDS })}</div>
        {s.step === "won" && <div className="party-pop absolute inset-x-0 top-[38%] text-center text-[5rem] font-black" style={{ textShadow: "0 .4rem 2rem #000" }}><bdi>{seats.find((p) => p.id === s.last)?.name}</bdi> 🏆</div>}
      </div>
      <Scores list={list} mark={Object.fromEntries(s.out.map((id) => [id, "💥"]))} />
    </div>
  );
}
