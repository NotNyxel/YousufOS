// Channels as a list, like a receiver's: number, name, what's on now, how far
// along it is and what comes next. Rows are added as you go down.
import { useEffect, useMemo, useRef, useState } from "react";
import { Heart } from "lucide-react";
import { focusEl } from "../lib/nav";
import { formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { Bar, ChannelLogo } from "./shared";
import { usePrograms } from "./useHomeTv";

const FIRST = 24;
const PAGE = 7;

/** onKey(e, channel, index): the page's own buttons (coloured, hold OK). */
export default function GuideList({ channels, favs, onPlay, onKey, clock24, header, isDefault = true, className = "" }) {
  const { t, locale } = useI18n();
  const box = useRef(null);
  const [n, setN] = useState(FIRST);
  const shown = useMemo(() => channels.slice(0, n), [channels, n]);
  const programs = usePrograms(shown);
  // The bars move on.
  const [, tick] = useState(0);
  useEffect(() => {
    const id = setInterval(() => tick((x) => x + 1), 60000);
    return () => clearInterval(id);
  }, []);
  return (
    <div
      ref={box}
      onFocus={(e) => {
        const at = +e.target.dataset?.at;
        if (at > n - 12 && n < channels.length) setN(Math.min(channels.length, n + 24));
      }}
      onKeyDown={(e) => {
        const at = +document.activeElement?.dataset?.at;
        if (Number.isNaN(at)) return;
        if (e.key === "PageUp" || e.key === "PageDown") {
          // P+ / P-: a screenful.
          e.preventDefault();
          const rows = [...box.current.querySelectorAll("[data-at]")];
          return focusEl(rows[Math.max(0, Math.min(rows.length - 1, at + (e.key === "PageDown" ? PAGE : -PAGE)))]);
        }
        onKey?.(e, channels[at], at);
      }}
      className={`no-scrollbar overflow-y-auto px-[0.7rem] ${className}`}
    >
      {shown.map((ch, i) => {
        const p = ch.tuner && programs[ch.tuner.id];
        return (
          <div key={ch.url}>
            {header?.(i)}
            <button data-nav data-at={i} data-channel data-nav-default={(isDefault && i === 0) || undefined} onClick={() => onPlay(ch, i)}
              className="focus-row grid h-[5.6rem] w-full grid-cols-[4.2rem_5.6rem_minmax(0,1fr)_minmax(0,1.5fr)] items-center gap-[1.2rem] rounded-[1rem] px-[1.2rem] text-start">
              <span className="accent-on-focus tabular text-end text-[1.45rem] font-bold text-accent">{ch.number || i + 1}</span>
              <span className="flex h-[3.6rem] items-center justify-center">{ch.logo ? <ChannelLogo ch={ch} className="max-h-[3.2rem] max-w-[5.4rem]" /> : null}</span>
              <span className="flex min-w-0 items-center gap-[0.6rem] text-[1.5rem] font-semibold">
                <span dir="auto" className="truncate">{ch.name}</span>
                {favs?.has(ch.url) && <Heart className="h-[1.1rem] w-[1.1rem] shrink-0 fill-red-400 text-red-400" />}
              </span>
              <span className="min-w-0">
                {p?.now ? (
                  <>
                    <span className="flex items-baseline justify-between gap-[1rem]">
                      <span dir="auto" className="truncate text-[1.25rem] font-medium">{p.now}</span>
                      <span className="tabular shrink-0 text-[1rem] opacity-60">{formatTime(new Date(p.end), clock24, locale)}</span>
                    </span>
                    <Bar p={p} className="mt-[0.4rem]" />
                    {p.next && <span dir="auto" className="mt-[0.3rem] block truncate text-[1rem] opacity-60">{t("Next")}: {p.next}</span>}
                  </>
                ) : (
                  <span className="text-[1.1rem] opacity-40">{ch.radio ? t("Radio") : ""}</span>
                )}
              </span>
            </button>
          </div>
        );
      })}
    </div>
  );
}
