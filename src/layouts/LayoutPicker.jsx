import { Check } from "lucide-react";
import { useI18n } from "../lib/settings-store";
import { LAYOUTS } from ".";

// Small drawings of each layout: [x, y, width, height, colour, round] in percent.
const A = "var(--accent)";
const I = "rgb(var(--ink-rgb) / 0.85)";
const D = "rgb(var(--ink-rgb) / 0.32)";
const F = "rgb(var(--ink-rgb) / 0.16)";
const apps = (y, w, h, n, x = 6, gap = 2) => Array.from({ length: n }, (_, i) => [x + i * (w + gap), y, w, h, ["#c4302b", "#2b2b2f", "#1a86d9", "#3fae8f", "#5b3a80", "#1a6f9a", "#b5752a"][i % 7], 3]);
const rail = [18, 28, 38, 48, 58, 84].map((y, i) => [2.4, y, 2, 3.6, i === 1 ? A : D, 9]);
const DRAW = {
  classic: [...rail, [40, 26, 26, 16, I, 2], [44, 47, 18, 3, D, 9], [46, 53, 14, 3, A, 9], [76, 6, 20, 20, F, 6], [78, 11, 9, 5, I, 2], [78, 20, 12, 2, A, 9], ...apps(74, 12, 14, 4, 9)],
  cinema: [[33, 4, 34, 7, F, 9], [36, 6, 6, 3, I, 9], [44, 6, 5, 3, D, 9], [51, 6, 5, 3, D, 9], [58, 6, 5, 3, D, 9], [5, 34, 12, 2.4, A, 9], [5, 39, 34, 9, I, 2], [5, 51, 22, 3, D, 9], [5, 57, 10, 6, I, 9], [4, 68, 92, 20, F, 8], ...apps(71, 11, 14, 7, 6, 1.8), [5, 93, 14, 3, D, 9]],
  discover: [[5, 5, 5, 3, I, 9], [13, 5, 5, 3, D, 9], [21, 5, 5, 3, D, 9], [5, 10, 5, 0.9, A, 9], [5, 20, 12, 2.4, A, 9], [5, 25, 38, 8, I, 2], [5, 36, 26, 3, D, 9], ...apps(47, 11, 11, 7, 5, 2), ...[0, 1, 2, 3, 4].flatMap((i) => [[5 + i * 18.6, 65, 16.8, 16, F, 4], [6.5 + i * 18.6, 77, 8 + ((i * 3) % 6), 1.4, A, 9]]), ...[0, 1, 2, 3, 4].map((i) => [5 + i * 18.6, 88, 16.8, 12, i ? F : A, 4])],
  guide: [...rail, [8, 5, 62, 90, F, 5], ...[0, 1, 2, 3, 4, 5, 6].flatMap((i) => [[10.5, 10 + i * 12, 4, 3.4, A, 2], [18, 10 + i * 12, 14 + ((i * 5) % 8), 3.4, I, 2], [41, 9.6 + i * 12, 18, 2.4, D, 2], [41, 14 + i * 12, 27, 1, F, 9], [41, 14 + i * 12, 8 + ((i * 7) % 16), 1, A, 9]]), [76, 6, 20, 11, I, 2], [75, 26, 21, 17, F, 5], ...[0, 1, 2].flatMap((r) => [[75, 52 + r * 15, 9.8, 12, ["#c4302b", "#1a86d9", "#5b3a80"][r], 3], [86.2, 52 + r * 15, 9.8, 12, ["#2b2b2f", "#3fae8f", "#b5752a"][r], 3]])],
  mosaic: [...rail, [8, 5, 35, 38, "#1f4e8c", 5], [11, 33, 18, 5, I, 2], [45, 5, 27, 24, F, 5], [48, 12, 15, 9, I, 2], [74, 5, 22, 24, A, 5], [45, 32, 51, 36, "#1d6b4f", 5], [70, 47, 22, 5, I, 2], [8, 46, 35, 22, F, 5], [11, 58, 24, 4, I, 2], ...apps(71, 13.1, 24, 6, 8, 1.88)],
  calm: [[6, 36, 20, 6, I, 2], ...[0, 1, 2, 3, 4].map((i) => [6, 47 + i * 8, 10 + ((i * 7) % 8), 4, D, 2]), ...[0, 1, 2, 3].map((i) => [6 + i * 8, 90, 6, 2.6, D, 2]), [66, 56, 28, 20, I, 2], [76, 80, 18, 3, D, 9], [80, 86, 14, 3, A, 9]],
};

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
