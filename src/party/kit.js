// What the phone games share: colours, the clock, presses and small sounds.
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";

export const COLORS = ["#e5484d", "#2f7de1", "#2f9e6e", "#dc9a1c", "#9b5de5", "#e8702a", "#12a5a5", "#d6457f", "#7a8b1f", "#5b6ee1", "#a0522d", "#3aa0d8", "#b0409c", "#5f7a8a", "#c23b22", "#1f8a4c"];
/** A name inside a sentence of the other language keeps its place. */
export const own = (name) => `\u2068${name || ""}\u2069`;
export const colorOf = (p) => COLORS[(p?.color ?? 0) % COLORS.length];

/** Seconds left of a stretch of time. It stops for the Adhan, and calls onEnd once. */
export function useClock(id, seconds, paused, onEnd) {
  const [at, setAt] = useState({ id: null, ms: 0 });
  const spent = useRef({ id: null, ms: 0 });
  const end = useRef(onEnd);
  useLayoutEffect(() => {
    end.current = onEnd;
  });
  useEffect(() => {
    if (spent.current.id !== id) spent.current = { id, ms: 0 };
    if (paused || !seconds) return;
    let last = performance.now();
    const timer = setInterval(() => {
      const now = performance.now();
      spent.current.ms += now - last;
      last = now;
      setAt({ id, ms: spent.current.ms });
      if (spent.current.ms >= seconds * 1000) {
        clearInterval(timer);
        end.current?.();
      }
    }, 200);
    return () => clearInterval(timer);
  }, [id, seconds, paused]);
  return Math.max(0, seconds - (at.id === id ? at.ms / 1000 : 0));
}

/**
 * A game's state, with get(): what it is right now. Two phones can press before
 * the TV has drawn once; each press has to build on the one before it, not on
 * what was last drawn, or one of them is lost.
 */
export function useLive(init) {
  const [s, show] = useState(init);
  const now = useRef(s);
  const set = useCallback((v) => {
    now.current = typeof v === "function" ? v(now.current) : v;
    show(now.current);
  }, []);
  const get = useCallback(() => now.current, []);
  return [s, set, get];
}
/** For what was pressed in time but arrived late. */
export const GRACE = 0.8;

/** Presses from phones, always with the newest function. */
export function useInput(party, fn) {
  const ref = useRef(fn);
  useLayoutEffect(() => {
    ref.current = fn;
  });
  const { on } = party;
  useEffect(() => on((m) => ref.current(m)), [on]);
}

/** Sends the phones what they show whenever it changes. */
export function usePush(party, shared, each) {
  const { push } = party;
  const text = JSON.stringify([shared, each]);
  useEffect(() => {
    push(...JSON.parse(text));
  }, [push, text]);
}

let ctx;
const TUNES = { tick: [[880, 0, 0.05]], join: [[523, 0, 0.09], [784, 0.09, 0.14]], yes: [[659, 0, 0.1], [988, 0.1, 0.2]], no: [[220, 0, 0.25]], go: [[784, 0, 0.35]], ready: [[392, 0, 0.16]], roll: [[300, 0, 0.04], [360, 0.07, 0.04], [320, 0.14, 0.04], [410, 0.22, 0.06]], hit: [[330, 0, 0.1], [220, 0.1, 0.22]], win: [[523, 0, 0.14], [659, 0.14, 0.14], [784, 0.28, 0.14], [1047, 0.42, 0.45]] };
export function sound(name) {
  try {
    ctx = ctx || new AudioContext();
    if (ctx.state === "suspended") ctx.resume();
    for (const [f, at, long] of TUNES[name]) {
      const o = ctx.createOscillator();
      const g = ctx.createGain();
      const t = ctx.currentTime + at;
      o.type = "triangle";
      o.frequency.value = f;
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(0.16, t + 0.012);
      g.gain.exponentialRampToValueAtTime(0.0001, t + long);
      o.connect(g).connect(ctx.destination);
      o.start(t);
      o.stop(t + long + 0.05);
    }
  } catch {
    /* no sound */
  }
}

export const say = (x, lang) => (lang === "ar" ? x.ar : x.en);
/** Everyone here, or who has something to show for it. */
export const present = (party) => party.players.filter((p) => p.here !== false);
export const ranked = (players, points) => [...players].map((p) => ({ ...p, points: points[p.id] || 0 })).sort((a, b) => b.points - a.points);
