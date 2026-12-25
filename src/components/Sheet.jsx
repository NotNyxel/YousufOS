import { useEffect, useLayoutEffect, useRef } from "react";
import { createPortal } from "react-dom";
import { focusDefault } from "../lib/nav";

// A window over the page that keeps the remote inside it until Back.
export default function Sheet({ title, hint, width = "56rem", onClose, children }) {
  const closeRef = useRef(onClose);
  const box = useRef(null);
  useLayoutEffect(() => {
    closeRef.current = onClose;
  });
  useEffect(() => {
    const id = requestAnimationFrame(() => focusDefault(box.current));
    const before = document.activeElement;
    const onKey = (e) => {
      // Another window (the keyboard) on top of this one has its own Back.
      const open = document.querySelectorAll("[data-nav-scope]");
      if (open[open.length - 1] !== box.current) return;
      if (["Escape", "Backspace", "BrowserBack", "GoBack"].includes(e.key)) {
        e.preventDefault();
        e.stopImmediatePropagation();
        closeRef.current();
      }
    };
    window.addEventListener("keydown", onKey, true);
    return () => {
      cancelAnimationFrame(id);
      window.removeEventListener("keydown", onKey, true);
      // Back to where the person was.
      requestAnimationFrame(() => {
        if (before?.isConnected && (!document.activeElement || document.activeElement === document.body)) before.focus();
      });
    };
  }, []);
  return createPortal(
    <div ref={box} data-nav-scope className="fixed inset-0 z-[88] flex items-center justify-center bg-black/65 fade-up" onClick={onClose}>
      <div onClick={(e) => e.stopPropagation()} className="glass-strong flex max-h-[88vh] flex-col rounded-[1.8rem] p-[1.6rem] shadow-2xl" style={{ width }}>
        {title && <div className="px-[0.6rem] text-[1.7rem] font-bold">{title}</div>}
        {hint && <div className="px-[0.6rem] pt-[0.2rem] text-[1.05rem] text-ink-dim">{hint}</div>}
        <div className={`min-h-0 flex-1 overflow-y-auto px-[0.2rem] py-[0.2rem] ${title ? "mt-[1rem]" : ""}`}>{children}</div>
      </div>
    </div>,
    document.body,
  );
}
