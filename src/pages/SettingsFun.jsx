import { useState } from "react";
import { Award, CalendarHeart, Pencil, Play } from "lucide-react";
import TextEntry from "../components/TextEntry";
import { ActionRow, OptionRow, SectionTitle, ToggleRow } from "../components/controls";
import { useI18n } from "../lib/settings-store";

const open = (what) => window.dispatchEvent(new CustomEvent("yos-fun", { detail: what }));

export default function FunSection({ settings, update }) {
  const { t, lang } = useI18n();
  const fun = settings.fun || {};
  const [naming, setNaming] = useState(false);
  return (
    <>
      <SectionTitle>The home screen</SectionTitle>
      <ToggleRow isDefault label="A living sky" hint="A drawn wallpaper that follows the sun, the moon and the weather" value={!!fun.sky} onChange={(v) => update("fun.sky", v)} />
      <OptionRow label="A little friend on the home screen" hint="It sleeps at night and wears a hat on birthdays. OK pokes it" value={fun.pet || "off"} onChange={(v) => update("fun.pet", v)}
        options={[{ value: "off", label: "Nobody" }, { value: "falcon", label: "A falcon" }, { value: "oryx", label: "An oryx" }]} />
      {fun.pet && fun.pet !== "off" && <ActionRow label="Its name" hint={fun.petName || t(fun.pet === "oryx" ? "Reem" : "Saqr")} Icon={Pencil} onAction={() => setNaming(true)} />}
      <SectionTitle>When the TV turns on</SectionTitle>
      <ToggleRow label="A welcome when the TV turns on" hint="A short animation with a tune, different on Eid, National Day and birthdays. Silent at night" value={!!fun.intro} onChange={(v) => update("fun.intro", v)} />
      <ActionRow label="Show it now" Icon={Play} onAction={() => window.dispatchEvent(new Event("yos-intro"))} />
      <SectionTitle>Together</SectionTitle>
      <ToggleRow label="Reactions from phones" hint="Emoji from the phone panel float up over what you're watching" value={fun.reactions !== false} onChange={(v) => update("fun.reactions", v)} />
      <ToggleRow label="Badges" hint="Silly things to earn. What's counted stays on this TV" value={fun.badges !== false} onChange={(v) => update("fun.badges", v)} />
      <ActionRow label="See the badges" Icon={Award} onAction={() => open("badges")} />
      <ActionRow label="Your family's year" hint={t("The year so far, as a short story")} Icon={CalendarHeart} onAction={() => open("story")} />
      <div className="px-[1.5rem] pt-[0.8rem] text-[1rem] text-ink-faint">{t("Psst: some four-digit numbers do something on the home screen.")}</div>
      {naming && (
        <TextEntry title={t("Its name")} value={fun.petName} layout="text" arabic={lang === "ar"} onClose={() => setNaming(false)}
          onSave={(v) => {
            update("fun.petName", v.trim().slice(0, 20));
            setNaming(false);
          }} />
      )}
    </>
  );
}
