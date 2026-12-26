// "Ask the TV" on the Search page: the answer to a question while it's typed,
// or one button that says what OK will do.
import { useEffect, useRef, useState } from "react";
import { MessageCircleQuestion, Sparkles } from "lucide-react";
import { focusEl } from "../lib/nav";
import { useI18n } from "../lib/settings-store";

const ROW = "focus-row flex w-full items-center gap-[1.2rem] rounded-[1.1rem] bg-white/[0.07] px-[1.4rem] py-[1rem] text-start";
const TRY = ["When is Maghrib?", "What's the weather tomorrow?", "Remind me in 20 minutes to check the oven", "Add milk and bread to the shopping list", "Turn off the TV in 30 minutes", "What's on the shopping list?"];

export default function AskCard({ ask, text, said, setSaid, onUse }) {
  const { t } = useI18n();
  const [seen, setSeen] = useState({ text: null, r: null });
  const busy = useRef(false);
  const box = useRef(null);
  useEffect(() => {
    if (text.length < 3) return;
    let alive = true;
    const id = setTimeout(() => ask.look(text).then((r) => alive && setSeen({ text, r }), () => {}), 350);
    return () => {
      alive = false;
      clearTimeout(id);
    };
  }, [ask, text]);
  const run = async (words) => {
    if (busy.current) return;
    busy.current = true;
    try {
      const r = await ask.run(words);
      if (r?.say) setSaid(r);
      requestAnimationFrame(() => focusEl(box.current?.querySelector("[data-nav]")));
    } finally {
      busy.current = false;
    }
  };
  const now = seen.text === text ? seen.r : null;
  if (!said && !now && text) return null;
  return (
    <section ref={box} data-ask className="mb-[2rem]">
      {said ? (
        <>
          <div className="flex items-start gap-[1.2rem] rounded-[1.3rem] bg-accent/20 px-[1.6rem] py-[1.3rem]">
            <Sparkles className="mt-[0.3rem] h-[1.9rem] w-[1.9rem] shrink-0 text-accent" />
            <div dir="auto" data-said className="whitespace-pre-line text-[1.6rem] font-semibold leading-snug">{said.say}</div>
          </div>
          <div className="mt-[0.7rem] flex flex-col gap-[0.5rem]">
            {(said.choices || []).map((c) => <button key={c.text} data-nav className={`${ROW} text-[1.25rem] font-semibold`} onClick={() => run(c.text)}><span dir="auto">{c.label}</span></button>)}
          </div>
        </>
      ) : now?.say ? (
        <div className="flex items-start gap-[1.2rem] rounded-[1.3rem] bg-accent/20 px-[1.6rem] py-[1.3rem]">
          <Sparkles className="mt-[0.3rem] h-[1.9rem] w-[1.9rem] shrink-0 text-accent" />
          <div dir="auto" data-said className="whitespace-pre-line text-[1.6rem] font-semibold leading-snug">{now.say}</div>
        </div>
      ) : now?.do ? (
        <button data-nav data-do className={ROW} onClick={() => !now.do.wait && run(text)}>
          <Sparkles className="h-[2rem] w-[2rem] shrink-0 text-accent" />
          <span className="min-w-0"><span className="block text-[1.4rem] font-bold">{now.do.title}</span><span dir="auto" className="dim-on-focus block text-[1.15rem] text-ink-dim">{now.do.text}</span></span>
        </button>
      ) : (
        <>
          <h2 className="mb-[0.9rem] text-[1.35rem] font-bold">{t("Ask the TV")}</h2>
          <div className="flex flex-col gap-[0.5rem]">
            {TRY.map((x) => <button key={x} data-nav className={`${ROW} text-[1.2rem]`} onClick={() => onUse(t(x))}><MessageCircleQuestion className="h-[1.5rem] w-[1.5rem] shrink-0 text-accent" /><span dir="auto">{t(x)}</span></button>)}
          </div>
        </>
      )}
    </section>
  );
}
