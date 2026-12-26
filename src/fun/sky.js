// The sky over the chosen place: its colours follow that day's own sunrise,
// sunset and prayer times, and the moon has its real phase.
const hex = (c) => [1, 3, 5].map((i) => parseInt(c.slice(i, i + 2), 16));
export const mix = (a, b, k) => {
  const [x, y] = [hex(a), hex(b)];
  return `#${x.map((v, i) => Math.round(v + (y[i] - v) * k).toString(16).padStart(2, "0")).join("")}`;
};
//            top        middle     low        light on the sand (0 night .. 1 day)
const NIGHT = ["#050b1c", "#0b1836", "#1a2a4d", 0.08];
const FAJR = ["#0c1a3c", "#2a3a68", "#6d5a7c", 0.16];
const RISE = ["#3d6aa3", "#e29a6b", "#ffd29a", 0.55];
const DAY = ["#2f78bd", "#74b2df", "#cfe6f1", 1];
const LATE = ["#3f7cb5", "#a9c4d3", "#f3dcae", 0.88];
const SET = ["#35407a", "#d0663f", "#ffb35c", 0.42];
const DUSK = ["#101a42", "#4a3a6e", "#a2587a", 0.18];

const HOUR = 3600e3;
const SYNODIC = 29.530588853 * 24 * HOUR;
/** The moon's age: 0 new, 0.5 full, 1 new again. */
export const moonPhase = (at) => ((((at - Date.UTC(2000, 0, 6, 18, 14)) / SYNODIC) % 1) + 1) % 1;

/** {top, middle, low, light, dark, sun: {x, y}|null, moon: {x, y, phase}|null}; x and y in percent. */
export function skyAt(now, day) {
  const at = +now;
  const T = (k) => +day[k];
  const stops = [
    [T("fajr") - 0.7 * HOUR, NIGHT], [T("fajr"), FAJR], [T("sunrise"), RISE], [T("sunrise") + 1.3 * HOUR, DAY], [T("asr"), DAY], [T("maghrib") - 1.2 * HOUR, LATE],
    [T("maghrib"), SET], [T("maghrib") + 0.5 * HOUR, DUSK], [T("isha") + 0.3 * HOUR, NIGHT],
  ];
  let c = NIGHT;
  for (let i = 1; i < stops.length; i++) {
    const [[a, from], [b, to]] = [stops[i - 1], stops[i]];
    if (at >= a && at < b) {
      const k = (at - a) / (b - a);
      c = [0, 1, 2].map((n) => mix(from[n], to[n], k)).concat(from[3] + (to[3] - from[3]) * k);
    }
  }
  const across = (from, to) => {
    const k = (at - from) / (to - from);
    return k >= -0.02 && k <= 1.02 ? { x: 8 + 84 * k, y: 66 - 52 * Math.sin(Math.PI * Math.max(0, Math.min(1, k))) } : null;
  };
  // Night runs over midnight: from this evening, or from yesterday's.
  const night = at > T("isha") - HOUR ? across(T("isha") - HOUR, T("fajr") + 24 * HOUR) : across(T("isha") - 25 * HOUR, T("fajr"));
  const phase = moonPhase(at);
  const lit = (1 - Math.cos(2 * Math.PI * phase)) / 2;
  return { top: c[0], middle: c[1], low: c[2], light: c[3], dark: Math.max(0, Math.min(1, (0.3 - c[3]) / 0.22)), sun: across(T("sunrise"), T("maghrib")), moon: night && lit > 0.02 ? { ...night, phase } : null };
}

/** The lit part of the moon (radius r, centre 0,0), as seen from the north. */
export function moonPath(phase, r) {
  const waxing = phase < 0.5;
  const k = Math.cos(2 * Math.PI * phase); // 1 new .. -1 full
  const rx = Math.abs(k) * r;
  const outer = waxing ? 1 : 0;
  // The inner edge bulges towards the lit side before the half moon, away after it.
  const inner = k > 0 ? 1 - outer : outer;
  return `M0 ${-r}A${r} ${r} 0 0 ${outer} 0 ${r}A${rx.toFixed(2)} ${r} 0 0 ${inner} 0 ${-r}Z`;
}

/** What falls and floats, from the weather code. */
export const weatherOf = (code) => ({
  clouds: code === 2 ? 2 : code >= 3 ? 4 : 0,
  rain: (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || code >= 95,
  snow: code >= 71 && code <= 77,
  fog: code === 45 || code === 48,
});
