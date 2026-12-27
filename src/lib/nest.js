// Falcon Mode: YousufOS without a web engine. On the TV it's all Kotlin and this
// web version isn't even started (nest/Host.kt): here it can only be switched on. On a
// computer its pages are Rust, as far as they're written (desktop/), and lie over
// this version, which has the rest; this says when they may be in front.
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { android, invoke, isAndroid, isTauri, listen } from "./platform";

export const NESTED = ["home", "prayer", "apps", "news"];
const send = (line) => invoke("nest_send", { line }).catch(() => {});
const api = {
  nestShow: (page, menu) => send({ show: { page, menu } }), nestHide: (ms) => send({ hide: ms }), nestReady: () => send({ ready: true }),
  nestSettings: (json) => send({ settings: JSON.parse(json) }), nestPhoto: (json) => send({ photo: JSON.parse(json) }),
  nestFamily: (json) => send({ family: JSON.parse(json) }),
};
/** It comes with this YousufOS; it hasn't stopped twice. (A computer has to be asked, once.) */
const pc = { there: false, ok: false };
if (isTauri() && !isAndroid()) Promise.all([invoke("nest_there"), invoke("nest_ok")]).then(([there, ok]) => {
  Object.assign(pc, { there, ok });
  window.dispatchEvent(new Event("yos-nest"));
}, () => {});
export const canNest = () => (isAndroid() ? typeof android().restart === "function" : pc.there);
export const nestOk = () => (isAndroid() ? android().nestOk() : pc.ok);
/** Falcon Mode is switched on. (4.1.0 had a switch of its own for these.) */
export const nestWanted = (settings) => settings.experimental?.falcon ?? (settings.experimental?.nest === true || settings.iptv?.native === true);
export const nestOn = (settings) => !isAndroid() && canNest() && nestWanted(settings) && nestOk();
/** Switched on again: as if nothing had happened. */
export function nestAgain() {
  // (Once the settings are saved.)
  if (isAndroid()) return void setTimeout(() => android().restart(), 1500);
  pc.ok = pc.there;
  invoke("nest_again").catch(() => {});
}
/** Draws again once the computer has answered. */
export function useNestThere() {
  const [, set] = useState(0);
  useEffect(() => {
    const f = () => set((n) => n + 1);
    window.addEventListener("yos-nest", f);
    return () => window.removeEventListener("yos-nest", f);
  }, []);
  return canNest();
}

/** loaded: the settings are known (until then it's left as it is); on: allowed at all; page; covered: something else is on the screen; photo: a wallpaper of one's own choice; family: what the board says now. True while it's in front. */
export function useNest({ loaded, on, page, covered, settings, photo, family, onAsk, onPage }) {
  const can = useNestThere();
  // Windows that open by themselves (update help…) hang straight on the body.
  const [window_, setWindow] = useState(false);
  useEffect(() => {
    if (!can || !on) return;
    const look = () => setWindow(!!document.querySelector("body > :not(#root) [data-nav], [data-nav-scope]"));
    const eye = new MutationObserver(look);
    eye.observe(document.body, { childList: true });
    look();
    return () => eye.disconnect();
  }, [can, on]);
  const up = can && on && !covered && !window_ && NESTED.includes(page);

  const calls = useRef({});
  useLayoutEffect(() => {
    calls.current = { onAsk, onPage };
  });
  const told = useRef(""); // the page it said it's on
  useEffect(() => {
    if (!can) return;
    const offs = [
      listen("nest-go", (what) => calls.current.onAsk(what)),
      listen("nest-page", (p) => {
        told.current = p;
        calls.current.onPage(p);
      }),
      // (A computer: it stopped by itself. This version goes on.)
      listen("nest-gone", () => {
        pc.ok = false;
        window.dispatchEvent(new Event("yos-nest"));
      }),
    ];
    return () => offs.forEach((o) => o.then((f) => f()));
  }, [can]);

  useEffect(() => {
    if (can && on) api.nestSettings(JSON.stringify(settings));
  }, [can, on, settings, up]);
  useEffect(() => {
    if (can && on && up) api.nestPhoto(JSON.stringify(photo ? { url: photo.url, title: photo.title || "", credit: photo.credit || "" } : {}));
  }, [can, on, up, photo]);
  const board = JSON.stringify(family.map(({ id, kind, title, sub }) => ({ id, kind, title, sub })));
  useEffect(() => {
    if (can && on && up) api.nestFamily(board);
  }, [can, on, up, board]);
  const was = useRef(false);
  useEffect(() => {
    if (!can || !loaded) return;
    document.documentElement.classList.toggle("nest", up);
    if (up) {
      // It moved there by itself: nothing to tell.
      if (!was.current || told.current !== page) api.nestShow(page, !!document.activeElement?.closest?.("nav[data-sidebar]"));
      api.nestReady();
    } else api.nestHide(260);
    told.current = "";
    was.current = up;
     
  }, [can, loaded, up, page]);
  // The start: it asked for something before anyone could answer.
  useEffect(() => {
    if (can && on) api.nestReady();
  }, [can, on]);
  return up;
}
