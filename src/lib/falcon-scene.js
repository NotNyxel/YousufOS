// Falcon Mode, the describing half: what the whole screen looks like, as a tree
// of things to draw (boxes, gradients, words, pictures, icons), the buttons on
// it and the parts that scroll or move. Falcon.kt draws that and moves the
// highlight itself, so a press doesn't pass through the web engine at all.
//
// It runs again whenever something changes, on a slow chip, so nothing is
// worked out twice: styles, lines of words and whole buttons are kept until
// something about them changes (forget), and only what's new is sent.
import { argb as paint, pathOf } from "./native-ground";

const px = (s) => parseFloat(s) || 0;
const round = (n) => Math.round(n * 10) / 10;
const inks = new Map();
const argb = (css) => {
  let c = inks.get(css);
  if (c === undefined) {
    if (inks.size > 2000) inks.clear();
    inks.set(css, (c = paint(css)));
  }
  return c;
};
const faded = (c, a) => (c && a < 1 ? "#" + Math.round(parseInt(c.slice(1, 3), 16) * a).toString(16).padStart(2, "0") + c.slice(3) : c);

/** Things a page asks for that can't be drawn yet (tests look at this). */
export const odd = new Set();

// ---- Names that stay with an element ------------------------------------------
let count = 0;
const ids = new WeakMap();
export const idOf = (e) => {
  let i = ids.get(e);
  if (!i) ids.set(e, (i = `e${++count}`));
  return i;
};

// ---- Pictures: asked for once each; the TV fetches them itself where it can ----
const named = new Map(); // link -> name
const links = new Map(); // name -> link
function picture(src, w, h, api) {
  let id = named.get(src);
  if (!id) {
    id = `p${named.size + 1}`;
    named.set(src, id);
    links.set(id, src);
    api.falconWant(id, src, Math.ceil(w), Math.ceil(h));
  }
  return id;
}
const reading = (blob) => new Promise((ok, no) => {
  const f = new FileReader();
  f.onload = () => ok(f.result);
  f.onerror = no;
  f.readAsDataURL(blob);
});
let line = Promise.resolve();
/** The TV couldn't get a picture by itself (it's inside the app, or a drawing): from here, one after another. */
export function sendPicture(id, api) {
  const src = links.get(id);
  if (!src) return;
  line = line.then(async () => {
    try {
      const vector = /^data:image\/svg|\.svg(\?|#|$)/i.test(src);
      if (!vector) {
        const blob = await (await fetch(src)).blob();
        if (blob.size && !/svg/.test(blob.type)) return api.falconPicture(id, await reading(blob));
      }
      const img = new Image();
      img.crossOrigin = "anonymous";
      img.src = src;
      await img.decode();
      const [w, h] = [img.naturalWidth || 420, img.naturalHeight || 260];
      const k = Math.min(vector ? 99 : 1, 560 / w, 420 / h);
      const c = document.createElement("canvas");
      c.width = Math.max(1, Math.round(w * k));
      c.height = Math.max(1, Math.round(h * k));
      c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
      api.falconPicture(id, await reading(await new Promise((ok) => c.toBlob(ok, "image/png"))));
    } catch {
      /* it stays empty, as a broken picture does on a page */
    }
    await new Promise((ok) => setTimeout(ok, 0));
  });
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
const SIDES = { "to top": 0, "to right": 90, "to bottom": 180, "to left": 270 };
/** A computed gradient on a box (all in the TV's pixels; k: how many of them to one of the page's), or null. */
export function gradient(css, x, y, w, h, k = 1) {
  const m = /^(repeating-)?(linear|radial|conic)-gradient\((.*)\)$/s.exec(css.trim());
  if (!m) return null;
  const list = parts(m[3]);
  const colour = /^(#|rgb|color|oklab|oklch|hsl|transparent|currentcolor)/i;
  const how = colour.test(list[0]) || (m[2] !== "radial" && /^[a-z]+(\s[\d.]|$)/.test(list[0]) && !/^(to|from|at|in)\b/.test(list[0])) ? "" : list.shift().replace(/\s*\bin \w+( \w+ hue)?/, "").trim();
  const place = (v, of) => (/%$/.test(v) ? (px(v) / 100) * of : px(v) * k);
  let [cx, cy] = [x + w / 2, y + h / 2];
  let long; // how far 100 % is
  let out;
  const at = / ?at ([^ ]+) ([^ ]+)/.exec(` ${how}`);
  if (at) [cx, cy] = [x + place(at[1], w), y + place(at[2], h)];
  if (m[2] === "linear") {
    let deg = how ? SIDES[how] : 180;
    if (deg === undefined) {
      const corner = (Math.atan2(h, w) * 180) / Math.PI;
      deg = /deg$/.test(how) ? parseFloat(how) : /turn$/.test(how) ? parseFloat(how) * 360 : { "to top right": corner, "to right top": corner, "to bottom right": 180 - corner, "to right bottom": 180 - corner, "to bottom left": 180 + corner, "to left bottom": 180 + corner, "to top left": 360 - corner, "to left top": 360 - corner }[how] ?? 180;
    }
    const a = (deg * Math.PI) / 180;
    long = Math.abs(w * Math.sin(a)) + Math.abs(h * Math.cos(a));
    const half = long / 2;
    out = (end) => ({ line: [cx - Math.sin(a) * half, cy + Math.cos(a) * half, cx - Math.sin(a) * half + Math.sin(a) * long * end, cy + Math.cos(a) * half - Math.cos(a) * long * end].map(round) });
  } else if (m[2] === "radial") {
    const [near, far] = [[Math.min(cx - x, x + w - cx), Math.min(cy - y, y + h - cy)], [Math.max(cx - x, x + w - cx), Math.max(cy - y, y + h - cy)]];
    const circle = /circle/.test(how);
    let [rx, ry] = /closest-side/.test(how) ? near : far;
    const own = how.replace(/ ?at .*/, "").match(/-?[\d.]+(%|px)/g);
    if (own) [rx, ry] = [place(own[0], w), place(own[1] || own[0], own[1] ? h : w)];
    else if (/closest-side|farthest-side/.test(how)) { if (circle) rx = ry = /closest/.test(how) ? Math.min(rx, ry) : Math.max(rx, ry); }
    else if (circle) rx = ry = Math.hypot(rx, ry);
    else [rx, ry] = [rx * Math.SQRT2, ry * Math.SQRT2];
    long = rx;
    out = () => ({ radial: [cx, cy, rx, ry].map(round) });
  } else {
    const from = /from ([-\d.]+)(deg|turn)/.exec(how);
    out = () => ({ conic: [round(cx), round(cy), from ? +from[1] * (from[2] === "turn" ? 360 : 1) : 0] });
    long = 360;
  }
  const stops = [];
  for (const s of list) {
    const p = /((?:\s-?[\d.e-]+(?:%|px|deg|turn))+)$/.exec(s);
    const c = argb(p ? s.slice(0, p.index) : s) || "";
    const to = (v) => (/%$/.test(v) ? parseFloat(v) / 100 : /deg$/.test(v) ? parseFloat(v) / 360 : /turn$/.test(v) ? parseFloat(v) : /^-?0(px)?$/.test(v) ? 0 : (px(v) * k) / (long || 1));
    if (!p) stops.push({ c, at: null });
    else for (const v of p[1].trim().split(/\s+/)) stops.push({ c, at: to(v) });
  }
  if (stops.length < 2) return null;
  stops[0].at ??= 0;
  stops[stops.length - 1].at ??= 1;
  for (let i = 1; i < stops.length - 1; i++) if (stops[i].at == null) {
    let j = i;
    while (stops[j].at == null) j++;
    stops[i].at = stops[i - 1].at + (stops[j].at - stops[i - 1].at) / (j - i + 1);
  }
  for (let i = 1; i < stops.length; i++) stops[i].at = Math.max(stops[i].at, stops[i - 1].at);
  // See-through: the colour next to it, without the paint. (Black would grey the way there.)
  stops.forEach((s, i) => s.c || (s.c = "#00" + (stops[i + 1]?.c || stops[i - 1]?.c || "#ff000000").slice(3)));
  // Repeating: one round of it, over and over.
  const end = m[1] && m[2] !== "conic" ? stops[stops.length - 1].at || 1 : 1;
  const shape = out(end);
  if (m[1] && m[2] === "radial") shape.radial = [shape.radial[0], shape.radial[1], round(shape.radial[2] * end), round(shape.radial[3] * end)];
  if (m[1] && m[2] === "conic") {
    const one = stops[stops.length - 1].at;
    const all = [];
    for (let i = 0; i * one < 0.999; i++) for (const s of stops) all.push({ c: s.c, at: s.at + i * one });
    stops.splice(0, stops.length, ...all);
  }
  return { stops: stops.map((s) => [Math.round((s.at / end) * 1e4) / 1e4, s.c]), ...(m[1] && m[2] !== "conic" ? { rep: 1 } : {}), ...shape };
}

// ---- Styles, kept until something changes -------------------------------------------
let styles = new WeakMap();
const words = new WeakMap(); // a piece of text -> its lines, measured from its element's corner
let kept = new WeakMap(); // a button -> what it looked like
// The side menu is always described open, so what's known of it is kept apart from the page's.
let aside = { styles: new WeakMap(), kept: new WeakMap() };
function swap() {
  const now = { styles, kept };
  ({ styles, kept } = aside);
  aside = now;
}
const looks = new WeakMap(); // ...and what it was like the last time it was described in full
let age = 0; // everything from before is stale (the theme or the language changed)
export const forgetAll = () => {
  age++;
  heights.clear(); // (measured before a font had come)
};
/** Something about this element changed: it, what's in it and the buttons it's part of. */
export function forget(e) {
  if (!e) return;
  if (e.nodeType !== 1) return forget(e.parentElement);
  const all = [styles, kept, aside.styles, aside.kept];
  for (const m of all) m.delete(e);
  for (const c of e.getElementsByTagName("*")) for (const m of all) m.delete(c);
  for (let p = e.parentElement; p; p = p.parentElement) kept.delete(p), aside.kept.delete(p);
}

const SHADOW = /(rgba?\([^)]*\)|color\([^)]*\)|oklab\([^)]*\)|oklch\([^)]*\)|#[0-9a-f]+)/i;
/** "color x y blur spread inset, ..." -> [{c, x, y, b, s, in}] */
function shadows(css) {
  if (!css || css === "none") return null;
  const out = [];
  for (const p of parts(css)) {
    const m = SHADOW.exec(p);
    const c = m && argb(m[1]);
    if (!c) continue;
    const [x = 0, y = 0, b = 0, s = 0] = p.replace(m[1], "").match(/-?[\d.]+px/g)?.map(px) || [];
    if (!x && !y && !b && !s) continue;
    out.push({ c, x, y, b, s, in: /inset/.test(p) });
  }
  return out.length ? out : null;
}
const FACES = {
  Amiri: "amiri", "Amiri Quran": "mushaf", "Manrope Variable": "ui", "Noto Kufi Arabic Variable": "kufi", "Inter Variable": "inter", "Outfit Variable": "outfit", "Cairo Variable": "cairo",
  Tajawal: "tajawal", "IBM Plex Sans Arabic": "plex", "Readex Pro Variable": "readex", "Scheherazade New": "scheherazade", "Noto Naskh Arabic Variable": "naskh",
};
/** Words of its own (not only in things inside it). */
function hasWords(e) {
  for (let n = e.firstChild; n; n = n.nextSibling) if (n.nodeType === 3 && n.data.trim()) return true;
  return false;
}
const SQUARE = ["0px", "0px", "0px", "0px"];
const NONE = [0, 0, 0, 0];
// Asking for a value costs more than anything else here, so only what this one can use: most are plain
// boxes, without words, an edge or round corners.
function look(e) {
  const s = getComputedStyle(e);
  if (s.display === "none") return { none: true };
  const tag = e.tagName;
  const words = hasWords(e) || tag === "text";
  const overX = s.overflowX;
  const overY = s.overflowY;
  const clip = /hidden|clip|auto|scroll/.test(overX + overY);
  const edge = s.borderWidth !== "0px";
  const [tr, sc, ro, tl, filter, cp, shadow, image] = [s.transform, s.scale, s.rotate, s.translate, s.filter, s.clipPath, s.boxShadow, s.backgroundImage];
  const o = {
    age, words, hidden: s.visibility === "hidden", o: +s.opacity, z: s.zIndex === "auto" || s.position === "static" ? 0 : +s.zIndex || 0, fixed: s.position === "fixed",
    bg: argb(s.backgroundColor), img: image === "none" ? "" : image,
    bw: edge ? [px(s.borderTopWidth), px(s.borderRightWidth), px(s.borderBottomWidth), px(s.borderLeftWidth)] : NONE,
    clip, sx: /auto|scroll/.test(overX), sy: /auto|scroll/.test(overY), tall: overY === "visible", wide: overX === "visible",
    sh: shadows(shadow), tr: tr === "none" ? "" : tr, sc: sc === "none" ? "" : sc, ro: ro === "none" ? "" : ro, tl: tl === "none" ? "" : tl,
    rtl: s.direction === "rtl",
    cp: /^polygon\(/.test(cp) ? `M${cp.slice(8, -1).split(",").map((q) => q.trim().split(/\s+/).map(px).join(" ")).join("L")}z` : "",
  };
  o.rad = (clip || edge || o.bg || o.img || o.sh || tag === "IMG" || tag === "CANVAS") && s.borderRadius !== "0px" ? [s.borderTopLeftRadius, s.borderTopRightRadius, s.borderBottomRightRadius, s.borderBottomLeftRadius] : SQUARE;
  if (clip) {
    o.more = s.textOverflow === "ellipsis";
    o.clamp = +s.webkitLineClamp || 0;
  }
  if (edge) {
    o.bc = [argb(s.borderTopColor), argb(s.borderRightColor), argb(s.borderBottomColor), argb(s.borderLeftColor)];
    o.bs = s.borderTopStyle;
  }
  if (o.img && /url\(/.test(o.img)) o.pos = [s.backgroundSize, s.backgroundPosition];
  if (filter !== "none") {
    if (!/^(drop-shadow|brightness|saturate)/.test(filter)) odd.add(`filter ${filter}`);
    if (/^drop-shadow/.test(filter)) o.drop = shadows(filter.slice(12, -1))?.[0];
    if (/brightness|grayscale/.test(filter)) o.dim = +(/brightness\(([\d.]+)\)/.exec(filter)?.[1] ?? 1);
  }
  if (words) {
    const shade = s.textShadow;
    Object.assign(o, {
      size: px(s.fontSize), wt: +s.fontWeight || 400, c: argb(s.color), ls: px(s.letterSpacing), up: s.textTransform, tn: /tabular/.test(s.fontVariantNumeric),
      fam: s.fontFamily, st: s.fontStyle, tsh: shade === "none" ? null : shadows(shade)?.[0], ul: /underline/.test(s.textDecorationLine),
    });
    // (Zoomed: a document from a phone. Places are measured as they are, a letter's size isn't.)
    const big = e.currentCSSZoom || 1;
    if (big !== 1) [o.size, o.ls] = [o.size * big, o.ls * big];
    const first = o.fam.split(",")[0].replace(/["']/g, "").trim();
    o.face = FACES[first] || (/serif$/.test(o.fam) && !/sans-serif$/.test(o.fam) || /times|cambria|georgia|garamond|palatino|book|roman/i.test(first) ? "serif" : "sans");
    if (!FACES[first] && !e.closest(".shared-doc")) odd.add(`font ${first}`);
  }
  return o;
}
const styleOf = (e) => {
  let s = styles.get(e);
  if (!s || s.age !== age || (s.words === false && hasWords(e))) styles.set(e, (s = look(e)));
  if (s.none) s.age = age;
  return s;
};

// ---- Words ------------------------------------------------------------------------
const ruler = document.createElement("canvas").getContext("2d");
const heights = new Map();
/** How much of a line's box is above the letters' feet. */
function feet(s) {
  const f = `${s.st} ${s.wt} ${s.size}px ${s.fam}`;
  let h = heights.get(f);
  if (h === undefined) {
    ruler.font = f;
    const m = ruler.measureText("x");
    if (heights.size > 500) heights.clear();
    heights.set(f, (h = m.fontBoundingBoxAscent / (m.fontBoundingBoxAscent + m.fontBoundingBoxDescent || 1)));
  }
  return h;
}
/** A text node's lines: [{t, left, top, width, height}]. */
function lines(node) {
  const range = document.createRange();
  range.selectNodeContents(node);
  const all = [...range.getClientRects()].filter((r) => r.width > 0.5);
  if (!all.length) return [];
  const text = node.data;
  const one = (r, t) => ({ t, left: r.left, top: r.top, width: r.width, height: r.height });
  // ("Next: " before a name: the space at its end isn't part of the word, or the word is stretched over it.)
  const trimmed = text.trim();
  if (trimmed && trimmed.length < text.length) {
    const from = text.indexOf(trimmed);
    range.setStart(node, from);
    range.setEnd(node, from + trimmed.length);
  }
  if (all.every((r) => Math.abs(r.top - all[0].top) < 2)) return [one(range.getBoundingClientRect(), text.replace(/\s+/g, " ").trim())];
  const out = [];
  for (const w of text.matchAll(/\S+/g)) {
    range.setStart(node, w.index);
    range.setEnd(node, w.index + w[0].length);
    const pieces = [...range.getClientRects()].filter((r) => r.width > 0.5);
    if (!pieces.length) continue;
    // A word too long for a line is broken inside.
    if (pieces.length > 1 && Math.abs(pieces[0].top - pieces[pieces.length - 1].top) > 3) {
      let from = w.index;
      let at = null;
      for (let i = w.index; i <= w.index + w[0].length; i++) {
        let r = null;
        if (i < w.index + w[0].length) {
          range.setStart(node, i);
          range.setEnd(node, i + 1);
          r = range.getBoundingClientRect();
        }
        if (at && (!r || Math.abs(r.top - at.top) > 3)) {
          range.setStart(node, from);
          range.setEnd(node, i);
          out.push(one(range.getBoundingClientRect(), text.slice(from, i)));
          from = i;
        }
        at = r;
      }
      continue;
    }
    const r = range.getBoundingClientRect();
    const last = out[out.length - 1];
    if (last && Math.abs(last.top - r.top) < 3) {
      last.t += " " + w[0];
      const left = Math.min(last.left, r.left);
      last.width = Math.max(last.left + last.width, r.right) - left;
      last.left = left;
    } else out.push(one(r, w[0]));
  }
  return out;
}
const ARABIC = /[\u0590-\u08ff\ufb1d-\ufeff]/;

// ---- Movement -----------------------------------------------------------------------
/** "translateX(2rem) rotate(4deg)" -> {x, y, r, rx, ry, s, sy}, in the TV's pixels. */
function moves(css, e, k, rem) {
  const m = { x: 0, y: 0, r: 0, rx: 0, ry: 0, s: 1, sy: 1 };
  if (!css || css === "none") return m;
  const full = css.replace(/var\((--[\w-]+)[^)]*\)/g, (_, v) => getComputedStyle(e).getPropertyValue(v).trim() || "0");
  const len = (v, of) => (/%$/.test(v) ? (px(v) / 100) * of : /rem$/.test(v) ? px(v) * rem : px(v)) * k;
  const deg = (v) => (/turn$/.test(v) ? px(v) * 360 : /rad$/.test(v) ? (px(v) * 180) / Math.PI : px(v));
  for (const f of full.matchAll(/([\w]+)\(([^()]*)\)/g)) {
    const a = f[2].split(/\s*,\s*/);
    const n = f[1];
    if (n === "matrix") {
      const [p, q, , , x, y] = a.map(Number);
      const s = Math.hypot(p, q);
      m.x += x * k; m.y += y * k; m.r += (Math.atan2(q, p) * 180) / Math.PI; m.s *= s; m.sy *= s;
    } else if (/^translate(X|3d)?$/.test(n)) {
      m.x += len(a[0], e.offsetWidth);
      if (n !== "translateX" && a[1]) m.y += len(a[1], e.offsetHeight);
    } else if (n === "translateY") m.y += len(a[0], e.offsetHeight);
    else if (n === "rotate" || n === "rotateZ") m.r += deg(a[0]);
    else if (n === "rotateX") m.rx += deg(a[0]);
    else if (n === "rotateY") m.ry += deg(a[0]);
    else if (n === "scale") { m.s *= +a[0]; m.sy *= +(a[1] ?? a[0]); }
    else if (n === "scaleX") m.s *= +a[0];
    else if (n === "scaleY") m.sy *= +a[0];
  }
  return m;
}
const packed = (m) => [round(m.x), round(m.y), +m.r.toFixed(2), +m.rx.toFixed(2), +m.ry.toFixed(2), +m.s.toFixed(4), +m.sy.toFixed(4)];
const EASE = { linear: [0, 0, 1, 1], ease: [0.25, 0.1, 0.25, 1], "ease-in": [0.42, 0, 1, 1], "ease-out": [0, 0, 0.58, 1], "ease-in-out": [0.42, 0, 0.58, 1] };
const ease = (css) => EASE[css] || /cubic-bezier\(([^)]*)\)/.exec(css || "")?.[1].split(",").map(Number) || EASE.linear;

const animated = new WeakMap(); // element -> its movement, played by the TV
/** The page's own animations: taken over by the TV. Here they're finished, so everything is measured at rest. */
export function takeAnimations() {
  const list = document.getAnimations?.() || [];
  if (!list.length) return false;
  const k = window.devicePixelRatio || 1;
  const rem = px(getComputedStyle(document.documentElement).fontSize);
  let some = false;
  for (const a of list) {
    const e = a.effect?.target;
    if (!e || a.effect.pseudoElement || a.falcon) continue;
    a.falcon = true;
    const t = a.effect.getTiming();
    const frames = a.effect.getKeyframes();
    const own = typeof t.duration === "number" && t.duration > 0 && frames.some((f) => f.transform || f.opacity != null || f.rotate || f.scale || f.translate);
    const spec = own && {
      // The keyframes that leave something out take it from the element itself.
      k: frames.map((f) => [f.computedOffset, !(f.translate || f.rotate || f.scale || f.transform) ? 0 : packed(moves([f.translate && `translate(${f.translate.replace(" ", ",")})`, f.rotate && `rotate(${f.rotate})`, f.scale && `scale(${f.scale.replace(" ", ",")})`, f.transform].filter((v) => v && v !== "none").join(" "), e, k, rem)), f.opacity == null ? -1 : +f.opacity, ease(f.easing)]),
      d: t.duration, w: t.delay || 0, n: t.iterations === Infinity ? -1 : t.iterations, alt: /alternate/.test(t.direction) ? 1 : 0,
      fill: /forwards|both/.test(t.fill) ? 1 : 0, at: performance.timeOrigin + performance.now() - (a.currentTime || 0), id: ++count,
    };
    try {
      if (t.iterations === Infinity || !/forwards|both/.test(t.fill)) a.cancel();
      else a.finish();
    } catch {
      a.cancel();
    }
    if (spec) animated.set(e, spec);
    forget(e);
    some = true;
  }
  return some;
}

/**
 * Reads the screen. root: everything there is; menu: the side menu, which is
 * drawn as one thing of its own.
 * Returns {items, nodes: name -> element, ...}: items is the tree, in the order it's painted.
 *   {i: name, o: [things to draw]}            words, boxes, pictures (Scene.kt)
 *   {i, n: {r, o, lit, ...}}                  a button, as it is and as it is highlighted
 *   {i, l: {b?, sc?, tx?, an?, items}}        a part that scrolls, moves or is cut off as one
 *   {i, d: {r, n, roll, idle}}                a die
 *   {i: "ground"} / {i: "menu"}               the wallpaper, the side menu
 */
export function describe(root, menu, { api, rest = false, lit = true }) {
  const k = window.devicePixelRatio || 1;
  const html = document.documentElement;
  const css = getComputedStyle(html);
  const rem = px(css.fontSize);
  const ink = argb(css.getPropertyValue("--ink"));
  const nodes = new Map(); // name -> element
  const wait = []; // buttons whose highlighted look isn't known yet
  const active = document.activeElement;
  let front = null; // an element that covers the wallpaper completely

  const inside = (a, b) => a[0] < b[0] + b[2] - 0.5 && b[0] < a[0] + a[2] - 0.5 && a[1] < b[1] + b[3] - 0.5 && b[1] < a[1] + a[3] - 0.5;
  const shell = (id) => ({ id, items: [], n: 0 });
  /** Into the last list of things that nothing painted since is in the way of. */
  const put = (layer, op, r) => {
    const list = layer.items;
    for (let i = list.length - 1; i >= 0; i--) {
      if (list[i].o) return void list[i].o.push(op);
      if (!list[i].r || inside(list[i].r, r)) break;
    }
    list.push({ i: `${layer.id}.${layer.n++}`, o: [op] });
  };

  /**
   * c: where we are: {layer, dx, dy: from the screen to the layer's own measure,
   * a: how solid, clip, cut: words end here, zoom, node, map: undoing a highlighted button's growth, lit}
   */
  const walk = (e, c) => {
    if (e.nodeType !== 1 || e.tagName === "SCRIPT" || e.tagName === "STYLE") return;
    const s = c.lit ? look(e) : styleOf(e);
    if (s.none || e.hasAttribute("data-falcon-skip")) return;
    if (e === menu) return void c.layer.items.push({ i: "menu" });
    if (e.hasAttribute("data-falcon-ground")) c.layer.items.push({ i: "ground" });
    if (s.o < 0.02 && !c.lit && !(e.hasAttribute("data-nav-caption"))) {
      // Not there now; words that come with a button's highlight are asked for later.
      if (/peer-focus:opacity-/.test(e.className?.baseVal ?? e.className ?? "") && c.layer.last) c.layer.last.cap = e;
      return;
    }
    const spec = animated.get(e);
    const a = c.a * (spec?.k.some((f) => f[2] >= 0) && s.o === 0 ? 1 : s.o);
    if (a < 0.02 && !spec) return;
    const tag = e.tagName;
    if (/^(VIDEO|IFRAME|INPUT|TEXTAREA)$/.test(tag)) {
      if (e.getClientRects().length) throw new Error(`can't draw <${tag}>`);
      return;
    }

    // Moves, turns or grows: a layer of its own, measured as if it didn't.
    const inline = e.style?.transform && e.style.transform !== "none";
    const turned = s.ro || /-/.test(s.sc) || (s.tr && !/^matrix\([-\d.]+, 0, 0, [-\d.]+,/.test(s.tr));
    if (!c.lit && !c.still && tag !== "path" && (spec || inline || (turned && tag !== "svg")) && !e.matches("[data-nav]")) return moving(e, s, c, spec);

    // Over everything (a window, a message): as one, so a highlighted card under it stays under it.
    if (s.fixed && s.z >= 40 && !c.lit && !c.above && !e.matches("[data-nav]")) {
      const layer = shell(idOf(e));
      c.layer.items.push({ i: layer.id, l: { hi: s.z, items: layer.items } });
      return walk(e, { ...c, layer, above: 1 });
    }

    // Dice: drawn there as what they are.
    if (e.dataset?.die !== undefined && !c.lit) {
      const r = e.getBoundingClientRect();
      c.layer.items.push({ i: idOf(e), d: { r: [round((r.left + c.dx) * k), round((r.top + c.dy) * k), round(r.width * k), round(r.height * k)], n: +e.dataset.die || 1, roll: +e.dataset.roll || 0, idle: e.dataset.idle ? 1 : 0 } });
      return;
    }

    // Far from what shows: buttons keep their place (the arrows need it), nothing is drawn yet.
    let far = false;
    if (c.view && !c.map && (e.childElementCount || e.matches("[data-nav]"))) {
      const r = e.getBoundingClientRect();
      const v = c.view;
      if (r.width && (r.bottom < v[1] || r.top > v[3] || r.right < v[0] || r.left > v[2])) {
        far = true;
        if (!e.matches("[data-nav]") && !e.querySelector("[data-nav]")) return;
      }
    }
    let zoom = c.zoom;
    let box = null; // [x, y, w, h] on the screen, at rest
    const rect = () => {
      if (!box) {
        const r = e.getBoundingClientRect();
        box = c.map ? c.map(r.left, r.top, r.width, r.height) : [r.left, r.top, r.width, r.height];
      }
      return box;
    };
    const at = (b) => [round((b[0] + c.dx) * k), round((b[1] + c.dy) * k), round(b[2] * k), round(b[3] * k)];
    if (!c.map && (s.sc || (s.tr && !turned)) && e.offsetWidth) zoom = c.zoom * (rect()[2] / (e.offsetWidth * c.zoom) || 1);

    if (!c.lit && e.matches("[data-nav]")) {
      const r = at(rect());
      const id = idOf(e);
      nodes.set(id, e);
      const old = kept.get(e);
      const size = `${r}|${a}|${c.clip}|${zoom}|${far}`;
      const item = { i: id, r, n: null };
      c.layer.items.push(item);
      if (old && old.age === age && old.size === size) {
        item.n = old.n;
        c.layer.last = old;
        old.item = item;
        if (!old.n.lit && !far) wait.push(old);
        return;
      }
      const n = { r, o: [] };
      // Half there: the whole of it at once, not each part by itself (an icon would shine through its tile).
      const dim = s.o > 0 && s.o < 1 && (s.bg || s.img) ? s.o : 0;
      if (dim) n.a = +dim.toFixed(3);
      item.n = n;
      place(e, n, at);
      const own = { layer: { id, items: [{ o: n.o }], n: 0 }, dx: c.dx, dy: c.dy, a: a / (s.o || 1), clip: c.clip, cut: null, zoom, node: n };
      const now = { e, n, size, age, item, c: { ...c, layer: null }, s };
      c.layer.last = now;
      kept.set(e, now);
      if (far) return;
      wait.push(now);
      inner(e, s, { ...own, a: dim ? own.a : a }, rect, at, zoom);
      // The same as it was: then it's the same highlighted, too.
      now.text = JSON.stringify(n);
      const was = looks.get(e);
      if (was && was.age === age && was.text === now.text) {
        now.n = item.n = was.n;
        wait.pop();
      }
      return;
    }
    inner(e, s, { ...c, a, zoom }, rect, at, zoom);
  };

  /** What the remote needs to know about a button (Falcon.kt chooses the next one as nav.js does). */
  const place = (e, n, at) => {
    const near = (q) => e.closest(q);
    const trap = near('[data-nav-trap="y"]');
    const row = near("[data-nav-row]");
    const line = near("[data-nav-row], [data-nav-top]");
    const enter = near("[data-nav-enter]");
    if (trap) n.tr = idOf(trap);
    if (line) n.ln = idOf(line);
    if (row) {
      const r = row.getBoundingClientRect();
      const [, y, , h] = at([r.left, r.top, r.width, r.height]);
      n.rw = [y, h];
    }
    if (near("[data-nav-top]")) n.top = 1;
    if (enter) {
      n.en = idOf(enter);
      if ((enter.querySelector("[data-nav-default]") || enter.querySelector("[data-nav]")) === e) n.first = 1;
    }
    if (near('[data-sidebar][data-bar="top"]')) n.bar = e.dataset.active ? 2 : 1;
    if (e.dataset.adjust !== undefined) n.adj = 1;
    const keys = near("[data-falcon-keys]");
    if (keys) n.keys = keys.dataset.falconKeys || "xy";
    if (e.disabled) n.off = 1;
  };

  /** A box, what's behind it and what's in it. */
  const inner = (e, s, c, rect, at, zoom) => {
    const { a, layer } = c;
    const tag = e.tagName;
    // (lb: only there while the menu is open)
    if (e.classList.contains("side-label")) c = { ...c, lb: 1 };
    const clip = c.clip || c.lb ? { ...(c.clip ? { clip: c.clip } : {}), ...(c.lb ? { lb: 1 } : {}) } : null;
    if (tag === "svg") {
      const r = rect();
      if (r[2] && !s.hidden) {
        if (s.bg || s.sh || s.bc) boxes(e, s, c, at(r), radii(s, r, zoom), clip);
        svg(e, s, c, at(r), clip);
      }
      return;
    }
    if (tag === "IMG") {
      const r = rect();
      if (!e.src || !r[2] || !r[3] || s.hidden) return;
      const b = at(r);
      const rad = radii(s, r, zoom);
      const own = rad ? { clip: [...b, rad] } : clip;
      const f = getComputedStyle(e);
      put(layer, { img: picture(e.currentSrc || e.src, b[2], b[3], api), b, fit: f.objectFit, ...(f.objectPosition !== "50% 50%" ? { pos: f.objectPosition.split(" ").map((v) => px(v) / 100) } : {}), ...(a < 1 ? { a: +a.toFixed(3) } : {}), ...(s.dim != null && s.dim < 1 ? { dim: s.dim } : {}), ...(s.drop ? { ds: [round(s.drop.x * k), round(s.drop.y * k), round(s.drop.b * k), s.drop.c] } : {}), ...own }, b);
      return;
    }
    if (tag === "CANVAS") {
      if (e.closest("[data-falcon]")) throw new Error("a game of its own"); // (the hidden one: 60 pictures a second)
      const r = rect();
      if (!r[2]) return;
      const b = at(r);
      if (s.bg) boxes(e, { ...s, bc: null }, c, b, radii(s, r, zoom), clip);
      put(layer, { img: canvas(e, api), b, fit: "fill", clip: c.clip ? cross(c.clip, [...b, radii(s, r, zoom)]) : [...b, radii(s, r, zoom)] }, b);
      return;
    }
    const solid = s.bg || s.img || s.sh || s.bc;
    let b = null;
    let rad = 0;
    if (solid || s.clip) {
      const r = rect();
      b = at(r);
      rad = radii(s, r, zoom);
    }
    if (solid && b[2] && b[3] && !s.hidden && !e.hasAttribute("data-falcon-ground")) boxes(e, s, c, b, rad, clip);

    // Cut off at the edges: what's inside only shows inside.
    let next = c;
    if (s.clip && b && b[2] && b[3] && !e.hasAttribute("data-falcon-ground")) {
      const r = rect();
      const scrolls = !c.lit && !c.node && ((s.sy && e.scrollHeight > e.clientHeight + 1) || (s.sx && e.scrollWidth > e.clientWidth + 1));
      const edge = [b[0] + s.bw[3] * k, b[1] + s.bw[0] * k, b[2] - (s.bw[1] + s.bw[3]) * k, b[3] - (s.bw[0] + s.bw[2]) * k].map(round);
      if (scrolls) return scroller(e, s, c, edge, rad);
      // Only cut at the sides (words with "…"): letters may hang out below.
      if (s.tall) { edge[1] = round(edge[1] - 200); edge[3] = round(edge[3] + 400); }
      if (s.wide) { edge[0] = round(edge[0] - 400); edge[2] = round(edge[2] + 800); }
      const now = c.clip ? cross(c.clip, [...edge, rad]) : [...edge, rad];
      next = { ...c, clip: now, cut: s.more || s.clamp || /hidden|clip/.test("hidden") ? { l: r[0], t: r[1], r: r[0] + r[2], b: r[1] + r[3], more: s.more || !!s.clamp, clamp: s.clamp, out: c.clip } : c.cut };
    }
    // Painted by depth: what's put below, the rest, what's put on top.
    const kids = e.childNodes;
    let deep = null;
    for (const child of kids) if (child.nodeType === 1) {
      const z = (c.lit ? look(child) : styleOf(child)).z;
      if (z) (deep ||= []).push([z, child]);
    }
    if (deep) {
      deep.sort((p, q) => p[0] - q[0]);
      for (const [z, child] of deep) if (z < 0) walk(child, next);
    }
    for (const child of kids) {
      if (child.nodeType === 1) {
        if (!deep || !deep.some((d) => d[1] === child)) walk(child, next);
      } else if (child.nodeType === 3 && !s.hidden && s.c && child.data.trim()) text(e, child, s, next, zoom);
    }
    if (deep) for (const [z, child] of deep) if (z > 0) walk(child, next);
  };
  const cross = (p, q) => {
    const x = Math.max(p[0], q[0]);
    const y = Math.max(p[1], q[1]);
    const w = Math.min(p[0] + p[2], q[0] + q[2]) - x;
    const h = Math.min(p[1] + p[3], q[1] + q[3]) - y;
    // Each corner is round where it's the corner of either one.
    const near = (a, b) => Math.abs(a - b) <= 0.5;
    const turn = [[x, y, 0, 0], [x + w, y, 1, 0], [x + w, y + h, 1, 1], [x, y + h, 0, 1]].map(([cx, cy, i, j], n) =>
      Math.max(...[p, q].map((o) => (o[4] && near(o[0] + i * o[2], cx) && near(o[1] + j * o[3], cy) ? (Array.isArray(o[4]) ? o[4][n] : o[4]) : 0))));
    return [round(x), round(y), round(Math.max(0, w)), round(Math.max(0, h)), turn.every((v) => v === turn[0]) ? turn[0] : turn];
  };

  /** Corners: 0, one number, or four when they differ. */
  const radii = (s, r, zoom) => {
    if (s.rad.every((v) => v === "0px")) return 0;
    const most = Math.min(r[2], r[3]) / 2;
    const of = s.rad.map((v) => round(Math.min(/%/.test(v) ? (px(v) / 100) * r[2] : px(v) * zoom, s.rad.every((q) => q === v) ? most : Math.min(r[2], r[3])) * k));
    return of.every((n) => n === of[0]) ? of[0] : of;
  };

  const boxes = (e, s, c, b, rad, clip) => {
    const { a, layer } = c;
    const box = [...b, rad];
    if (s.sh) for (const h of s.sh.toReversed()) {
      if (h.in) continue;
      const g = h.s * k;
      const r = [round(b[0] - g + h.x * k), round(b[1] - g + h.y * k), round(b[2] + 2 * g), round(b[3] + 2 * g)];
      const more = Array.isArray(rad) ? rad.map((n) => (n ? round(n + g) : 0)) : rad ? round(Math.max(0, rad + g)) : 0;
      if (h.b) put(layer, { box: [...r, more], blur: round(h.b * k), c: faded(h.c, a), hole: box, ...clip }, [r[0] - h.b * k, r[1] - h.b * k, r[2] + 2 * h.b * k, r[3] + 2 * h.b * k]);
      else put(layer, { box: [...r, more], c: faded(h.c, a), hole: box, ...clip }, r);
    }
    const back = faded(s.bg, a);
    if (back && s.cp) put(layer, { at: b, view: [0, 0, 100, 100], slice: 2, shapes: [{ d: s.cp, fill: back, stroke: "", width: 0 }], ...clip }, b);
    else if (back) put(layer, { box, c: back, ...clip }, b);
    if (s.img) for (const g of parts(s.img).reverse()) {
      const link = /^url\("?(.*?)"?\)$/s.exec(g);
      if (link) {
        const [size, pos] = s.pos;
        put(layer, { img: picture(link[1], b[2], b[3], api), b, fit: /cover|contain/.exec(size)?.[0] || "fill", pos: pos.split(" ").slice(0, 2).map((v) => px(v) / 100), clip: c.clip ? cross(c.clip, box) : box, ...(a < 1 ? { a } : {}) }, b);
        if (!front && e.classList.contains("page-veil")) front = layer;
        continue;
      }
      const d = gradient(g, b[0], b[1], b[2], b[3], k);
      if (d) put(layer, { box, g: { ...d, stops: d.stops.map(([p, q]) => [p, faded(q, a)]) }, ...clip }, b);
      else if (!/^none/.test(g)) odd.add(`background ${g.slice(0, 60)}`);
    }
    // Lines on the inside, over what's behind it: along one side, or all round.
    if (s.sh) for (const h of s.sh) if (h.in && !h.b) {
      put(layer, h.s ? { box: [...b, rad], s: faded(h.c, a), w: round(h.s * k), ...clip } : { box: h.y < 0 ? [b[0], round(b[1] + b[3] + h.y * k), b[2], round(-h.y * k), 0] : [b[0], b[1], b[2], round(h.y * k), 0], c: faded(h.c, a), ...clip }, b);
    }
    if (s.bc) {
      const [t, r, d, l] = s.bw.map((n) => round(n * k));
      const same = t === r && t === d && t === l && s.bc.every((x) => x === s.bc[0]);
      const dash = s.bs === "dashed" ? { dash: 1 } : null;
      if (same && t) {
        if (s.bc[0]) put(layer, { box, s: faded(s.bc[0], a), w: t, ...dash, ...clip }, b);
      } else if (rad && b[2] === b[3] && !Array.isArray(rad) && rad >= b[2] / 2 - 1) {
        // A ring with one side in another colour (something is loading).
        put(layer, { ring: b, w: Math.max(t, r, d, l), cs: s.bc.map((x) => faded(x, a)), ...clip }, b);
      } else {
        const side = (x, y, w, h, q) => w > 0 && h > 0 && q && put(layer, { box: [round(x), round(y), round(w), round(h), 0], c: faded(q, a), ...clip }, b);
        side(b[0], b[1], b[2], t, s.bc[0]);
        side(b[0] + b[2] - r, b[1], r, b[3], s.bc[1]);
        side(b[0], b[1] + b[3] - d, b[2], d, s.bc[2]);
        side(b[0], b[1], l, b[3], s.bc[3]);
      }
    }
  };

  const svg = (e, s, c, b, clip) => {
    const v = (e.getAttribute("viewBox") || `0 0 ${px(e.getAttribute("width")) || 24} ${px(e.getAttribute("height")) || 24}`).split(/[\s,]+/).map(Number);
    let own = null;
    let shapes = [];
    const parts = []; // shapes and words, in the order they're painted
    const lettered = (op, r) => {
      if (shapes.length) parts.push(shapes);
      shapes = [];
      parts.push([op, r]);
    };
    for (const p of e.querySelectorAll("path,circle,ellipse,line,polyline,polygon,rect,text")) {
      if (p.closest("defs,clipPath,mask")) continue;
      const q = getComputedStyle(p);
      let o = c.a * +q.opacity;
      for (let g = p.parentElement; g && g !== e; g = g.parentElement) o *= +(g.getAttribute("opacity") || g.style?.opacity || 1);
      if (p.tagName === "text") {
        const r = p.getBoundingClientRect();
        const q1 = styleOf(p);
        const m = p.getScreenCTM?.();
        const [left, top, w, h] = c.map ? c.map(r.left, r.top, r.width, r.height) : [r.left, r.top, r.width, r.height];
        const color = faded(argb(q.fill), o * +q.fillOpacity);
        // Where its letters stand (the height of its box is rounded to whole units, and a unit can be a square of a board).
        const start = m && p.getNumberOfChars() ? p.getStartPositionOfChar(0) : null;
        const y = start ? m.b * start.x + m.d * start.y + m.f : 0;
        const stand = !start ? top + h * feet(q1) : c.map ? c.map(0, y, 0, 0)[1] : y;
        if (color && w) lettered({ t: p.textContent.trim(), x: round((left + c.dx) * k), y: round((stand + c.dy) * k), w: round(w * k), z: round(q1.size * (m ? Math.hypot(m.a, m.b) : 1) * k), wt: q1.wt, c: color, ...clip }, [round((left + c.dx) * k), round((top + c.dy) * k), round(w * k), round(h * k)]);
        continue;
      }
      const m = p.getCTM?.();
      own ||= e.getCTM?.()?.inverse();
      const t = m && own ? own.multiply(m) : null;
      const moved = t && Math.abs(t.a - 1) + Math.abs(t.b) + Math.abs(t.c) + Math.abs(t.d - 1) + Math.abs(t.e) + Math.abs(t.f) > 0.001;
      const fill = /^url/.test(q.fill) ? fillOf(e, q.fill, o) : faded(argb(q.fill), o * +q.fillOpacity);
      const shape = { d: pathOf(p), fill, stroke: /^url/.test(q.stroke) ? "" : faded(argb(q.stroke), o * +q.strokeOpacity), width: px(q.strokeWidth), ...(moved ? { m: [t.a, t.b, t.c, t.d, t.e, t.f].map((n) => +n.toFixed(4)) } : {}), ...(q.strokeLinecap === "butt" ? { butt: 1 } : {}), ...(q.fillRule === "evenodd" ? { eo: 1 } : {}) };
      const dash = q.strokeDasharray;
      if (dash && dash !== "none") {
        const long = p.getAttribute("pathLength") ? (p.getTotalLength?.() || 0) / +p.getAttribute("pathLength") : 1;
        shape.dash = [...dash.split(/[\s,]+/).map((n) => px(n) * long), px(q.strokeDashoffset) * long].map((n) => +n.toFixed(2));
        if (shape.dash.length === 2) shape.dash.splice(1, 0, shape.dash[0]);
      }
      if (shape.d && (shape.fill || shape.stroke)) shapes.push(shape);
    }
    if (shapes.length) parts.push(shapes);
    // Turned as a whole (an arrow pointing the other way).
    let rot = s.ro ? px(s.ro) * (/turn/.test(s.ro) ? 360 : 1) : 0;
    let flip = 0;
    const m = /^matrix\(([^)]*)\)/.exec(s.tr)?.[1].split(",").map(Number);
    if (m) {
      if (Math.abs(m[1]) > 0.001) rot += (Math.atan2(m[1], m[0]) * 180) / Math.PI;
      else if (m[0] < 0) flip = 1;
    }
    if (/^-1/.test(s.sc)) flip = 1;
    if (rot % 90 && e.clientWidth) {
      const w = e.clientWidth * k;
      const h = e.clientHeight * k;
      b = [b[0] + (b[2] - w) / 2, b[1] + (b[3] - h) / 2, w, h].map(round);
    }
    const slice = /slice/.test(e.getAttribute("preserveAspectRatio") || "") ? { slice: 1 } : /none/.test(e.getAttribute("preserveAspectRatio") || "") ? { slice: 2 } : null;
    for (const x of parts) {
      if (x[0].t !== undefined) put(c.layer, x[0], x[1]);
      else put(c.layer, { at: b, view: v, shapes: x, ...slice, ...(rot ? { rot: round(rot) } : {}), ...(flip ? { flip } : {}), ...clip }, b);
    }
  };
  const fillOf = (e, css, o) => {
    const g = e.querySelector(/#([^")]+)/.exec(css)?.[0] || "none") || document.querySelector(/#[^")]+/.exec(css)?.[0] || "none");
    const stops = [...(g?.querySelectorAll("stop") || [])];
    if (!stops.length) return "";
    const num = (n, d) => { const v = g.getAttribute(n); return v == null ? d : /%/.test(v) ? px(v) / 100 : +v; };
    const list = stops.map((q) => { const y = getComputedStyle(q); return [px(q.getAttribute("offset")) / (/%/.test(q.getAttribute("offset")) ? 100 : 1), faded(argb(y.stopColor), o * +y.stopOpacity) || "#00000000"]; });
    const user = g.getAttribute("gradientUnits") === "userSpaceOnUse";
    return g.tagName === "radialGradient" ? { stops: list, rad: [num("cx", 0.5), num("cy", 0.5), num("r", 0.5)], user } : { stops: list, lin: [num("x1", 0), num("y1", 0), num("x2", 1), num("y2", 0)], user };
  };

  const text = (e, node, s, c, zoom) => {
    const color = faded(s.c, c.a);
    if (!color) return;
    let all;
    if (c.map) all = lines(node).map((l) => { const [left, top, width, height] = c.map(l.left, l.top, l.width, l.height); return { ...l, left, top, width, height }; });
    else {
      const r = e.getBoundingClientRect();
      const old = words.get(node);
      if (old && old.data === node.data && old.s === s && Math.abs(old.w - r.width) < 0.01 && Math.abs(old.h - r.height) < 0.01) all = old.all.map((l) => ({ ...l, left: l.left + r.left, top: l.top + r.top }));
      else {
        all = lines(node);
        words.set(node, { data: node.data, s, w: r.width, h: r.height, all: all.map((l) => ({ ...l, left: l.left - r.left, top: l.top - r.top })) });
      }
    }
    const cut = c.cut;
    if (cut) {
      const seen = all.filter((l) => l.top + l.height * 0.55 < cut.b && l.top + l.height * 0.45 > cut.t);
      if (cut.clamp && seen.length < all.length && seen.length) seen[seen.length - 1] = { ...seen[seen.length - 1], t: seen[seen.length - 1].t + "…", dots: 1 };
      all = seen;
    }
    const size = s.size * zoom;
    const up = s.up === "uppercase" ? (t) => t.toLocaleUpperCase(html.lang) : s.up === "capitalize" ? (t) => t.replace(/(^|\s)\S/g, (x) => x.toUpperCase()) : (t) => t;
    for (const l of all) {
      const rtl = s.rtl && ARABIC.test(l.t);
      let { left, width } = l;
      let short = l.dots;
      if (cut?.more) {
        const right = Math.min(left + width, cut.r);
        const start = Math.max(left, cut.l);
        if (right - start < 3) continue;
        if (right - start < width - 1) {
          left = start;
          width = right - start;
          short = 1;
        }
      }
      // Words that fit aren't cut by their own box: the last letter can hang over its edge.
      const clip = cut?.more ? cut.out : c.clip;
      const b = [round((left + c.dx) * k), round((l.top + c.dy) * k), round(width * k), round(l.height * k)];
      put(c.layer, {
        t: up(l.t), x: b[0], y: round((l.top + c.dy + l.height * feet(s)) * k), w: b[2], z: round(size * k), wt: s.wt, c: color,
        ...(s.face !== "ui" ? { f: s.face } : {}), ...(short ? { cut: 1 } : {}), ...(rtl || (short && s.rtl) ? { r: 1 } : {}),
        ...(s.ls ? { ls: +(s.ls / s.size).toFixed(3) } : {}), ...(s.tn ? { tn: 1 } : {}), ...(s.st === "italic" ? { it: 1 } : {}), ...(s.ul ? { ul: 1 } : {}),
        ...(s.tsh ? { sh: [faded(s.tsh.c, c.a), round(s.tsh.y * k), round(s.tsh.b * k)] } : {}), ...(clip && !short ? { clip } : {}),
      }, b);
    }
  };

  const scroller = (e, s, c, edge, rad) => {
    const id = idOf(e);
    const x = e.scrollLeft;
    const y = e.scrollTop;
    const layer = shell(id);
    const clip = [...edge, rad];
    const item = { i: id, r: edge, l: { b: c.clip ? cross(c.clip, clip) : clip, sc: [x, y].map((n) => round(n * k)), max: [s.sx ? round((e.scrollWidth - e.clientWidth) * k) : 0, s.sy ? round((e.scrollHeight - e.clientHeight) * k) : 0], ...(s.rtl ? { rtl: 1 } : {}), ...(e.dataset.navSnap !== undefined ? { snap: 1 } : {}), ...(e.dataset.navOwn !== undefined ? { own: 1 } : {}), items: layer.items } };
    c.layer.items.push(item);
    nodes.set(id, e);
    const [w, h] = [e.clientWidth, e.clientHeight];
    const f = e.getBoundingClientRect();
    const view = [f.left - w * 0.8, f.top - h * 1.1, f.right + w * 0.8, f.bottom + h * 1.1];
    const next = { ...c, layer, dx: c.dx + x, dy: c.dy + y, clip: null, cut: null, view: c.view ? [Math.max(view[0], c.view[0]), Math.max(view[1], c.view[1]), Math.min(view[2], c.view[2]), Math.min(view[3], c.view[3])] : view };
    flow(e, s, next);
  };
  /** The children of something whose own box is done. */
  const flow = (e, s, c) => inner(e, { ...s, bg: "", img: "", sh: null, bc: null, clip: false, z: 0 }, c, () => [0, 0, 0, 0], () => [0, 0, 0, 0], c.zoom);

  const moving = (e, s, c, spec) => {
    const id = idOf(e);
    const before = e.style.cssText;
    for (const p of ["transform", "rotate", "scale", "translate"]) e.style.setProperty(p, "none", "important");
    const r = e.getBoundingClientRect();
    const o = getComputedStyle(e).transformOrigin.split(" ").map(px);
    const layer = shell(id);
    const tx = moves([s.tl && `translate(${s.tl.replace(" ", ",")})`, s.ro && `rotate(${s.ro})`, s.sc && `scale(${s.sc.replace(" ", ",")})`, s.tr].filter(Boolean).join(" "), e, k, rem);
    // The page's keyframes come on top of where it is by itself.
    const own = moves([s.tl && `translate(${s.tl.replace(" ", ",")})`, s.ro && `rotate(${s.ro})`, s.sc && `scale(${s.sc.replace(" ", ",")})`].filter(Boolean).join(" "), e, k, rem);
    const base = packed(own);
    if (spec) spec = { ...spec, k: spec.k.map(([p, m, ...more]) => [p, m ? m.map((v, i) => (i < 5 ? round(v + base[i]) : +(v * base[i]).toFixed(4))) : packed(tx), ...more]) };
    const item = { i: id, l: { tx: packed(tx), pv: [round((r.left + c.dx + o[0]) * k), round((r.top + c.dy + o[1]) * k)], ...(spec ? { an: spec } : {}), ...(s.o < 1 && !(spec && s.o === 0) ? { a: s.o } : {}), items: layer.items } };
    // (Its edges move with it; those it's cut off at don't.)
    c.layer.items.push(c.clip && c.clip[2] * c.clip[3] < innerWidth * innerHeight * k * k * 0.98 ? { i: `${id}w`, l: { b: c.clip, items: [item] } } : item); // no r: it can be anywhere, so nothing painted later goes under it
    nodes.set(id, e);
    const rest = { ...s, tr: "", ro: "", sc: "", tl: "" };
    styles.set(e, rest);
    try {
      const next = { ...c, layer, a: c.a, still: 1, clip: null, held: [...(c.held || []), e] };
      const at = (b) => [round((b[0] + c.dx) * k), round((b[1] + c.dy) * k), round(b[2] * k), round(b[3] * k)];
      if (e.tagName === "svg") inner(e, rest, next, () => [r.left, r.top, r.width, r.height], at, c.zoom);
      else inner(e, rest, { ...next, still: 0 }, () => [r.left, r.top, r.width, r.height], at, c.zoom);
    } finally {
      e.style.cssText = before;
      styles.set(e, s);
    }
  };

  const top = shell("top");
  walk(root, { layer: top, dx: 0, dy: 0, a: 1, clip: null, cut: null, zoom: 1 });
  if (!rest) for (const e of document.body.children) if (e.id !== "root" && !/^(SCRIPT|STYLE|TEMPLATE)$/.test(e.tagName)) walk(e, { layer: top, dx: 0, dy: 0, a: 1, clip: null, cut: null, zoom: 1 });

  // ---- Highlighted: every button that isn't known yet, all at once -----------------
  // (The one that's highlighted now at once, the others after the page is up.)
  const list = rest ? [] : lit ? wait : wait.filter((w) => w.e === active);
  const later = !rest && list.length < wait.length;
  if (list.length) {
    // (Inside something that's moved or scaled as a whole: measured as if it weren't, as before.)
    const held = [...new Set(list.flatMap((w) => w.c.held || []))].map((e) => [e, e.style.cssText]);
    for (const [e] of held) for (const p of ["transform", "rotate", "scale", "translate"]) e.style.setProperty(p, "none", "important");
    for (const w of list) w.e.classList.add("fz");
    try {
      for (const w of list) highlighted(w);
    } finally {
      for (const w of list) w.e.classList.remove("fz");
      for (const [e, was] of held) e.style.cssText = was;
    }
  }
  function highlighted(w) {
    const { e, n, c } = w;
    const s = look(e);
    const at = (b) => [round((b[0] + c.dx) * k), round((b[1] + c.dy) * k), round(b[2] * k), round(b[3] * k)];
    // How much it grows and from where; everything is described at its own size.
    const base = moves([w.s.tl && `translate(${w.s.tl.replace(" ", ",")})`, w.s.sc && `scale(${w.s.sc.replace(" ", ",")})`, w.s.tr].filter(Boolean).join(" "), e, 1, rem);
    const now = moves([s.tl && `translate(${s.tl.replace(" ", ",")})`, s.sc && `scale(${s.sc.replace(" ", ",")})`, s.tr].filter(Boolean).join(" "), e, 1, rem);
    const g = now.s / base.s || 1;
    const [mx, my] = [now.x - base.x, now.y - base.y];
    const o = getComputedStyle(e).transformOrigin.split(" ").map(px);
    const [rx, ry, rw, rh] = [n.r[0] / k - c.dx, n.r[1] / k - c.dy, n.r[2] / k, n.r[3] / k];
    const [ox, oy] = [rx + (o[0] / (e.offsetWidth || 1)) * rw, ry + (o[1] / (e.offsetHeight || 1)) * rh];
    const map = (x, y, q, h) => [ox + (x - mx - ox) / g, oy + (y - my - oy) / g, q / g, h / g];
    const layer = { id: "", items: [{ o: [] }], n: 0 };
    const lit = { o: layer.items[0].o };
    const a = c.a * s.o;
    const zoom = c.zoom * (base.s || 1);
    let box = null;
    const rect = () => (box ||= [rx, ry, rw, rh]);
    inner(e, s, { ...c, layer, a, zoom, cut: null, node: n, map, lit: 1 }, rect, at, zoom);
    if (Math.abs(g - 1) > 0.001) lit.g = +g.toFixed(4);
    if (o[0] < 1 || o[0] > (e.offsetWidth || 1) - 1) lit.px = o[0] < 1 ? 0 : 1;
    if (mx || my) lit.d = [round(mx * k), round(my * k)];
    if (w.cap?.isConnected) {
      const cap = { id: "", items: [{ o: [] }], n: 0 };
      walk(w.cap, { ...c, layer: cap, map: null, lit: 1, a: c.a });
      if (cap.items[0].o.length) lit.cap = cap.items[0].o;
    }
    w.n = w.item.n = { ...n, lit };
    looks.set(e, w);
  }

  // The wallpaper isn't needed under a page with a ground of its own.
  if (front) {
    const i = front.items.findIndex((x) => x.i === "ground");
    if (i >= 0) front.items.splice(i, 1);
  }
  return { items: top.items, nodes, ink, u: rem * k, later };
}

// ---- Canvases: as a picture, again when they changed ----------------------------------
const sheets = new Map(); // canvas -> {id, last}
function canvas(e, api) {
  let c = sheets.get(e);
  if (!c) sheets.set(e, (c = { id: `c${idOf(e)}`, last: "" }));
  refresh(e, c, api);
  return c.id;
}
function refresh(e, c, api) {
  try {
    const now = e.toDataURL("image/png");
    if (now !== c.last) api.falconPicture(c.id, (c.last = now));
  } catch {
    /* it has a picture from elsewhere on it */
  }
}
/** True while there's one to look at again. */
export function refreshCanvases(api) {
  for (const [e, c] of sheets) if (!e.isConnected) sheets.delete(e);
    else refresh(e, c, api);
  return sheets.size > 0;
}

/** Only its place changed: the new one, for the layer it already has. */
export function moved(e) {
  const s = getComputedStyle(e);
  const k = window.devicePixelRatio || 1;
  return packed(moves([s.translate !== "none" && `translate(${s.translate.replace(" ", ",")})`, s.rotate !== "none" && `rotate(${s.rotate})`, s.scale !== "none" && `scale(${s.scale.replace(" ", ",")})`, s.transform].filter((v) => v && v !== "none").join(" "), e, k, 0));
}

/** The side menu: always described open, with its words; Falcon.kt opens and closes it. */
export function describeMenu(nav, opts) {
  swap();
  try {
    return describe(nav, null, { ...opts, rest: true });
  } finally {
    swap();
  }
}
