import { memo } from "react";
import { Lock, MoonStar, Search, Settings } from "lucide-react";
import { LogoMark } from "../components/icons";
import { useI18n } from "../lib/settings-store";

const MAIN = [
  ["home", "Home"],
  ["livetv", "Live TV"],
  ["apps", "Apps"],
  ["games", "Games"],
  ["prayer", "Prayer"],
  ["quran", "Qur'an"],
  ["cameras", "Cameras"],
  ["news", "News"],
];

// The menu along the top (Cinema, Discover). Passing over a page previews it;
// Down or OK goes into it, and Up from the top of a page comes back here.
function TopNav({ page, onPreview, onChoose, clock, kids, onExitKids, sleepLabel, onSleep, look = "pill" }) {
  const { t } = useI18n();
  const item = (id, content, label, act) => {
    const active = page === id;
    return (
      <button key={id} data-nav data-page={id} data-active={active || undefined} aria-label={label} onFocus={() => (act ? null : onPreview(id))} onClick={() => (act ? act() : onChoose(id))}
        className={`focus-row flex h-[3rem] shrink-0 items-center justify-center whitespace-nowrap rounded-full text-[1.25rem] font-semibold ${typeof content === "string" ? "px-[1.4rem]" : "w-[3rem]"} ${active ? (look === "pill" ? "bg-ink/15 text-ink" : "text-ink") : "text-ink-dim"}`}>
        {content}
      </button>
    );
  };
  const may = ([id]) => !kids || kids.includes(id);
  return (
    <nav data-sidebar data-bar="top" className="top-nav fixed inset-x-0 top-0 z-30 flex h-[6.4rem] items-center justify-between ps-[5rem] pe-[4rem]">
      <div className="flex w-[14rem] items-center gap-[0.8rem] text-accent">
        <LogoMark className="h-[2.2rem] w-[2.2rem]" />
        {sleepLabel && <span className="truncate text-[1rem] text-ink-dim">{sleepLabel}</span>}
      </div>
      <div className={`flex items-center gap-[0.2rem] ${look === "pill" ? "glass rounded-full p-[0.35rem]" : ""}`}>
        {may(["search"]) && item("search", <Search className="h-[1.4rem] w-[1.4rem]" />, t("Search"))}
        {MAIN.filter(may).map(([id, label]) => item(id, t(label), t(label)))}
        {item("sleep", <MoonStar className="h-[1.4rem] w-[1.4rem]" />, t("Sleep timer"), onSleep)}
        {kids ? item("exitkids", <Lock className="h-[1.4rem] w-[1.4rem]" />, t("Leave Kids profile"), onExitKids) : item("settings", <Settings className="h-[1.4rem] w-[1.4rem]" />, t("Settings"))}
      </div>
      <div data-clock className="tabular w-[14rem] text-end text-[1.6rem] font-semibold text-ink">{clock}</div>
    </nav>
  );
}

export default memo(TopNav);
