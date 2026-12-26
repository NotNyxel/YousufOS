// Musical chairs: walk while the music plays; when it stops, find a chair.
import { useEffect, useRef } from "react";
import { useI18n } from "../lib/settings-store";
import { Field, Puck } from "./Arena";
import { H, W, aim, fieldOf, ring, sizeFor, useArena, useSeats, walls } from "./engine";
import { present, sound, tune, useClock, useInput, useLive, usePush } from "./kit";

const less = (n) => (n > 8 ? Math.ceil(n * 0.7) : n - 1); // a big party goes faster
/** Chairs in a ring, back to back. */
const around = (n) => Array.from({ length: n }, (_, i) => {
  const a = (i / n) * Math.PI * 2;
  const k = n < 3 ? 3 : Math.min(16, 4 + n * 0.75);
  return { x: W / 2 + Math.cos(a) * k * 1.35, y: H / 2 + Math.sin(a) * k * 0.95 };
});
export default function Chairs({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const seats = useSeats(party, lang);
  const r = sizeFor(seats.length) * 0.9;
  const [s, setS, get] = useLive(() => ({ i: 0, step: "music", out: [], chairs: around(less(seats.length)), taken: {}, long: 5 + Math.random() * 7 }));
  const { put, body, refs } = useArena({
    party, paused, on: s.step !== "sat", seats, place: ring(46, 21), r, speed: 23, grip: 9,
    think: (b, w) => {
      const now = get();
      if (b.fixed) return;
      const a = Math.atan2((b.y - H / 2) * 2, b.x - W / 2);
      if (now.step === "music") {
        b.when = 0;
        return aim(b, W / 2 + Math.cos(a + 0.35) * 42, H / 2 + Math.sin(a + 0.35) * 20, 0.55);
      }
      b.when ||= w.t + 0.25 + Math.random() * 0.6; // they need a moment too
      if (w.t < b.when) return;
      const free = now.chairs.map((c, i) => ({ c, i })).filter(({ i }) => !Object.values(now.taken).includes(i)).sort((x, y) => Math.hypot(x.c.x - b.x, x.c.y - b.y) - Math.hypot(y.c.x - b.x, y.c.y - b.y))[0];
      if (free) aim(b, free.c.x, free.c.y, 0.9);
      else b.jx = b.jy = 0;
    },
    onTick: (w) => {
      const now = get();
      for (const b of Object.values(w.bodies)) {
        if (b.out) continue;
        walls(b);
        if (now.step === "music") {
          // While it plays, nobody gets near the chairs.
          const [dx, dy] = [(b.x - W / 2) / 34, (b.y - H / 2) / 19];
          const d = Math.hypot(dx, dy) || 0.01;
          if (d < 1) {
            b.x = W / 2 + (dx / d) * 34;
            b.y = H / 2 + (dy / d) * 19;
          }
        } else if (now.step === "stop" && !b.fixed) {
          const n = now.chairs.findIndex((c, i) => !Object.values(get().taken).includes(i) && Math.hypot(c.x - b.x, c.y - b.y) < b.r + 1.1);
          if (n < 0) continue;
          Object.assign(b, { x: now.chairs[n].x, y: now.chairs[n].y - 0.6, vx: 0, vy: 0, jx: 0, jy: 0, fixed: true });
          sound("tick");
          const taken = { ...get().taken, [b.id]: n };
          setS({ ...get(), taken });
          if (Object.keys(taken).length >= now.chairs.length) return sit();
        }
        if (b.fixed) b.vx = b.vy = 0;
      }
    },
  });
  const sit = () => {
    const now = get();
    if (now.step !== "stop") return;
    const lost = seats.map((p) => p.id).filter((id) => !now.out.includes(id) && now.taken[id] == null);
    sound("no");
    setS({ ...now, step: "sat", lost, out: [...now.out, ...lost] });
    for (const id of lost) put(id, { out: true });
  };
  useClock(`${s.i}${s.step}`, { music: s.long, stop: 9, sat: 2.8 }[s.step], paused, () => {
    const now = get();
    if (now.step === "music") {
      sound("ready");
      return setS({ ...now, step: "stop" });
    }
    if (now.step === "stop") return sit();
    const rest = seats.filter((p) => !now.out.includes(p.id)).map((p) => p.id);
    const people = present(party).filter((p) => rest.includes(p.id)).length;
    if (rest.length <= 1 || !people) return onOver(Object.fromEntries([...now.out, ...rest].map((id, n) => [id, n + 1])), seats.filter((p) => p.bot));
    rest.forEach((id, i) => put(id, { fixed: false, when: 0 }, ring(46, 21)(null, i, rest.length)));
    setS({ ...now, i: now.i + 1, step: "music", chairs: around(less(rest.length)), taken: {}, lost: [], long: 4 + Math.random() * 8 });
  });
  useInput(party, ({ id, type }) => {
    if (type !== "leave" || !body(id) || get().out.includes(id)) return;
    put(id, { out: true });
    setS({ ...get(), out: [...get().out, id] });
  });
  const playing = s.step === "music" && !paused;
  const stop = useRef(null);
  useEffect(() => {
    if (!playing) return;
    stop.current = tune();
    return () => stop.current?.();
  }, [playing]);

  const used = Object.values(s.taken);
  usePush(party, { view: "wait", key: "chairs", field: fieldOf("chairs", seats, r, { speed: 23, grip: 9, chairs: s.chairs.map((c) => [Math.round(c.x * 10) / 10, Math.round(c.y * 10) / 10]), taken: Object.values(s.taken), inside: s.step !== "music" }), en: "Musical chairs! You're in the next game.", ar: "لعبة الكراسي! ستشارك في اللعبة القادمة." },
    Object.fromEntries(seats.filter((p) => !p.bot).map((p) => {
      const out = s.out.includes(p.id);
      const sat = s.taken[p.id] != null;
      return [p.id, { view: "joy", key: "c", out: out || sat, alarm: s.step === "stop" && !sat && !out, en: out ? "No chair! You're out." : sat ? "You have a chair!" : s.step === "stop" ? "FIND A CHAIR!" : "Walk around… 🎵", ar: out ? "بلا كرسي! خرجت." : sat ? "لديك كرسي!" : s.step === "stop" ? "ابحث عن كرسي!" : "امشِ حول الكراسي… 🎵" }];
    })));
  return (
    <div className="flex h-full flex-col items-center justify-center">
      <div key={s.step} className="party-pop mb-[0.8rem] text-[2.6rem] font-black">{s.step === "music" ? "🎵 🎶 🎵" : s.step === "stop" ? t("Find a chair!") : t("{n} left", { n: seats.length - s.out.length })}</div>
      <Field className="rounded-[2.4rem]" style={{ background: "radial-gradient(#8c2f45, #4e1a2b)", boxShadow: "inset 0 0 0 .5rem #d9b45a66" }}>
        <div className="absolute rounded-full" style={{ left: `${W / 2 - 32}rem`, top: `${H / 2 - 17}rem`, width: "64rem", height: "34rem", border: ".3rem dashed rgb(255 255 255 / .22)" }} />
        {s.chairs.map((c, i) => <span key={`${s.i}-${i}`} className="party-pop absolute text-[4.8rem] leading-none" style={{ left: `${c.x - 2.4}rem`, top: `${c.y - 2.4}rem`, animationDelay: `${i * 30}ms`, opacity: used.includes(i) ? 0.75 : 1 }}>🪑</span>)}
        {seats.map((p) => <Puck key={p.id} p={p} r={r} refs={refs} out={s.out.includes(p.id)} color={s.taken[p.id] != null ? "#4ee08a" : null} />)}
      </Field>
    </div>
  );
}
