// The speed test: slides a wall of cards about, then walks through the real
// pages by itself, pressing the arrows, and measures what a person would feel.
import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { pressKey } from "../lib/nav";
import { android, isAndroid } from "../lib/platform";
import { useI18n } from "../lib/settings-store";

const RUN = 5000;
const PAGES = ["home", "apps", "livetv", "quran", "settings"]; // livetv only where it's a web page
const frame = () => new Promise((r) => requestAnimationFrame(r));
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const middle = (l) => [...l].sort((a, b) => a - b)[Math.floor(l.length / 2)] || 0;

function graphics() {
  try {
    const gl = document.createElement("canvas").getContext("webgl");
    const x = gl.getExtension("WEBGL_debug_renderer_info");
    const name = String(gl.getParameter(x ? x.UNMASKED_RENDERER_WEBGL : gl.RENDERER)).slice(0, 60);
    gl.getExtension("WEBGL_lose_context")?.loseContext();
    return name;
  } catch {
    return "";
  }
}

async function wall(box) {
  const first = await frame();
  let [last, frames, slow, t] = [first, 0, 0, 0];
  while (t < RUN) {
    const now = await frame();
    frames++;
    slow = Math.max(slow, now - last);
    last = now;
    t = now - first;
    if (box) box.style.transform = `translate3d(0,${-(0.5 - Math.cos((t / RUN) * Math.PI * 6) / 2) * 60}%,0)`;
  }
  return { fps: Math.round((frames * 1000) / t), slow: Math.round(slow) };
}

async function walk(go, alive, native) {
  const [steps, opens] = [[], {}];
  for (const page of PAGES.filter((p) => p !== "livetv" || !native)) {
    if (!alive()) return null;
    let t0 = performance.now();
    go(page);
    const there = () => document.querySelector(`[data-shown="${page}"] [data-nav]`);
    while (!there() && performance.now() - t0 < 6000) await wait(16);
    await frame();
    await frame();
    opens[page] = Math.round(performance.now() - t0);
    await wait(700);
    for (const key of ["ArrowDown", "ArrowDown", "ArrowDown", "ArrowUp", "ArrowDown", "ArrowUp"]) {
      if (!alive()) return null;
      t0 = performance.now();
      pressKey(key);
      // The first frame carries the change; the second one says it's done.
      await frame();
      await frame();
      steps.push(performance.now() - t0);
      await wait(260);
    }
  }
  return { step: Math.round(middle(steps)), worst: Math.round(Math.max(...steps)), open: Math.round(middle(Object.values(opens))), opens };
}

export default function SpeedRun({ go, onDone, native }) {
  const { t } = useI18n();
  const box = useRef(null);
  const ref = useRef({ go, onDone, native });
  useEffect(() => {
    ref.current = { go, onDone, native };
  });
  const [walking, setWalking] = useState(false);
  useEffect(() => {
    let on = true;
    (async () => {
      const a = await wall(box.current);
      if (!on) return;
      setWalking(true);
      await wait(200);
      const b = await walk((p) => ref.current.go(p), () => on, ref.current.native);
      if (!on || !b) return;
      const free = isAndroid() && android().freeMemory ? +android().freeMemory() || 0 : 0;
      const web = navigator.userAgent.match(/Chrome\/(\d+)/)?.[1] || "";
      ref.current.onDone({ ...a, ...b, free, gpu: graphics(), web, dpr: window.devicePixelRatio, start: ((window.__yosStarted || 0) / 1000).toFixed(1) });
    })();
    return () => {
      on = false;
    };
  }, []);
  return createPortal(
    walking ? (
      <div data-speed className="pointer-events-none fixed bottom-[2rem] left-1/2 z-[90] -translate-x-1/2 rounded-full bg-black/85 px-[2rem] py-[0.8rem] text-[1.3rem] font-semibold text-white">{t("Speed test: the TV is pressing the buttons itself. Please wait…")}</div>
    ) : (
      <div data-speed data-nav-scope className="fixed inset-0 z-[90] overflow-hidden bg-black/60">
        <div ref={box} style={{ willChange: "transform" }} className="grid grid-cols-6 gap-[1.1rem] p-[3rem]">
          {Array.from({ length: 72 }, (_, i) => <div key={i} className="glass-strong h-[11rem] rounded-[1.1rem] p-[1.2rem] text-[1.2rem] font-semibold">{i + 1}</div>)}
        </div>
      </div>
    ),
    document.body,
  );
}
