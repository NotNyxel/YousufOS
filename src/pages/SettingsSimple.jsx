// Settings -> Simple mode, and Settings -> TV (the TV's own settings, page by page).
import { useState } from "react";
import { Accessibility, AppWindow, Bluetooth, CalendarClock, Clock, HardDrive, Info, Keyboard, Languages, MonitorCog, Radar, ShieldCheck, Tv, UserRound, Volume1, Volume2, Wifi } from "lucide-react";
import { ActionRow, OptionRow, SectionTitle, ToggleRow } from "../components/controls";
import { android, isAndroid } from "../lib/platform";
import { useI18n } from "../lib/settings-store";
import { DEFAULT_TILES, MAX_TILES, tileChoices } from "../lib/simple";
import { hasTuner } from "../lib/tuner";
import RemoteButtons from "./RemoteButtons";

export function SimpleSection({ settings, update, apps }) {
  const { t } = useI18n();
  const s = settings.simple || {};
  const tiles = s.tiles || DEFAULT_TILES;
  const choices = tileChoices(apps, t, settings.iptv?.custom);
  const setTile = (i, v) =>
    update("simple.tiles", (l = DEFAULT_TILES) => {
      const n = Array.from({ length: MAX_TILES }, (_, k) => l[k] || "");
      n[i] = v;
      return n;
    });
  return (
    <>
      <SectionTitle>Simple mode</SectionTitle>
      <ToggleRow isDefault label="Simple mode" hint="A home screen with a few big buttons, and nothing else" value={!!s.active} onChange={(v) => update("simple.active", v)} />
      <SectionTitle>The big buttons</SectionTitle>
      {Array.from({ length: MAX_TILES }, (_, i) => (
        <OptionRow key={i} label={t("Button {n}", { n: i + 1 })} value={choices.some((c) => c.value === tiles[i]) ? tiles[i] : ""} options={choices} onChange={(v) => setTile(i, v)} />
      ))}
      <OptionRow label="TV buttons start with" value={s.start || "first"} onChange={(v) => update("simple.start", v)}
        hint={(s.start || "first") === "first" ? "Always the first channel in the list" : "The channel that was on last time"}
        options={[{ value: "first", label: "First channel" }, { value: "last", label: "Last channel" }]} />
      <RemoteButtons settings={settings} update={update} action="simple" />
      <div className="px-[1.5rem] pt-[0.6rem] text-[1rem] leading-relaxed text-ink-faint">
        {!isAndroid() ? t("To leave Simple mode, choose “Full menu” at the bottom of the screen, or press Ctrl+M. “My channels” are your Live TV favourites.") : t("To leave Simple mode, press that button again, or hold OK on “Full menu” at the bottom of the screen. “My channels” are your Live TV favourites.")}
      </div>
    </>
  );
}

const PAGES = [
  ["network", "Wi-Fi and network", Wifi],
  ["picture", "Picture and display", MonitorCog],
  ["sound", "Sound", Volume2],
  ["bluetooth", "Remotes and Bluetooth", Bluetooth],
  ["accounts", "Accounts", UserRound],
  ["applist", "Apps on this TV", AppWindow],
  ["storage", "Storage", HardDrive],
  ["date", "Date and time", CalendarClock],
  ["language", "TV language", Languages],
  ["keyboard", "Keyboard", Keyboard],
  ["accessibility", "Accessibility", Accessibility],
  ["security", "Security", ShieldCheck],
  ["dream", "Screen off and energy", Clock],
  ["about", "About this TV", Info],
];

export function TvSection() {
  const { t } = useI18n();
  // Only the pages this TV has.
  const [have] = useState(() => {
    try {
      return JSON.parse(android().settingsPages());
    } catch {
      return [];
    }
  });
  const [level, setLevel] = useState(() => (isAndroid() ? android().volume(0) : 0));
  if (!isAndroid()) return null;
  return (
    <>
      <SectionTitle>TV</SectionTitle>
      <ActionRow isDefault label="Volume up" hint={t("Now {n}%", { n: level })} Icon={Volume2} onAction={() => setLevel(android().volume(1))} />
      <ActionRow label="Volume down" hint={t("Now {n}%", { n: level })} Icon={Volume1} onAction={() => setLevel(android().volume(-1))} />
      {hasTuner() && <ActionRow label="Scan for channels" hint={t("The TV's own satellite scan")} Icon={Radar} onAction={() => android().tvSetup()} />}
      {PAGES.filter(([id]) => have.includes(id)).map(([id, label, Icon]) => (
        <ActionRow key={id} label={label} Icon={Icon} onAction={() => android().openSettings(id)} />
      ))}
      <ActionRow label="All TV settings" hint={t("Everything else, in the TV's own menu")} Icon={Tv} onAction={() => android().openSettings("")} />
      <div className="px-[1.5rem] pt-[0.6rem] text-[1rem] leading-relaxed text-ink-faint">{t("These open the TV's own pages. Press Back to return here.")}</div>
    </>
  );
}
