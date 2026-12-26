// Out of the loop (برا السالفة): everyone knows the word but one. They ask each
// other about it out loud, then vote; the one who's out tries to guess the word.
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { SECRETS } from "./facts";
import { GRACE, fresh, own, present, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { shuffle } from "./questions";

const [ROUNDS, LOOK, TALK, ASK, VOTE, GUESS, SHOW] = [3, 14, 150, 15, 30, 20, 9];

const ALL = SECRETS.flatMap((set) => set.words.map((word) => ({ set, word })));
export default function Spy({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const deal = (i, points, out) => {
    const seats = shuffle(present(party).map((p) => p.id));
    const [{ set, word }] = fresh("secrets", ALL, 1, (x) => x.word.en);
    // Not the same one twice in a row.
    const spy = seats.find((id) => id !== out) || seats[0];
    return { i, step: "look", seats: shuffle(seats), kind: set.kind, word, options: shuffle([word, ...shuffle(set.words.filter((w) => w !== word)).slice(0, 5)]), spy, ready: {}, votes: {}, guess: null, points };
  };
  const [s, setS, get] = useLive(() => deal(0, {}, null));
  const name = (id) => party.players.find((p) => p.id === id);
  const spyGone = !name(s.spy) || name(s.spy).here === false;

  const go = (step) => {
    const now = get();
    if (step === "vote") sound("go");
    setS({ ...now, step });
  };
  const count = (now) => {
    const n = {};
    for (const id of Object.values(now.votes)) n[id] = (n[id] || 0) + 1;
    return n;
  };
  const finish = () => {
    const now = get();
    if (now.step !== "guess") return;
    const points = { ...now.points };
    const add = (id, n) => (points[id] = (points[id] || 0) + n);
    const votes = count(now);
    const most = Math.max(0, ...Object.values(votes));
    const caught = votes[now.spy] === most && most > 0 && Object.values(votes).filter((n) => n === most).length === 1;
    for (const [id, who] of Object.entries(now.votes)) if (who === now.spy && id !== now.spy) add(id, 100);
    if (!caught) add(now.spy, 200);
    const knew = now.guess != null && now.options[now.guess] === now.word;
    if (knew) add(now.spy, 100);
    sound(caught ? "yes" : "win");
    setS({ ...now, step: "show", points, caught, knew });
  };
  const long = { look: LOOK, talk: TALK, vote: VOTE, guess: GUESS, show: SHOW }[s.step];
  const clock = useClock(`${s.i}${s.step}`, long + (s.step === "vote" || s.step === "guess" ? GRACE : 0), paused, () => {
    const now = get();
    if (now.step === "look") return go("talk");
    if (now.step === "talk") return go("vote");
    if (now.step === "vote") return go("guess");
    if (now.step === "guess") return finish();
    if (now.i + 1 >= ROUNDS || present(party).length < 3) return onOver(now.points);
    setS(deal(now.i + 1, now.points, now.spy));
  });
  // The one who's out has left: a new word.
  useClock(`gone${s.i}${spyGone}`, spyGone && s.step !== "show" ? 12 : 0, paused, () => (present(party).length < 3 ? onOver(get().points) : setS(deal(get().i, get().points, null))));
  useInput(party, ({ id, type, data }) => {
    const now = get();
    if (!now.seats.includes(id)) return;
    if (type === "ready" && now.step === "talk" && data === now.i) setS({ ...now, ready: { ...now.ready, [id]: true } });
    if (type === "vote" && now.step === "vote" && data?.i === now.i && data.who !== id && now.seats.includes(data.who)) setS({ ...now, votes: { ...now.votes, [id]: data.who } });
    if (type === "answer" && now.step === "guess" && data?.i === now.i && id === now.spy && now.guess == null && now.options[data.n]) setS({ ...now, guess: +data.n });
  });
  const seated = s.seats.filter((id) => name(id) && name(id).here !== false);
  const want = Math.floor(seated.length / 2) + 1;
  const ready = seated.filter((id) => s.ready[id]).length;
  const done = s.step === "talk" ? ready >= want : s.step === "vote" ? seated.every((id) => s.votes[id]) : s.step === "guess" ? s.guess != null : false;
  useClock(`all${s.i}${s.step}${done}`, done ? 1 : 0, paused, () => {
    const now = get();
    if (now.step === "talk") go("vote");
    else if (now.step === "vote") go("guess");
    else finish();
  });
  // Who asks whom: round the circle, then two seats on.
  const spoken = TALK - clock;
  const turn = s.step === "talk" ? Math.floor(spoken / ASK) : 0;
  const n = seated.length || 1;
  const asks = seated[turn % n];
  const asked = seated[(turn + 1 + (Math.floor(turn / n) % Math.max(1, n - 1))) % n];
  const line = s.step === "talk" && asks && asked ? { en: `${own(name(asks)?.name)} asks ${own(name(asked)?.name)} about the word`, ar: `${own(name(asks)?.name)} يسأل ${own(name(asked)?.name)} عن الكلمة` } : null;

  const list = ranked(party.players, s.points);
  const people = seated.map((id) => name(id)).map(({ id, name: label, face, color }) => ({ id, name: label, face, color }));
  usePush(party, { view: "wait", key: `s${s.i}${s.step === "look" || s.step === "talk" ? "word" : s.step}`, i: s.i, seconds: s.step === "look" || s.step === "talk" ? LOOK + TALK : long, en: "They're finding out who's out of the loop. You're in the next round.", ar: "يبحثون عمّن برا السالفة. ستشارك في الجولة القادمة." },
    Object.fromEntries(s.seats.map((id) => {
      const spy = id === s.spy;
      if (s.step === "look" || s.step === "talk") return [id, { view: "secret", spy, ...(spy ? {} : { word: s.word }), ask: line, talk: s.step === "talk", done: !!s.ready[id], ready, of: want }];
      if (s.step === "vote") return [id, { view: "vote", players: people, picked: s.votes[id] || null, q: { en: "Who is out of the loop?", ar: "من برا السالفة؟" } }];
      if (s.step === "guess") return [id, spy ? { view: "choice", q: { en: "What was the word?", ar: "ما هي الكلمة؟" }, options: s.options, colors: ["#b3363f", "#2f74d0", "#a9740f", "#23875d", "#7b4bc0", "#0f8585"], picked: s.guess } : { view: "wait", en: `It was ${own(name(s.spy)?.name)}! Can they guess the word?`, ar: `كان ${own(name(s.spy)?.name)}! هل سيعرف الكلمة؟` }];
      const good = spy ? !s.caught || s.knew : s.votes[id] === s.spy;
      return [id, { view: "note", good, emoji: spy ? "🕵️" : good ? "✅" : "❌", en: `The word was: ${s.word.en}`, ar: `الكلمة: ${s.word.ar}`, points: s.points[id] || 0, place: list.findIndex((x) => x.id === id) + 1 }];
    })));

  const votes = count(s);
  const open = s.step === "guess" || s.step === "show";
  return (
    <div className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col items-center justify-center text-center">
        <div className="text-[1.6rem] font-semibold text-white/75">{t("{n} of {all}", { n: s.i + 1, all: ROUNDS })} · {t("The word is about:")} <b className="text-accent">{say(s.kind, lang)}</b></div>
        <div key={`${s.step}${turn}`} className="party-rise mt-[1.6rem] text-[4.4rem] font-extrabold leading-[1.25]">
          {s.step === "look" ? t("Look at your phone, and don't show it to anyone") : s.step === "talk" ? (line ? say(line, lang) : "") : s.step === "vote" ? t("Who is out of the loop?") : t("{name} was out of the loop!", { name: own(name(s.spy)?.name) })}
        </div>
        {s.step === "guess" && <div className="mt-[1rem] text-[2rem] text-white/75">{t("Can they guess the word?")}</div>}
        {s.step === "show" && <div data-word className="mt-[1.4rem] text-[2.6rem] font-bold">{t("The word")}: <span className="text-accent">{say(s.word, lang)}</span>{s.guess != null && <span className="ms-[1.6rem] text-[2rem] text-white/75">{s.knew ? t("They guessed it!") : t("They guessed: {word}", { word: say(s.options[s.guess], lang) })}</span>}</div>}
        <div className="mt-[3.4rem] flex max-w-[78rem] flex-wrap justify-center gap-[1.8rem]">
          {seated.map((id) => {
            const p = name(id);
            const big = s.step === "talk" ? id === asks || id === asked : open && id === s.spy;
            return (
              <div key={id} data-seat={id} className="flex w-[9.6rem] flex-col items-center gap-[0.6rem] text-[1.4rem] font-semibold" style={{ opacity: big || s.step === "look" || s.step === "vote" ? 1 : 0.5 }}>
                <span className="relative"><Face p={p} size={big ? 8 : 6.4} className={big ? "ring-[0.35rem] ring-white" : ""} />{s.step === "vote" && s.votes[id] && <span className="absolute -bottom-[0.4rem] -end-[0.4rem] text-[2rem]">👍</span>}{open && votes[id] > 0 && <span className="tabular absolute -end-[0.6rem] -top-[0.6rem] flex h-[2.8rem] min-w-[2.8rem] items-center justify-center rounded-full bg-white px-[0.6rem] text-[1.5rem] font-extrabold text-black">{votes[id]}</span>}</span>
                <bdi className="max-w-full truncate">{p.name}</bdi>
              </div>
            );
          })}
        </div>
        <div className="mt-[3rem] text-[1.7rem] text-white/75"><span className="tabular me-[1.6rem] text-[2.4rem] font-bold text-accent">{s.step === "show" ? "" : Math.ceil(Math.max(0, clock - (s.step === "vote" || s.step === "guess" ? GRACE : 0)))}</span>{s.step === "talk" ? t("Ready to vote: {n} of {all}", { n: ready, all: want }) : ""}</div>
      </div>
      {s.i > 0 || s.step === "show" ? <Scores list={list} /> : null}
    </div>
  );
}
