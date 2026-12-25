// Settings -> Live TV: tidying the channels, your own categories, and what
// opens when the TV turns on.
import { useState } from "react";
import { EyeOff, FolderPlus, Globe, Pencil, Radar, RotateCcw, Trash2, X } from "lucide-react";
import CountryPicker from "../components/CountryPicker";
import Sheet from "../components/Sheet";
import TextEntry from "../components/TextEntry";
import { ActionRow, OptionRow, SectionTitle, ToggleRow } from "../components/controls";
import { TYPE_ORDER, displayName } from "../lib/catalog";
import { SAT_CATEGORIES } from "../lib/satellite";
import { useI18n } from "../lib/settings-store";
import { checkChannels, deadList } from "../lib/tuner-events";
import { hasTuner } from "../lib/tuner";

const WHY = { encrypted: "Encrypted", signal: "No signal", unavailable: "Doesn't play" };

export function ChannelRows({ settings, update, setStatus }) {
  const { t, lang } = useI18n();
  const iptv = settings.iptv;
  const [open, setOpen] = useState(false);
  const mine = iptv.hiddenChannels || [];
  const dead = hasTuner() ? deadList(iptv) : [];
  const unhide = (key) => update("iptv.hiddenChannels", (l = []) => l.filter((h) => h.key !== key));
  const revive = (key) =>
    update("iptv.dead", (d = {}) => {
      const next = { ...d };
      delete next[key];
      return next;
    });
  return (
    <>
      <SectionTitle>Tidy up the channels</SectionTitle>
      <ToggleRow label="Remove test channels" hint="Anything called TEST, Test 1, تجريبي and the like" value={iptv.noTest !== false} onChange={(v) => update("iptv.noTest", v)} />
      {hasTuner() && (
        <>
          <ToggleRow label="Show each channel once" hint="When the satellite carries the same channel twice, keep the copy that works (HD first)" value={iptv.merge !== false} onChange={(v) => update("iptv.merge", v)} />
          <ToggleRow label="Skip channels that don't play" hint="Up and Down go past them, and after a few tries they're hidden" value={iptv.skipDead !== false} onChange={(v) => update("iptv.skipDead", v)} />
          <ActionRow label="Check every channel now" hint="Tries them one by one, a few seconds each (it can take over an hour). Back stops it and keeps the results" Icon={Radar} confirm
            onAction={() => !checkChannels(settings, t, lang) && setStatus(t("No satellite channels yet."))} />
        </>
      )}
      <ActionRow label="Hidden channels" hint={mine.length + dead.length ? t("{n} channels: press to bring them back", { n: mine.length + dead.length }) : t("None")} Icon={EyeOff} onAction={() => setOpen(true)} />
      {open && (
        <Sheet title={t("Hidden channels")} hint={t("OK on a channel brings it back")} onClose={() => setOpen(false)}>
          {mine.length + dead.length === 0 && <div className="px-[0.6rem] py-[1rem] text-[1.2rem] text-ink-dim">{t("No hidden channels.")}</div>}
          {mine.length + dead.length > 1 && (
            <ActionRow isDefault label="Bring all of them back" Icon={RotateCcw} confirm onAction={() => update({ iptv: { hiddenChannels: [] } }) || update("iptv.dead", () => ({}))} />
          )}
          {mine.map((h) => <ActionRow key={h.key} label={h.name} hint="Hidden by you" Icon={RotateCcw} onAction={() => unhide(h.key)} />)}
          {dead.map((h) => <ActionRow key={h.key} label={h.name} hint={WHY[h.why] || WHY.unavailable} Icon={RotateCcw} onAction={() => revive(h.key)} />)}
          <button data-nav onClick={() => setOpen(false)} className="focus-row mt-[0.8rem] rounded-full bg-ink/10 px-[1.6rem] py-[0.7rem] text-[1.15rem] font-semibold">{t("Close")}</button>
        </Sheet>
      )}
    </>
  );
}

// ------------------------------------------------------------- your own categories
const KINDS = [...new Set([...SAT_CATEGORIES.map((c) => c[1]), ...TYPE_ORDER])].filter((l) => l !== "Other" && l !== "General");

export function MyCategories({ settings, update }) {
  const { t, lang } = useI18n();
  const list = settings.iptv.custom || [];
  const [editing, setEditing] = useState(null); // id
  const [naming, setNaming] = useState(null); // id, or "new"
  const [countries, setCountries] = useState(false);
  const my = list.find((c) => c.id === editing);
  const change = (id, patch) => update("iptv.custom", (l = []) => l.map((c) => (c.id === id ? { ...c, ...patch } : c)));
  const flip = (l = [], v) => (l.includes(v) ? l.filter((x) => x !== v) : [...l, v]);
  const about = (c) =>
    [
      ...(c.types || []).map((x) => t(x)),
      ...(c.countries || []).map((x) => displayName("region", x, lang)),
      (c.channels || []).length ? t("{n} channels", { n: c.channels.length }) : "",
    ].filter(Boolean).join(" · ") || t("Empty: press to choose what goes in it");
  return (
    <>
      <SectionTitle>My categories</SectionTitle>
      {list.map((c) => <ActionRow key={c.id} label={c.name} hint={about(c)} Icon={Pencil} onAction={() => setEditing(c.id)} />)}
      <ActionRow label="New category" hint="For example “Grandma”: Egypt + series, or channels you pick one by one" Icon={FolderPlus} onAction={() => setNaming("new")} />
      {my && (
        <Sheet title={my.name} hint={t("Channels that are any of these kinds, from any of these countries")} onClose={() => setEditing(null)}>
          <ActionRow isDefault label="Name" hint={my.name} Icon={Pencil} onAction={() => setNaming(my.id)} />
          <ActionRow label="Countries" hint={(my.countries || []).map((x) => displayName("region", x, lang)).join(", ") || t("Any country")} Icon={Globe} onAction={() => setCountries(true)} />
          <SectionTitle>Kinds of channel</SectionTitle>
          {KINDS.map((k) => <ToggleRow key={k} label={k} value={(my.types || []).includes(k)} onChange={() => change(my.id, { types: flip(my.types, k) })} />)}
          <SectionTitle>Chosen channels</SectionTitle>
          {(my.channels || []).map((c) => <ActionRow key={c.key} label={c.ch?.name || c.key} hint="Press to take it out" Icon={X} onAction={() => change(my.id, { channels: my.channels.filter((x) => x.key !== c.key) })} />)}
          <div className="px-[1.5rem] py-[0.6rem] text-[1rem] leading-relaxed text-ink-faint">{t("To add a channel: in Live TV, open its options (yellow button, or hold OK with the quick menu on) → Add to one of my categories.")}</div>
          <ActionRow label="Delete this category" Icon={Trash2} danger confirm onAction={() => {
            setEditing(null);
            update("iptv.custom", (l = []) => l.filter((c) => c.id !== my.id));
          }} />
          <button data-nav onClick={() => setEditing(null)} className="focus-row mt-[0.8rem] rounded-full bg-accent px-[1.6rem] py-[0.7rem] text-[1.15rem] font-bold text-on-accent">{t("Done")}</button>
        </Sheet>
      )}
      {my && countries && (
        <CountryPicker multi title={t("Countries")} values={(my.countries || []).map((c) => c.toUpperCase())}
          onPick={(c) => change(my.id, { countries: flip(my.countries, c.code.toLowerCase()) })} onClose={() => setCountries(false)} />
      )}
      {naming && (
        <TextEntry title={t("Name of the category")} value={naming === "new" ? "" : my?.name} layout="text" arabic={lang === "ar"}
          onClose={() => setNaming(null)}
          onSave={(v) => {
            const name = v.trim();
            if (name && naming === "new") {
              const id = Date.now().toString(36);
              update("iptv.custom", (l = []) => [...l, { id, name, types: [], countries: [], channels: [] }]);
              setEditing(id);
            } else if (name) change(naming, { name });
            setNaming(null);
          }} />
      )}
    </>
  );
}

// ------------------------------------------------------------- when the TV turns on
export function StartupRow({ settings, update }) {
  const { t } = useI18n();
  const value = settings.startup?.open || "home";
  const options = [
    { value: "home", label: t("Home screen") },
    { value: "last", label: t("The last channel") },
    { value: "fav", label: t("My channels") },
    ...(settings.iptv.custom || []).map((c) => ({ value: `my:${c.id}`, label: c.name })),
    ...SAT_CATEGORIES.filter((c) => c[0] !== "other").map(([id, label]) => ({ value: id, label: t(label) })),
  ];
  return (
    <>
      <SectionTitle>Startup</SectionTitle>
      <OptionRow label="When the TV turns on, open" value={value} options={options} onChange={(v) => update("startup.open", v)}
        hint={value === "home" ? "YousufOS as usual" : "Straight to TV, like an ordinary receiver"} />
    </>
  );
}
