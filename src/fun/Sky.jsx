import { memo, useMemo } from "react";
import { fromCache, readCache } from "../lib/weather";
import { mix, moonPath, skyAt, weatherOf } from "./sky";
import "./fun.css";

const STARS = Array.from({ length: 110 }, (_, i) => {
  const r = (n) => ((Math.sin(i * 127.1 + n * 311.7) * 43758.5453) % 1 + 1) % 1;
  return [r(1) * 1920, r(2) * 640, 0.7 + r(3) * 1.5, 0.35 + r(4) * 0.65];
});
const Cloud = ({ x, y, s, c, slow }) => (
  <g transform={`translate(${x} ${y}) scale(${s})`}><g className="sky-drift" style={{ animationDuration: `${slow}s` }} fill={c}><ellipse cx="0" cy="0" rx="150" ry="34" /><ellipse cx="-50" cy="-26" rx="66" ry="44" /><ellipse cx="38" cy="-38" rx="84" ry="56" /></g></g>
);

// A drawn wallpaper that lives through the day. It changes once a minute;
// only clouds, rain and snow move, and they are single layers the TV's
// graphics chip can slide by itself.
function Sky({ now, schedule, location, still }) {
  const s = skyAt(now, schedule.today);
  const w = useMemo(() => weatherOf(fromCache(readCache(location.lat, location.lng), now)?.code ?? 0), [location.lat, location.lng, now]);
  const grey = w.clouds > 2 || w.fog || w.rain ? 0.45 : 0;
  const c = (x) => mix(x, s.light > 0.3 ? "#9aa7b3" : "#151c28", grey);
  const sand = (day, night) => mix(night, day, s.light);
  const cloud = mix("#1f2a40", "#ffffff", 0.12 + s.light * 0.8);
  return (
    <div className={`absolute inset-0 overflow-hidden ${still ? "sky-still" : ""}`} data-sky>
      <svg viewBox="0 0 1920 1080" preserveAspectRatio="xMidYMax slice" className="absolute inset-0 h-full w-full">
        <defs>
          <linearGradient id="sky" x1="0" y1="0" x2="0" y2="0.78"><stop offset="0" stopColor={c(s.top)} /><stop offset="0.6" stopColor={c(s.middle)} /><stop offset="1" stopColor={c(s.low)} /></linearGradient>
          <radialGradient id="glow"><stop offset="0" stopColor="#fff3cf" stopOpacity="0.95" /><stop offset="0.12" stopColor="#ffe3a0" stopOpacity="0.6" /><stop offset="1" stopColor="#ffd08a" stopOpacity="0" /></radialGradient>
          <linearGradient id="far" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor={sand("#e3b883", "#1b2238")} /><stop offset="1" stopColor={sand("#c48f56", "#121829")} /></linearGradient>
          <linearGradient id="near" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor={sand("#d89f62", "#151c30")} /><stop offset="1" stopColor={sand("#94602f", "#080c18")} /></linearGradient>
        </defs>
        <rect width="1920" height="1080" fill="url(#sky)" />
        {s.dark > 0 && <g opacity={s.dark * (1 - grey)}>{STARS.map(([x, y, r, o], i) => <circle key={i} cx={x} cy={y} r={r} opacity={o} fill="#fff" className={i % 9 ? undefined : "sky-twinkle"} style={i % 9 ? undefined : { animationDelay: `${(i % 7) * 0.9}s` }} />)}</g>}
        {s.sun && <g transform={`translate(${s.sun.x * 19.2} ${s.sun.y * 10.8})`} opacity={1 - grey}><circle r="330" fill="url(#glow)" /><circle r="42" fill="#fff6dc" /></g>}
        {s.moon && <g transform={`translate(${s.moon.x * 19.2} ${s.moon.y * 10.8})`} opacity={s.dark}><circle r="46" fill="#fff" opacity="0.05" /><path d={moonPath(s.moon.phase, 40)} fill="#f6f0dc" transform="rotate(-28)" /></g>}
        {w.clouds > 0 && [[260, 210, 1, 240], [1180, 150, 1.25, 300], [720, 320, 0.8, 200], [1600, 290, 1.05, 270]].slice(0, w.clouds).map(([x, y, k, d]) => <Cloud key={x} x={x} y={y} s={k} c={`${cloud}cc`} slow={d} />)}
        {/* The town, far away: houses with wind towers, a mosque, palms. */}
        <g fill={mix(c(s.low), s.light > 0.3 ? "#8a6a55" : "#0a1022", 0.55)} transform="translate(0 6)">
          <path d="M1180 742v-40h26v-52h34v52h40v-24h52v64z" /><path d="M1224 648v-8h8v-10h6v10h6v8z" />
          <path d="M1370 742v-46h22c4-30 26-42 38-54 12 12 34 24 38 54h22v46z" /><path d="M1427 642v-16h6v16z" /><path d="M1506 742v-128l7-20 7 20v128z" />
          <path d="M1545 742v-30h58v-20h30v50z" /><path d="M1700 742v-34h40v-46h30v46h46v34z" />
          {[1130, 1664, 1850, 1086].map((x) => <path key={x} d={`M${x} 742q4-40 0-74q-26-6-34 14q6-26 34-20q-14-18-34-10q20-20 38 4q14-26 40-10q-22 0-36 12q28-8 36 16q-16-14-38-6q4 38 0 74z`} />)}
        </g>
        <path d="M0 756C260 690 430 716 660 742S1130 770 1380 736 1770 716 1920 742V1080H0z" fill="url(#far)" />
        <path d="M0 850C300 770 520 806 820 850S1390 878 1920 800V1080H0z" fill={sand("#cf9558", "#121829")} />
        <path d="M0 850C300 770 520 806 820 850C560 846 320 830 0 916z" fill={sand("#e8bd87", "#1c2540")} opacity="0.8" />
        <path d="M0 1010C420 900 760 960 1100 984S1680 934 1920 900V1080H0z" fill="url(#near)" />
        {w.fog && <rect width="1920" height="1080" fill={mix("#2a3240", "#e4e7ea", s.light)} opacity="0.45" />}
      </svg>
      {w.rain && <div className="sky-rain" />}
      {w.snow && <div className="sky-snow" />}
      <div className="pointer-events-none absolute inset-0" style={{ background: `linear-gradient(180deg, rgb(0 0 0 / ${0.1 + 0.22 * s.light}) 0%, transparent 30%, rgb(0 0 0 / 0.12) 60%, rgb(0 0 0 / 0.55) 100%)` }} />
      <div className="pointer-events-none absolute inset-0" style={{ background: "rgb(0 0 0 / var(--wall-dim))" }} />
    </div>
  );
}
export default memo(Sky);
