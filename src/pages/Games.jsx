import { Suspense, lazy, memo, useEffect, useRef, useState } from "react";
import { Award, CalendarHeart, Smartphone } from "lucide-react";
import { focusDefault } from "../lib/nav";
import { useI18n } from "../lib/settings-store";
import { PLAY } from "../party/games";

const Party = lazy(() => import("../party/Party"));

// Games for everyone in the room: phones are the controllers.
function Games({ paused, onPlayingChange }) {
  const { t, lang } = useI18n();
  const [open, setOpen] = useState(null);
  const last = useRef(null);
  useEffect(() => {
    onPlayingChange?.(!!open);
    if (!open && last.current) {
      const el = document.querySelector(`[data-game="${last.current}"]`);
      requestAnimationFrame(() => (el ? el.focus() : focusDefault()));
    }
  }, [open, onPlayingChange]);
  useEffect(() => () => onPlayingChange?.(false), [onPlayingChange]);
  return (
    <div className="flex h-full flex-col pb-[3.5rem] ps-[9rem] pe-[4rem] pt-[3.5rem]">
      <h1 className="text-[2.6rem] font-bold tracking-tight">{t("Games")}</h1>
      <p className="mt-[0.3rem] flex items-center gap-[0.8rem] text-[1.25rem] text-ink-dim"><Smartphone className="h-[1.5rem] w-[1.5rem]" />{t("Everyone plays with their phone. Choose a game, then scan the code on the screen.")}</p>
      <div className="mt-[2.2rem] grid min-h-0 flex-1 auto-rows-fr grid-cols-4 gap-[1.2rem]">
        {PLAY.map((g, i) => (
          <button key={g.id} data-nav data-game={g.id} data-nav-default={i === 0 || undefined} onClick={() => {
            last.current = g.id;
            setOpen(g.id);
          }} className="flex min-h-0 flex-col justify-between rounded-[1.6rem] px-[1.5rem] py-[1.2rem] text-start text-white transition-transform duration-200 focus:scale-[1.04] focus:ring-[0.25rem] focus:ring-ink" style={{ background: `linear-gradient(150deg, color-mix(in srgb, ${g.color} 88%, white), ${g.color} 45%, color-mix(in srgb, ${g.color} 72%, black))` }}>
            <g.Icon className="h-[2.6rem] w-[2.6rem] shrink-0" />
            <span><span className="block text-[1.7rem] font-bold leading-tight">{lang === "ar" ? g.ar : g.en}</span><span className="mt-[0.2rem] line-clamp-2 text-[1.1rem] leading-snug text-white/85">{t(g.hint)}</span></span>
          </button>
        ))}
      </div>
      <div className="mt-[1.8rem] flex gap-[1.4rem]">
        {[["badges", "Badges", Award], ["story", "Your family's year", CalendarHeart]].map(([id, label, Icon]) => (
          <button key={id} data-nav onClick={() => window.dispatchEvent(new CustomEvent("yos-fun", { detail: id }))} className="glass flex items-center gap-[1rem] rounded-full px-[2rem] py-[1rem] text-[1.3rem] font-semibold focus:ring-[0.22rem] focus:ring-ink"><Icon className="h-[1.7rem] w-[1.7rem] text-accent" />{t(label)}</button>
        ))}
      </div>
      {open && <Suspense fallback={null}><Party paused={paused} first={open} onExit={() => setOpen(null)} /></Suspense>}
    </div>
  );
}

export default memo(Games);
