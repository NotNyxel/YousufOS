// Before each game: what it is, who's in it, and 3-2-1 together with the phones.
import { useEffect } from "react";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { say, sound, useClock, usePush } from "./kit";

const LONG = 5.2;
export default function Intro({ party, paused, game, onDone }) {
  const { t, lang } = useI18n();
  const left = useClock("intro", LONG, paused, onDone);
  const n = Math.ceil(left);
  useEffect(() => {
    if (n > 0 && n <= 3) sound("ready");
  }, [n]);
  useEffect(() => () => sound("go"), []);
  usePush(party, { view: "count", key: "intro", seconds: LONG, game: game.id, name: { en: game.en, ar: game.ar } }, {});
  return (
    <div className="flex h-full flex-col items-center justify-center text-center">
      {n > 3 ? (
        <>
          <span className="party-icon flex h-[15rem] w-[15rem] items-center justify-center rounded-[4rem]" style={{ background: game.color }}><game.Icon className="h-[8.4rem] w-[8.4rem]" /></span>
          <div className="party-rise mt-[2.4rem] text-[6.4rem] font-black leading-tight" style={{ animationDelay: "120ms" }}>{say(game, lang)}</div>
          <div className="party-rise mt-[0.6rem] text-[2.2rem] text-white/80" style={{ animationDelay: "220ms" }}>{t(game.hint)}</div>
        </>
      ) : <div className="flex h-[27rem] items-center"><span key={n} data-count={n} className="party-count text-[24rem] font-black leading-none" style={{ textShadow: `0 0 6rem ${game.color}` }}>{n || t("Go!")}</span></div>}
      <div className="mt-[3.4rem] flex max-w-[96rem] flex-wrap justify-center gap-[1.4rem]">
        {party.players.filter((p) => p.here !== false).slice(0, 24).map((p, i) => <span key={p.id} className="party-pop" style={{ animationDelay: `${260 + i * 60}ms` }}><span className="party-hop block" style={{ animationDelay: `${(i % 5) * 110}ms` }}><Face p={p} size={6} className="ring-[0.3rem] ring-white/80" /></span></span>)}
      </div>
    </div>
  );
}
