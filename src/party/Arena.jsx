import { Face } from "./Face";
import { H, W } from "./engine";

export function Field({ children, style, className = "" }) {
  return <div dir="ltr" data-field className={`relative mx-auto shrink-0 ${className}`} style={{ width: `${W}rem`, height: `${H}rem`, ...style }}>{children}</div>;
}
export function Puck({ p, r, refs, out, color, extra, gone = "scale(0)" }) {
  return (
    <div ref={refs.body(p.id)} data-glide data-puck={p.id} className="pointer-events-none absolute left-0 top-0" style={{ willChange: "transform" }}>
      <div className="absolute" style={{ left: `${-r}rem`, top: `${-r}rem`, transform: out ? gone : "none", opacity: out ? 0 : 1, transition: "transform 500ms ease-in, opacity 500ms" }}>
        <Face p={{ ...p, here: true }} size={r * 2} className="ring-[0.22rem]" />
        <span className="absolute inset-0 rounded-full" style={{ boxShadow: `0 0 0 ${color ? 0.5 : 0.22}rem ${color || "#fff"}` }} />
        <bdi className="absolute left-1/2 top-full mt-[0.3rem] -translate-x-1/2 whitespace-nowrap text-[1.15rem] font-bold" style={{ textShadow: "0 0.1rem 0.4rem #000" }}>{p.name}</bdi>
        {extra}
      </div>
    </div>
  );
}
