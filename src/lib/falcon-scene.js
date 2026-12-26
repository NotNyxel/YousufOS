// Falcon Mode, the describing half: what a page looks like, as a list of things
// to draw (boxes, gradients, words, pictures, icons) and the buttons on it with
// where each arrow leads. Falcon.kt draws that and moves the highlight itself,
// so a press doesn't pass through the web engine at all.
import { argb, pathOf } from "./native-ground";
import { nextFocus } from "./nav";

const px = (s) => parseFloat(s) || 0;
const round = (n) => Math.round(n * 10) / 10;

// ---- Pictures: sent once each, under a name of their own ---------------------
const named = new Map(); // src -> {id, state: "making" | "sent" | "bad"}
let made = 0;
async function send(src, id, api) {
  const img = new Image();
  if (/^https?:/i.test(src) && !src.startsWith(location.origin)) img.crossOrigin = "anonymous";
  img.src = src;
  await img.decode();
  const vector = /svg/i.test(src.slice(0, 60)) || /\.svg/i.test(src);
  // As large as it can get on a card; a vector as sharp as that.
  const k = Math.min(vector ? 99 : 1, 420 / Math.max(img.naturalWidth || 420, 1), 260 / Math.max(img.naturalHeight || 260, 1));
  const c = document.createElement("canvas");
  c.width = Math.max(1, Math.round((img.naturalWidth || 420) * k));
  c.height = Math.max(1, Math.round((img.naturalHeight || 260) * k));
  c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
  api.falconPicture(id, c.toDataURL("image/png"));
}
function picture(src, api, again) {
  let p = named.get(src);
  if (!p) {
    named.set(src, (p = { id: `p${++made}`, state: "making" }));
    send(src, p.id, api).then(() => (p.state = "sent"), () => (p.state = "bad")).finally(again);
  }
  return p;
}

// ---- Gradients ------------------------------------------------------------------
/** Splits at the commas that aren't inside brackets. */
function parts(s) {
  const out = [];
  let depth = 0;
  let from = 0;
  for (let i = 0; i < s.length; i++) {
    if (s[i] === "(") depth++;
    else if (s[i] === ")") depth--;
    else if (s[i] === "," && !depth) out.push(s.slice(from, i).trim()), (from = i + 1);
  }
  out.push(s.slice(from).trim());
  return out;
}
const SIDES = { "to top": 0, "to top right": 45, "to right": 90, "to bottom right": 135, "to bottom": 180, "to bottom left": 225, "to left": 270, "to top left": 315 };
/** A computed linear or radial gradient, or null when it's something else. */
export function gradient(css, x, y, w, h) {
  const m = /^(linear|radial)-gradient\((.*)\)$/s.exec(css.trim());
  if (!m) return null;
  const list = parts(m[2]);
  let deg = 180;
  if (m[1] === "linear") {
    if (/deg$/.test(list[0])) deg = parseFloat(list.shift());
    else if (SIDES[list[0]] != null) deg = SIDES[list.shift()];
  } else if (!/^(#|rgb|color|oklab|oklch|hsl|transparent|[a-z]+$)/.test(list[0])) list.shift();
  const stops = list.map((s) => {
    const at = /\s(-?[\d.]+)%$/.exec(s);
    return { c: argb(at ? s.slice(0, at.index) : s) || "", at: at ? parseFloat(at[1]) / 100 : null };
  });
  if (stops.length < 2 || stops.some((s) => s.at != null && Number.isNaN(s.at))) return null;
  stops[0].at ??= 0;
  stops[stops.length - 1].at ??= 1;
  for (let i = 1; i < stops.length - 1; i++) if (stops[i].at == null) {
    let j = i;
    while (stops[j].at == null) j++;
    stops[i].at = stops[i - 1].at + (stops[j].at - stops[i - 1].at) / (j - i + 1);
  }
  // See-through: the colour next to it, without the paint. (Black would grey the way there.)
  stops.forEach((s, i) => s.c || (s.c = "#00" + (stops[i + 1]?.c || stops[i - 1]?.c || "#ff000000").slice(3)));
  const [cx, cy] = [x + w / 2, y + h / 2];
  const line = { stops: stops.map((s) => [round(s.at * 1000) / 1000, s.c]) };
  if (m[1] === "radial") return { ...line, radial: [cx, cy, w / 2, h / 2].map(round) };
  const a = (deg * Math.PI) / 180;
  const len = (Math.abs(w * Math.sin(a)) + Math.abs(h * Math.cos(a))) / 2;
  return { ...line, line: [cx - Math.sin(a) * len, cy + Math.cos(a) * len, cx + Math.sin(a) * len, cy - Math.cos(a) * len].map(round) };
}

// ---- Words ------------------------------------------------------------------------
const ruler = document.createElement("canvas").getContext("2d");
const heights = new Map();
/** How much of a line's box is above the letters' feet. */
function feet(s) {
  const f = `${s.fontStyle} ${s.fontWeight} ${s.fontSize} ${s.fontFamily}`;
  if (!heights.has(f)) {
    ruler.font = f;
    const m = ruler.measureText("x");
    heights.set(f, m.fontBoundingBoxAscent / (m.fontBoundingBoxAscent + m.fontBoundingBoxDescent || 1));
  }
  return heights.get(f);
}
/** A text node's lines: [{t, r}]. */
function lines(node) {
  const range = document.createRange();
  range.selectNodeContents(node);
  const all = [...range.getClientRects()].filter((r) => r.width > 0.5);
  if (!all.length) return [];
  const text = node.data;
  if (all.every((r) => Math.abs(r.top - all[0].top) < 2)) {
    const r = range.getBoundingClientRect();
    return [{ t: text.replace(/\s+/g, " ").trim(), r }];
  }
  const out = [];
  const words = [...text.matchAll(/\S+/g)];
  for (const w of words) {
    range.setStart(node, w.index);
    range.setEnd(node, w.index + w[0].length);
    const r = range.getBoundingClientRect();
    const last = out[out.length - 1];
    if (last && Math.abs(last.r.top - r.top) < 3) {
      last.t += " " + w[0];
      const left = Math.min(last.r.left, r.left);
      const right = Math.max(last.r.right, r.right);
      last.r = { left, right, width: right - left, top: last.r.top, height: last.r.height };
    } else out.push({ t: w[0], r });
  }
  return out;
}

/**
 * Reads the page. roots: the parts of it, in the order they're drawn.
 * Returns {ops, nodes, els}, or null when something on it can't be drawn yet.
 */
export function describe(roots, { api, again }) {
  const k = window.devicePixelRatio || 1;
  const rem = px(getComputedStyle(document.documentElement).fontSize);
  const ink = argb(getComputedStyle(document.documentElement).getPropertyValue("--ink"));
  const canvas = argb(getComputedStyle(document.documentElement).getPropertyValue("--canvas"));
  const accent = argb(getComputedStyle(document.documentElement).getPropertyValue("--accent"));
  const ops = [];
  const nodes = [];
  const els = [];
  const box = (r) => [round(r.left * k), round(r.top * k), round(r.width * k), round(r.height * k)];
  const faded = (c, a) => (c && a < 1 ? "#" + Math.round(parseInt(c.slice(1, 3), 16) * a).toString(16).padStart(2, "0") + c.slice(3) : c);

  const walk = (e, out, alpha, clip) => {
    const s = getComputedStyle(e);
    if (s.display === "none" || s.visibility === "hidden") return;
    if (e.hasAttribute("data-falcon-skip")) return;
    // A caption that only shows while its button is lit goes with the button.
    const caption = /peer-focus:opacity-100/.test(e.className?.baseVal ?? e.className ?? "");
    const a = caption ? alpha : alpha * +s.opacity;
    if (a < 0.02) return;
    const r = e.getBoundingClientRect();
    let into = out;
    if (caption) {
      const n = nodes[nodes.length - 1];
      if (!n) return;
      into = n.lit ||= [];
    }
    if (e.matches("[data-nav]")) {
      const row = e.classList.contains("focus-row");
      const grow = /focus:scale-\[([\d.]+)\]/.exec(e.className);
      const node = { r: box(r), rad: round(px(s.borderTopLeftRadius) * k), row, grow: row ? 1 : grow ? +grow[1] : 1.04, ops: [], ...(e.matches("[data-pet]") ? { plain: 1 } : {}), ...(e.classList.contains("calm-word") ? { word: s.direction === "rtl" ? 2 : 1, grow: 1.12 } : {}) };
      nodes.push(node);
      els.push(e);
      into = node.ops;
    }
    if (e.tagName === "svg") {
      const v = (e.getAttribute("viewBox") || "0 0 24 24").split(/[\s,]+/).map(Number);
      const shapes = [...e.querySelectorAll("path,circle,ellipse,line,polyline,polygon,rect")].filter((p) => !p.closest("defs,clipPath,mask")).map((p) => {
        const c = getComputedStyle(p);
        const o = a * +c.opacity;
        const m = p.getCTM?.();
        const own = e.getCTM?.();
        const t = m && own ? own.inverse().multiply(m) : null;
        const moved = t && (Math.abs(t.a - 1) + Math.abs(t.b) + Math.abs(t.c) + Math.abs(t.d - 1) + Math.abs(t.e) + Math.abs(t.f) > 0.001);
        return { d: pathOf(p), fill: faded(argb(c.fill), o * +c.fillOpacity), stroke: faded(argb(c.stroke), o * +c.strokeOpacity), width: px(c.strokeWidth), ...(moved ? { m: [t.a, t.b, t.c, t.d, t.e, t.f].map((n) => +n.toFixed(4)) } : {}) };
      }).filter((p) => p.d && (p.fill || p.stroke));
      if (shapes.length && r.width) into.push({ at: box(r), view: v, shapes });
      return;
    }
    if (e.tagName === "IMG") {
      if (!e.src || !r.width) return;
      const p = picture(e.src, api, again);
      if (p.state === "sent") into.push({ img: p.id, b: box(r), fit: s.objectFit, ...(a < 1 ? { a } : {}), ...(clip ? { clip } : {}) });
      return;
    }
    if (/^(CANVAS|VIDEO|IFRAME|INPUT)$/.test(e.tagName)) throw new Error(`can't draw <${e.tagName}>`);
    if (r.width && r.height && !e.hasAttribute("data-falcon-ground")) {
      const rad = Math.min(px(s.borderTopLeftRadius), r.width / 2, r.height / 2) * k;
      const b = [...box(r), round(rad)];
      // Turned a little (the news's diamonds): as a small dot.
      const back = faded(argb(s.backgroundColor), a);
      if (back) into.push({ box: b, c: back, ...(clip ? { clip } : {}) });
      if (s.backgroundImage !== "none")
        for (const g of parts(s.backgroundImage).reverse()) {
          const d = gradient(g, r.left * k, r.top * k, r.width * k, r.height * k);
          if (d) into.push({ box: b, g: { ...d, stops: d.stops.map(([at, c]) => [at, faded(c, a)]) }, ...(clip ? { clip } : {}) });
        }
      const bw = px(s.borderTopWidth);
      const bc = bw && s.borderTopStyle !== "none" ? faded(argb(s.borderTopColor), a) : "";
      if (bc) into.push(px(s.borderLeftWidth) ? { box: b, s: bc, w: round(bw * k) } : { box: [b[0], b[1], b[2], round(bw * k), 0], c: bc });
    }
    const from = into.length;
    const inside = /hidden|clip/.test(s.overflowX) && r.width && !e.hasAttribute("data-falcon-ground") ? [...box(r), round(px(s.borderTopLeftRadius) * k)] : clip;
    for (const c of e.childNodes) {
      if (c.nodeType === 1) walk(c, into, a, inside);
      else if (c.nodeType === 3 && c.data.trim()) {
        const color = faded(argb(s.color), a);
        if (!color) continue;
        const size = px(s.fontSize);
        const family = s.fontFamily.split(",")[0].replace(/["']/g, "").trim();
        const own = { Amiri: "amiri", "Amiri Quran": "mushaf", "Manrope Variable": "ui", "Noto Kufi Arabic Variable": "ui" }[family];
        if (!own) throw new Error(`no ${family} there`);
        const spaced = px(s.letterSpacing);
        const shadow = /(rgba?\([^)]*\)|color\([^)]*\)) ([-\d.]+)px ([-\d.]+)px ([-\d.]+)px/.exec(s.textShadow);
        const upper = s.textTransform === "uppercase";
        let all = lines(c);
        // Lines cut off by a fixed height, and words cut off with three dots.
        const end = r.top + r.height + 1;
        const cut = /hidden|clip/.test(s.overflowY) || s.webkitLineClamp !== "none";
        if (cut) {
          const seen = all.filter((l) => l.r.top + l.r.height * 0.6 < end);
          if (seen.length < all.length && seen.length) seen[seen.length - 1].t += "…";
          all = seen;
        }
        for (const l of all) {
          const wide = cut && l.r.width > r.width + 1 ? r.width : 0;
          const rtl = /[\u0590-\u08ff\ufb1d-\ufeff]/.test(l.t) && s.direction === "rtl";
          const left = wide ? (rtl ? r.left + r.width - wide : r.left) : l.r.left;
          into.push({
            t: upper ? l.t.toLocaleUpperCase(document.documentElement.lang) : l.t,
            x: round(left * k), y: round((l.r.top + l.r.height * feet(s)) * k), w: round((wide || l.r.width) * k),
            z: round(size * k), wt: +s.fontWeight || 400, c: color,
            ...(own !== "ui" ? { f: own } : {}), ...(wide ? { cut: 1 } : {}), ...(rtl ? { r: 1 } : {}),
            ...(spaced ? { ls: +(spaced / size).toFixed(3) } : {}), ...(/tabular/.test(s.fontVariantNumeric) ? { tn: 1 } : {}),
            ...(shadow ? { sh: [argb(shadow[1]), round(shadow[3] * k), round(shadow[4] * k)] } : {}),
          });
        }
      }
    }
    // Only there while the menu is open.
    if (e.classList.contains("side-label")) for (const o of into.slice(Math.max(0, from - 1))) if (!o.at) o.lb = 1;
  };
  for (const e of roots) if (e) walk(e, ops, 1, null);
  // Calm's words have no frame: they turn bold and bright instead.
  for (const n of nodes) if (n.word) {
    let more = 0;
    n.on = n.ops.map((o) => {
      const way = n.word === 2 ? -1 : 1;
      if (!o.t || o.c.slice(3) !== ink.slice(3)) return { ...o, ...(o.x != null ? { x: round(o.x + more * way) } : {}) };
      const wide = (w) => ((ruler.font = `${w} ${o.z}px "Manrope Variable", "Noto Kufi Arabic Variable"`), ruler.measureText(o.t).width);
      const add = o.cut ? 0 : wide(700) - wide(o.wt);
      more += add;
      return { ...o, wt: 700, c: ink, w: round(o.w + add), x: round(way < 0 ? o.x - add : o.x) };
    });
  }
  return { ops, nodes, els, ink, canvas, accent, u: rem * k };
}

/** For every button: where left, right, up and down lead (-1 nowhere, -2 the menu). */
export function ways(els) {
  const at = new Map(els.map((e, i) => [e, i]));
  return els.map((e) => ["left", "right", "up", "down"].map((d) => {
    const to = nextFocus(d, e);
    if (!to) return -1;
    if (to.closest("[data-sidebar]")) return -2;
    return at.get(to) ?? -1;
  }));
}
