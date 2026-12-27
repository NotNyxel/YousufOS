// "Kotlin only" (Settings -> Experimental): the pages that are written in Kotlin
// already (nest/Host.kt) lie over this web version, which has the rest. This says
// when they may be in front, and does what they ask for.
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { android, isAndroid, listen } from "./platform";

const PAGES = ["home", "prayer", "apps", "news"];
export const canNest = () => isAndroid() && typeof android().nestShow === "function";
export const nestOn = (settings) => canNest() && settings.experimental?.nest === true && android().nestOk();

/** loaded: the settings are known (until then it's left as it is); on: allowed at all; page; covered: something else is on the screen; photo: a wallpaper of one's own choice. True while it's in front. */
export function useNest({ loaded, on, page, covered, settings, photo, quick, onAsk, onPage }) {
  const can = canNest();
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
  const up = can && on && !covered && !window_ && PAGES.includes(page);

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
    ];
    return () => offs.forEach((o) => o.then((f) => f()));
  }, [can]);

  useEffect(() => {
    if (can && on) android().nestSettings(JSON.stringify(settings));
  }, [can, on, settings, up]);
  useEffect(() => {
    if (can && on && up) android().nestPhoto(JSON.stringify(photo ? { url: photo.url, title: photo.title || "", credit: photo.credit || "" } : {}));
  }, [can, on, up, photo]);
  const was = useRef(false);
  useEffect(() => {
    if (!can || !loaded) return;
    document.documentElement.classList.toggle("nest", up);
    if (up) {
      // It moved there by itself: nothing to tell.
      if (!was.current || told.current !== page) android().nestShow(page, !!document.activeElement?.closest?.("nav[data-sidebar]"));
      android().nestReady();
    } else android().nestHide(quick ? 60 : 260);
    told.current = "";
    was.current = up;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [can, loaded, up, page]);
  // The start: it asked for something before anyone could answer.
  useEffect(() => {
    if (can && on) android().nestReady();
  }, [can, on]);
  return up;
}
