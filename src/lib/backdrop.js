// What's behind the pages on a TV: the wallpaper, out of focus and dark enough
// to read on. It's painted once, small, for each photo. A real blur over the
// photo is worked out again for every frame, which a TV's chip can't keep up with.
import { useEffect } from "react";

const W = 480;
const H = 270;

const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) || 0);

async function paint(url, canvas, light) {
  const img = new Image();
  if (/^https?:/i.test(url)) img.crossOrigin = "anonymous";
  img.src = url;
  await img.decode();
  const c = document.createElement("canvas");
  c.width = W;
  c.height = H;
  const x = c.getContext("2d", { willReadFrequently: true });
  // Halved twice, then blurred: smooth, without the blocks of one big step.
  const k = Math.max(W / img.naturalWidth, H / img.naturalHeight) * 1.08;
  const [w, h] = [img.naturalWidth * k, img.naturalHeight * k];
  x.filter = "blur(9px) saturate(1.7)";
  x.drawImage(img, (W - w) / 2, (H - h) / 2, w, h);
  x.filter = "none";
  const d = x.getImageData(0, 0, W, H).data;
  let sum = 0;
  for (let i = 0; i < d.length; i += 64) sum += d[i] * 0.3 + d[i + 1] * 0.59 + d[i + 2] * 0.11;
  const mean = sum / (d.length / 64);
  // A bright sky is held back more than a night street, so the words read equally well on both.
  const keep = light ? Math.min(0.34, (0.34 * mean) / 170) : Math.min(0.5, 40 / Math.max(mean, 1));
  const [r, g, b] = rgb(canvas);
  x.fillStyle = `rgb(${r} ${g} ${b} / ${1 - keep})`;
  x.fillRect(0, 0, W, H);
  const down = x.createLinearGradient(0, 0, 0, H);
  down.addColorStop(0, `rgb(${r} ${g} ${b} / 0.05)`);
  down.addColorStop(1, `rgb(${r} ${g} ${b} / 0.6)`);
  x.fillStyle = down;
  x.fillRect(0, 0, W, H);
  const blob = await new Promise((ok) => c.toBlob(ok, "image/png"));
  return URL.createObjectURL(blob);
}

/** Keeps --backdrop on the page in step with the wallpaper (index.css, .page-veil). */
export function useBackdrop(url, canvas, light, on) {
  useEffect(() => {
    const root = document.documentElement;
    root.dataset.wall = url || "";
    if (!on || !url || !/^#[0-9a-f]{6}$/i.test(canvas)) {
      root.style.removeProperty("--backdrop");
      root.dataset.backdrop = "";
      return;
    }
    let alive = true;
    let made = "";
    // After the photo itself has faded in.
    const id = setTimeout(() => {
      paint(url, canvas, light).then(async (u) => {
        const ready = new Image();
        ready.src = u;
        await ready.decode().catch(() => {});
        if (!alive) return URL.revokeObjectURL(u);
        made = u;
        root.style.setProperty("--backdrop", `url("${u}")`);
        root.dataset.backdrop = url;
      }, () => alive && root.style.removeProperty("--backdrop")); // can't be read: the plain ground
    }, root.dataset.backdrop ? 1500 : 200);
    return () => {
      alive = false;
      clearTimeout(id);
      if (made) setTimeout(() => URL.revokeObjectURL(made), 10000);
    };
  }, [url, canvas, light, on]);
}
