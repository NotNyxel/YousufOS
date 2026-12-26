// What a native screen (Backdrop.kt) stands on, described for it: the wallpaper
// out of focus and the side menu as it looks now, so it can be drawn the same.
import { android } from "./platform";
import { backdropNow } from "./backdrop";

/** A computed colour as #aarrggbb ("" when nothing would show). */
const ink = document.createElement("canvas").getContext("2d", { willReadFrequently: true });
export function argb(css) {
  if (!css || css === "none" || css === "transparent") return "";
  ink.clearRect(0, 0, 1, 1);
  ink.fillStyle = "#000";
  ink.fillStyle = css;
  ink.fillRect(0, 0, 1, 1);
  const [r, g, b, a] = ink.getImageData(0, 0, 1, 1).data;
  return a ? "#" + [a, r, g, b].map((n) => n.toString(16).padStart(2, "0")).join("") : "";
}

/** Arcs written the short way ("a2 2 0 01-2 2": two flags and a number run together), which Android can't read, spelled out. */
function spelled(d) {
  return d.replace(/([aA])([^a-zA-Z]*)/g, (_, c, args) => {
    const out = [];
    let at = 0;
    while (at < args.length) {
      const flag = out.length % 7 === 3 || out.length % 7 === 4;
      const m = (flag ? /^[\s,]*([01])/ : /^[\s,]*([-+]?(?:\d+\.?\d*|\.\d+)(?:e[-+]?\d+)?)/i).exec(args.slice(at));
      if (!m) break;
      out.push(m[1]);
      at += m[0].length;
    }
    return c + out.join(" ") + " ";
  });
}

const num = (e, k) => +e.getAttribute(k) || 0;
/** Any simple SVG shape as path data. */
export function pathOf(e) {
  const round = (cx, cy, rx, ry) => `M${cx - rx} ${cy}a${rx} ${ry} 0 1 0 ${rx * 2} 0a${rx} ${ry} 0 1 0 ${-rx * 2} 0z`;
  switch (e.tagName) {
    case "path": return spelled(e.getAttribute("d") || "");
    case "circle": return round(num(e, "cx"), num(e, "cy"), num(e, "r"), num(e, "r"));
    case "ellipse": return round(num(e, "cx"), num(e, "cy"), num(e, "rx"), num(e, "ry"));
    case "line": return `M${num(e, "x1")} ${num(e, "y1")}L${num(e, "x2")} ${num(e, "y2")}`;
    case "polyline":
    case "polygon": return `M${e.getAttribute("points").trim()}${e.tagName === "polygon" ? "z" : ""}`;
    case "rect": {
      const [x, y, w, h] = ["x", "y", "width", "height"].map((k) => num(e, k));
      const r = Math.min(num(e, "rx") || num(e, "ry"), w / 2, h / 2);
      return r ? `M${x + r} ${y}h${w - 2 * r}a${r} ${r} 0 0 1 ${r} ${r}v${h - 2 * r}a${r} ${r} 0 0 1 ${-r} ${r}h${2 * r - w}a${r} ${r} 0 0 1 ${-r} ${-r}v${2 * r - h}a${r} ${r} 0 0 1 ${r} ${-r}z` : `M${x} ${y}h${w}v${h}h${-w}z`;
    }
    default: return "";
  }
}

export function nativeGround() {
  const root = document.documentElement;
  const css = getComputedStyle(root);
  const k = window.devicePixelRatio || 1;
  const px = (r) => [r.left * k, r.top * k, r.width * k, r.height * k];
  const items = [];
  const nav = document.querySelector("[data-sidebar]");
  const top = nav?.dataset.bar === "top";
  // The labels and the panel only show while the remote is in the menu; a clock would stand still.
  const skip = ".side-label, .side-panel, .side-dim, [data-clock]";
  const walk = (e) => {
    if (e.matches(skip)) return;
    const s = getComputedStyle(e);
    if (s.display === "none" || s.visibility === "hidden") return;
    const r = e.getBoundingClientRect();
    if (e.tagName === "svg") {
      const v = (e.getAttribute("viewBox") || "0 0 24 24").split(/[\s,]+/).map(Number);
      const shapes = [...e.querySelectorAll("path,circle,ellipse,line,polyline,polygon,rect")].map((p) => {
        const c = getComputedStyle(p);
        return { d: pathOf(p), fill: argb(c.fill), stroke: argb(c.stroke), width: parseFloat(c.strokeWidth) || 0 };
      }).filter((p) => p.d && (p.fill || p.stroke));
      if (shapes.length) items.push({ at: px(r), view: v, shapes });
      return;
    }
    const color = argb(s.backgroundColor);
    if (color && r.width) items.push({ box: [...px(r), (parseFloat(s.borderTopLeftRadius) || 0) * k], color });
    for (const c of e.childNodes) {
      if (c.nodeType === 1) walk(c);
      else if (c.nodeType === 3 && c.data.trim()) items.push({ text: c.data.trim(), x: (r.left + r.width / 2) * k, y: (r.top + r.height / 2) * k, size: parseFloat(s.fontSize) * k, weight: +s.fontWeight || 400, color: argb(s.color) });
    }
  };
  if (nav) walk(nav);
  const { key, picture } = backdropNow();
  return {
    key, canvas: css.getPropertyValue("--canvas").trim(), rtl: root.dir === "rtl", items,
    rail: nav && !top ? 9 * parseFloat(css.fontSize) * k : 0,
    ...(key && !android().hasGround?.(key) ? { picture } : {}),
  };
}
