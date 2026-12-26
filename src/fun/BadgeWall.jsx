import { Lock } from "lucide-react";
import Sheet from "../components/Sheet";
import { useI18n } from "../lib/settings-store";
import { BADGES } from "./badges";
import { useStats } from "./stats";

export default function BadgeWall({ onClose }) {
  const { t, locale } = useI18n();
  const s = useStats();
  const n = BADGES.filter((b) => s.got[b.id]).length;
  return (
    <Sheet title={t("Badges")} hint={t("{n} of {all} earned", { n, all: BADGES.length })} width="104rem" onClose={onClose}>
      <div data-badges className="grid grid-cols-6 gap-[1.1rem] p-[0.6rem]">
        {BADGES.map((b, i) => {
          const at = s.got[b.id];
          return (
            <button key={b.id} data-nav data-nav-default={i === 0 || undefined} className={`flex h-[14.4rem] flex-col items-center justify-start gap-[0.4rem] rounded-[1.3rem] p-[1rem] text-center focus:ring-[0.22rem] focus:ring-ink ${at ? "bg-accent/20" : "bg-ink/5"}`}>
              <span className={`flex h-[4.6rem] items-center text-[3.6rem] leading-none ${at ? "" : "opacity-25 grayscale"}`}>{at ? b.icon : <Lock className="h-[2.6rem] w-[2.6rem]" />}</span>
              <span className={`text-[1.25rem] font-bold leading-tight ${at ? "" : "opacity-60"}`}>{t(b.title)}</span>
              <span className="text-[1rem] leading-snug opacity-65">{at ? new Date(`${at}T12:00`).toLocaleDateString(locale, { day: "numeric", month: "long" }) : t(b.hint)}</span>
            </button>
          );
        })}
      </div>
    </Sheet>
  );
}
