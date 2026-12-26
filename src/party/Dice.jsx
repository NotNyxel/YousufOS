// A real cube: it's thrown, turns over a few times and lands on its number.
import "./dice.css";

const PIPS = { 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8] };
/** n: what it shows; roll: a number that changes with each throw; idle: waiting to be thrown. */
export default function Dice({ n, roll, idle, size = 11 }) {
  return (
    <span data-die={idle ? 0 : n || 0} data-roll={roll || 0} data-idle={idle ? 1 : undefined} className="dice" style={{ "--s": `${size}rem` }}>
      <span key={`s${roll}`} className={`dice-shadow ${roll && !idle ? "thrown" : ""}`} />
      <span key={roll} className={`dice-toss ${roll && !idle ? "thrown" : ""} ${idle ? "idle" : ""}`}>
        <span className={`dice-cube to-${n || 1}`}>
          {[1, 2, 3, 4, 5, 6].map((f) => <span key={f} className={`dice-face f-${f}`}>{Array.from({ length: 9 }, (_, i) => <i key={i} className={PIPS[f].includes(i) ? (f === 1 ? "pip one" : "pip") : ""} />)}</span>)}
        </span>
      </span>
    </span>
  );
}
