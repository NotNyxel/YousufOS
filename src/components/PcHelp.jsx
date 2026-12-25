// Windows / Linux: what the keyboard, mouse and controller do (F1, and Settings -> System).
import { useEffect } from "react";
import { createPortal } from "react-dom";
import { Gamepad2, Keyboard, Mouse } from "lucide-react";
import { SectionTitle } from "./controls";
import { focusDefault } from "../lib/nav";
import { useI18n } from "../lib/settings-store";

const LISTS = [
  ["Keyboard", Keyboard, [
    ["← ↑ ↓ →", "Move"],
    ["Enter", "Open"],
    ["Esc", "Back"],
    ["Shift + Enter", "Favourite, options, or hide a category"],
    ["Ctrl + 1 … 9", "Home, Live TV, Apps, Games, Prayer, Qur'an, Cameras, News, Settings"],
    ["Ctrl + F", "Search"],
    ["Ctrl + M", "Simple mode on / off"],
    ["Ctrl + ↑ / ↓", "Volume"],
    ["Page Up / Down", "Next page, or a screenful of channels in Live TV"],
    ["F11", "Window or full screen"],
    ["F1", "This list"],
  ]],
  ["Mouse", Mouse, [
    ["Click", "Open"],
    ["Right click", "Favourite, options, or hide a category"],
    ["Side button", "Back"],
  ]],
  ["Controller", Gamepad2, [
    ["D-pad / left stick", "Move"],
    ["A · B", "Open · Back"],
    ["Y", "Favourite, options, or hide a category"],
    ["LB / RB", "Switch pages"],
    ["LT / RT", "Volume"],
    ["Menu · View", "Side menu · Home"],
    ["Xbox", "Back to YousufOS from any app"],
  ]],
];

function Rows({ rows }) {
  const { t } = useI18n();
  return (
    <div className="grid grid-cols-[auto_1fr] items-baseline gap-x-[1.4rem] gap-y-[0.55rem] text-[1.05rem]">
      {rows.map(([k, v]) => (
        <div key={k} className="contents">
          <kbd dir="ltr" className="justify-self-start whitespace-nowrap rounded-[0.5rem] bg-ink/10 px-[0.7rem] py-[0.2rem] font-sans font-semibold text-ink">{t(k)}</kbd>
          <span className="text-ink-dim">{t(v)}</span>
        </div>
      ))}
    </div>
  );
}

export function PcControlsList() {
  return LISTS.map(([title, , rows]) => (
    <div key={title}>
      <SectionTitle>{title}</SectionTitle>
      <div className="px-[1.5rem] py-[0.5rem]">
        <Rows rows={rows} />
      </div>
    </div>
  ));
}

export default function PcHelp({ onClose }) {
  const { t } = useI18n();
  useEffect(() => {
    const id = requestAnimationFrame(() => focusDefault());
    const onKey = (e) => {
      if (!["Escape", "Backspace", "BrowserBack", "GoBack"].includes(e.key)) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      onClose();
    };
    window.addEventListener("keydown", onKey, true);
    return () => {
      cancelAnimationFrame(id);
      window.removeEventListener("keydown", onKey, true);
    };
  }, [onClose]);
  return createPortal(
    <div data-nav-scope className="fixed inset-0 z-[92] flex items-center justify-center bg-black/70" onClick={onClose}>
      <div onClick={(e) => e.stopPropagation()} className="glass-strong max-h-[92vh] overflow-y-auto rounded-[1.8rem] p-[2.2rem] shadow-2xl">
        <div className="flex gap-[3rem]">
          {[LISTS.slice(0, 1), LISTS.slice(1)].map((col, i) => (
            <div key={i} className="flex flex-col gap-[1.8rem]">
              {col.map(([title, Icon, rows]) => (
                <div key={title}>
                  <div className="mb-[0.9rem] flex items-center gap-[0.7rem] text-[1.4rem] font-bold">
                    <Icon className="h-[1.6rem] w-[1.6rem] text-accent" /> {t(title)}
                  </div>
                  <Rows rows={rows} />
                </div>
              ))}
            </div>
          ))}
        </div>
        <button data-nav data-nav-default onClick={onClose} className="focus-row mt-[1.8rem] rounded-full bg-accent px-[1.8rem] py-[0.7rem] text-[1.1rem] font-semibold text-on-accent">{t("Close")}</button>
      </div>
    </div>,
    document.body,
  );
}
