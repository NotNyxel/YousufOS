import { memo } from "react";
import "./fun.css";

const ALL = ["#e4572e", "#ffd166", "#3fae8f", "#4a90d9", "#c9558f", "#f4f4f4"];
/** Paper falling for a few seconds. */
function Confetti({ colors = ALL, n = 46 }) {
  return (
    <div className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden="true">
      {Array.from({ length: n }, (_, i) => (
        <i key={i} className="confetti" style={{ left: `${(i * 61.8) % 100}%`, background: colors[i % colors.length], animationDelay: `${(i * 0.137) % 1.6}s`, animationDuration: `${2.6 + ((i * 0.37) % 1.6)}s`, width: `${0.7 + (i % 3) * 0.25}rem`, height: `${1.1 + (i % 4) * 0.2}rem` }} />
      ))}
    </div>
  );
}
export default memo(Confetti);
