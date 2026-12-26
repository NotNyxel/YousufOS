// Camel race: the camels run by themselves; everyone jumps over what's in the
// way. A jump at just the right moment gives a sprint, a bush costs time.
import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { colorOf, live, present, sound, useClock, useInput, usePush } from "./kit";

const [LONG, SPEED, AIR] = [560, 13.5, 0.72]; // rem to the finish, rem a second, seconds in the air
const LATE = 0.3; // a press may still be on its way when the bush is reached
const BOTS = [["Barq", "برق"], ["Reeh", "ريح"]];
const THINGS = ["🌵", "🪨", "🌿", "🌵"];
function track() {
  const out = [];
  let at = 34;
  while (at < LONG - 22) {
    out.push({ at, e: THINGS[Math.floor(Math.random() * THINGS.length)] });
    // Closer together towards the end.
    at += 17 + Math.random() * 14 - (at / LONG) * 5;
  }
  return out;
}
export default function Race({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [grid] = useState(() => {
    const list = present(party);
    return [...list, ...(list.length > 1 ? [] : BOTS.map(([en, ar], i) => ({ id: `bot${i}`, name: lang === "ar" ? ar : en, face: "🤖", color: 4 + i, bot: 0.78 + i * 0.1 })))];
  });
  const riders = grid.map((r) => party.players.find((p) => p.id === r.id) || r);
  const [bushes] = useState(track);
  const [places, setPlaces] = useState([]);
  const [falls, setFalls] = useState({});
  const run = useRef(null);
  const els = useRef({});

  useInput(party, ({ id, type, data }) => {
    const c = run.current?.[id];
    if (type !== "jump" || !c || paused) return;
    // When it was pressed, by the TV's clock: the way here doesn't count (up to a point).
    const ago = Math.max(0, Math.min(LATE, (Date.now() - (+data?.at || Date.now())) / 1000));
    if (c.t - ago < c.up + AIR * 0.92 || c.t < c.down) return;
    c.up = c.t - ago;
  });
  useEffect(() => {
    if (!run.current) run.current = Object.fromEntries(grid.map((p) => [p.id, { t: 0, x: 0, up: -9, down: 0, fast: 0, next: 0, bot: p.bot, plan: null, end: 0 }]));
    if (paused) return;
    let raf = 0;
    let last = performance.now();
    let sent = 0;
    const done = Object.entries(run.current).filter(([, c]) => c.end).sort((a, b) => a[1].end - b[1].end).map(([id]) => id);
    const frame = (now) => {
      raf = requestAnimationFrame(frame);
      const dt = Math.min(0.1, (now - last) / 1000);
      last = now;
      const all = Object.entries(run.current);
      for (const [id, c] of all) {
        c.t += dt;
        if (c.end) continue;
        const v = SPEED * (c.t < c.down ? 0.3 : c.t < c.fast ? 1.32 : 1);
        c.x += v * dt;
        // The time each bush was reached is noted; judged a moment later, when presses have come in.
        const b = bushes[c.next];
        if (b && c.x >= b.at && !c.at) c.at = c.t;
        if (c.bot && b && c.plan !== c.next && b.at - c.x < v * 0.36) {
          c.plan = c.next;
          if (Math.random() < c.bot) c.up = c.t;
        }
        if (c.at && c.t - c.at >= (c.bot ? 0.05 : LATE * 0.7)) {
          const air = c.at - c.up;
          if (air >= 0.02 && air <= AIR * 0.94) {
            if (Math.abs(air - AIR / 2) < 0.12) c.fast = c.t + 1.1;
          } else {
            c.down = c.t + 0.9;
            c.fast = 0;
            setFalls((f) => ({ ...f, [id]: (f[id] || 0) + 1 }));
          }
          c.at = 0;
          c.next++;
        }
        if (c.x >= LONG) {
          c.x = LONG;
          c.end = now;
          done.push(id);
          if (done.length === 1) sound("win");
          setPlaces([...done]);
        }
      }
      if (now - sent >= 45) {
        sent = now;
        live.frame({ t: Date.now(), r: all.map(([, c]) => [Math.round(c.x * 100) / 100, c.end ? 0 : SPEED * (c.t < c.down ? 0.3 : c.t < c.fast ? 1.32 : 1), c.t < c.down ? 1 : c.t < c.fast ? 2 : 0]) });
      }
      const first = Math.max(...all.map(([, c]) => c.x));
      for (const [id, c] of all) {
        const el = els.current[id];
        if (!el?.camel || !el.road) continue;
        const x = Math.max(9, 58 - (first - c.x) * 0.8);
        const p = (c.t - c.up) / AIR;
        const y = p > 0 && p < 1 ? -4 * p * (1 - p) : 0;
        el.camel.style.transform = `translate(${x.toFixed(2)}rem,${(y * el.h * 0.34).toFixed(2)}rem) rotate(${c.t < c.down ? 14 : y ? -8 * (1 - 2 * p) : 0}deg)`;
        el.road.style.transform = `translateX(${(x + el.h * 0.36 - c.x).toFixed(2)}rem)`;
        el.camel.dataset.fast = c.t < c.fast ? "1" : "";
      }
    };
    raf = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(raf);
  }, [grid, bushes, paused]);
  useEffect(() => {
    live.reset();
    sound("go");
  }, []);
  const finished = places.length >= Math.max(1, riders.length - 1);
  const end = () => {
    const rest = riders.map((p) => p.id).filter((id) => !places.includes(id)).sort((a, b) => run.current[b].x - run.current[a].x);
    onOver(Object.fromEntries([...places, ...rest].map((id, i) => [id, riders.length - i])), grid.filter((p) => p.bot));
  };
  useClock(`end${places.length > 0}${finished}`, finished ? 2.5 : places.length ? 9 : 100, paused, end);
  usePush(party, { view: "wait", key: "race", race: { long: LONG, air: AIR, bushes: bushes.map((b) => [Math.round(b.at * 10) / 10, b.e]), who: riders.map((p) => ({ id: p.id, face: p.face, color: colorOf(p) })) }, en: "A race is on. You're in the next one.", ar: "السباق جارٍ. ستشارك في السباق القادم." },
    Object.fromEntries(riders.filter((p) => !p.bot).map((p) => [p.id, { view: "jump", key: "race", fell: falls[p.id] || 0, place: places.indexOf(p.id) + 1 }])));
  const tall = Math.min(13, 54 / riders.length);
  return (
    <div dir="ltr" className="relative flex h-full flex-col justify-center">
      <div className="overflow-hidden rounded-[1.6rem]" style={{ background: "linear-gradient(#efcf98,#d3a263)" }}>
        {riders.map((p, i) => {
          const place = places.indexOf(p.id);
          return (
            <div key={p.id} data-lane={p.id} className="relative overflow-hidden" style={{ height: `${tall}rem`, borderTop: i ? "0.16rem dashed rgb(255 255 255 / .55)" : 0 }}>
              <div data-glide ref={(el) => ((els.current[p.id] ||= {}).road = el)} className="absolute bottom-[8%] left-0" style={{ willChange: "transform" }}>
                {bushes.map((b) => <span key={b.at} className="absolute bottom-0 -translate-x-1/2 leading-none" style={{ left: `${b.at}rem`, fontSize: `${tall * 0.34}rem` }}>{b.e}</span>)}
                <span className="absolute bottom-[-10rem] w-[2.4rem]" style={{ left: `${LONG}rem`, height: "30rem", background: "repeating-conic-gradient(#fff 0 25%,#222 0 50%) 0 0/1.2rem 1.2rem" }} />
              </div>
              <div data-glide ref={(el) => Object.assign((els.current[p.id] ||= {}), { camel: el, h: tall })} className="race-camel absolute bottom-[6%] left-0" style={{ fontSize: `${tall * 0.6}rem`, lineHeight: 1, willChange: "transform" }}>
                <span className="block -scale-x-100">🐪</span>
                <span className="absolute -top-[14%] left-[22%]"><Face p={p} size={tall * 0.32} className="ring-[0.2rem] ring-white" /></span>
              </div>
              <span dir="auto" className="absolute start-[1.2rem] top-[8%] max-w-[16rem] truncate rounded-full bg-black/30 px-[0.9rem] font-extrabold" style={{ fontSize: `${Math.max(1, Math.min(1.5, tall * 0.18))}rem` }}>{p.name}</span>
              {place >= 0 && <span className="party-pop absolute right-[1.4rem] top-1/2 -mt-[2rem] text-[3.4rem]">{["🥇", "🥈", "🥉"][place] || place + 1}</span>}
            </div>
          );
        })}
      </div>
      <div className="mt-[1.6rem] text-center text-[1.6rem] text-white/75" dir="auto">{t("Jump at the right moment. A perfect jump gives a sprint!")}</div>
    </div>
  );
}
