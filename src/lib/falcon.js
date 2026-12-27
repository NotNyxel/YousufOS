// Falcon Mode: the screen is drawn by the TV itself (Falcon.kt) instead of the
// web engine. The page stays here, never painted, as the one that knows
// everything: what changes on it is described again (falcon-scene.js), a press
// comes back as a press on its button.
import { useEffect, useRef } from "react";
import { android, isAndroid, listen } from "./platform";
import { focusDefault, pressKey } from "./nav";
import { describe, describeMenu, forget, forgetAll, idOf, moved, odd, refreshCanvases, sendPicture, takeAnimations } from "./falcon-scene";

/** This YousufOS can do it (Android TV). */
export const canFalcon = () => isAndroid() && typeof android().falconScene === "function";
/** Switched on in Settings -> Experimental. (Before 3.6.1 it was "Fast Live TV", for that page alone.) */
export const falconOn = (settings) => isAndroid() && (settings.experimental?.falcon ?? (settings.experimental?.nest === true || settings.iptv?.native === true));
/** ...and it hasn't stopped the TV in this version. */
export const falconAll = (settings) => canFalcon() && falconOn(settings) && settings.experimental?.homeOff !== __APP_VERSION__;

const shell = () => document.querySelector("main")?.parentElement;

/** The photo behind the home screen, once for each. */
let ground = { key: "", sent: "" };
const asLink = (blob) => new Promise((ok, no) => {
  const f = new FileReader();
  f.onload = () => ok(f.result);
  f.onerror = no;
  f.readAsDataURL(blob);
});
/** The picture's own file, as it is: nothing to draw or pack again. null: not possible here. */
async function fileOf(src) {
  try {
    const r = await fetch(src);
    const b = r.ok && (await r.blob());
    return b && /^image\/(jpeg|png|webp)/.test(b.type) && b.size < 8e6 ? await asLink(b) : null;
  } catch {
    return null;
  }
}
async function sendGround(again) {
  const img = [...(shell()?.querySelector("[data-falcon-ground]")?.querySelectorAll("img") || [])].filter((i) => i.src && i.closest("[data-falcon-skip]")?.style.visibility !== "hidden").sort((a, b) => (+b.parentElement.style.zIndex || 0) - (+a.parentElement.style.zIndex || 0))[0];
  if (!img?.naturalWidth) return;
  const key = `${img.src.slice(0, 200)}|${img.src.length}|${getComputedStyle(document.documentElement).getPropertyValue("--wall-filter")}`;
  if (key === ground.key) return;
  ground.key = key;
  try {
    // (Only our own wallpapers: a photo may have to be turned first, which the page knows how to do.)
    const plain = img.src.startsWith(location.origin) && getComputedStyle(img).filter === "none" && (await fileOf(img.src));
    if (ground.key !== key) return;
    if (plain) {
      android().falconGround(key, plain);
      ground.sent = key;
      return again();
    }
    const [W, H] = [innerWidth * devicePixelRatio, innerHeight * devicePixelRatio];
    const c = document.createElement("canvas");
    c.width = W;
    c.height = H;
    const x = c.getContext("2d");
    const filter = getComputedStyle(img).filter;
    if (filter !== "none") x.filter = filter;
    const k = Math.max(W / img.naturalWidth, H / img.naturalHeight);
    const [w, h] = [img.naturalWidth * k, img.naturalHeight * k];
    x.drawImage(img, (W - w) / 2, (H - h) / 2, w, h);
    const blob = await new Promise((ok) => c.toBlob(ok, "image/jpeg", 0.88));
    const link = await asLink(blob);
    if (ground.key !== key) return;
    android().falconGround(key, link);
  } catch {
    /* a photo that can't be read: the plain colour is there */
  }
  ground.sent = key;
  again();
}

/** on: Falcon Mode; name: the page that's shown (for the report, if it stops). */
export function useFalcon({ on, name }) {
  const now = useRef({ on, name });
  const look = useRef(() => {});
  useEffect(() => {
    now.current = { on, name };
    look.current();
  });

  useEffect(() => {
    if (!canFalcon()) return;
    const api = android();
    const html = document.documentElement;
    let timer = 0;
    let due = 0; // when the next look is planned for
    let last = 0; // ms the last one took
    let ended = 0;
    let shown = false;
    let alive = true;
    let quiet = false;
    let lit = false; // this time the highlighted looks of everything
    let seq = 0; // the TV's last press that's been dealt with
    let nodes = new Map(); // name -> element
    let menu = { text: "", nodes: new Map(), stale: true, of: null };
    let sent = new Map(); // name -> what the TV has
    let outline = "";
    const places = new WeakMap(); // a moving element -> its other styles

    /** The tree, with only the names of what the TV has already. */
    const pack = (items, seen) => items.map((x) => {
      if (!x.o && !x.n && !x.l && !x.d) return x.i;
      seen.add(x.i);
      if (x.l) {
        const { items: kids, ...head } = x.l;
        const text = JSON.stringify(head);
        const fresh = sent.get(x.i) !== text;
        if (fresh) sent.set(x.i, text);
        return { i: x.i, ...(fresh ? { l: head } : {}), k: pack(kids, seen) };
      }
      if (x.n) {
        if (sent.get(x.i) === x.n) return x.i;
        const { lit: high, ...calm } = x.n;
        const [text, more] = [JSON.stringify(calm), high ? JSON.stringify(high) : ""];
        const [same, known] = [sent.get(`${x.i}~`) === text, sent.get(`${x.i}^`) === more];
        sent.set(x.i, x.n);
        sent.set(`${x.i}~`, text);
        if (more || !same) sent.set(`${x.i}^`, more);
        // Often only the highlighted look is new.
        return !same ? { i: x.i, n: x.n } : known || !more ? x.i : { i: x.i, q: high };
      }
      const text = JSON.stringify(x.o || x.d);
      if (sent.get(x.i) === text) return x.i;
      sent.set(x.i, text);
      return x;
    });

    const atNow = () => {
      const a = document.activeElement;
      if (!a || a === document.body || !a.isConnected) return "";
      const id = idOf(a);
      return nodes.has(id) || menu.nodes.has(id) ? id : a.matches?.("[data-nav]") ? id : "";
    };

    const stop = () => {
      if (!shown) return;
      shown = false;
      html.classList.remove("falcon");
      // The page first, then the TV's version away.
      requestAnimationFrame(() => requestAnimationFrame(() => shown || api.falconShow(false)));
    };

    const update = () => {
      timer = 0;
      if (!alive) return;
      const { on, name } = now.current;
      if (!on) return stop();
      if (document.hidden) return;
      const t0 = performance.now();
      const root = shell();
      if (!root) return;
      try {
        if (!shown) html.classList.add("falcon");
        heed(eye.takeRecords());
        takeAnimations();
        const nav = root.querySelector(":scope > nav[data-sidebar]:not([data-bar])");
        if (nav !== menu.of) menu = { text: "", nodes: new Map(), stale: true, of: nav };
        if (nav && menu.stale) sendMenu(nav);
        const s = describe(root, nav, { api, lit });
        lit = false;
        nodes = s.nodes;
        const seen = new Set();
        const k = pack(s.items, seen);
        for (const id of sent.keys()) if (!seen.has(id.replace(/[~^]$/, ""))) sent.delete(id);
        // A window is open: only its buttons count.
        const scopes = document.querySelectorAll("[data-nav-scope]");
        const scope = scopes[scopes.length - 1];
        const css = getComputedStyle(html);
        const head = {
          u: s.u, px: devicePixelRatio || 1, canvas: css.getPropertyValue("--canvas").trim(), name,
          ...(scope ? { scope: [...scope.querySelectorAll("[data-nav]")].map(idOf) } : {}), ...(scope && !scope.querySelector("[data-nav]") ? { raw: 1 } : {}), // (a picture, a story: every key is its own)
        };
        const text = JSON.stringify([k, head]);
        eye.takeRecords(); // (only what describing did itself)
        if (JSON.stringify(s.items).includes('"ground"')) sendGround(again);
        if (text !== outline) {
          outline = text;
          if (!shown || document.activeElement === document.body) if (!scope || !scope.contains(document.activeElement)) rescue(scope);
          api.falconScene(JSON.stringify({ k, ...head, at: atNow(), seq }));
          outline = JSON.stringify([slim(k), head]);
        }
        if (!shown) {
          shown = true;
          api.falconShow(true);
          here();
        }
        if (s.later) {
          lit = true;
          plan(30);
        } else if (refreshCanvases(api)) plan(140);
      } catch (e) {
        console.warn("falcon", e);
        stop();
        sent = new Map();
        outline = "";
      }
      ended = performance.now();
      last = ended - t0;
      window.__falcon = { last, odd, idOf };
    };
    /** What it would be if nothing changed until the next look. */
    const slim = (k) => k.map((x) => (typeof x === "string" ? x : x.k ? { i: x.i, k: slim(x.k) } : x.i));
    /** Something that was on top went away and left the highlight nowhere. */
    const rescue = (scope) => {
      if (document.activeElement !== document.body || !shown) return;
      quiet = true;
      focusDefault(scope || document.querySelector("main [data-main]"));
      quiet = false;
    };

    const sendMenu = (nav) => {
      nav.classList.add("falcon-open");
      let m;
      try {
        m = describeMenu(nav, { api });
      } finally {
        nav.classList.remove("falcon-open");
      }
      menu.stale = false;
      menu.nodes = m.nodes;
      const ops = [];
      const items = [];
      for (const x of m.items) if (x.o) ops.push(...x.o);
        else if (x.n) items.push({ i: x.i, r: x.n.r, on: menu.nodes.get(x.i).dataset.active ? 1 : 0, ops: x.n.o });
      const css = getComputedStyle(html);
      const hex = (v) => css.getPropertyValue(v).trim();
      const text = JSON.stringify({ ops, nodes: items, ink: m.ink, canvas: hex("--canvas"), accent: hex("--accent"), u: m.u, rtl: html.dir === "rtl", panel: [0.9 * m.u, innerHeight * devicePixelRatio - 1.8 * m.u, 18.25 * m.u] });
      if (text !== menu.text) api.falconMenu((menu.text = text));
    };

    // Never more than about a third of the page's time, however much goes on.
    const plan = (ms) => {
      const at = Math.max(performance.now() + ms, ended + Math.min(400, last * 2));
      if (timer && due <= at + 1) return;
      clearTimeout(timer);
      due = at;
      timer = setTimeout(update, Math.max(0, at - performance.now()));
    };
    const again = () => plan(24);
    look.current = again;

    const sliding = new Set();
    let slideTimer = 0;
    let slidAt = 0;
    const slide = () => {
      slideTimer = 0;
      slidAt = performance.now();
      if (shown) api.falconMoves(JSON.stringify([...sliding].filter((e) => e.isConnected).map((e) => [idOf(e), moved(e)])));
      sliding.clear();
    };
    /** What changed: forget how that looked. True when it could be seen. */
    const heed = (records) => {
      let some = false;
      const slid = [];
      for (const r of records) {
        const e = r.target.nodeType === 1 ? r.target : r.target.parentElement;
        if (!e || e === html) continue;
        if (r.type === "attributes") {
          if (r.oldValue === e.getAttribute(r.attributeName)) continue; // written again, the same
          if (/^(data-nav-default|tabindex|aria-|title$)/.test(r.attributeName) || r.attributeName === "class" && r.oldValue?.replace(/ ?\b(fz|falcon-open)\b/g, "") === (e.getAttribute("class") || "").replace(/ ?\b(fz|falcon-open)\b/g, "")) continue;
          if (r.attributeName === "style" && !e.matches("[data-nav]")) {
            // Only slid or turned: the TV moves the part it has.
            const rest = e.style.cssText.replace(/(^|;)\s*(transform|translate|rotate|scale)\s*:[^;]*/g, "").replace(/^[;\s]+/, "");
            const same = places.get(e) === rest;
            places.set(e, rest);
            if (same && nodes.get(idOf(e)) === e && sent.has(idOf(e))) {
              slid.push(e);
              continue;
            }
          }
        }
        if (menu.of?.contains(e)) menu.stale = true;
        // (What follows a "peer" depends on it too, so from the parent on.)
        forget(r.type === "attributes" && e.classList.contains("peer") ? e.parentElement : e);
        if (!e.parentElement?.checkVisibility || e.parentElement.checkVisibility()) some = true;
      }
      if (slid.length && shown) {
        for (const e of slid) sliding.add(e);
        // 30 times a second is plenty: the TV draws what's in between.
        slideTimer ||= setTimeout(slide, Math.max(0, 30 - (performance.now() - slidAt)));
      }
      return some;
    };
    const eye = new MutationObserver((l) => {
      if (now.current.on && heed(l)) again();
    });
    eye.observe(document.body, // (windows and games aren't inside #root)
      { childList: true, subtree: true, characterData: true, attributes: true, attributeOldValue: true });
    const all = () => {
      forgetAll();
      menu.stale = true;
      again();
    };
    let theme = html.style.cssText + html.dir + html.lang + html.className.replace(/ ?\bfalcon[\w-]*/g, "");
    const outside = new MutationObserver(() => {
      const t = html.style.cssText + html.dir + html.lang + html.className.replace(/ ?\bfalcon[\w-]*/g, "") + JSON.stringify(html.dataset);
      if (t === theme) return;
      theme = t;
      all();
    });
    outside.observe(html, { attributes: true });
    const sheets = new MutationObserver((l) => l.some((r) => [...r.addedNodes].some((n) => n.tagName === "STYLE")) && all()); // (a file of them: see loaded)
    sheets.observe(document.head, { childList: true });
    const scrolled = (e) => {
      const b = e.target.closest?.("[data-nav]"); // a button that's a page of its own (the mushaf)
      if (b) forget(b);
      again();
    };
    const loaded = (e) => {
      if (e.target.tagName === "IMG") {
        forget(e.target);
        again();
      } else if (e.target.tagName === "LINK") all();
    };
    document.addEventListener("load", loaded, true);
    window.addEventListener("resize", all);
    document.addEventListener("scroll", scrolled, true);
    document.addEventListener("animationstart", again, true);
    document.addEventListener("visibilitychange", again);
    document.fonts?.ready.then(all);
    document.fonts?.addEventListener?.("loadingdone", all);

    /** Where the highlight is, for the TV. */
    const here = () => {
      const id = atNow();
      if (id) api.falconAt(id, seq);
    };
    const moved2 = () => {
      if (!quiet && shown) here();
    };
    document.addEventListener("focusin", moved2);

    /** The TV's highlight moved: the page's follows, scrolled as it is there. */
    const follow = (d) => {
      window.dispatchEvent(new Event("yos-active"));
      seq = Math.max(seq, d.seq);
      const el = menu.nodes.get(d.i) || nodes.get(d.i);
      if (!el?.isConnected) return null;
      if (el !== document.activeElement) {
        quiet = true;
        el.focus({ preventScroll: true });
        quiet = false;
      }
      const k = devicePixelRatio || 1;
      for (const [id, x, y] of d.sc || []) nodes.get(id)?.scrollTo({ left: x / k, top: y / k, behavior: "instant" });
      return el;
    };
    const after = (d) => {
      api.falconDone(d.seq);
      plan(0);
    };
    const offs = [
      listen("falcon-at", (d) => {
        follow(d);
        api.falconDone(d.seq);
      }),
      listen("falcon-ok", (d) => {
        if (follow(d)) pressKey(d.long ? "LongEnter" : "Enter");
        after(d);
      }),
      listen("falcon-key", (d) => {
        follow(d);
        pressKey(d.key);
        after(d);
      }),
      listen("falcon-in", (d) => {
        follow(d)?.click();
        after(d);
      }),
      listen("falcon-want", (id) => sendPicture(id, api)),
    ];
    again();
    return () => {
      alive = false;
      clearTimeout(timer);
      clearTimeout(slideTimer);
      eye.disconnect();
      outside.disconnect();
      sheets.disconnect();
      document.removeEventListener("load", loaded, true);
      window.removeEventListener("resize", all);
      document.removeEventListener("scroll", scrolled, true);
      document.removeEventListener("animationstart", again, true);
      document.removeEventListener("visibilitychange", again);
      document.fonts?.removeEventListener?.("loadingdone", all);
      document.removeEventListener("focusin", moved2);
      offs.forEach((o) => o.then((f) => f()));
      html.classList.remove("falcon");
      api.falconShow(false);
      look.current = () => {};
    };
  }, []);
}
