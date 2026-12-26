import { colorOf } from "./kit";

export function Face({ p, size = 4, className = "" }) {
  return (
    <span className={`relative inline-flex shrink-0 items-center justify-center rounded-full leading-none ${className}`} style={{ width: `${size}rem`, height: `${size}rem`, fontSize: `${size * 0.56}rem`, background: colorOf(p), opacity: p.here === false ? 0.45 : 1 }}>
      {p.face}
    </span>
  );
}

/** Everyone's points down the side. */
export function Scores({ list, mark }) {
  return (
    <div className="flex w-[25rem] shrink-0 flex-col gap-[0.7rem]">
      {list.map((p) => (
        <div key={p.id} className="flex items-center gap-[1rem] rounded-full bg-white/10 py-[0.5rem] pe-[1.6rem] ps-[0.6rem]">
          <Face p={p} size={3.6} />
          <span className="min-w-0 flex-1 truncate text-start text-[1.6rem] font-semibold"><bdi>{p.name}</bdi></span>
          {mark?.[p.id] && <span className="text-[1.5rem]">{mark[p.id]}</span>}
          <span className="tabular text-[1.7rem] font-bold">{p.points}</span>
        </div>
      ))}
    </div>
  );
}
