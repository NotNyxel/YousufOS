import { Check } from "lucide-react";
import { useI18n } from "../lib/settings-store";
import { LAYOUTS } from ".";
import { DRAW } from "./drawings";

/** The six looks, drawn small. OK wears one straight away. */
export default function LayoutPicker({ value, onPick, isDefault = false }) {
  const { t } = useI18n();
  const now = LAYOUTS.some((l) => l.id === value) ? value : "classic";
  return (
    <div className="grid grid-cols-3 gap-[1.2rem] px-[0.8rem] py-[0.6rem]" data-layouts>
      {LAYOUTS.map((l) => {
        const on = l.id === now;
        return (
          <button key={l.id} data-nav data-label={t(l.label)} data-nav-default={(isDefault && on) || undefined} onClick={() => onPick(l.id)} className="group rounded-[1.2rem] text-start transition-transform focus:z-10 focus:scale-[1.04]">
            <span dir="ltr" className={`relative block aspect-video overflow-hidden rounded-[1rem] group-focus:ring-[0.25rem] group-focus:ring-ink ${on ? "ring-[0.18rem] ring-accent" : "ring-1 ring-line"}`} style={{ background: "linear-gradient(170deg, color-mix(in srgb, var(--canvas) 70%, #3b6ea5), var(--canvas) 75%)" }}>
              {DRAW[l.id].map(([x, y, w, h, c, r], i) => (
                <i key={i} className="absolute" style={{ left: `${x}%`, top: `${y}%`, width: `${w}%`, height: `${h}%`, background: c, borderRadius: r === 9 ? 99 : `${r / 12}rem` }} />
              ))}
              {on && <span className="absolute end-[0.6rem] top-[0.6rem] flex h-[1.9rem] w-[1.9rem] items-center justify-center rounded-full bg-accent text-on-accent"><Check className="h-[1.2rem] w-[1.2rem]" strokeWidth={3} /></span>}
            </span>
            <span className="mt-[0.6rem] block px-[0.3rem] text-[1.2rem] font-bold">{t(l.label)}</span>
            <span className="block min-h-[2.6rem] px-[0.3rem] text-[0.95rem] leading-snug text-ink-dim">{t(l.hint)}</span>
          </button>
        );
      })}
    </div>
  );
}
