// The TV's screen on the phones. Not a video: the TV sends what's on it (the
// page itself), a few KB each time something changes, and the phone draws it
// with the same styles, so it's sharp and moves smoothly. Only while a phone
// is looking.
import { useEffect } from "react";
import { invoke } from "../lib/platform";

const EVERY = 220; // ms between two at most
const INK = 550; // a drawing: that's a picture, so less often

function styles() {
  const out = [];
  for (const s of document.styleSheets) {
    try {
      for (const r of s.cssRules) if (r.type !== CSSRule.FONT_FACE_RULE) out.push(r.cssText);
    } catch {
      /* another site's: not ours */
    }
  }
  return out.join("\n");
}

// Every element keeps its number, so the phone knows which one moved, came or went.
const numbers = new WeakMap();
let count = 0;
function picture(el) {
  const copy = el.cloneNode(true);
  const [from, to] = [el.querySelectorAll("*"), copy.querySelectorAll("*")];
  const mark = (a, b) => {
    if (!numbers.has(a)) numbers.set(a, (++count).toString(36));
    b.setAttribute("data-n", numbers.get(a));
  };
  mark(el, copy);
  from.forEach((a, i) => mark(a, to[i]));
  const made = copy.querySelectorAll("canvas");
  el.querySelectorAll("canvas").forEach((c, i) => {
    const small = document.createElement("canvas");
    small.width = Math.min(640, c.width);
    small.height = Math.round((small.width * c.height) / c.width);
    small.getContext("2d").drawImage(c, 0, 0, small.width, small.height);
    const img = document.createElement("img");
    img.src = small.toDataURL("image/jpeg", 0.7);
    img.className = made[i].className;
    img.style.cssText = made[i].style.cssText;
    img.setAttribute("data-n", made[i].getAttribute("data-n"));
    made[i].replaceWith(img);
  });
  return copy.outerHTML;
}

/** root: () => the element shown; on: a phone is looking. */
export function useMirror(root, on, which) {
  useEffect(() => {
    const el = root();
    if (!on || !el) return;
    let last = "";
    let timer = 0;
    let at = 0;
    let css = styles();
    const send = () => {
      timer = 0;
      at = performance.now();
      const page = document.documentElement;
      const html = JSON.stringify({ dir: page.dir, lang: page.lang, style: page.style.cssText, cls: page.className, data: { ...page.dataset }, body: picture(el) });
      if (html === last) return;
      last = html;
      invoke("game_screen", { html, css }).catch(() => {});
      css = null; // the styles once
    };
    const soon = () => {
      if (!timer) timer = setTimeout(send, Math.max(0, EVERY - (performance.now() - at)));
    };
    const eye = new MutationObserver(soon);
    eye.observe(el, { subtree: true, childList: true, attributes: true, characterData: true });
    const ink = setInterval(() => el.querySelector("canvas") && soon(), INK);
    soon();
    return () => {
      eye.disconnect();
      clearInterval(ink);
      clearTimeout(timer);
    };
  }, [root, on, which]);
}
