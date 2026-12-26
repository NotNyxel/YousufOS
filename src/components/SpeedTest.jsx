import { Gauge } from "lucide-react";
import { ActionRow, SectionTitle } from "./controls";
import { useI18n } from "../lib/settings-store";

// Settings → System: starts the test (SpeedRun, over the whole interface) and keeps the last results.
export default function SpeedTest({ settings }) {
  const { t } = useI18n();
  const results = Object.entries(settings.speed || {}).reverse();
  return (
    <>
      <SectionTitle>Speed</SectionTitle>
      <ActionRow label="Speed test" Icon={Gauge} hint="Takes half a minute: the TV walks through its pages by itself. The results go along with bug reports" onAction={() => window.dispatchEvent(new Event("yos-speed"))} />
      {results.map(([v, r]) => (
        <div key={v} data-speed-of={v} className="px-[1.5rem] py-[0.3rem] text-[1.05rem] text-ink-dim">
          <b className="text-ink">{v}</b> · {r.step ? `${t("a press takes {step} ms, the slowest {worst} ms · pages open in {open} ms", { step: r.step, worst: r.worst, open: r.open })} · ` : ""}
          {t("{fps} pictures a second · longest pause {slow} ms · started in {start} s", { fps: r.fps, slow: r.slow, start: r.start })}{r.free ? ` · ${t("{n} MB free", { n: r.free })}` : ""}
        </div>
      ))}
    </>
  );
}
