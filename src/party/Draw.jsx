import { useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { own, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";
import { WORDS, judge } from "./words";

const [PICK, DRAW, SHOW] = [15, 75, 6];
const INKS = ["#1b1b1f", "#e5484d", "#2f7de1", "#2f9e6e", "#f0b429", "#8a5a34", "#9b5de5", "#ffffff"];
const [W, H] = [1200, 900];
const three = (used) => shuffle(WORDS.filter((w) => !used.includes(w.en))).slice(0, 3);

export default function Draw({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [order] = useState(() => {
    const ids = shuffle(party.players.filter((p) => p.here !== false).map((p) => p.id));
    return ids.length < 4 ? [...ids, ...ids] : ids.slice(0, 8); // a big party: eight of them draw
  });
  const [s, setS, get] = useLive(() => ({ turn: 0, step: "pick", options: three([]), used: [], word: null, right: {}, chat: [], points: {} }));
  const canvas = useRef(null);
  const ink = useRef([]);
  const drawer = party.players.find((p) => p.id === order[s.turn]);

  const paint = () => {
    const c = canvas.current?.getContext("2d");
    if (!c) return;
    c.fillStyle = "#fff";
    c.fillRect(0, 0, W, H);
    for (const x of ink.current) stroke(c, x, 0);
  };
  const stroke = (c, x, from) => {
    c.strokeStyle = INKS[x.c] || INKS[0];
    c.lineWidth = x.c === 7 ? 60 : 12;
    c.lineCap = c.lineJoin = "round";
    c.beginPath();
    const p = x.p.slice(Math.max(0, from - 2));
    c.moveTo(p[0], p[1]);
    if (p.length < 4) c.lineTo(p[0] + 0.1, p[1]);
    for (let i = 2; i < p.length; i += 2) c.lineTo(p[i], p[i + 1]);
    c.stroke();
  };
  useEffect(() => {
    if (s.step === "draw") ink.current = [];
    if (s.step !== "show") paint();
  }, [s.turn, s.step]);

  const next = (from) => {
    const turn = from.turn + 1;
    if (turn >= order.length) return onOver(from.points);
    setS({ ...from, turn, step: "pick", options: three(from.used), word: null, right: {}, chat: [] });
  };
  const choose = (n) => {
    const s = get();
    if (s.step !== "pick") return;
    const word = s.options[n] || s.options[0];
    sound("go");
    setS({ ...s, step: "draw", word, used: [...s.used, word.en] });
  };
  const long = { pick: PICK, draw: DRAW, show: SHOW }[s.step];
  const left = useClock(`${s.turn}${s.step}`, long, paused, () => {
    const s = get();
    if (s.step === "pick") choose(0);
    else if (s.step === "draw") setS({ ...s, step: "show" });
    else next(s);
  });
  // The one who draws has gone: the next one's turn.
  const gone = s.step !== "show" && (!drawer || drawer.here === false);
  useClock(`gone${s.turn}${gone}`, gone ? 6 : 0, paused, () => next(get()));

  const guessers = party.players.filter((p) => p.id !== drawer?.id);
  useInput(party, ({ id, type, data }) => {
    const s = get();
    if (id === order[s.turn]) {
      if (type === "pick" && data?.turn === s.turn) return choose(+data.n || 0);
      if (type === "pick") return;
      if (s.step !== "draw") return;
      const c = canvas.current?.getContext("2d");
      if (type === "ink" && Array.isArray(data?.p) && data.p.length <= 400 && data.p.every((n) => Number.isFinite(n))) {
        const p = data.p.map((n, i) => Math.max(0, Math.min(1, n)) * (i % 2 ? H : W));
        let x = ink.current.at(-1);
        if (data.new || !x) ink.current.push((x = { c: +data.c || 0, p: [] }));
        if (x.p.length > 6000 || ink.current.length > 900) return;
        const from = x.p.length;
        x.p.push(...p);
        if (c && x.p.length > 1) stroke(c, x, from);
      } else if (type === "undo") {
        ink.current.pop();
        paint();
      } else if (type === "clear") {
        ink.current = [];
        paint();
      }
      return;
    }
    if (type !== "guess" || s.step !== "draw" || s.right[id]) return;
    const p = party.players.find((x) => x.id === id);
    if (data?.turn !== s.turn) return; // about the picture before this one
    const text = String(data.text || "").trim().slice(0, 30);
    if (!p || !text) return;
    const how = judge(s.word, text);
    if (how !== "yes") {
      party.tell(id, { said: how === "close" ? "close" : "no", n: Date.now() });
      return setS({ ...s, chat: [...s.chat, { p, text, close: how === "close", id: Date.now() + Math.random() }].slice(-5) });
    }
    sound("yes");
    const got = 100 + Math.round((left / DRAW) * 10) * 10 + (Object.keys(s.right).length ? 0 : 30);
    const right = { ...s.right, [id]: got };
    const points = { ...s.points, [id]: (s.points[id] || 0) + got, [drawer.id]: (s.points[drawer.id] || 0) + Math.round(150 / guessers.length) };
    const all = guessers.filter((x) => x.here !== false).every((x) => right[x.id]);
    setS({ ...s, right, points, step: all ? "show" : "draw", chat: [...s.chat, { p, got, id: Date.now() + Math.random() }].slice(-5) });
  });

  // Letters appear at half time and near the end.
  const word = s.word ? say(s.word, lang) : "";
  const letters = [...word];
  const open = s.step === "show" ? letters.length : left < 18 ? 2 : left < 38 ? 1 : 0;
  const shown = letters.map((l, i) => (l === " " ? " " : s.step === "show" || (open > 0 && i === 0) || (open > 1 && letters.length > 3 && i === letters.length - 1) ? l : "_"));
  usePush(party, { view: s.step === "draw" ? "guess" : "wait", key: `d${s.turn}${s.step}`, seconds: long, turn: s.turn, by: drawer?.name,
    ...(s.step === "pick" ? { en: `${own(drawer?.name)} is choosing a word…`, ar: `${own(drawer?.name)} يختار كلمة…` } : s.step === "show" ? { en: `It was: ${s.word?.en}`, ar: `الكلمة: ${s.word?.ar}` } : { blanks: s.word && { en: [...s.word.en].map((l) => (l === " " ? " " : "_")).join(""), ar: [...s.word.ar].map((l) => (l === " " ? " " : "_")).join("") } }) },
    { ...Object.fromEntries(Object.entries(s.step === "draw" ? s.right : {}).map(([id, n]) => [id, { view: "good", points: n }])),
      ...(drawer && s.step === "pick" ? { [drawer.id]: { view: "pick", turn: s.turn, words: s.options.map(({ en, ar }) => ({ en, ar })) } } : {}),
      ...(drawer && s.step === "draw" ? { [drawer.id]: { view: "draw", word: { en: s.word.en, ar: s.word.ar }, inks: INKS, got: Object.keys(s.right).length, of: guessers.length } } : {}) });

  return (
    <div className="flex h-full items-stretch gap-[3rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="mb-[1.2rem] flex items-center gap-[1.2rem] text-[1.8rem] font-semibold">
          {drawer && <Face p={drawer} size={3.8} />}
          <span>{s.step === "pick" ? t("{name} is choosing a word…", { name: own(drawer?.name) }) : s.step === "draw" ? t("{name} is drawing", { name: own(drawer?.name) }) : t("It was")}</span>
          <span data-word className="mx-auto text-[3.2rem] font-bold" style={{ letterSpacing: s.step === "show" ? 0 : "0.35em" }}>{s.step === "show" ? word : shown.join("")}</span>
          <span className="tabular w-[6rem] text-end text-[2.6rem] font-bold text-accent">{Math.ceil(left)}</span>
        </div>
        <div className="relative min-h-0 flex-1">
          <canvas ref={canvas} width={W} height={H} className="mx-auto h-full rounded-[1.4rem] bg-white" style={{ aspectRatio: "4 / 3" }} />
        </div>
      </div>
      <div className="flex flex-col justify-between">
        <Scores list={ranked(party.players, s.points)} mark={Object.fromEntries([...Object.keys(s.right).map((id) => [id, "✅"]), [drawer?.id, "✏️"]])} />
        <div className="flex flex-col gap-[0.6rem]">
          {s.chat.map((m) => (
            <div key={m.id} className="fade-up flex items-center gap-[0.8rem] text-[1.5rem]">
              <Face p={m.p} size={2.6} />
              <span dir="auto" className={m.got ? "font-bold text-accent" : "text-white/85"}>{m.got ? t("Got it! +{n}", { n: m.got }) : m.text}{m.close ? ` · ${t("so close!")}` : ""}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
