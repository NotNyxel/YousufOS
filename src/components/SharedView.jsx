import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { ChevronLeft, ChevronRight, LoaderCircle, TriangleAlert } from "lucide-react";
import { fileSrc, invoke } from "../lib/platform";
import { openDocument } from "../lib/documents";
import { useI18n } from "../lib/settings-store";
import "./shared-view.css";

const EVERY = 7000; // slideshow

/** Closing never stops the rest of the screen from working. */
const shut = (d) => {
  try {
    Promise.resolve(d?.close()).catch(() => {});
  } catch (e) {
    console.warn("close", e);
  }
};

/** Waits until a file has arrived from the phone; its place on the TV, or null when it stopped. */
async function arrived(id, alive, progress) {
  while (alive()) {
    const f = await invoke("share_info", { id });
    if (!f) return null;
    if (!f.left) return f;
    progress(Math.round(100 - (100 * f.left * 1048576) / Math.max(f.size, 1)));
    await new Promise((r) => setTimeout(r, 350));
  }
  return null;
}

// Photos or a document sent from a phone, on the whole screen. Arrows turn the
// pages, on the TV's remote or the phone; Back closes.
// share: {key, kind: "photos" or a document kind, items: [{id, name}], by};
// controlRef: a ref that gets {next, prev, go, play}; onState: ({at, count, playing}).
export default function SharedView({ share, controlRef, onState, onClose }) {
  const { t } = useI18n();
  const photos = share.kind === "photos";
  const [at, setAt] = useState(0);
  const [pages, setPages] = useState(0);
  const [playing, setPlaying] = useState(photos && share.items.length > 1);
  const [ready, setReady] = useState({}); // photo id -> picture
  const [wait, setWait] = useState(0); // percent
  const [problem, setProblem] = useState("");
  const [bar, setBar] = useState(true);
  const box = useRef(null);
  const doc = useRef(null);
  const count = photos ? share.items.length : pages;
  const current = share.items[photos ? at : 0];

  // Photos: each one as it arrives.
  useEffect(() => {
    if (!photos) return;
    let on = true;
    for (const { id } of share.items)
      arrived(id, () => on, () => {}).then((f) => on && f && setReady((r) => ({ ...r, [id]: fileSrc(f.path) })), () => {});
    return () => {
      on = false;
    };
  }, [photos, share.items]);

  // A document: opened once all of it is here.
  useEffect(() => {
    if (photos) return;
    let on = true;
    (async () => {
      try {
        const f = await arrived(share.items[0].id, () => on, (p) => on && setWait(p));
        if (!on) return;
        if (!f) throw new Error("stopped");
        setWait(100);
        const raw = await invoke("read_media", { path: f.path });
        const bytes = raw instanceof ArrayBuffer ? raw : new Uint8Array(raw).buffer;
        if (!on) return;
        const d = await openDocument(share.kind, bytes, box.current);
        if (!on) return shut(d);
        doc.current = d;
        await d.show(0);
        if (on) setPages(d.count());
      } catch (e) {
        console.warn("shared file", e);
        if (on) setProblem(String(e?.message) === "stopped" ? t("The phone stopped sending it.") : t("This file couldn't be opened. Saving it as a PDF on the phone usually helps."));
      }
    })();
    return () => {
      on = false;
      shut(doc.current);
      doc.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [photos, share.items, share.kind]);

  useEffect(() => {
    if (!photos && pages) Promise.resolve(doc.current?.show(at)).catch((e) => console.warn("page", e));
  }, [photos, pages, at]);

  const go = (i) => {
    if (!count) return;
    setAt(photos ? (i + count) % count : Math.max(0, Math.min(count - 1, i)));
    setBar(true);
  };
  const acts = useRef({});
  useLayoutEffect(() => {
    acts.current = { next: () => go(at + 1), prev: () => go(at - 1), go, play: (on) => setPlaying(on), close: onClose };
    controlRef.current = acts.current;
  });
  useEffect(() => () => {
    controlRef.current = null;
  }, [controlRef]);
  useEffect(() => onState({ at, count, playing }), [onState, at, count, playing]);

  const shown = photos ? ready[current?.id] : pages > 0;
  useEffect(() => {
    if (!playing || !photos || !shown) return;
    const id = setTimeout(() => acts.current.next(), EVERY);
    return () => clearTimeout(id);
  }, [playing, photos, shown, at]);
  useEffect(() => {
    if (!bar || !shown) return;
    const id = setTimeout(() => setBar(false), 3500);
    return () => clearTimeout(id);
  }, [bar, shown, at]);

  useEffect(() => {
    const key = (e) => {
      const act = { ArrowRight: "next", ArrowDown: "next", PageDown: "next", Enter: "next", " ": "next", ArrowLeft: "prev", ArrowUp: "prev", PageUp: "prev", Escape: "close", Backspace: "close", GoBack: "close" }[e.key];
      if (!act) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      if (act !== "close") setPlaying(false);
      acts.current[act]();
    };
    window.addEventListener("keydown", key, true);
    return () => window.removeEventListener("keydown", key, true);
  }, []);

  const pct = Math.max(0, Math.min(100, wait));
  return createPortal(
    <div data-nav-scope data-shared dir="ltr" className="fixed inset-0 z-[97] bg-black text-white fade-up">
      {photos ? shown && <img key={current.id} src={shown} alt="" className="absolute inset-0 h-full w-full object-contain fade-up" />
        : <div ref={box} data-doc={share.kind} className={`shared-doc ${pages ? "" : "opacity-0"}`} />}
      {problem ? (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-[1.6rem] px-[12rem] text-center">
          <TriangleAlert className="h-[5rem] w-[5rem] text-amber-300" strokeWidth={1.6} />
          <div className="text-[2.6rem] font-bold" dir="auto">{problem}</div>
          <div className="text-[1.6rem] text-white/60">{t("Press Back to close")}</div>
        </div>
      ) : !shown && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-[1.6rem]">
          <LoaderCircle className="h-[4.6rem] w-[4.6rem] animate-spin text-accent" />
          <div className="text-[2rem] font-semibold" dir="auto">{current?.name}</div>
          <div className="text-[1.5rem] text-white/60">{pct >= 100 ? t("Opening…") : `${t("Coming from the phone")}${pct ? ` ${pct}%` : ""}`}</div>
        </div>
      )}
      <div className={`absolute bottom-[2.4rem] left-1/2 flex -translate-x-1/2 items-center gap-[1.4rem] rounded-full bg-black/75 px-[2rem] py-[0.8rem] text-[1.5rem] font-semibold transition-opacity duration-500 ${bar && shown ? "" : "opacity-0"}`}>
        {count > 1 && <ChevronLeft className="h-[2rem] w-[2rem]" />}
        <span dir="auto">{share.by ? t("From {name}'s phone", { name: share.by }) : t("From your phone")}</span>
        {count > 1 && <span className="tabular-nums text-white/70">{at + 1} / {count}</span>}
        {count > 1 && <ChevronRight className="h-[2rem] w-[2rem]" />}
      </div>
    </div>,
    document.body,
  );
}
