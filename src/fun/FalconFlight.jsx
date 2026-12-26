import { useEffect, useLayoutEffect, useRef } from "react";
import { createPortal } from "react-dom";
import { useI18n } from "../lib/settings-store";

const [W, H] = [960, 540];
const [GAP, WIDE, EVERY] = [178, 84, 300];

// Hidden behind a secret code: a falcon between the towers. OK flaps.
export default function FalconFlight({ best, onBest, onClose }) {
  const { t } = useI18n();
  const canvas = useRef(null);
  const act = useRef({});
  useLayoutEffect(() => {
    act.current = { onBest, onClose, best, again: t("Press OK to fly"), top: t("Best") };
  });
  useEffect(() => {
    const c = canvas.current.getContext("2d");
    let raf = 0;
    let last = 0;
    let g;
    let top = act.current.best || 0;
    const start = () => {
      g = { y: H / 2, v: 0, x: 0, score: 0, on: false, over: 0, towers: Array.from({ length: 5 }, (_, i) => ({ x: 700 + i * EVERY, gap: 110 + Math.random() * 200 })) };
    };
    start();
    const flap = () => {
      if (g.over) {
        if (performance.now() - g.over > 600) start();
        return;
      }
      g.on = true;
      g.v = -330;
    };
    const end = () => {
      g.over = performance.now();
      if (g.score > top) {
        top = g.score;
        act.current.onBest(top);
      }
    };
    const draw = (now) => {
      raf = requestAnimationFrame(draw);
      const dt = Math.min(0.04, (now - (last || now)) / 1000);
      last = now;
      if (g.on && !g.over) {
        const speed = 210 + Math.min(130, g.score * 5);
        g.v += 980 * dt;
        g.y += g.v * dt;
        for (const w of g.towers) {
          w.x -= speed * dt;
          if (!w.passed && w.x + WIDE < 180) {
            w.passed = true;
            g.score++;
          }
          if (w.x < 180 + 24 && w.x + WIDE > 180 - 24 && (g.y - 15 < w.gap || g.y + 15 > w.gap + GAP)) end();
        }
        if (g.towers[0].x < -WIDE) {
          g.towers.shift();
          g.towers.push({ x: g.towers.at(-1).x + EVERY, gap: 60 + Math.random() * 250 });
        }
        if (!g.over && (g.y > H - 34 || g.y < -30)) end();
      }
      const sky = c.createLinearGradient(0, 0, 0, H);
      sky.addColorStop(0, "#2c4a7c");
      sky.addColorStop(0.7, "#e39a63");
      sky.addColorStop(1, "#ffd9a0");
      c.fillStyle = sky;
      c.fillRect(0, 0, W, H);
      for (const w of g.towers) {
        for (const [y, h, up] of [[0, w.gap, true], [w.gap + GAP, H, false]]) {
          c.fillStyle = "#8a5a3a";
          c.fillRect(w.x, y, WIDE, h);
          c.fillStyle = "#6e452b";
          c.fillRect(w.x - 6, up ? h - 20 : y, WIDE + 12, 20);
          for (let i = 0; i < 3; i++) c.fillRect(w.x + 15 + i * 22, up ? h - 78 : y + 32, 10, 42);
        }
      }
      c.fillStyle = "#c98f55";
      c.fillRect(0, H - 22, W, 22);
      c.save();
      c.translate(180, g.y);
      c.rotate(Math.max(-0.5, Math.min(0.9, g.v / 700)));
      c.fillStyle = "#5a4030";
      c.beginPath();
      c.ellipse(-4, 0, 27, 13, 0, 0, 7);
      c.fill();
      c.beginPath();
      c.moveTo(-24, 0);
      c.lineTo(-46, -9);
      c.lineTo(-42, 9);
      c.fill();
      c.fillStyle = "#f2e3cb";
      c.beginPath();
      c.arc(20, -5, 11, 0, 7);
      c.fill();
      c.fillStyle = "#1b1410";
      c.beginPath();
      c.arc(23, -7, 2.4, 0, 7);
      c.fill();
      c.fillStyle = "#e9a93a";
      c.beginPath();
      c.moveTo(29, -6);
      c.lineTo(40, -1);
      c.lineTo(29, 1);
      c.fill();
      c.fillStyle = "#8a6446";
      const w = g.v < -60 ? -26 : g.v < 80 ? -4 : 20;
      c.beginPath();
      c.moveTo(-14, -3);
      c.lineTo(8, -3);
      c.lineTo(-10, w);
      c.fill();
      c.restore();
      c.textAlign = "center";
      c.fillStyle = "#fff";
      c.font = "800 56px sans-serif";
      c.fillText(String(g.score), W / 2, 76);
      if (!g.on || g.over) {
        c.font = "700 30px sans-serif";
        c.fillText(act.current.again, W / 2, H / 2 + 6);
        c.font = "600 20px sans-serif";
        c.fillText(`${act.current.top}: ${top}`, W / 2, H / 2 + 42);
      }
    };
    raf = requestAnimationFrame(draw);
    const key = (e) => {
      e.preventDefault();
      e.stopImmediatePropagation();
      if (["Escape", "Backspace", "GoBack", "BrowserBack"].includes(e.key)) act.current.onClose();
      else if (!e.repeat) flap();
    };
    window.addEventListener("keydown", key, true);
    return () => {
      cancelAnimationFrame(raf);
      window.removeEventListener("keydown", key, true);
    };
  }, []);
  return createPortal(
    <div data-nav-scope data-falcon className="fixed inset-0 z-[89] flex items-center justify-center bg-black"><canvas ref={canvas} width={W} height={H} className="h-full w-full object-contain" /></div>,
    document.body,
  );
}
