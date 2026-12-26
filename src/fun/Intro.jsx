import { useEffect, useLayoutEffect, useRef } from "react";
import { useI18n } from "../lib/settings-store";
import Confetti from "./Confetti";
import "./fun.css";

const TUNE = { plain: [392, 523.25, 659.25, 783.99], eid: [392, 440, 523.25, 587.33, 783.99], flag: [523.25, 523.25, 659.25, 783.99, 1046.5], birthday: [523.25, 659.25, 783.99, 659.25, 1046.5] };
function play(kind, volume) {
  try {
    const ctx = new (window.AudioContext || window.webkitAudioContext)();
    const out = ctx.createGain();
    out.gain.value = 0.16 * volume;
    out.connect(ctx.destination);
    const note = (f, at, long, type) => {
      const [o, g] = [ctx.createOscillator(), ctx.createGain()];
      o.type = type;
      o.frequency.value = f;
      g.gain.setValueAtTime(0, at);
      g.gain.linearRampToValueAtTime(1, at + 0.03);
      g.gain.exponentialRampToValueAtTime(0.001, at + long);
      o.connect(g).connect(out);
      o.start(at);
      o.stop(at + long);
    };
    const t = ctx.currentTime + 0.35;
    TUNE[kind].forEach((f, i) => {
      note(f, t + i * 0.17, 1.4, "sine");
      note(f / 2, t + i * 0.17, 1, "triangle");
    });
    TUNE[kind].slice(-3).forEach((f) => note(f, t + TUNE[kind].length * 0.17 + 0.05, 2.4, "sine"));
    setTimeout(() => ctx.close(), 6000);
  } catch {
    /* without the sound */
  }
}

/** The TV has just come on. kind: plain | eid | flag | birthday; words: what it says under the name. Any button skips it. */
export default function Intro({ kind, words, volume, onDone }) {
  const { t } = useI18n();
  const done = useRef(onDone);
  useLayoutEffect(() => {
    done.current = onDone;
  });
  useEffect(() => {
    if (volume > 0) play(kind, volume);
    const id = setTimeout(() => done.current(), 3700);
    const skip = (e) => {
      e.preventDefault();
      e.stopImmediatePropagation();
      done.current();
    };
    window.addEventListener("keydown", skip, true);
    return () => {
      clearTimeout(id);
      window.removeEventListener("keydown", skip, true);
    };
  }, [kind, volume]);
  return (
    <div data-nav-scope data-intro={kind} aria-label={t("Welcome")} className="intro fixed inset-0 z-[78] flex flex-col items-center justify-center overflow-hidden bg-[#070b14] text-white" dir="ltr">
      {kind === "flag" && <div className="intro-flag absolute inset-0">{["#d8202b", "#0b8f3f", "#f4f4f4", "#111"].map((c, i) => <i key={c} style={{ background: c, animationDelay: `${i * 0.12}s` }} />)}</div>}
      {(kind === "birthday" || kind === "eid") && <Confetti colors={kind === "eid" ? ["#ffd166", "#fff3c4", "#e9b44c"] : undefined} />}
      <svg viewBox="-60 -60 120 120" className="relative h-[17rem] w-[17rem]">
        <path className="intro-moon" d="M22 -36A42 42 0 1 0 36 22A34 34 0 1 1 22 -36Z" fill="none" stroke="#e8c26a" strokeWidth="3" pathLength="1" />
        <path className="intro-fill" d="M22 -36A42 42 0 1 0 36 22A34 34 0 1 1 22 -36Z" fill="#e8c26a" />
        <path className="intro-star" d="M28-16l4 9 10 1-8 6 3 10-9-6-9 6 3-10-8-6 10-1z" fill="#fff" />
      </svg>
      <div className="relative mt-[1.6rem] flex text-[6rem] font-bold tracking-tight">{[..."YousufOS"].map((c, i) => <span key={i} className="intro-letter" style={{ animationDelay: `${0.75 + i * 0.07}s` }}>{c}</span>)}</div>
      {words && <div dir="auto" className="intro-words relative mt-[0.6rem] text-[2.4rem] font-semibold text-[#ffe3a0]">{words}</div>}
    </div>
  );
}
