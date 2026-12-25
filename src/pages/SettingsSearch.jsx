import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { normalize } from "../lib/channels";

const find = (all, q) => {
  const words = normalize(q).split(" ").filter(Boolean);
  if (!words.length) return [];
  const score = (r) => {
    const name = normalize(r.label);
    const rest = `${name} ${normalize(r.hint)} ${normalize(r.title)}`;
    if (!words.every((w) => rest.includes(w))) return 0;
    return words.every((w) => name.includes(w)) ? (name.startsWith(words[0]) ? 3 : 2) : 1;
  };
  return all.map((r) => ({ ...r, s: score(r) })).filter((r) => r.s).sort((a, b) => b.s - a.s).slice(0, 30);
};

// Finding a setting by name. The sections are drawn once, out of sight, to
// read what's in them, so nothing has to be listed twice.
export default function SettingsSearch({ query, content, titles, onOpen }) {
  const { t } = useI18n();
  const box = useRef(null);
  const [all, setAll] = useState(null);
  useEffect(() => {
    const id = requestAnimationFrame(() => {
      const rows = [...box.current.querySelectorAll("[data-label]")].map((el) => {
        const section = el.closest("[data-of]").dataset.of;
        return { section, title: titles[section], label: el.dataset.label, hint: el.dataset.hint || "" };
      });
      setAll(rows);
    });
    return () => cancelAnimationFrame(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  if (!all)
    return (
      <div ref={box} hidden>
        {Object.entries(content).map(([id, el]) => <div key={id} data-of={id}>{el}</div>)}
      </div>
    );
  const hits = find(all, query);
  return (
    <div data-found>
      <div className="px-[1.5rem] pb-[0.6rem] text-[1.1rem] text-ink-dim">{hits.length ? t("Settings matching “{q}”", { q: query }) : t("No setting matches “{q}”.", { q: query })}</div>
      {hits.map((r, i) => (
        <button key={`${r.section}-${r.label}-${i}`} data-nav data-nav-default={i === 0 || undefined} onClick={() => onOpen(r)} className="focus-row flex min-h-[4.4rem] w-full items-center justify-between gap-[2rem] rounded-[1.1rem] px-[1.5rem] py-[0.8rem] text-start">
          <span className="min-w-0">
            <span className="block text-[1.25rem] font-semibold">{r.label}</span>
            {r.hint && <span className="dim-on-focus block truncate text-[0.95rem] text-ink-faint">{r.hint}</span>}
          </span>
          <span className="accent-on-focus shrink-0 text-[1.05rem] font-semibold text-accent">{r.title}</span>
        </button>
      ))}
    </div>
  );
}
