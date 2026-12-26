// Football: two teams, one ball, everyone on the pitch.
import { useEffect } from "react";
import { useI18n } from "../lib/settings-store";
import { Field, Puck } from "./Arena";
import { H, W, aim, fieldOf, sizeFor, useArena, useSeats, walls } from "./engine";
import { say, sound, useClock, useLive, usePush } from "./kit";
import { shuffle } from "./questions";

const TEAMS = [{ en: "Red", ar: "الأحمر", color: "#ff5a63" }, { en: "Blue", ar: "الأزرق", color: "#4a9bff" }];
const [LONG, EXTRA, GOAL, BALL] = [120, 45, 17, 1.5]; // seconds, golden goal, how wide the goal is
export default function Football({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const seats = useSeats(party, lang, (list) => {
    const l = shuffle(list).map((p, i) => ({ ...p, team: i % 2 }));
    if (l.length % 2) l.push({ id: "bot9", name: lang === "ar" ? "برق" : "Barq", face: "🤖", color: 7, team: 1, bot: true });
    return l;
  });
  const r = Math.min(2.5, sizeFor(seats.length));
  const place = (p, i, n) => {
    const row = Math.floor(i / 2);
    const rows = Math.max(1, Math.ceil(n / 2));
    const x = 14 + (row % 3) * 11;
    return { x: p.team ? W - x : x, y: (H * (row + 1)) / (rows + 1) };
  };
  const [s, setS, get] = useLive({ step: "go", goals: [0, 0], n: 0, half: 1 });
  const kick = (b, w) => {
    const { ball } = w;
    const d = Math.hypot(ball.x - b.x, ball.y - b.y);
    if (d > b.r + BALL + 1.8 || w.t < (b.next || 0)) return;
    b.next = w.t + 0.35;
    // Where the stick points, and a little where the ball already is.
    const j = Math.hypot(b.jx, b.jy);
    const [dx, dy] = [(ball.x - b.x) / d + (j ? (b.jx / j) * 1.4 : 0), (ball.y - b.y) / d + (j ? (b.jy / j) * 1.4 : 0)];
    const k = Math.hypot(dx, dy) || 1;
    ball.vx = (dx / k) * 52;
    ball.vy = (dy / k) * 52;
    sound("tick");
  };
  const { put, refs } = useArena({
    party, paused, on: s.step === "go", seats, place, r, speed: 20, grip: 7, bounce: 0.3,
    onAct: kick,
    onFrame: (w) => ({ ball: w.ball ? [w.ball.x, w.ball.y, w.ball.vx, w.ball.vy].map((n) => Math.round(n * 100) / 100) : null }),
    think: (b, w) => {
      const { ball } = w;
      const to = b.team ? 0 : W;
      const mates = Object.values(w.bodies).filter((o) => o.team === b.team);
      const first = mates.sort((a, c) => Math.hypot(a.x - ball.x, a.y - ball.y) - Math.hypot(c.x - ball.x, c.y - ball.y))[0] === b;
      if (!first) return aim(b, (ball.x + (b.team ? W : 0)) / 2, (ball.y + H / 2) / 2, 0.7);
      // Get behind the ball, then through it towards the goal.
      const a = Math.atan2(H / 2 - ball.y, to - ball.x);
      const [x, y] = [ball.x - Math.cos(a) * (b.r + BALL), ball.y - Math.sin(a) * (b.r + BALL)];
      if (Math.hypot(x - b.x, y - b.y) > 1.6) return aim(b, x, y, 0.8);
      aim(b, to, H / 2, 0.8);
      if (Math.abs(ball.x - to) < 45 && Math.random() < 0.06) kick(b, w);
    },
    onTick: (w, dt) => {
      const ball = (w.ball ||= { x: W / 2, y: H / 2, vx: 0, vy: 0, turn: 0 });
      ball.vx *= 1 - 0.75 * dt;
      ball.vy *= 1 - 0.75 * dt;
      ball.x += ball.vx * dt;
      ball.y += ball.vy * dt;
      ball.turn += ball.vx * dt * 26;
      const mouth = Math.abs(ball.y - H / 2) < GOAL / 2 - BALL * 0.4;
      if (ball.y < BALL) { ball.y = BALL; ball.vy = Math.abs(ball.vy) * 0.8; }
      if (ball.y > H - BALL) { ball.y = H - BALL; ball.vy = -Math.abs(ball.vy) * 0.8; }
      if (!mouth && ball.x < BALL) { ball.x = BALL; ball.vx = Math.abs(ball.vx) * 0.8; }
      if (!mouth && ball.x > W - BALL) { ball.x = W - BALL; ball.vx = -Math.abs(ball.vx) * 0.8; }
      if (get().step === "go" && (ball.x < -BALL || ball.x > W + BALL)) goal(ball.x < 0 ? 1 : 0);
      if (ball.x < -3 || ball.x > W + 3) ball.vx = ball.vy = 0;
      for (const b of Object.values(w.bodies)) {
        walls(b);
        const [dx, dy] = [ball.x - b.x, ball.y - b.y];
        const d = Math.hypot(dx, dy) || 0.01;
        if (d >= b.r + BALL) continue;
        const [nx, ny] = [dx / d, dy / d];
        ball.x = b.x + nx * (b.r + BALL);
        ball.y = b.y + ny * (b.r + BALL);
        const hit = (b.vx - ball.vx) * nx + (b.vy - ball.vy) * ny;
        if (hit > 0) {
          ball.vx += nx * hit * 1.25;
          ball.vy += ny * hit * 1.25;
        }
      }
    },
  });
  const goal = (k) => {
    const now = get();
    sound("win");
    setS({ ...now, step: "goal", last: k, goals: now.goals.map((n, i) => n + (i === k)) });
  };
  const end = () => {
    const [a, b] = get().goals;
    const bots = seats.filter((p) => p.bot);
    if (a === b) return onOver(Object.fromEntries(seats.map((p) => [p.id, 1])), bots, { en: "It's a draw!", ar: "تعادل!" });
    const k = a > b ? 0 : 1;
    onOver(Object.fromEntries(seats.map((p) => [p.id, p.team === k ? 2 : 1])), bots, { en: `${TEAMS[k].en} team won ${Math.max(a, b)}–${Math.min(a, b)}!`, ar: `فاز الفريق ${TEAMS[k].ar} ${Math.max(a, b)}–${Math.min(a, b)}!` });
  };
  // The clock runs on while a goal is celebrated.
  const left = useClock(`half${s.half}`, s.half === 1 ? LONG : EXTRA, paused, () => {
    const now = get();
    if (now.goals[0] !== now.goals[1] || now.half > 1) return end();
    sound("ready");
    setS({ ...now, half: 2 });
  });
  useClock(`goal${s.n}${s.step}`, s.step === "goal" ? 2.4 : 0, paused, () => {
    const now = get();
    if (now.half > 1) return end();
    put("ball", { x: W / 2, y: H / 2, vx: 0, vy: 0 });
    seats.forEach((p, i) => put(p.id, { vx: 0, vy: 0 }, place(p, i, seats.length)));
    setS({ ...now, step: "go", n: now.n + 1 });
  });
  useEffect(() => sound("go"), []);
  usePush(party, { view: "wait", key: "football", field: fieldOf("football", seats.map((p) => ({ ...p, tint: TEAMS[p.team].color })), r, { speed: 20, goal: GOAL, ball: BALL, goals: s.goals, teams: TEAMS.map((x) => x.color) }), seconds: s.half === 1 ? LONG : EXTRA, en: "A match is on. You're in the next one.", ar: "المباراة جارية. ستشارك في القادمة." },
    Object.fromEntries(seats.filter((p) => !p.bot).map((p) => [p.id, { view: "joy", key: "f", color: TEAMS[p.team].color, act: { en: "Kick!", ar: "سدّد!" }, wait: 0.35, en: s.step === "goal" ? (s.last === p.team ? "GOAL!" : "They scored") : `${TEAMS[p.team].en} team: score ${p.team ? "on the left" : "on the right"}`, ar: s.step === "goal" ? (s.last === p.team ? "هدف!" : "سجّلوا هدفاً") : `الفريق ${TEAMS[p.team].ar}: سجّل ${p.team ? "في اليسار" : "في اليمين"}` }])));
  const line = { border: "0.25rem solid rgb(255 255 255 / .5)" };
  const mouth = (k) => <div className="absolute" style={{ [k ? "right" : "left"]: "-2.6rem", top: `${(H - GOAL) / 2}rem`, width: "2.8rem", height: `${GOAL}rem`, border: `.5rem solid ${TEAMS[k].color}`, [k ? "borderLeft" : "borderRight"]: 0, borderRadius: k ? "0 .8rem .8rem 0" : ".8rem 0 0 .8rem", background: "repeating-linear-gradient(45deg,#ffffff2e 0 .2rem,transparent .2rem .8rem)" }} />;
  return (
    <div className="flex h-full flex-col items-center justify-center" dir="ltr">
      <div className="mb-[0.6rem] flex items-center gap-[2.4rem] text-[3rem] font-black">
        <span style={{ color: TEAMS[0].color }}>{say(TEAMS[0], lang)} <b data-goals className="tabular">{s.goals[0]}</b></span>
        <span className="tabular w-[14rem] rounded-full bg-white/12 text-center text-[2rem] leading-[3.4rem]">{s.half > 1 ? t("Golden goal") : `${Math.floor(Math.ceil(left) / 60)}:${String(Math.ceil(left) % 60).padStart(2, "0")}`}</span>
        <span style={{ color: TEAMS[1].color }}><b className="tabular">{s.goals[1]}</b> {say(TEAMS[1], lang)}</span>
      </div>
      <div style={{ width: `${W}rem`, transform: "scale(.955)", transformOrigin: "50% 0" }}>
        <Field className="rounded-[1rem]" style={{ background: "repeating-linear-gradient(90deg,#2e8b4f 0 11rem,#287e47 11rem 22rem)", ...line }}>
          <div className="absolute inset-y-0" style={{ left: `${W / 2 - 0.35}rem`, borderLeft: line.border }} />
          <div className="absolute rounded-full" style={{ left: `${W / 2 - 8.25}rem`, top: `${H / 2 - 8.25}rem`, width: "16rem", height: "16rem", ...line }} />
          {[0, 1].map((k) => <div key={k} className="absolute" style={{ [k ? "right" : "left"]: 0, top: `${(H - 28) / 2}rem`, width: "13rem", height: "28rem", ...line }} />)}
          {mouth(0)}{mouth(1)}
          {seats.map((p) => <Puck key={p.id} p={{ ...p, tint: TEAMS[p.team].color }} r={r} refs={refs} />)}
          <div ref={refs.thing("ball")} data-glide data-ball className="absolute left-0 top-0"><span className="absolute leading-none" style={{ left: `${-BALL}rem`, top: `${-BALL}rem`, fontSize: `${BALL * 1.75}rem` }}>⚽</span></div>
          {s.step === "goal" && <div className="party-pop absolute inset-x-0 top-[34%] text-center text-[11rem] font-black leading-none" style={{ color: TEAMS[s.last].color, textShadow: "0 .6rem 0 #0006, 0 0 4rem #000" }}>{t("GOAL!")}</div>}
        </Field>
      </div>
    </div>
  );
}
