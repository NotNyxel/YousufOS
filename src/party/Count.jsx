// How many? Animals run across the TV for a few seconds; the closest guess wins.
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { GRACE, present, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";

const [ROUNDS, LOOK, GUESS, SHOW] = [6, 6, 16, 6];
const KINDS = [["🐪", "camels", "جملاً"], ["🐠", "fish", "سمكة"], ["🐝", "bees", "نحلة"], ["🦜", "parrots", "ببغاء"], ["🐢", "turtles", "سلحفاة"], ["🦋", "butterflies", "فراشة"], ["🐐", "goats", "ماعزاً"], ["🐧", "penguins", "بطريقاً"], ["🐈", "cats", "قطة"], ["🐎", "horses", "حصاناً"]];
const PRIZE = [100, 70, 50, 35, 25];
function make(i) {
  const [a, b, c] = shuffle(KINDS);
  const n = [7, 12, 16, 22, 30, 38][i] + Math.floor(Math.random() * 7) - 2;
  // Later there are others in between, who don't count.
  const others = i < 2 ? 0 : i < 4 ? 8 : 14;
  const one = (e) => ({ e, x: 4 + Math.random() * 88, y: 4 + Math.random() * 84, dx: (Math.random() - 0.5) * 26, dy: (Math.random() - 0.5) * 18, s: 3.2 + Math.random() * 1.4 });
  return { what: a, n, all: shuffle([...Array.from({ length: n }, () => one(a[0])), ...Array.from({ length: others }, (_, k) => one(k % 2 ? b[0] : c[0]))]) };
}
export default function Count({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [s, setS, get] = useLive(() => ({ i: 0, step: "look", ...make(0), said: {}, points: {}, gain: {} }));
  const what = { en: s.what[1], ar: s.what[2] };
  const score = () => {
    const now = get();
    if (now.step !== "guess") return;
    const near = Object.entries(now.said).map(([id, v]) => [id, Math.abs(v - now.n)]).sort((a, b) => a[1] - b[1]);
    const gain = {};
    // As close as each other: the same prize.
    for (const [id, d] of near) gain[id] = (PRIZE[near.filter(([, x]) => x < d).length] || 10) + (d ? 0 : 50);
    const points = { ...now.points };
    for (const [id, g] of Object.entries(gain)) points[id] = (points[id] || 0) + g;
    sound(near[0]?.[1] === 0 ? "win" : "yes");
    setS({ ...now, step: "show", gain, points });
  };
  const clock = useClock(`${s.i}${s.step}`, { look: LOOK, guess: GUESS + GRACE, show: SHOW }[s.step], paused, () => {
    const now = get();
    if (now.step === "look") {
      sound("go");
      return setS({ ...now, step: "guess" });
    }
    if (now.step === "guess") return score();
    if (now.i + 1 >= ROUNDS) return onOver(now.points);
    setS({ ...now, i: now.i + 1, step: "look", ...make(now.i + 1), said: {}, gain: {} });
  });
  useInput(party, ({ id, type, data }) => {
    const now = get();
    const v = Math.round(+data?.v);
    if (type !== "number" || now.step !== "guess" || data?.i !== now.i || now.said[id] != null || !(v >= 0 && v < 1000)) return;
    setS({ ...now, said: { ...now.said, [id]: v } });
  });
  const here = present(party);
  const all = s.step === "guess" && here.length > 0 && here.every((p) => s.said[p.id] != null);
  useClock(`all${s.i}${all}`, all ? 0.6 : 0, paused, score);
  const list = ranked(party.players, s.points);
  usePush(party, { view: { look: "herd", guess: "number", show: "note" }[s.step], key: `n${s.i}${s.step}`, i: s.i, seconds: { look: LOOK, guess: GUESS }[s.step] || 0, all: s.step === "look" ? s.all.map((a) => [a.e, a.x, a.y, a.dx, a.dy, a.s].map((v) => (typeof v === "number" ? Math.round(v * 10) / 10 : v))) : undefined, q: { en: `How many ${what.en}?`, ar: `كم ${what.ar}؟` }, en: `Look at the TV! Count the ${s.what[0]}`, ar: `انظر إلى التلفاز! عُدّ ${s.what[0]}` },
    Object.fromEntries(party.players.map((p) => {
      const v = s.said[p.id];
      if (s.step !== "show") return [p.id, { said: v ?? null }];
      return [p.id, { good: v === s.n, emoji: v === s.n ? "🎯" : v == null ? "😴" : "🔢", en: v === s.n ? "Exactly right!" : `There were ${s.n}`, ar: v === s.n ? "بالضبط!" : `كان العدد ${s.n}`, sub: v == null ? null : { en: `You said ${v}`, ar: `قلت ${v}` }, points: s.points[p.id] || 0, place: list.findIndex((x) => x.id === p.id) + 1 }];
    })));
  const order = here.filter((p) => s.said[p.id] != null).sort((a, b) => Math.abs(s.said[a.id] - s.n) - Math.abs(s.said[b.id] - s.n));
  return (
    <div className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex items-center text-[2.4rem] font-bold">{t("How many {what}?", { what: `${s.what[0]} ${say(what, lang)}` })}<span className="ms-auto tabular text-[1.6rem] font-semibold text-white/75">{t("{n} of {all}", { n: s.i + 1, all: ROUNDS })}</span></div>
        <div key={`${s.i}${s.step}`} dir="ltr" className="relative mt-[1.4rem] flex flex-1 items-center justify-center overflow-hidden rounded-[2.4rem]" style={{ background: "linear-gradient(#6fc3e8, #bfe3c2 62%, #e9cf97)" }}>
          {s.step === "look" && s.all.map((a, n) => <span key={n} data-one={a.e} className="count-run absolute leading-none" style={{ left: `${a.x}%`, top: `${a.y}%`, fontSize: `${a.s}rem`, "--dx": `${a.dx}rem`, "--dy": `${a.dy}rem`, animationDelay: `${(n % 9) * -0.3}s` }}>{a.e}</span>)}
          {s.step === "guess" && <span className="party-pop text-[16rem] font-black text-[#17324a]">{Math.ceil(Math.max(0, clock - GRACE))}</span>}
          {s.step === "show" && (
            <div className="flex flex-col items-center text-[#17324a]" dir={lang === "ar" ? "rtl" : "ltr"}>
              <span data-n={s.n} className="party-pop text-[14rem] font-black leading-none">{s.n}</span>
              <div className="mt-[2rem] flex max-w-[66rem] flex-wrap justify-center gap-[1.2rem]">{order.slice(0, 12).map((p, n) => <span key={p.id} className="party-rise flex items-center gap-[0.8rem] rounded-full bg-white/60 py-[0.5rem] pe-[1.6rem] ps-[0.5rem] text-[1.9rem] font-extrabold" style={{ animationDelay: `${300 + n * 90}ms` }}><Face p={p} size={3.4} />{s.said[p.id]}</span>)}</div>
            </div>
          )}
        </div>
      </div>
      <Scores list={list} mark={Object.fromEntries(party.players.map((p) => [p.id, s.step === "show" ? (s.gain[p.id] ? `+${s.gain[p.id]}` : "") : s.said[p.id] != null ? "👍" : ""]))} />
    </div>
  );
}
