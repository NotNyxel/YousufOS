// Settings -> Reminders: messages at set times ("Time for your medicine").
import { useState } from "react";
import { BellPlus, Pencil, Play, Trash2 } from "lucide-react";
import Sheet from "../components/Sheet";
import TextEntry from "../components/TextEntry";
import { ActionRow, OptionRow, SectionTitle, ToggleRow } from "../components/controls";
import { EVERY_DAY, NOTE_TEXTS } from "../lib/notes";
import { formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";

const two = (n) => String(n).padStart(2, "0");

export function NoteRows({ settings, update, preview }) {
  const { t, lang, locale } = useI18n();
  const list = settings.notes?.list || [];
  const [editing, setEditing] = useState(null);
  const [typing, setTyping] = useState(false);
  const note = list.find((n) => n.id === editing);
  const change = (patch) => update("notes.list", (l = []) => l.map((n) => (n.id === editing ? { ...n, ...patch } : n)));
  const clock = (time) => {
    const [h, m] = time.split(":").map(Number);
    return formatTime(new Date(2026, 0, 1, h, m), settings.clock24, locale);
  };
  const dayName = (d, style = "long") => new Date(2026, 0, 4 + d).toLocaleDateString(locale, { weekday: style }); // 4 January 2026: a Sunday
  const days = (n) => n.date ? new Date(`${n.date}T12:00`).toLocaleDateString(locale, { weekday: "long", day: "numeric", month: "long" }) : ((n.days || EVERY_DAY).length === 7 ? t("Every day") : (n.days || []).map((d) => dayName(d, "short")).join(", ") || t("No days"));
  const add = () => {
    const id = Date.now().toString(36);
    update("notes.list", (l = []) => [...l, { id, text: NOTE_TEXTS[0], time: "08:00", days: EVERY_DAY, sound: true, on: true }]);
    setEditing(id);
  };
  const [h, m] = (note?.time || "08:00").split(":").map(Number);
  const own = note && !NOTE_TEXTS.includes(note.text);
  return (
    <>
      <SectionTitle>Reminders at a set time</SectionTitle>
      {list.map((n) => (
        <ActionRow key={n.id} label={`${clock(n.time)} · ${t(n.text)}`} hint={n.on === false ? t("Off") : days(n)} Icon={Pencil} onAction={() => setEditing(n.id)} />
      ))}
      <ActionRow isDefault label="New reminder" hint="A big message with a sound, for medicine or anything else. The channel pauses until someone presses OK" Icon={BellPlus} onAction={add} />
      {note && (
        <Sheet title={t("Reminder")} onClose={() => setEditing(null)}>
          <OptionRow isDefault label="Message" value={note.text} onChange={(v) => change({ text: v })}
            options={[...NOTE_TEXTS, ...(own ? [note.text] : [])].map((x) => ({ value: x, label: x }))} />
          <ActionRow label="Write your own message" hint={own ? note.text : "In English or Arabic; you can also type it on the phone remote"} Icon={Pencil} onAction={() => setTyping(true)} />
          <OptionRow label="Hour" value={h} onChange={(v) => change({ time: `${two(v)}:${two(m)}` })} options={Array.from({ length: 24 }, (_, i) => ({ value: i, label: clock(`${i}:${m}`) }))} />
          <OptionRow label="Minutes" value={m} onChange={(v) => change({ time: `${two(h)}:${two(v)}` })} options={Array.from({ length: 12 }, (_, i) => ({ value: i * 5, label: two(i * 5) }))} />
          <ToggleRow label="Sound" hint="Rings again every minute until OK is pressed" value={note.sound !== false} onChange={(v) => change({ sound: v })} />
          <ToggleRow label="On" value={note.on !== false} onChange={(v) => change({ on: v })} />
          <ActionRow label="Show it now" Icon={Play} onAction={() => {
            setEditing(null);
            preview(note);
          }} />
          {!note.date && <SectionTitle>Days</SectionTitle>}
          {!note.date && EVERY_DAY.map((d) => (
            <ToggleRow key={d} label={dayName(d)} value={(note.days || EVERY_DAY).includes(d)}
              onChange={(v) => change({ days: v ? [...(note.days || EVERY_DAY), d].sort() : (note.days || EVERY_DAY).filter((x) => x !== d) })} />
          ))}
          <ActionRow label="Delete this reminder" Icon={Trash2} danger confirm onAction={() => {
            setEditing(null);
            update("notes.list", (l = []) => l.filter((n) => n.id !== note.id));
          }} />
          <button data-nav onClick={() => setEditing(null)} className="focus-row mt-[0.8rem] rounded-full bg-accent px-[1.6rem] py-[0.7rem] text-[1.15rem] font-bold text-on-accent">{t("Done")}</button>
        </Sheet>
      )}
      {typing && (
        <TextEntry title={t("Message")} value={own ? note.text : ""} layout="text" arabic={lang === "ar"} onClose={() => setTyping(false)}
          onSave={(v) => {
            if (v.trim()) change({ text: v.trim() });
            setTyping(false);
          }} />
      )}
    </>
  );
}
