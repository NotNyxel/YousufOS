// Games where everyone runs about on the TV at once, with the phone as a
// joystick: the field, how bodies move and bump, and the drawing. Each game
// adds its own rules with onTick. Positions go straight to the screen, 60 times
// a second, without React.
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { colorOf, live, present, useInput } from "./kit";

const EVERY = 40; // ms between two pictures of the field for the phones

export const [W, H] = [110, 53]; // the field, in rem
const NAMES = [["Barq", "برق"], ["Reem", "ريم"], ["Saqr", "صقر"]];

/** Who's in it. Someone alone gets three of the TV's own to play with. */
export function useSeats(party, lang, more) {
  const [seats] = useState(() => {
    const list = present(party).map((p) => ({ ...p }));
    const bots = list.length === 1 ? 3 : 0;
    const free = Array.from({ length: 16 }, (_, i) => i).filter((c) => !list.some((p) => p.color === c));
    for (let i = 0; i < bots; i++) list.push({ id: `bot${i}`, name: NAMES[i][lang === "ar" ? 1 : 0], face: "🤖", color: free[i], bot: true });
    return more ? more(list) : list;
  });
  // The seat stays; whoever sits in it now is shown.
  return seats.map((m) => ({ ...m, ...party.players.find((p) => p.id === m.id), team: m.team }));
}
/** The more there are, the smaller. */
export const sizeFor = (n) => Math.max(1.5, Math.min(3, 3.4 - n * 0.075));

/**
 * onTick(world, dt): the rules, 60 times a second. world.bodies: id → {x, y, vx, vy,
 * jx, jy (the stick), r, out}. think(body, world): what one of the TV's own does.
 */
export function useArena({ party, paused, on, seats, place, speed = 26, grip = 7, bounce = 0.5, r, onTick, onTouch, onFrame, think, onAct, solid = true }) {
  const world = useRef(null);
  const els = useRef({});
  const things = useRef({});
  const now = useRef({});
  useLayoutEffect(() => {
    now.current = { onTick, onTouch, onFrame, think, onAct, speed, on, seats, place, r, grip, bounce, solid };
    if (!world.current) world.current = { bodies: {}, t: 0 };
    for (const [i, p] of seats.entries())
      if (!world.current.bodies[p.id]) world.current.bodies[p.id] = { id: p.id, bot: p.bot, team: p.team, vx: 0, vy: 0, jx: 0, jy: 0, r, ...place(p, i, seats.length) };
  });
  useInput(party, ({ id, type, data }) => {
    const b = world.current?.bodies[id];
    if (!b) return;
    if (type === "joy") {
      const [x, y] = [+data?.x || 0, +data?.y || 0];
      const k = Math.max(1, Math.hypot(x, y));
      Object.assign(b, { jx: x / k, jy: y / k });
    } else if (type === "act" && now.current.on) now.current.onAct?.(b, world.current);
    else if (type === "leave") Object.assign(b, { jx: 0, jy: 0 });
  });
  useEffect(() => {
    if (paused) return;
    let raf = 0;
    let last = performance.now();
    let sent = 0;
    const step = (w, dt) => {
      const g = now.current;
      const list = Object.values(w.bodies).filter((b) => !b.out);
      w.t += dt;
      for (const b of list) {
        if (b.bot && g.on) g.think?.(b, w, dt);
        const v = g.speed * (b.fast || 1);
        const k = Math.min(1, dt * g.grip * (b.slip || 1));
        b.vx += ((g.on ? b.jx * v : 0) - b.vx) * k;
        b.vy += ((g.on ? b.jy * v : 0) - b.vy) * k;
        b.x += b.vx * dt;
        b.y += b.vy * dt;
      }
      if (g.solid)
        for (let i = 0; i < list.length; i++)
          for (let j = i + 1; j < list.length; j++) {
            const [a, b] = [list[i], list[j]];
            const dx = b.x - a.x;
            const dy = b.y - a.y;
            const d = Math.hypot(dx, dy) || 0.01;
            const over = a.r + b.r - d;
            if (over <= 0) continue;
            const [nx, ny] = [dx / d, dy / d];
            const [ma, mb] = [a.fixed ? 0 : b.fixed ? 1 : 0.5, b.fixed ? 0 : a.fixed ? 1 : 0.5];
            a.x -= nx * over * ma;
            a.y -= ny * over * ma;
            b.x += nx * over * mb;
            b.y += ny * over * mb;
            const hit = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny;
            if (hit > 0) {
              const push = hit * (1 + g.bounce);
              a.vx -= nx * push * ma;
              a.vy -= ny * push * ma;
              b.vx += nx * push * mb;
              b.vy += ny * push * mb;
            }
            g.onTouch?.(a, b, w);
          }
      g.onTick?.(w, dt);
    };
    const frame = (t) => {
      raf = requestAnimationFrame(frame);
      const w = world.current;
      let dt = Math.min(0.1, (t - last) / 1000);
      last = t;
      while (dt > 0) {
        step(w, Math.min(dt, 1 / 60));
        dt -= 1 / 60;
      }
      for (const b of Object.values(w.bodies)) if (els.current[b.id]) els.current[b.id].style.transform = `translate(${b.x.toFixed(2)}rem,${b.y.toFixed(2)}rem)`;
      if (t - sent >= EVERY) {
        sent = t;
        const g = now.current;
        const n = (v) => Math.round(v * 100) / 100;
        live.frame({ t: Date.now(), on: g.on ? 1 : 0, b: g.seats.map((p) => { const b = w.bodies[p.id]; return [n(b.x), n(b.y), n(b.vx), n(b.vy), (b.out ? 1 : 0) + (b.fixed ? 2 : 0), b.fast || 1]; }), ...g.onFrame?.(w) });
      }
      for (const [k, el] of Object.entries(things.current)) if (el && w[k]) el.style.transform = `translate(${w[k].x.toFixed(2)}rem,${w[k].y.toFixed(2)}rem)${w[k].turn ? ` rotate(${w[k].turn.toFixed(1)}deg)` : ""}`;
    };
    raf = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(raf);
  }, [paused]);
  useEffect(() => {
    live.reset();
  }, []);
  const [refs] = useState(() => ({ body: (id) => (el) => (els.current[id] = el), thing: (k) => (el) => (things.current[k] = el) }));
  /** Changes something about a body, or about another thing on the field. */
  const put = useCallback((id, what) => Object.assign(world.current.bodies[id] || world.current[id] || {}, what), []);
  const get = useCallback((id) => world.current.bodies[id], []);
  return { put, body: get, refs };
}
/** What a phone needs to know to draw the field itself; where everyone is comes live. */
export const fieldOf = (kind, seats, r, more) => ({ kind, w: W, h: H, r, speed: 26, grip: 7, ...more, who: seats.map((p) => ({ id: p.id, name: p.name, face: p.face, color: p.tint || colorOf(p) })) });
export function walls(b, pad = 0) {
  if (b.x < b.r + pad) { b.x = b.r + pad; b.vx = Math.abs(b.vx) * 0.5; }
  if (b.x > W - b.r - pad) { b.x = W - b.r - pad; b.vx = -Math.abs(b.vx) * 0.5; }
  if (b.y < b.r + pad) { b.y = b.r + pad; b.vy = Math.abs(b.vy) * 0.5; }
  if (b.y > H - b.r - pad) { b.y = H - b.r - pad; b.vy = -Math.abs(b.vy) * 0.5; }
}
export const aim = (b, x, y, k = 1) => {
  const d = Math.hypot(x - b.x, y - b.y) || 1;
  b.jx = ((x - b.x) / d) * k;
  b.jy = ((y - b.y) / d) * k;
};
/** A few seconds of the players' places in a ring round the middle. */
export const ring = (rx, ry) => (p, i, n) => ({ x: W / 2 + Math.cos((i / n) * Math.PI * 2 - Math.PI / 2) * rx, y: H / 2 + Math.sin((i / n) * Math.PI * 2 - Math.PI / 2) * ry });

