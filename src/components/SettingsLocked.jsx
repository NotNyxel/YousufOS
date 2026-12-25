import { useState } from "react";
import { Lock } from "lucide-react";
import PinPad from "./PinPad";
import { useI18n } from "../lib/settings-store";

// Shown instead of the settings while they're locked (Settings -> System -> Settings lock).
export default function SettingsLocked({ pin, onOpen }) {
  const { t } = useI18n();
  const [asking, setAsking] = useState(false);
  return (
    <div className="flex h-full flex-col items-center justify-center gap-[1.4rem] text-center">
      <Lock className="h-[5rem] w-[5rem] text-accent" strokeWidth={1.6} />
      <div className="text-[2.4rem] font-bold">{t("The settings are locked")}</div>
      <button data-nav data-nav-default onClick={() => setAsking(true)} className="focus-row rounded-full bg-accent px-[2.6rem] py-[0.9rem] text-[1.4rem] font-bold text-on-accent">{t("Enter the PIN")}</button>
      {asking && (
        <PinPad title={t("Settings PIN")} onCancel={() => setAsking(false)}
          onSubmit={(v) => {
            if (v !== pin) return false;
            onOpen();
            return true;
          }} />
      )}
    </div>
  );
}
