import { memo } from "react";
import { Cake, ShoppingCart, StickyNote, Trophy } from "lucide-react";
import { useI18n } from "../lib/settings-store";

const ICON = { match: Trophy, birthday: Cake, note: StickyNote, shopping: ShoppingCart };

/** What the family should know now, as small cards on the home screen. OK opens the board. items: useFamily(). */
function FamilyStrip({ items, className = "", card = "w-[25rem]", max = 3 }) {
  const { t } = useI18n();
  if (!items?.length) return null;
  return (
    <div data-family data-nav-row className={`flex flex-col gap-[0.7rem] ${className}`} aria-label={t("Family board")}>
      {items.slice(0, max).map((x) => {
        const Icon = ICON[x.kind];
        return (
          <button key={x.id} data-nav onClick={() => window.dispatchEvent(new Event("yos-board"))}
            className={`glass-strong ring-out flex items-center gap-[1rem] rounded-[1.2rem] px-[1.2rem] py-[0.8rem] text-start text-ink focus:z-10 focus:scale-[1.04] ${card}`}>
            <Icon className="h-[1.8rem] w-[1.8rem] shrink-0 text-accent" strokeWidth={1.8} />
            <span className="min-w-0 flex-1">
              <span dir="auto" className="block truncate text-[1.25rem] font-bold leading-snug">{x.title}</span>
              {x.sub && <span dir="auto" className="block truncate text-[1.02rem] text-ink-dim">{x.sub}</span>}
            </span>
          </button>
        );
      })}
    </div>
  );
}
export default memo(FamilyStrip);
