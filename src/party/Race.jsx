import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { sound, useClock, useInput, usePush } from "./kit";

const LONG = 130; // steps to the end
const BOTS = [["Barq", "برق"], ["Reeh", "ريح"]];

export default function Race({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  // With one phone, two camels of the TV run too.
  const [bots] = useState(() => (party.players.length > 1 ? [] : BOTS.map(([en, ar], i) => ({ id: `bot${i}`, name: lang === "ar" ? ar : en, face: "🤖", color: 4 + i, bot: 5.6 + Math.random() * 2.4 }))));
  const [grid] = useState(() => [...party.players, ...bots]);
  const riders = grid.map((r) => party.players.find((p) => p.id === r.id) || r);
  const [go, setGo] = useState(false);
  const [places, setPlaces] = useState([]);
  const [steps, setSteps] = useState({});
  const run = useRef({ steps: {}, at: {}, done: [] });

  const ready = useClock("ready", 1, paused, () => {
    sound("go");
    run.current.start = performance.now();
    setGo(true);
  });
  const count = Math.ceil(ready) - 1;
  useEffect(() => {
    if (!go && count > 0) sound("ready");
  }, [count, go]);

  const add = (id, n) => {
    const r = run.current;
    if (r.done.includes(id)) return;
    r.steps[id] = Math.min(LONG, (r.steps[id] || 0) + n);
    if (r.steps[id] >= LONG) {
      r.done = [...r.done, id];
      if (r.done.length === 1) sound("win");
      setPlaces(r.done);
    }
  };
  useInput(party, ({ id, type, data }) => {
    if (type !== "run" || !go || paused || !riders.some((p) => p.id === id)) return;
    // The phone says how many steps it has taken altogether, so it doesn't matter
    // if some of its messages are late, together or lost. Nobody's thumbs do more than 15 a second.
    const r = run.current;
    r.start ??= performance.now();
    const most = Math.ceil(((performance.now() - r.start) / 1000 + 0.6) * 15);
    const total = Math.max(0, Math.min(+data || 0, most));
    add(id, Math.max(0, total - (r.steps[id] || 0)));
  });
  const adding = useRef(add);
  useEffect(() => {
    adding.current = add;
  });
  useEffect(() => {
    if (!go || paused) return;
    const id = setInterval(() => {
      for (const b of bots) adding.current(b.id, (b.bot + Math.random() * 3 - 1.5) * 0.2);
      setSteps({ ...run.current.steps });
    }, 200);
    return () => clearInterval(id);
  }, [go, paused, bots]);
  const finished = places.length >= Math.max(1, riders.length - 1);
  const end = () => {
    const order = [...places, ...riders.map((p) => p.id).filter((id) => !places.includes(id)).sort((a, b) => (run.current.steps[b] || 0) - (run.current.steps[a] || 0))];
    onOver(Object.fromEntries(order.map((id, i) => [id, riders.length - i])), bots);
  };
  useClock(`end${places.length > 0}${finished}`, finished ? 2.5 : places.length ? 9 : go ? 90 : 0, paused, end);

  usePush(party, { view: "run", key: "run", go, count: go ? 0 : Math.max(0, count) }, Object.fromEntries(party.players.map((p) => [p.id, riders.some((r) => r.id === p.id) ? { place: places.indexOf(p.id) + 1 } : { view: "wait", en: "A race is on. You're in the next one.", ar: "السباق جارٍ. ستشارك في السباق القادم." }])));
  const tall = Math.min(12, 54 / riders.length);
  return (
    <div dir="ltr" className="relative flex h-full flex-col justify-center">
      <div className="overflow-hidden rounded-[1.6rem]" style={{ background: "linear-gradient(#e9c48d,#d3a263)" }}>
        {riders.map((p, i) => {
          const x = (steps[p.id] || 0) / LONG;
          const place = places.indexOf(p.id);
          return (
            <div key={p.id} data-lane={p.id} className="relative" style={{ height: `${tall}rem`, borderTop: i ? "0.16rem dashed rgb(255 255 255 / .55)" : 0 }}>
              <div className="absolute inset-y-0 right-[7rem] w-[2.4rem]" style={{ background: "repeating-conic-gradient(#fff 0 25%,#222 0 50%) 0 0/1.2rem 1.2rem" }} />
              <span dir="auto" className="absolute left-[1.2rem] top-1/2 w-[13rem] -translate-y-1/2 truncate text-left text-[1.6rem] font-extrabold text-[#5b3a17]/60">{p.name}</span>
              <div className="absolute inset-y-0 flex items-center" style={{ left: "14rem", width: "calc(100% - 31rem)", transform: `translateX(${x * 100}%)`, transition: "transform 220ms linear" }}>
                <div className="relative" style={{ fontSize: `${tall * 0.72}rem`, lineHeight: 1 }}>
                  <span className={`block ${go && place < 0 && x > 0 ? "race-run" : ""}`}><span className="block -scale-x-100">🐪</span></span>
                  <span className="absolute -top-[8%] left-[24%]"><Face p={p} size={tall * 0.36} className="ring-[0.2rem] ring-white" /></span>
                </div>
              </div>
              {place >= 0 && <span className="absolute right-[1.4rem] top-1/2 -translate-y-1/2 text-[3.4rem]">{["🥇", "🥈", "🥉"][place] || place + 1}</span>}
            </div>
          );
        })}
      </div>
      {!go && <div className="absolute inset-0 flex items-center justify-center"><span key={count} className="fade-up text-[20rem] font-black text-white" style={{ textShadow: "0 0.8rem 4rem #000" }}>{count > 0 ? count : t("Go!")}</span></div>}
      <div className="mt-[1.6rem] text-center text-[1.6rem] text-white/75" dir="auto">{t("Tap left, right, left, right as fast as you can")}</div>
    </div>
  );
}
