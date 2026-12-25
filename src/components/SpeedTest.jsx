import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Gauge } from "lucide-react";
import { ActionRow, SectionTitle } from "./controls";
import { android, isAndroid } from "../lib/platform";
import { useI18n } from "../lib/settings-store";

const RUN = 5000;

// Slides a wall of cards about, like the pages do, and counts the pictures drawn.
function Course({ onDone }) {
  const box = useRef(null);
  const done = useRef(onDone);
  useEffect(() => {
    let raf = 0;
    let first = 0;
    let last = 0;
    let frames = 0;
    let slow = 0;
    const step = (now) => {
      if (!first) first = now;
      else {
        frames++;
        slow = Math.max(slow, now - last);
      }
      last = now;
      const t = now - first;
      if (box.current) box.current.style.transform = `translate3d(0,${-(0.5 - Math.cos((t / RUN) * Math.PI * 6) / 2) * 60}%,0)`;
      if (t < RUN) raf = requestAnimationFrame(step);
      else done.current({ fps: Math.round((frames * 1000) / t), slow: Math.round(slow) });
    };
    raf = requestAnimationFrame(step);
    return () => cancelAnimationFrame(raf);
  }, []);
  return createPortal(
    <div data-nav-scope className="fixed inset-0 z-[90] overflow-hidden bg-black/60">
      <div ref={box} className="grid grid-cols-6 gap-[1.1rem] p-[3rem]">
        {Array.from({ length: 72 }, (_, i) => (
          <div key={i} className="glass-strong h-[11rem] rounded-[1.1rem] p-[1.2rem] text-[1.2rem] font-semibold">{i + 1}</div>
        ))}
      </div>
    </div>,
    document.body,
  );
}

export default function SpeedTest({ settings, update }) {
  const { t } = useI18n();
  const [running, setRunning] = useState(false);
  const words = (r) => `${t("{fps} pictures a second · longest pause {slow} ms · started in {start} s", { fps: r.fps, slow: r.slow, start: r.start })}${r.free ? ` · ${t("{n} MB free", { n: r.free })}` : ""}`;
  const results = Object.entries(settings.speed || {}).reverse();
  return (
    <>
      <SectionTitle>Speed</SectionTitle>
      <ActionRow label="Speed test" Icon={Gauge} hint={running ? t("Testing…") : "Takes five seconds. Results stay here, so versions can be compared"} onAction={() => setRunning(true)} />
      {results.map(([v, r]) => (
        <div key={v} className="px-[1.5rem] py-[0.3rem] text-[1.05rem] text-ink-dim">
          <b className="text-ink">{v}</b> · {words(r)}
        </div>
      ))}
      {running && (
        <Course
          onDone={(r) => {
            const free = isAndroid() && android().freeMemory ? +android().freeMemory() || 0 : 0;
            const one = { ...r, start: ((window.__yosStarted || 0) / 1000).toFixed(1), free };
            // The last few versions.
            update("speed", (old = {}) => Object.fromEntries([...Object.entries(old).filter(([v]) => v !== __APP_VERSION__), [__APP_VERSION__, one]].slice(-6)));
            setRunning(false);
          }}
        />
      )}
    </>
  );
}
