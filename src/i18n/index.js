// Tiny i18n: the English text is the key. Each language file maps
// English -> translation; anything missing falls back to English.
import { langInfo } from "./languages";

import ar from "./locales/ar.json";

// The other languages are loaded when they're chosen (loadLocale).
const files = import.meta.glob(["./locales/*.json", "!./locales/ar.json"], { import: "default" });
const DICTS = { ar };
export async function loadLocale(code) {
  const get = files[`./locales/${code}.json`];
  if (!get || DICTS[code]) return;
  DICTS[code] = await get().catch(() => undefined);
}

export function makeT(code) {
  const dict = DICTS[code] || {};
  return (text, vars) => {
    let s = dict[text] || text;
    if (vars) s = s.replace(/\{(\w+)\}/g, (m, k) => (vars[k] ?? m));
    return s;
  };
}

export function i18nFor(code) {
  const info = langInfo(code);
  return { t: makeT(info.code), lang: info.code, dir: info.dir, locale: info.locale };
}
