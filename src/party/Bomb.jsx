// Pass the bomb: touch someone to give it away before it goes off.
import { useEffect, useRef } from "react";
import { useI18n } from "../lib/settings-store";
import { Field, Puck } from "./Arena";
import { H, W, aim, fieldOf, ring, sizeFor, useArena, useSeats, walls } from "./engine";
import { present, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";

const fuse = (left) => 9 + Math.random() * 9 + Math.min(4, left * 0.4);
export default function Bomb({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const seats = useSeats(party, lang);
  const r = sizeFor(seats.length);
  // A big party has more than one.
  const arm = (alive) => shuffle(alive).slice(0, Math.max(1, Math.floor(alive.length / 6)));
  const [s, setS, get] = useLive(() => ({ i: 0, step: "go", out: [], bombs: arm(seats.map((p) => p.id)), long: fuse(seats.length) }));
  const alive = seats.filter((p) => !s.out.includes(p.id));
  const { put, body, refs } = useArena({
    party, paused, on: s.step === "go", seats, place: ring(34, 18), r, speed: 21, grip: 8,
    think: (b, w) => {
      const now = get();
      const has = now.bombs.includes(b.id);
      const others = Object.values(w.bodies).filter((o) => o !== b && !o.out && now.bombs.includes(o.id) !== has);
      const near = others.sort((a, c) => Math.hypot(a.x - b.x, a.y - b.y) - Math.hypot(c.x - b.x, c.y - b.y))[0];
      if (!near) return (b.jx = b.jy = 0);
      if (has) return aim(b, near.x, near.y, 0.9);
      if (Math.hypot(near.x - b.x, near.y - b.y) > 24) return (b.jx = b.jy = 0);
      // Away from it, but not into a corner.
      aim(b, 2 * b.x - near.x + (W / 2 - b.x) * 0.7, 2 * b.y - near.y + (H / 2 - b.y) * 0.9, 0.85);
    },
    onFrame: () => ({ bombs: get().step === "go" ? seats.flatMap((p, i) => (get().bombs.includes(p.id) ? [i] : [])) : [] }),
    onTick: (w) => {
      const { bombs } = get();
      for (const b of Object.values(w.bodies)) {
        walls(b);
        b.fast = bombs.includes(b.id) ? 1.16 : 1;
      }
    },
    onTouch: (a, b, w) => {
      const now = get();
      if (now.step !== "go") return;
      const [x, y] = [now.bombs.includes(a.id), now.bombs.includes(b.id)];
      if (x === y) return;
      const [from, to] = x ? [a, b] : [b, a];
      if (w.t < (from.since || 0) + 0.7 || w.t < (to.safe || 0)) return;
      to.since = w.t;
      from.safe = w.t + 1.2; // not straight back
      sound("hit");
      setS({ ...now, bombs: now.bombs.map((id) => (id === from.id ? to.id : id)) });
    },
  });
  const drop = (ids) => {
    const now = get();
    const out = [...now.out, ...ids.filter((id) => !now.out.includes(id))];
    for (const id of ids) put(id, { out: true });
    sound("no");
    setS({ ...now, step: "boom", out, hit: ids });
  };
  const left = useClock(`${s.i}${s.step}`, s.step === "go" ? s.long : 2.6, paused, () => {
    const now = get();
    if (now.step === "go") return drop(now.bombs);
    const rest = seats.filter((p) => !now.out.includes(p.id)).map((p) => p.id);
    const people = present(party).filter((p) => rest.includes(p.id)).length;
    if (rest.length <= 1 || !people) return onOver(Object.fromEntries([...now.out, ...rest].map((id, n) => [id, n + 1])), seats.filter((p) => p.bot));
    for (const id of rest) put(id, { since: 0 });
    sound("go");
    setS({ ...now, i: now.i + 1, step: "go", bombs: arm(rest), long: fuse(rest.length), hit: [] });
  });
  useInput(party, ({ id, type }) => {
    if (type !== "leave" || !body(id) || get().out.includes(id)) return;
    put(id, { out: true });
    const now = get();
    const rest = seats.filter((p) => p.id !== id && !now.out.includes(p.id) && !now.bombs.includes(p.id)).map((p) => p.id);
    setS({ ...now, out: [...now.out, id], bombs: now.bombs.map((b) => (b === id ? rest[0] || b : b)) });
  });
  // It ticks faster and faster, but nobody sees how long is left.
  const quick = s.step === "go" && left < 4 ? 2 : s.step === "go" && left < 8 ? 1 : 0;
  const beat = useRef(0);
  useEffect(() => {
    if (s.step !== "go" || paused) return;
    beat.current = setInterval(() => sound("tick"), [800, 420, 200][quick]);
    return () => clearInterval(beat.current);
  }, [quick, s.step, paused]);

  usePush(party, { view: "wait", key: "bomb", field: fieldOf("bomb", seats, r, { speed: 21, grip: 8 }), en: "The bomb is going round! You're in the next game.", ar: "القنبلة تدور! ستشارك في اللعبة القادمة." },
    Object.fromEntries(seats.filter((p) => !p.bot).map((p) => {
      const has = s.bombs.includes(p.id) && s.step === "go";
      const out = s.out.includes(p.id);
      return [p.id, { view: "joy", key: "b", out, alarm: has, en: out ? "Boom! You're out." : has ? "You have the bomb! Touch someone!" : "Run from the bomb!", ar: out ? "بوم! خرجت من اللعبة." : has ? "القنبلة معك! المس أحداً!" : "اهرب من القنبلة!" }];
    })));
  return (
    <div className="flex h-full flex-col items-center justify-center">
      <div className="mb-[0.8rem] text-[2rem] font-bold">{s.step === "boom" ? "💥" : t("{n} left", { n: alive.length })}</div>
      <Field className="rounded-[2.4rem]" style={{ background: "radial-gradient(#5b3a63, #33203f)", boxShadow: "inset 0 0 0 .5rem rgb(255 255 255 / .14)" }}>
        {seats.map((p) => {
          const has = s.bombs.includes(p.id) && s.step === "go";
          return <Puck key={p.id} p={p} r={r} refs={refs} out={s.out.includes(p.id)} gone="scale(3)" color={has ? "#ff5a3c" : null} extra={<>{has && <span className={`absolute left-1/2 ${["bomb-1", "bomb-2", "bomb-3"][quick]}`} style={{ top: `${-r * 1.7}rem`, marginLeft: `${-r * 0.95}rem`, fontSize: `${r * 1.5}rem`, lineHeight: 1 }}>💣</span>}</>} />;
        })}
        {s.step === "boom" && (s.hit || []).map((id) => <Boom key={id} id={id} at={body} />)}
      </Field>
    </div>
  );
}
function Boom({ id, at }) {
  const el = useRef(null);
  useEffect(() => {
    const b = at(id);
    if (el.current) el.current.style.transform = `translate(${b.x}rem,${b.y}rem)`;
  }, [id, at]);
  return <div ref={el} className="absolute left-0 top-0"><span className="boom absolute text-[14rem] leading-none" style={{ left: "-7rem", top: "-7rem" }}>💥</span></div>;
}
