// Four numbers typed on the home screen, and something happens.
import { useEffect, useRef } from "react";

export const CODES = { 1971: "flag", 1980: "old", 1111: "snow", 5555: "disco", 3252: "falcon", 9999: "party" };

/** on(name, code) when one is typed. enabled: only on the home screen, with nothing on top. */
export function useSecrets(enabled, on) {
  const ref = useRef(on);
  useEffect(() => {
    ref.current = on;
  });
  useEffect(() => {
    if (!enabled) return;
    let typed = "";
    let timer;
    const key = (e) => {
      if (!/^\d$/.test(e.key) || document.querySelector("[data-nav-scope]") || /INPUT|TEXTAREA/.test(e.target?.tagName)) return;
      clearTimeout(timer);
      typed = (typed + e.key).slice(-4);
      timer = setTimeout(() => (typed = ""), 3000);
      if (!CODES[typed]) return;
      const code = typed;
      typed = "";
      ref.current(CODES[code], code);
    };
    window.addEventListener("keydown", key);
    return () => {
      clearTimeout(timer);
      window.removeEventListener("keydown", key);
    };
  }, [enabled]);
}
