// Everything fun that lives over the pages, loaded when it's first wanted.
import { useCallback, useEffect, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { newBadges } from "./badges";
import BadgeWall from "./BadgeWall";
import Confetti from "./Confetti";
import FalconFlight from "./FalconFlight";
import Reactions from "./Reactions";
import YearStory from "./YearStory";
import { useSecrets } from "./secrets";
import { found, poked, unlock, useStats } from "./stats";
import "./fun.css";

const LASTS = { flag: 7000, party: 7000, snow: 60000, disco: 12000, old: 60000 };

export default function Fun({ settings, update, home, quiet }) {
  const { t } = useI18n();
  const stats = useStats();
  const [show, setShow] = useState(null); // badges | story | falcon
  const [trick, setTrick] = useState(null);
  const [won, setWon] = useState(null);
  const end = useCallback(() => setShow(null), []);

  useEffect(() => {
    const open = ({ detail }) => setShow(detail);
    const stat = ({ detail }) => detail === "poke" && poked();
    window.addEventListener("yos-fun", open);
    window.addEventListener("yos-stat", stat);
    return () => {
      window.removeEventListener("yos-fun", open);
      window.removeEventListener("yos-stat", stat);
    };
  }, []);

  useSecrets(home && !quiet, (name, code) => {
    found(code);
    if (name === "falcon") setShow("falcon");
    else setTrick({ name, id: Date.now() });
  });
  useEffect(() => {
    if (!trick) return;
    document.documentElement.dataset.secret = trick.name;
    const id = setTimeout(() => setTrick(null), LASTS[trick.name]);
    return () => {
      delete document.documentElement.dataset.secret;
      clearTimeout(id);
    };
  }, [trick]);

  // A new badge: shown for a few seconds, one at a time, never over the Adhan.
  const earned = quiet || won || settings.fun?.badges === false ? null : newBadges(stats)[0];
  useEffect(() => {
    if (!earned) return;
    const id = setTimeout(() => {
      unlock([earned.id]);
      setWon(earned);
    }, 1500);
    return () => clearTimeout(id);
  }, [earned]);
  useEffect(() => {
    if (!won) return;
    const id = setTimeout(() => setWon(null), 6500);
    return () => clearTimeout(id);
  }, [won]);

  return (
    <>
      <Reactions />
      {trick && (
        <div key={trick.id} data-trick={trick.name} className="pointer-events-none fixed inset-0 z-[96] overflow-hidden">
          {trick.name === "flag" && <><Confetti n={70} colors={["#d8202b", "#0b8f3f", "#ffffff", "#111111"]} /><div className="absolute inset-x-0 top-[34%] text-center text-[7rem] font-extrabold text-white fade-up" style={{ textShadow: "0 0.4rem 2rem #000" }}>{t("Long live the Emirates")}</div></>}
          {trick.name === "party" && <Confetti n={90} />}
          {trick.name === "snow" && <div className="sky-snow" />}
          {trick.name === "disco" && <div className="disco" />}
          {trick.name === "old" && <div className="old-tv" />}
        </div>
      )}
      {won && (
        <div data-badge={won.id} className="glass-strong pointer-events-none fixed left-1/2 top-[2.2rem] z-[87] flex items-center gap-[1.4rem] rounded-[1.6rem] px-[2rem] py-[1rem] shadow-2xl" style={{ animation: "banner-in 600ms cubic-bezier(.2,.7,.2,1) both" }}>
          <span className="text-[3.4rem] leading-none">{won.icon}</span>
          <span><span className="block text-[1.05rem] font-semibold text-accent">{t("New badge")}</span><span className="block text-[1.6rem] font-bold leading-tight">{t(won.title)}</span></span>
        </div>
      )}
      {show === "badges" && <BadgeWall onClose={end} />}
      {show === "story" && <YearStory clock24={settings.clock24} onClose={end} />}
      {show === "falcon" && <FalconFlight best={settings.games?.best?.falcon} onBest={(n) => update("games.best.falcon", n)} onClose={end} />}
    </>
  );
}
