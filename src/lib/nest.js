// Falcon Mode: YousufOS without a web engine. On the TV it's all Kotlin and this
// web version isn't even started (nest/Host.kt): here it can only be switched on. On a
// computer its pages are Rust, as far as they're written (desktop/), and lie over
// this version, which has the rest; this says when they may be in front.
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { android, invoke, isAndroid, isTauri, listen } from "./platform";
import { recitedFar, reciteFar } from "../quran/audio";

/** The pages it has. (Live TV and the cameras once it says that it can play one: nest-video.) */
export const NESTED = ["home", "prayer", "apps", "news", "quran", "settings", "search"];
const send = (line) => invoke("nest_send", { line }).catch(() => {});
const api = {
  nestShow: (page, menu, section) => send({ show: { page, menu, section } }), nestHide: (ms, left) => send({ hide: ms, left }), nestReady: () => send({ ready: true }),
  nestSettings: (settings, n) => send({ settings, ...(n && { n }) }), nestPhoto: (json) => send({ photo: JSON.parse(json) }),
  nestFamily: (json) => send({ family: JSON.parse(json) }),
  nestInfo: (json) => send({ info: JSON.parse(json) }), nestToast: (toast) => send({ toast }),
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
/** Switched on or off: YousufOS starts again in the version that was chosen, once the settings are saved. */
export const nestAgain = () => setTimeout(() => (isAndroid() ? android().restart() : invoke("nest_restart").catch(() => {})), 1500);
/** Its window in front of a new one, with the keys. */
export const nestRaise = () => setTimeout(() => send({ raise: true }), 1200);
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

/** loaded: the settings are known (until then it's left as it is); on: allowed at all; page; covered: something else is on the screen; photo: a wallpaper of one's own choice; family: what the board says now; toast: a word along the bottom; quran: a verse to open ({ index, play }), onQuran: it's opened; onTv: it plays a channel, or stopped; info: what its settings show that only this version knows; onSet: a setting it changed; onDo: something it wants done, and what came of it. True while it's in front. */
export function useNest({ loaded, on, page, covered, settings, photo, family, toast, info, section, quran, onQuran, onTv, onAsk, onPage, onSection, onSet, onDo }) {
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
  const [sets, setSets] = useState(0); // how many of its changes are in the settings here
  useLayoutEffect(() => {
    calls.current = { onAsk, onPage, onSection, onSet, onDo, onQuran, onTv, section, up };
  });
  const told = useRef(""); // the page it said it's on
  const part = useRef(""); // the part of the settings it said it shows
  useEffect(() => {
    if (!can) return;
    const offs = [
      listen("nest-go", (what) => calls.current.onAsk(what)),
      listen("nest-page", (p) => {
        told.current = p;
        calls.current.onPage(p);
      }),
      listen("nest-section", (s) => {
        part.current = s;
        calls.current.onSection(s);
      }),
      listen("nest-recite", recitedFar),
      listen("nest-video", () => {
        if (NESTED.includes("livetv")) return;
        NESTED.push("livetv", "cameras");
        window.dispatchEvent(new Event("yos-nest"));
      }),
      listen("nest-tv", (on) => calls.current.onTv(on)),
      // (Typed on a phone.)
      listen("remote-text", (type) => calls.current.up && send({ type })),
      listen("nest-active", () => window.dispatchEvent(new Event("yos-active"))),
      listen("nest-set", ({ path, value, n }) => {
        calls.current.onSet(path, value);
        setSets(n);
      }),
      listen("nest-do", async ({ id, what, args }) => {
        const value = await calls.current.onDo(what, args).catch((e) => String(e?.message || e));
        send({ answer: { id, value: value ?? null } });
      }),
      // (A computer: it stopped by itself. This version goes on.)
      listen("nest-gone", () => {
        pc.ok = false;
        calls.current.onTv(false);
        window.dispatchEvent(new Event("yos-nest"));
      }),
    ];
    return () => offs.forEach((o) => o.then((f) => f()));
  }, [can]);

  useEffect(() => {
    if (can && on) api.nestSettings(settings, sets);
  }, [can, on, settings, sets, up]);
  useEffect(() => {
    if (can && on && up) api.nestPhoto(JSON.stringify(photo ? { url: photo.url, title: photo.title || "", credit: photo.credit || "" } : {}));
  }, [can, on, up, photo]);
  const board = JSON.stringify(family.map(({ id, kind, title, sub }) => ({ id, kind, title, sub })));
  useEffect(() => {
    if (can && on && up) api.nestFamily(board);
  }, [can, on, up, board]);
  const more = JSON.stringify(info);
  useEffect(() => {
    if (can && on) api.nestInfo(more);
  }, [can, on, up, more]);
  useEffect(() => {
    if (can && on && up && toast) api.nestToast(toast);
  }, [can, on, up, toast]);
  const was = useRef(false);
  useEffect(() => {
    if (!can || !loaded) return;
    document.documentElement.classList.toggle("nest", up);
    if (up) {
      // It moved there by itself: nothing to tell.
      if (!was.current || told.current !== page) api.nestShow(page, !!document.activeElement?.closest?.("nav[data-sidebar]"), page === "settings" && !was.current ? calls.current.section : "");
      api.nestReady();
    } else api.nestHide(260, !NESTED.includes(page)); // (left: not only behind something for now)
    told.current = "";
    was.current = up;
     
  }, [can, loaded, up, page]);
  // Whoever recites is there, even while this version is in front.
  useEffect(() => {
    if (!can || !loaded || isAndroid()) return;
    reciteFar(on ? (recite) => send({ recite }) : null);
  }, [can, loaded, on]);
  useEffect(() => {
    if (!can || !up || page !== "quran" || !quran) return;
    send({ quran: { index: quran.index ?? 0, play: !!quran.play } });
    calls.current.onQuran();
  }, [can, up, page, quran]);
  // Another part of the settings was asked for here (a phone, a message).
  useEffect(() => {
    if (can && up && page === "settings" && was.current && section !== part.current) api.nestShow(page, false, section);
    part.current = section;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [section]);
  // The start: it asked for something before anyone could answer.
  useEffect(() => {
    if (can && on) api.nestReady();
  }, [can, on]);
  return up;
}
