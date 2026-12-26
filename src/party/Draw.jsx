// Draw and guess. The one who draws has pens, a rubber, a bucket and sixteen
// colours; the lines come to the TV in pieces and are drawn at an even pace, so
// it looks like a hand drawing. At the end everyone picks the best picture.
import { useCallback, useEffect, useRef, useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { fresh, live, own, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";
import { WORDS, judge } from "./words";
import "../../src-tauri/play/ink.js";

const Ink = globalThis.yosInk;
const [PICK, DRAW, SHOW, VOTE, BEST] = [15, 80, 6, 22, 7];
const three = () => fresh("drawn", WORDS, 3, (w) => w.en);

export default function Draw({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [order] = useState(() => {
    const ids = shuffle(party.players.filter((p) => p.here !== false).map((p) => p.id));
    return ids.length < 4 ? [...ids, ...ids] : ids.slice(0, 8); // a big party: eight of them draw
  });
  const [s, setS, get] = useLive(() => ({ turn: 0, step: "pick", options: three(), word: null, right: {}, chat: [], points: {}, pics: [], votes: {} }));
  const canvas = useRef(null);
  // list: what was drawn; gone: taken back; cx: where the hand is: points of the last line already on the TV.
  const ink = useRef({ list: [], gone: [], drawn: 0, c: null });
  const drawer = party.players.find((p) => p.id === order[s.turn]);

  const sheet = useCallback((el) => {
    canvas.current = el;
    if (el) ink.current.c = Ink.page(el);
  }, []);
  /** What's still on its way to the TV's page, at once. */
  const flush = () => {
    const x = ink.current;
    const last = x.list.at(-1);
    if (last?.p && x.drawn < last.p.length / 2) Ink.line(x.c, last, x.drawn);
    x.drawn = last?.p ? last.p.length / 2 : 0;
  };
  const again = () => {
    const x = ink.current;
    Ink.all(x.c, x.list);
    x.drawn = x.list.at(-1)?.p ? x.list.at(-1).p.length / 2 : 0;
  };
  useEffect(() => {
    if (s.step !== "draw") return;
    Object.assign(ink.current, { list: [], gone: [], drawn: 0 });
    Ink.all(ink.current.c, []);
    live.reset();
    // The hand: a few points each frame, more when it's behind.
    let raf = 0;
    const frame = () => {
      raf = requestAnimationFrame(frame);
      const x = ink.current;
      const last = x.list.at(-1);
      if (!last?.p) return;
      const n = last.p.length / 2;
      if (x.drawn >= n) return;
      const to = Math.min(n, x.drawn + Math.max(1, Math.ceil((n - x.drawn) / 7)));
      Ink.line(x.c, { ...last, p: last.p.slice(0, to * 2) }, x.drawn);
      x.drawn = to;
    };
    raf = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(raf);
  }, [s.turn, s.step]);

  const next = (from) => {
    const turn = from.turn + 1;
    if (turn >= order.length) return from.pics.length > 1 ? setS({ ...from, step: "vote", votes: {} }) : onOver(from.points);
    setS({ ...from, turn, step: "pick", options: three(), word: null, right: {}, chat: [] });
  };
  const choose = (n) => {
    const s = get();
    if (s.step !== "pick") return;
    const word = s.options[n] || s.options[0];
    sound("go");
    setS({ ...s, step: "draw", word });
  };
  /** The turn is over: the picture is kept for the end. */
  const keep = (from) => {
    flush();
    if (!ink.current.list.some((x) => x.p || x.fill)) return { ...from, step: "show" };
    const small = document.createElement("canvas");
    small.width = 440;
    small.height = 330;
    small.getContext("2d").drawImage(canvas.current, 0, 0, 440, 330);
    return { ...from, step: "show", pics: [...from.pics, { by: order[from.turn], word: from.word, src: small.toDataURL("image/jpeg", 0.72) }] };
  };
  const elect = () => {
    const now = get();
    if (now.step !== "vote") return;
    const n = now.pics.map((_, i) => Object.values(now.votes).filter((v) => v === i).length);
    const most = Math.max(...n);
    if (!most) return onOver(now.points);
    const points = { ...now.points };
    const best = n.flatMap((v, i) => (v === most ? [i] : []));
    for (const id of new Set(best.map((i) => now.pics[i].by))) points[id] = (points[id] || 0) + 150;
    sound("win");
    setS({ ...now, step: "best", best, points, n });
  };
  const long = { pick: PICK, draw: DRAW, show: SHOW, vote: VOTE, best: BEST }[s.step];
  const left = useClock(`${s.turn}${s.step}`, long, paused, () => {
    const s = get();
    if (s.step === "pick") choose(0);
    else if (s.step === "draw") setS(keep(s));
    else if (s.step === "vote") elect();
    else if (s.step === "best") onOver(s.points);
    else next(s);
  });
  // The one who draws has gone: the next one's turn.
  const gone = (s.step === "pick" || s.step === "draw") && (!drawer || drawer.here === false);
  useClock(`gone${s.turn}${gone}`, gone ? 6 : 0, paused, () => next(get()));

  const guessers = party.players.filter((p) => p.id !== drawer?.id);
  useInput(party, ({ id, type, data }) => {
    const s = get();
    if (type === "vote" && s.step === "vote") {
      const n = +data?.who;
      if (!s.pics[n] || s.pics[n].by === id || !party.players.some((p) => p.id === id)) return;
      return setS({ ...s, votes: { ...s.votes, [id]: n } });
    }
    if (id === order[s.turn]) {
      if (type === "pick") return data?.turn === s.turn ? choose(+data.n || 0) : undefined;
      const x = ink.current;
      if (s.step !== "draw" || !x.c) return;
      if (["ink", "fill", "undo", "redo", "clear"].includes(type) && JSON.stringify(data ?? null).length < 9000) live.log([type, data ?? null]);
      const color = Math.max(0, Math.min(Ink.COLORS.length - 1, +data?.c || 0));
      if (type === "ink" && Array.isArray(data?.p) && data.p.length <= 400 && data.p.every((n) => Number.isFinite(n))) {
        const p = data.p.map((n, i) => Math.max(0, Math.min(i % 2 ? Ink.H : Ink.W, n)));
        if (x.list.length > 900) return;
        if (data.new || !x.list.at(-1)?.p) {
          flush();
          x.list.push({ c: color, w: Math.max(0, Math.min(3, +data.w || 0)), p: [] });
          x.gone = [];
          x.drawn = 0;
        }
        if (x.list.at(-1).p.length < 8000) x.list.at(-1).p.push(...p);
      } else if (type === "fill" && Array.isArray(data?.at) && data.at.every((n) => Number.isFinite(n))) {
        flush();
        const f = { fill: data.at.slice(0, 2), c: color };
        x.list.push(f);
        x.gone = [];
        Ink.one(x.c, f);
      } else if (type === "undo") {
        const l = x.list.pop();
        if (l) x.gone.push(l);
        again();
      } else if (type === "redo") {
        const l = x.gone.pop();
        if (l) x.list.push(l);
        again();
      } else if (type === "clear") {
        x.list.push({ clear: true });
        x.gone = [];
        again();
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
    const now = { ...s, right, points, chat: [...s.chat, { p, got, id: Date.now() + Math.random() }].slice(-5) };
    setS(all ? keep(now) : now);
  });
  const voters = party.players.filter((p) => p.here !== false && s.pics.some((x) => x.by !== p.id));
  const voted = s.step === "vote" && voters.length > 0 && voters.every((p) => s.votes[p.id] != null);
  useClock(`voted${voted}`, voted ? 0.8 : 0, paused, elect);

  // Letters appear at half time and near the end.
  const word = s.word ? say(s.word, lang) : "";
  const open = left < DRAW * 0.25 ? 2 : left < DRAW * 0.5 ? 1 : 0;
  const hint = (w) => {
    const l = [...w];
    return l.map((c, i) => (c === " " || (open > 0 && i === 0) || (open > 1 && l.length > 3 && i === l.length - 1) ? c : "_")).join("");
  };
  const voting = s.step === "vote" || s.step === "best";
  const name = (id) => party.players.find((p) => p.id === id);
  usePush(party, { view: s.step === "draw" ? "guess" : "wait", key: voting ? s.step : `d${s.turn}${s.step}`, seconds: long, turn: s.turn, by: drawer?.name,
    ...(s.step === "pick" ? { en: `${own(drawer?.name)} is choosing a word…`, ar: `${own(drawer?.name)} يختار كلمة…` } : s.step === "show" ? { en: `It was: ${s.word?.en}`, ar: `الكلمة: ${s.word?.ar}` } : voting ? { en: "Which picture is the best?", ar: "ما أجمل رسمة؟" } : { blanks: s.word && { en: hint(s.word.en), ar: hint(s.word.ar) } }) },
    s.step === "vote" ? Object.fromEntries(voters.map((p) => [p.id, { view: "vote", i: "best", self: true, picked: s.votes[p.id] != null ? String(s.votes[p.id]) : null, q: { en: "Which picture is the best?", ar: "ما أجمل رسمة؟" }, players: s.pics.map((x, i) => ({ id: String(i), name: `${own(name(x.by)?.name)} · ${say(x.word, lang)}`, face: name(x.by)?.face, color: name(x.by)?.color, by: x.by })).filter((x) => x.by !== p.id) }]))
      : { ...Object.fromEntries(Object.entries(s.step === "draw" ? s.right : {}).map(([id, n]) => [id, { view: "good", points: n }])),
        ...(drawer && s.step === "pick" ? { [drawer.id]: { view: "pick", turn: s.turn, words: s.options.map(({ en, ar }) => ({ en, ar })) } } : {}),
        ...(drawer && s.step === "draw" ? { [drawer.id]: { view: "draw", word: { en: s.word.en, ar: s.word.ar }, got: Object.keys(s.right).length, of: guessers.length } } : {}) });

  if (voting)
    return (
      <div className="flex h-full flex-col justify-center">
        <div className="mb-[2rem] text-center text-[3.2rem] font-bold">{s.step === "vote" ? t("Which picture is the best? Vote on your phone") : t("The best picture")}</div>
        <div className="flex flex-wrap items-start justify-center gap-[2rem]">
          {s.pics.map((x, i) => {
            const won = s.best?.includes(i);
            return (
              <div key={i} data-pic={won || undefined} className="party-rise" style={{ animationDelay: `${i * 90}ms` }}>
                <div className="overflow-hidden rounded-[1.2rem] bg-white" style={{ width: s.pics.length > 6 ? "24rem" : s.pics.length > 4 ? "28rem" : "33rem", opacity: s.step === "best" && !won ? 0.35 : 1, transform: won ? "scale(1.06)" : "none", boxShadow: won ? "0 0 0 .5rem #ffc93c, 0 0 5rem #ffc93c88" : "none", transition: "transform 500ms cubic-bezier(0.3,1.7,0.5,1), opacity 400ms" }}>
                  <img src={x.src} alt="" className="block w-full" />
                </div>
                <div className="mt-[1rem] flex items-center justify-center gap-[0.8rem] text-[1.6rem] font-semibold">{name(x.by) && <Face p={name(x.by)} size={2.8} />}<bdi>{name(x.by)?.name}</bdi><span className="text-white/60">{say(x.word, lang)}</span>{s.n?.[i] > 0 && <span className="party-pop font-bold text-accent">{"❤️"} {s.n[i]}</span>}</div>
              </div>
            );
          })}
        </div>
      </div>
    );
  return (
    <div className="flex h-full items-stretch gap-[3rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="mb-[1.2rem] flex items-center gap-[1.2rem] text-[1.8rem] font-semibold">
          {drawer && <Face p={drawer} size={3.8} />}
          <span>{s.step === "pick" ? t("{name} is choosing a word…", { name: own(drawer?.name) }) : s.step === "draw" ? t("{name} is drawing", { name: own(drawer?.name) }) : t("It was")}</span>
          <span data-word className="mx-auto text-[3.2rem] font-bold" style={{ letterSpacing: s.step === "show" ? 0 : "0.35em" }}>{s.step === "show" ? word : hint(word)}</span>
          <span className="tabular w-[6rem] text-end text-[2.6rem] font-bold text-accent">{Math.ceil(left)}</span>
        </div>
        <div className="relative min-h-0 flex-1">
          <canvas ref={sheet} className="mx-auto h-full rounded-[1.4rem] bg-white" style={{ aspectRatio: "4 / 3" }} />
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
