import { useEffect, useLayoutEffect, useRef } from "react";
import Sheet from "./Sheet";
import { matchName, usualChannel } from "../lib/matches";
import { formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";

// "Your team plays in 15 minutes", with a way to the channel. It leaves by itself.
export default function MatchSoon({ match, now, channel, clock24, onWatch, onClose }) {
  const { t, lang, locale } = useI18n();
  const closeRef = useRef(onClose);
  useLayoutEffect(() => {
    closeRef.current = onClose;
  });
  useEffect(() => {
    const id = setTimeout(() => closeRef.current(), 2 * 60000);
    return () => clearTimeout(id);
  }, []);
  const left = Math.max(0, Math.ceil((match.at - now) / 60000));
  const usual = usualChannel(match.league);
  const logo = (x) => (x.logo ? <img src={x.logo} alt="" className="h-[8rem] w-[8rem] object-contain" onError={(e) => (e.currentTarget.style.visibility = "hidden")} /> : null);
  return (
    <Sheet width="70rem" onClose={onClose}>
      <div data-match className="flex flex-col items-center px-[2rem] py-[1.6rem] text-center">
        <div className="flex items-center gap-[4rem]">{logo(match.home)}<div className="tabular text-[2.4rem] font-bold text-accent">{formatTime(new Date(match.at), clock24, locale)}</div>{logo(match.away)}</div>
        <div dir="auto" className="mt-[1.4rem] text-[3rem] font-bold leading-tight">{matchName(match, lang)}</div>
        <div className="mt-[0.6rem] text-[1.7rem] text-ink-dim">{left ? t("Starts in {n} min", { n: left }) : t("Starting now")} · {t(match.league)}</div>
        {!channel && usual && <div className="mt-[0.3rem] text-[1.4rem] text-ink-dim">{t("Usually on {name}", { name: usual })}</div>}
        <div className="mt-[2rem] flex gap-[1.2rem]">
          {channel && <button data-nav data-nav-default onClick={() => onWatch(channel)} className="focus-row rounded-[1.6rem] bg-accent px-[2.8rem] py-[1.1rem] text-[1.9rem] font-bold text-on-accent">{t("Watch on {name}", { name: channel.name })}</button>}
          <button data-nav data-nav-default={!channel || undefined} onClick={onClose} className="focus-row rounded-[1.6rem] bg-ink/10 px-[2.8rem] py-[1.1rem] text-[1.9rem] font-bold">{t("OK")}</button>
        </div>
      </div>
    </Sheet>
  );
}
