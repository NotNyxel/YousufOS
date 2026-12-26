// Paint the floor: everything you walk over takes your colour. Most floor wins.
import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Field, Puck } from "./Arena";
import { H, W, aim, fieldOf, ring, sizeFor, useArena, useSeats, walls } from "./engine";
import { colorOf, live, say, sound, useClock, useLive, usePush } from "./kit";

const [LONG, K] = [70, 3]; // seconds; dots to a rem
const [CW, CH] = [W * K, H * K];
const TEAMS = [{ en: "Red", ar: "الأحمر", color: "#e5484d" }, { en: "Blue", ar: "الأزرق", color: "#2f7de1" }, { en: "Green", ar: "الأخضر", color: "#2f9e6e" }, { en: "Yellow", ar: "الأصفر", color: "#e3a51c" }];
export default function Paint({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  // Up to eight, each for themselves; more than that are four teams.
  const seats = useSeats(party, lang, (l) => (l.length > 8 ? l.map((p, i) => ({ ...p, team: i % 4 })) : l));
  const teams = seats[0].team != null;
  const [groups] = useState(() => (teams ? TEAMS.map((g, i) => ({ ...g, ids: seats.filter((p) => p.team === i).map((p) => p.id) })) : seats.map((p) => ({ en: p.name, ar: p.name, color: colorOf(p), ids: [p.id] }))));
  const r = sizeFor(seats.length) * 0.9;
  const [s, setS] = useLive({ share: groups.map(() => 0) });
  const canvas = useRef(null);
  const floor = useRef(null);
  if (floor.current == null) floor.current = { own: new Uint8Array(CW * CH), n: groups.map(() => 0) };
  const splash = (b, size) => {
    const c = canvas.current?.getContext("2d");
    const g = groups.findIndex((x) => x.ids.includes(b.id));
    if (!c || g < 0) return;
    const { own, n } = floor.current;
    const [cx, cy, q] = [b.x * K, b.y * K, size * K];
    c.fillStyle = groups[g].color;
    for (let y = Math.max(0, Math.ceil(cy - q)); y < Math.min(CH, cy + q); y++) {
      const w = Math.sqrt(Math.max(0, q * q - (y - cy) * (y - cy)));
      const from = Math.max(0, Math.round(cx - w));
      const to = Math.min(CW, Math.round(cx + w));
      if (to <= from) continue;
      c.fillRect(from, y, to - from, 1);
      for (let i = y * CW + from; i < y * CW + to; i++)
        if (own[i] !== g + 1) {
          if (own[i]) n[own[i] - 1]--;
          own[i] = g + 1;
          n[g]++;
        }
    }
  };
  const { refs } = useArena({
    party, paused, on: true, seats, place: ring(42, 19), r, speed: 25, grip: 8,
    onAct: (b, w) => {
      if (w.t < (b.next || 0)) return;
      b.next = w.t + 6;
      sound("hit");
      splash(b, 7.5);
      live.log({ i: seats.findIndex((p) => p.id === b.id), x: Math.round(b.x * 10) / 10, y: Math.round(b.y * 10) / 10, r: 7.5 });
    },
    think: (b, w) => {
      if (w.t > (b.turn || 0)) {
        b.turn = w.t + 0.8 + Math.random();
        // Somewhere that isn't theirs yet.
        const g = groups.findIndex((x) => x.ids.includes(b.id)) + 1;
        b.goal = Array.from({ length: 6 }, () => [4 + Math.random() * (W - 8), 4 + Math.random() * (H - 8)]).find(([x, y]) => floor.current.own[Math.floor(y * K) * CW + Math.floor(x * K)] !== g) || [W / 2, H / 2];
      }
      aim(b, ...b.goal, 0.8);
    },
    onTick: (w) => {
      for (const b of Object.values(w.bodies)) {
        walls(b);
        splash(b, b.r + 0.5);
      }
    },
  });
  useEffect(() => {
    sound("go");
    const id = setInterval(() => setS({ share: floor.current.n.map((n) => (n / (CW * CH)) * 100) }), 400);
    // The whole floor now and then, for a phone that came late or missed a bit.
    const all = setInterval(() => canvas.current && live.log({ map: canvas.current.toDataURL("image/png") }), 5000);
    return () => {
      clearInterval(id);
      clearInterval(all);
    };
  }, [setS]);
  const left = useClock("paint", LONG, paused, () => {
    const { n } = floor.current;
    const points = Object.fromEntries(groups.flatMap((g, i) => g.ids.map((id) => [id, n[i]])));
    const k = n.indexOf(Math.max(...n));
    onOver(points, seats.filter((p) => p.bot), teams ? { en: `${TEAMS[k].en} team won!`, ar: `فاز الفريق ${TEAMS[k].ar}!` } : null);
  });
  const soon = Math.ceil(left) <= 5 ? Math.ceil(left) : 0;
  useEffect(() => {
    if (soon) sound("tick");
  }, [soon]);
  const order = s.share.map((v, i) => ({ v, g: groups[i] })).sort((a, b) => b.v - a.v);
  usePush(party, { view: "wait", key: "paint", seconds: LONG, field: fieldOf("paint", teams ? seats.map((p) => ({ ...p, tint: TEAMS[p.team].color })) : seats, r, { speed: 25, grip: 8 }), en: "They're painting the floor. You're in the next game.", ar: "يلوّنون الأرض. ستشارك في اللعبة القادمة." },
    Object.fromEntries(seats.filter((p) => !p.bot).map((p) => [p.id, { view: "joy", key: "p", color: teams ? TEAMS[p.team].color : null, act: { en: "Splash!", ar: "رشّة!" }, wait: 6, en: teams ? `${TEAMS[p.team].en} team: paint everything!` : "Paint everything your colour!", ar: teams ? `الفريق ${TEAMS[p.team].ar}: لوّنوا كل شيء!` : "لوّن كل شيء بلونك!" }])));
  return (
    <div className="flex h-full flex-col items-center justify-center">
      <div className="mb-[1rem] flex w-[110rem] items-center gap-[1.6rem]">
        <div dir="ltr" className="flex h-[3.4rem] flex-1 overflow-hidden rounded-full bg-white/12">
          {groups.map((g, i) => <div key={g.en + i} data-share={Math.round(s.share[i])} className="flex items-center justify-center overflow-hidden text-[1.4rem] font-extrabold" style={{ width: `${s.share[i]}%`, background: g.color, transition: "width 400ms linear" }}>{s.share[i] > 6 && `${Math.round(s.share[i])}%`}</div>)}
        </div>
        <span className="w-[16rem] truncate text-[1.7rem] font-bold">{order[0].v > 0 && <>👑 <bdi>{say(order[0].g, lang)}</bdi></>}</span>
        <span className={`tabular w-[6rem] text-end text-[2.8rem] font-black ${soon ? "text-accent" : ""}`} title={t("Time left")}>{Math.ceil(left)}</span>
      </div>
      <Field className="overflow-hidden rounded-[1.6rem]" style={{ background: "#e9e4d8" }}>
        <canvas ref={(el) => {
          canvas.current = el;
          el?.getContext("2d", { willReadFrequently: true });
        }} width={CW} height={CH} className="absolute inset-0 h-full w-full" />
        {seats.map((p) => <Puck key={p.id} p={teams ? { ...p, tint: TEAMS[p.team].color } : p} r={r} refs={refs} />)}
      </Field>
    </div>
  );
}
