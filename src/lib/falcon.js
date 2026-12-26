// Falcon Mode: pages drawn by the TV itself (Falcon.kt) instead of the web
// engine. The page stays here, out of sight, as the one that knows everything:
// what changes on it is described again (falcon-scene.js), a press comes back
// as a press on its button. Whenever something else is on the screen, or a page
// can't be described, the TV's version steps aside and this one is there.
import { useEffect, useRef } from "react";
import { android, isAndroid, listen } from "./platform";
import { focusDefault, focusEl, pressKey } from "./nav";
import { describe, ways } from "./falcon-scene";

/** This YousufOS can do it (Android TV). */
export const canFalcon = () => isAndroid() && typeof android().falconShow === "function";
/** Switched on in Settings -> Experimental. (Before 3.6.1 it was "Fast Live TV", for that page alone.) */
export const falconOn = (settings) => isAndroid() && (settings.experimental?.falcon ?? settings.iptv?.native === true);
/** ...and the home screen and the menu haven't stopped the TV in this version. */
export const falconHome = (settings) => canFalcon() && falconOn(settings) && settings.experimental?.homeOff !== __APP_VERSION__;

const shell = () => document.querySelector("main")?.parentElement;
const shows = (e) => {
  const r = e.getBoundingClientRect();
  if (r.width < 2 || r.height < 2) return false;
  const s = getComputedStyle(e);
  return s.display !== "none" && s.visibility !== "hidden" && s.opacity !== "0";
};
/** Something is on top of the pages: a message, a window, a film. */
function covered() {
  if (document.querySelector("[data-nav-scope]")) return true;
  const box = shell();
  if (!box) return true;
  for (const c of box.children) if (c !== box.firstElementChild && !c.matches("main, nav[data-sidebar], .page-veil, [data-pet]") && shows(c)) return true;
  for (const c of document.body.children) if (c.id !== "root" && !/^(SCRIPT|STYLE|TEMPLATE)$/.test(c.tagName) && shows(c)) return true;
  return false;
}

/** Looks without disturbing: no highlight, nothing half way through a movement, and nobody notices. */
const hush = (e) => e.stopImmediatePropagation();
const EVENTS = ["focus", "blur", "focusin", "focusout"];
function still(look, open) {
  const root = document.documentElement;
  const at = document.activeElement;
  for (const n of EVENTS) window.addEventListener(n, hush, true);
  root.classList.add("falcon-flat");
  if (open) root.classList.add("falcon-open");
  try {
    if (at && at !== document.body) at.blur();
    return look();
  } finally {
    root.classList.remove("falcon-flat", "falcon-open");
    if (at && at !== document.body && at.isConnected) at.focus({ preventScroll: true });
    for (const n of EVENTS) window.removeEventListener(n, hush, true);
  }
}

/** The photo behind the home screen, once for each. */
let ground = { key: "", sent: "" };
async function sendGround(again) {
  const img = [...(shell()?.firstElementChild?.querySelectorAll("img") || [])].filter((i) => i.src && i.closest("[data-falcon-skip]")?.style.visibility !== "hidden").sort((a, b) => (+b.parentElement.style.zIndex || 0) - (+a.parentElement.style.zIndex || 0))[0];
  if (!img?.naturalWidth) return;
  const key = `${img.src.slice(0, 200)}|${img.src.length}|${img.style.filter}`;
  if (key === ground.key) return;
  ground.key = key;
  try {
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
    const link = await new Promise((ok, no) => {
      const f = new FileReader();
      f.onload = () => ok(f.result);
      f.onerror = no;
      f.readAsDataURL(blob);
    });
    if (ground.key !== key) return;
    android().falconGround(key, link);
    ground.sent = key;
  } catch {
    ground.sent = ""; // a photo that can't be read: this page stays with the web engine
  }
  again();
}

/** on: Falcon Mode; home: the home screen is the page shown and can be drawn there. */
export function useFalcon({ on, home }) {
  const live = useRef({ els: [], items: [], where: "", index: -1 });
  const now = useRef({ on, home });
  const look = useRef(() => {});
  useEffect(() => {
    now.current = { on, home };
    look.current();
  });

  useEffect(() => {
    if (!canFalcon()) return;
    const api = android();
    const st = live.current;
    let timer = 0;
    let sent = { page: "", menu: "", ways: "", show: "" };
    let quiet = false;

    const tell = (page, menu) => {
      const show = JSON.stringify([page, menu]);
      if (show === sent.show) return;
      sent.show = show;
      document.documentElement.classList.toggle("falcon", menu);
      api.falconShow(page, menu);
      // Something that was on top went away and left the highlight nowhere.
      if (page && document.activeElement === document.body) focusDefault(document.querySelector("main [data-main]"));
      if (page || menu) here();
    };
    /** Where the highlight is, for the TV's version. */
    const here = () => {
      const a = document.activeElement;
      let i = st.els.indexOf(a);
      let where = "page";
      if (i < 0) {
        i = st.items.indexOf(a);
        where = i < 0 ? "web" : "menu";
      }
      if (i < 0 && now.current.home && st.els.length && (!a || a === document.body)) return;
      st.where = where;
      st.index = i;
      api.falconAt(where, i);
    };
    const update = () => {
      timer = 0;
      const { on, home } = now.current;
      if (!on || covered()) return tell(false, false);
      const box = shell();
      const nav = document.querySelector("nav[data-sidebar]:not([data-bar])");
      let page = false;
      let menu = false;
      try {
        if (nav) {
          const m = still(() => describe([nav], { api, again }), true);
          const panel = nav.querySelector(".side-panel");
          st.items = m.els;
          const k = devicePixelRatio || 1;
          const rem = m.u / k;
          const text = JSON.stringify({ ...m, els: undefined, nodes: m.nodes.map((n, i) => ({ ...n, on: m.els[i].dataset.active ? 1 : 0, id: m.els[i].dataset.page })), rtl: document.documentElement.dir === "rtl", panel: panel && [0.9 * m.u, innerHeight * k - 1.8 * m.u, 18.25 * rem * k] });
          if (text !== sent.menu) api.falconMenu((sent.menu = text));
          menu = true;
        } else st.items = [];
        if (home && (document.querySelector("main [data-main]")?.dataset.body === "home")) {
          sendGround(again);
          const body = document.querySelector("main [data-main]");
          const s = still(() => describe([box.firstElementChild, body, box.querySelector(":scope > [data-pet]")], { api, again }));
          st.els = s.els;
          // Where the arrows lead only changes when the buttons do.
          const shape = JSON.stringify([s.nodes.map((n) => n.r), st.items.length]);
          if (shape !== sent.ways) {
            st.ways = ways(s.els);
            sent.ways = shape;
          }
          const text = JSON.stringify({ ...s, els: undefined, nodes: s.nodes.map((n, i) => ({ ...n, go: st.ways[i] })), ground: ground.key, rtl: document.documentElement.dir === "rtl" });
          if (text !== sent.page) api.falconPage((sent.page = text));
          page = s.nodes.length > 0 && ground.sent === ground.key && !!ground.key;
        } else st.els = [];
      } catch (e) {
        console.warn("falcon", e);
        page = false;
      }
      tell(page, menu);
    };
    const again = () => {
      if (!timer) timer = setTimeout(update, 60);
    };
    look.current = again;

    const eye = new MutationObserver(again);
    const root = document.getElementById("root");
    eye.observe(root, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ["class", "style", "src", "data-active", "data-page", "dir", "disabled"] });
    const outside = new MutationObserver(again);
    outside.observe(document.body, { childList: true });
    outside.observe(document.documentElement, { attributes: true, attributeFilter: ["style", "dir", "lang", "data-theme", "data-scheme"] });
    window.addEventListener("resize", again);
    const fonts = document.fonts?.ready.then(again);
    const moved = () => {
      if (!quiet && now.current.on) here();
    };
    document.addEventListener("focusin", moved);

    /** The TV's highlight moved: the page's follows, a moment later. */
    const follow = ({ where, i }) => {
      window.dispatchEvent(new Event("yos-active"));
      const el = (where === "menu" ? st.items : st.els)[i];
      if (!el || el === document.activeElement) return el;
      quiet = true;
      if (where === "menu") focusEl(el);
      else el.focus({ preventScroll: true });
      quiet = false;
      st.where = where;
      st.index = i;
      return el;
    };
    const offs = [
      listen("falcon-at", follow),
      listen("falcon-ok", (d) => follow(d) && pressKey(d.long ? "LongEnter" : "Enter")),
      listen("falcon-in", (d) => follow(d) && document.activeElement.click()),
    ];
    again();
    return () => {
      clearTimeout(timer);
      eye.disconnect();
      outside.disconnect();
      window.removeEventListener("resize", again);
      document.removeEventListener("focusin", moved);
      offs.forEach((o) => o.then((f) => f()));
      document.documentElement.classList.remove("falcon");
      api.falconShow(false, false);
      look.current = () => {};
      void fonts;
    };
  }, []);
}
