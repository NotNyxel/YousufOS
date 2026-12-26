import { memo, useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import "./fun.css";

// Where there's room on each home screen (from the bottom, and the start side).
const SPOT = { classic: "bottom-[15.5rem] start-[78rem]", cinema: "top-[31.4rem] start-[64rem]", discover: "top-[21rem] start-[74rem]", guide: "bottom-[23.4rem] end-[11.6rem]", mosaic: "bottom-[0.4rem] start-[60rem]", calm: "bottom-[8rem] start-[56rem]" };

const Eye = ({ x, y, shut, r = 5 }) => (shut ? <path d={`M${x - r} ${y}q${r} ${r} ${r * 2} 0`} fill="none" stroke="#1b1410" strokeWidth="2.6" strokeLinecap="round" /> : <g className="pet-eye" style={{ transformOrigin: `${x}px ${y}px` }}><circle cx={x} cy={y} r={r} fill="#1b1410" /><circle cx={x + r * 0.35} cy={y - r * 0.4} r={r * 0.32} fill="#fff" /></g>);
const Hat = ({ x, y }) => <g transform={`translate(${x} ${y})`}><path d="M-13 0L0-34 13 0z" fill="#e4572e" /><path d="M-9-10L6-18M-6-20L3-25" stroke="#ffd166" strokeWidth="4" /><circle cy="-35" r="5" fill="#ffd166" /></g>;
const Scarf = ({ d }) => <path d={d} fill="none" stroke="#d9b45a" strokeWidth="9" strokeLinecap="round" />;

function Falcon({ shut, hat, fan }) {
  return (
    <>
      <path d="M46 116l-10 24 14-6 8 8 6-26z" fill="#5a4030" />
      <ellipse cx="62" cy="82" rx="33" ry="42" fill="#8a6446" />
      <path d="M62 48c18 0 25 18 23 38-2 20-12 34-23 34s-21-14-23-34c-2-20 5-38 23-38z" fill="#f2e3cb" />
      {[70, 82, 94, 106].map((y, i) => <path key={y} d={`M${50 + (i % 2) * 3} ${y}q5 5 10 0M${64 + (i % 2) * 3} ${y}q5 5 10 0`} stroke="#8a6446" strokeWidth="2.4" fill="none" />)}
      <path className="pet-wing" d="M32 62c-12 14-12 40 2 58 8-16 9-36 6-56z" fill="#5a4030" /><path className="pet-wing r" d="M92 62c12 14 12 40-2 58-8-16-9-36-6-56z" fill="#5a4030" />
      <circle cx="62" cy="38" r="25" fill="#8a6446" />
      <path d="M44 42c0-10 8-14 18-14s18 4 18 14c0 12-8 19-18 19s-18-7-18-19z" fill="#f6ead6" />
      <path d="M48 44v12M76 44v12" stroke="#5a4030" strokeWidth="4.5" strokeLinecap="round" />
      <Eye x={52} y={38} shut={shut} /><Eye x={72} y={38} shut={shut} />
      <path d="M56 45h12l-3 9c-1 4-5 4-6 0z" fill="#e9a93a" /><path d="M59 51h6l-3 7z" fill="#3a2c22" />
      <path d="M52 122v10m-5 0h10M72 122v10m-5 0h10" stroke="#e9a93a" strokeWidth="4" strokeLinecap="round" />
      {fan && <Scarf d="M42 63q20 12 40 0M78 66l6 18" />}
      {hat && <Hat x={62} y={16} />}
    </>
  );
}
function Oryx({ shut, hat, fan }) {
  return (
    <>
      <path d="M52 26C46 12 44-4 46-20M72 26C78 12 80-4 78-20" stroke="#4a3b30" strokeWidth="5" strokeLinecap="round" fill="none" />
      <path className="pet-wing r" d="M98 92q14 4 12 22" stroke="#4a3b30" strokeWidth="5" strokeLinecap="round" fill="none" />
      {[40, 54, 74, 88].map((x) => <path key={x} d={`M${x} 104v26`} stroke={x === 54 || x === 74 ? "#e6dccb" : "#5b493b"} strokeWidth="9" strokeLinecap="round" />)}
      <ellipse cx="64" cy="92" rx="36" ry="24" fill="#f7f1e6" />
      <path d="M44 34L28 28q2 14 18 16zM80 34l16-6q-2 14-18 16z" fill="#e6dccb" />
      <path d="M44 40c0-14 8-20 18-20s18 6 18 20c0 8-4 14-5 24-1 9-6 14-13 14s-12-5-13-14c-1-10-5-16-5-24z" fill="#f7f1e6" />
      <path d="M56 24h12l-2 16h-8zM55 54h14l-2 14H57z" fill="#4a3b30" />
      <path d="M50 46l2 14M74 46l-2 14" stroke="#4a3b30" strokeWidth="3.6" strokeLinecap="round" />
      <Eye x={52} y={42} shut={shut} /><Eye x={72} y={42} shut={shut} />
      <path d="M58 70h8" stroke="#1b1410" strokeWidth="3" strokeLinecap="round" />
      {fan && <Scarf d="M44 78q18 12 36 0M76 82l6 16" />}
      {hat && <Hat x={62} y={22} />}
    </>
  );
}

/** A small friend on the home screen. mood: {asleep, birthday: name, match: name, live}. OK pokes it. */
function Pet({ kind, name, layout, mood }) {
  const { t } = useI18n();
  const [away, setAway] = useState(false);
  const [says, setSays] = useState("");
  const [move, setMove] = useState("");
  const pokes = useRef(0);
  const { asleep, birthday, match, live } = mood;
  // Now and then it does something by itself.
  useEffect(() => {
    if (asleep || away) return;
    const id = setInterval(() => {
      setMove(["pet-hop", "pet-look", "pet-flap"][Math.floor(Math.random() * 3)]);
      setTimeout(() => setMove(""), 1500);
    }, live ? 9000 : 38000);
    return () => clearInterval(id);
  }, [asleep, away, live]);
  useEffect(() => {
    if (!says) return;
    const id = setTimeout(() => setSays(""), 4500);
    return () => clearTimeout(id);
  }, [says]);
  useEffect(() => {
    if (!away) return;
    const id = setTimeout(() => setAway(false), 15000);
    return () => clearTimeout(id);
  }, [away]);
  // The page under it has been scrolled: it isn't standing on anything now.
  const [scrolled, setScrolled] = useState(false);
  useEffect(() => {
    const on = (e) => e.target?.closest?.("[data-main]") && e.target.scrollHeight > e.target.clientHeight && !e.target.matches("[data-guide]") && setScrolled(layout !== "guide" && e.target.scrollTop > 60);
    window.addEventListener("scroll", on, true);
    return () => window.removeEventListener("scroll", on, true);
  }, [layout]);
  const poke = () => {
    if (away) return;
    pokes.current++;
    window.dispatchEvent(new CustomEvent("yos-stat", { detail: "poke" }));
    if (asleep) return setSays(pokes.current % 3 ? "Zzz…" : t("Five more minutes…"));
    if (birthday && pokes.current % 2) return setSays(t("Happy birthday, {name}!", { name: birthday }));
    if (match && pokes.current % 2) return setSays(live ? t("Shh! The match is on!") : t("Is it kick-off yet?"));
    if (pokes.current % 3 === 0) return setAway(true); // that's enough
    setMove("pet-hop");
    setTimeout(() => setMove(""), 1500);
    setSays([t("Hey, that tickles!"), t("Hello! I'm {name}", { name }), t("What are we watching?"), t("Did someone say dates?")][pokes.current % 4]);
  };
  if (scrolled) return null;
  const Body = kind === "oryx" ? Oryx : Falcon;
  return (
    <button data-nav data-pet aria-label={name} onClick={poke} className={`pet group absolute z-[12] h-[9.5rem] w-[8.4rem] overflow-visible ${SPOT[layout] || SPOT.classic}`}>
      {says && <span dir="auto" className="absolute bottom-[128%] start-1/2 w-max max-w-[22rem] -translate-x-1/2 rounded-[1.1rem] bg-white px-[1.2rem] py-[0.6rem] text-[1.2rem] font-semibold text-[#1b1410] shadow-xl fade-up rtl:translate-x-1/2">{says}</span>}
      {asleep && !says && <span className="pet-zzz absolute -top-[1.2rem] end-[0.4rem] text-[1.5rem] font-bold text-white/80">z</span>}
      <span className="absolute inset-x-0 bottom-0 block h-[12rem] overflow-hidden">
        <svg viewBox="0 -28 124 172" className={`h-full w-full transition-transform duration-500 ${away ? "translate-y-[88%]" : ""} ${move}`} style={{ transformOrigin: "50% 100%" }}><Body shut={asleep} hat={!!birthday} fan={!!match} /></svg>
      </span>
      <span className="absolute inset-x-[10%] -bottom-[0.3rem] h-[0.7rem] rounded-[50%] bg-black/30 ring-accent group-focus:bg-accent" />
    </button>
  );
}
export default memo(Pet);
