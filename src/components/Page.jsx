import { createElement, useEffect, useState } from "react";
import { loadPage, ready } from "../lib/pages";

/** Shows a page by name, as soon as it has loaded (lib/pages.js). */
export default function Page({ name, ...props }) {
  const [, again] = useState(0);
  const has = ready.has(name);
  useEffect(() => {
    if (has) return;
    let alive = true;
    loadPage(name).then(() => alive && again((n) => n + 1), () => {});
    return () => {
      alive = false;
    };
  }, [name, has]);
  return has ? createElement(ready.get(name), props) : null;
}
