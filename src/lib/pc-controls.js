// Keyboard and mouse on Windows and Linux. What a controller's Y does
// (favourite, options, hide a category, Chrome) is right click or Shift+Enter.
import { useEffect, useLayoutEffect, useRef } from "react";
import { focusEl } from "./nav";
import { changeVolume, isTauri, system } from "./platform";

const sendY = (el) => el.dispatchEvent(new KeyboardEvent("keydown", { key: "y", bubbles: true, cancelable: true }));

export function usePcControls({ enabled, ...handlers }) {
  const ref = useRef(handlers);
  useLayoutEffect(() => {
    ref.current = handlers;
  });
  useEffect(() => {
    if (!enabled) return;
    const typing = () => /^(INPUT|TEXTAREA)$/.test(document.activeElement?.tagName || "");
    const onKey = (e) => {
      const h = ref.current;
      const ctrl = (e.ctrlKey || e.metaKey) && !e.altKey;
      const take = (f) => {
        e.preventDefault();
        e.stopImmediatePropagation();
        f();
      };
      if (e.key === "F1") return take(h.onHelp);
      if (e.key === "F11" && isTauri()) return take(() => system("window"));
      // A window or menu is open: only the two above.
      if (document.querySelector("[data-nav-scope]")) return;
      if (ctrl && /^[1-9]$/.test(e.key)) {
        const p = h.pages[+e.key - 1];
        return take(() => p && h.go(p));
      }
      const k = e.key.toLowerCase();
      if (ctrl && k === "m") return take(h.onSimple);
      if (ctrl && (k === "k" || k === "f") && h.pages.length > 1) return take(() => h.go("search"));
      if (ctrl && e.key === "," && h.pages.includes("settings")) return take(() => h.go("settings"));
      if (ctrl && (e.key === "ArrowUp" || e.key === "ArrowDown")) return take(() => changeVolume(e.key === "ArrowUp" ? 5 : -5));
      if (e.shiftKey && e.key === "Enter" && !typing()) {
        const el = document.activeElement;
        if (el?.dataset?.nav !== undefined) return take(() => sendY(el));
      }
    };
    const onContext = (e) => {
      e.preventDefault(); // never the web view's own menu (Reload, Inspect...)
      const el = e.target.closest?.("[data-nav]");
      if (!el) return;
      focusEl(el);
      sendY(el);
    };
    // The mouse's side button: Back.
    const onMouse = (e) => {
      if (e.button !== 3) return;
      e.preventDefault();
      const cur = document.activeElement || document.body;
      cur.dispatchEvent(new KeyboardEvent("keydown", { key: "GoBack", bubbles: true, cancelable: true }));
    };
    window.addEventListener("keydown", onKey, true);
    window.addEventListener("contextmenu", onContext);
    window.addEventListener("mouseup", onMouse);
    return () => {
      window.removeEventListener("keydown", onKey, true);
      window.removeEventListener("contextmenu", onContext);
      window.removeEventListener("mouseup", onMouse);
    };
  }, [enabled]);
}
