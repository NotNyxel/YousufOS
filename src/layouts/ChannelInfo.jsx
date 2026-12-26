// The right side of Live TV: the highlighted channel, what's on it, and a
// small live picture of it.
import { useEffect, useImperativeHandle, useRef, useState } from "react";
import { Radio, TvMinimal } from "lucide-react";
import { android, isAndroid, listen, currentStreamProxy } from "../lib/platform";
import { formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { Bar } from "./shared";
import { usePrograms } from "./useHomeTv";

const STILL = 900; // ms on a channel before its picture starts

/** The native picture over `boxRef`, on Android TV. It goes away while anything opens over the page. */
function usePicture(ch, how, paused, boxRef, t) {
  const [still, setStill] = useState(null);
  useEffect(() => {
    const id = setTimeout(() => setStill(ch), STILL);
    return () => clearTimeout(id);
  }, [ch]);
  const show = isAndroid() && !!android().previewShow && how !== "off" && !paused && ch && still === ch && !ch.radio && !ch.web;
  useEffect(() => {
    if (!show) return;
    let up = false;
    let away = false; // a channel or an app is on the whole screen
    const words = { tuning: t("Tuning…"), no_signal: t("No signal"), no_cable: t("The dish cable isn't connected to the TV."), encrypted: t("Encrypted channel"), radio: t("Radio"), blocked: t("Blocked by the TV's parental controls."), unavailable: t("No picture right now") };
    const look = () => {
      if (away) return;
      const covered = document.hidden || document.querySelector("[data-nav-scope]") || document.activeElement?.closest("[data-sidebar]");
      if (covered) {
        if (up) android().previewHide();
        up = false;
        return;
      }
      if (up || !boxRef.current) return;
      const r = boxRef.current.getBoundingClientRect();
      const k = window.devicePixelRatio || 1;
      android().previewShow(JSON.stringify({
        key: ch.url, x: Math.round(r.left * k), y: Math.round(r.top * k), w: Math.round(r.width * k), h: Math.round(r.height * k), sound: how === "sound", words,
        ...(ch.tuner ? { id: ch.tuner.id, input: ch.tuner.input } : { url: ch.url, ua: ch.ua || "", proxy: currentStreamProxy() }),
      }));
      up = true;
    };
    look();
    const id = setInterval(look, 300);
    // The TV lets go of the picture when YousufOS isn't in front; it starts again on the way back.
    const offs = [listen("android-pause", () => ([up, away] = [false, true])), listen("android-resume", () => (away = false))];
    return () => {
      clearInterval(id);
      offs.forEach((o) => o.then((f) => f()));
      android().previewHide();
    };
  }, [show, ch, how, boxRef, t]);
}

/** infoRef: {set(channel)}, so moving down the list redraws only this. */
export default function ChannelInfo({ infoRef, preview, paused, clock24, okLabel, holdLabel }) {
  const { t, locale } = useI18n();
  const [ch, setCh] = useState(null);
  const timer = useRef(0);
  useImperativeHandle(infoRef, () => ({
    set(c) {
      clearTimeout(timer.current);
      timer.current = setTimeout(() => setCh(c), 70);
    },
  }), []);
  useEffect(() => () => clearTimeout(timer.current), []);
  const box = useRef(null);
  usePicture(ch, preview, paused, box, t);
  const programs = usePrograms(ch ? [ch] : []);
  const p = ch?.tuner && programs[ch.tuner.id];
  const time = (x) => formatTime(new Date(x), clock24, locale);
  if (!ch) return null;
  const room = isAndroid() && !!android().previewShow && preview !== "off";
  return (
    <aside data-info className="flex h-full flex-col">
      <div className="flex items-start gap-[1.2rem]">
        <div className="min-w-0 flex-1">
          <div className="tabular text-[1.4rem] font-semibold text-accent">{ch.number || (ch.tuner ? "" : t("Internet"))}</div>
          <div className="mt-[0.1rem] line-clamp-2 pb-[0.3rem] text-[2.2rem] font-bold leading-[1.3] tracking-tight"><bdi>{ch.name}</bdi></div>
        </div>
        {ch.logo && <span className={`flex h-[5rem] w-[7rem] shrink-0 items-center justify-center rounded-[0.8rem] ${ch.light ? "bg-white/85" : ""}`}><img src={ch.logo} alt="" className="max-h-[4.6rem] max-w-[6.6rem] object-contain" onError={(e) => (e.currentTarget.style.visibility = "hidden")} /></span>}
      </div>
      {p?.now ? (
        <div className="mt-[1.8rem]">
          <div className="flex items-baseline justify-between text-[1.05rem] text-ink-dim"><span>{t("On now")}</span><span className="tabular">{time(p.start)} – {time(p.end)}</span></div>
          <div className="mt-[0.2rem] line-clamp-2 text-[1.6rem] font-semibold leading-snug"><bdi>{p.now}</bdi></div>
          <Bar p={p} className="mt-[0.8rem]" />
          {p.next && <div className="mt-[0.9rem] line-clamp-1 text-[1.15rem] text-ink-dim">{t("Next")}: <bdi>{p.next}</bdi></div>}
        </div>
      ) : (
        <div className="mt-[0.8rem] text-[1.2rem] text-ink-dim">{ch.radio ? t("Radio") : ch.group && !ch.tuner ? t(ch.group) : ""}</div>
      )}
      <div className="mt-auto">
        {room && (
          <div ref={box} data-preview className="flex aspect-video w-full items-center justify-center bg-black ring-1 ring-white/12">
            {ch.radio ? <Radio className="h-[3.4rem] w-[3.4rem] text-white/35" /> : <TvMinimal className="h-[3.4rem] w-[3.4rem] text-white/25" />}
          </div>
        )}
        <div className="mt-[1rem] flex justify-between text-[1.05rem] text-ink-dim"><span>{okLabel}</span><span>{holdLabel}</span></div>
      </div>
    </aside>
  );
}
