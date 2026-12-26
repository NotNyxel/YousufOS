import { colorOf } from "./kit";

export function Face({ p, size = 4, className = "" }) {
  return (
    <span className={`relative inline-flex shrink-0 items-center justify-center rounded-full leading-none ${className}`} style={{ width: `${size}rem`, height: `${size}rem`, fontSize: `${size * 0.56}rem`, background: p.tint || colorOf(p), opacity: p.here === false ? 0.45 : 1 }}>
      {p.face}
    </span>
  );
}

/** Everyone's points down the side. The rows slide past each other as places change. */
export function Scores({ list: all, mark }) {
  const list = all.filter((p) => p.here !== false || p.points > 0); // not those who left with nothing
  const tall = Math.min(5.4, 60 / Math.max(1, list.length));
  const k = tall / 5.4;
  const place = new Map(list.map((p, i) => [p.id, i]));
  return (
    <div className="relative w-[25rem] shrink-0" style={{ height: `${tall * list.length}rem` }}>
      {[...list].sort((a, b) => (a.id < b.id ? -1 : 1)).map((p) => (
        <div key={p.id} className="absolute inset-x-0 top-0 flex items-center gap-[1rem] rounded-full bg-white/10 pe-[1.6rem]" style={{ height: `${tall * 0.88}rem`, paddingInlineStart: `${0.6 * k}rem`, transform: `translateY(${place.get(p.id) * tall}rem)`, transition: "transform 620ms cubic-bezier(0.3,1.25,0.4,1)" }}>
          <Face p={p} size={3.7 * k} />
          <span className="min-w-0 flex-1 truncate text-start font-semibold" style={{ fontSize: `${Math.max(1.1, 1.6 * k)}rem` }}><bdi>{p.name}</bdi></span>
          {mark?.[p.id] && <span key={mark[p.id]} className="party-pop" style={{ fontSize: `${Math.max(1, 1.5 * k)}rem` }}>{mark[p.id]}</span>}
          <span className="tabular font-bold" style={{ fontSize: `${Math.max(1.1, 1.7 * k)}rem` }}>{p.points}</span>
        </div>
      ))}
    </div>
  );
}
