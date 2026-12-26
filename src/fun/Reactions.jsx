import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import "./fun.css";

/** Emoji sent from the phones float up over YousufOS (over channels and films, Android draws them itself). */
export default function Reactions() {
  const [list, setList] = useState([]);
  useEffect(() => {
    const add = ({ detail }) => {
      const id = Math.random();
      setList((l) => [...l.slice(-13), { ...detail, id, x: 6 + Math.random() * 26 }]);
      setTimeout(() => setList((l) => l.filter((r) => r.id !== id)), 3600);
    };
    window.addEventListener("yos-react", add);
    return () => window.removeEventListener("yos-react", add);
  }, []);
  if (!list.length) return null;
  return createPortal(
    <div data-reactions className="pointer-events-none fixed inset-0 z-[98] overflow-hidden" aria-hidden="true">
      {list.map((r) => <span key={r.id} className="react" style={{ right: `${r.x}%` }}><b>{r.emoji}</b>{r.name && <small dir="auto">{r.name}</small>}</span>)}
    </div>,
    document.body,
  );
}
