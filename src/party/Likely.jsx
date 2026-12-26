// Who's most likely…? Everyone points at someone; you score by thinking what the others think.
import { useState } from "react";
import { useI18n } from "../lib/settings-store";
import { Face, Scores } from "./Face";
import { GRACE, fresh, own, present, ranked, say, sound, useClock, useInput, useLive, usePush } from "./kit";
import { LIKELY } from "./likely-list";

const [ROUNDS, VOTE, SHOW] = [8, 22, 7];
export default function Likely({ party, paused, onOver }) {
  const { t, lang } = useI18n();
  const [asks] = useState(() => fresh("likely", LIKELY, ROUNDS, (x) => x.en));
  const [s, setS, get] = useLive({ i: 0, step: "vote", votes: {}, points: {}, top: [] });
  const q = asks[s.i];
  const text = { en: `Who is most likely to ${q.en}?`, ar: `من الأكثر احتمالاً أن ${q.ar}؟` };
  const count = Object.values(s.votes).reduce((n, id) => ({ ...n, [id]: (n[id] || 0) + 1 }), {});
  const score = () => {
    const now = get();
    if (now.step !== "vote") return;
    const n = Object.values(now.votes).reduce((c, id) => ({ ...c, [id]: (c[id] || 0) + 1 }), {});
    const most = Math.max(0, ...Object.values(n));
    const top = Object.keys(n).filter((id) => n[id] === most);
    const points = { ...now.points };
    if (most > 1) for (const [id, who] of Object.entries(now.votes)) if (top.includes(who)) points[id] = (points[id] || 0) + 100;
    sound("win");
    setS({ ...now, step: "show", top, points });
  };
  const clock = useClock(`${s.i}${s.step}`, s.step === "vote" ? VOTE + GRACE : SHOW, paused, () => {
    const now = get();
    if (now.step === "vote") return score();
    if (now.i + 1 >= ROUNDS) return onOver(now.points);
    setS({ ...now, i: now.i + 1, step: "vote", votes: {}, top: [] });
  });
  const here = present(party);
  useInput(party, ({ id, type, data }) => {
    const now = get();
    if (type !== "vote" || now.step !== "vote" || data?.i !== now.i || !party.players.some((p) => p.id === data.who) || !party.players.some((p) => p.id === id)) return;
    setS({ ...now, votes: { ...now.votes, [id]: data.who } });
  });
  const all = s.step === "vote" && here.length > 1 && here.every((p) => s.votes[p.id]);
  useClock(`all${s.i}${all}`, all ? 1.2 : 0, paused, score);
  const list = ranked(party.players, s.points);
  const people = here.map(({ id, name, face, color }) => ({ id, name, face, color }));
  usePush(party, { view: s.step === "vote" ? "vote" : "note", key: `m${s.i}`, i: s.i, q: text, seconds: VOTE, players: people, self: true, en: "", ar: "", ...(s.step === "show" ? { sub: Object.fromEntries(["en", "ar"].map((l) => [l, here.filter((p) => count[p.id]).sort((a, b) => count[b.id] - count[a.id]).slice(0, 4).map((p) => `${own(p.name)} ${count[p.id]}`).join(l === "ar" ? "، " : ", ")])) } : {}) },
    Object.fromEntries(party.players.map((p) => {
      if (s.step === "vote") return [p.id, { picked: s.votes[p.id] || null }];
      const me = s.top.includes(p.id);
      const good = s.top.includes(s.votes[p.id]) && count[s.votes[p.id]] > 1;
      return [p.id, { good: good || me, emoji: me ? "👑" : good ? "✅" : "🤷", en: me ? "They all mean you!" : good ? "You all agree!" : "The others think otherwise", ar: me ? "الجميع يقصدك!" : good ? "كلكم متفقون!" : "للآخرين رأي آخر", points: s.points[p.id] || 0, place: list.findIndex((x) => x.id === p.id) + 1 }];
    })));
  const shown = s.step === "show" ? here.filter((p) => count[p.id]).sort((a, b) => count[b.id] - count[a.id]).slice(0, 6) : [];
  return (
    <div className="flex h-full items-stretch gap-[4rem]">
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex text-[1.6rem] font-semibold text-white/75">{t("{n} of {all}", { n: s.i + 1, all: ROUNDS })}<span className="ms-auto tabular text-[2.4rem] font-bold text-accent">{s.step === "vote" ? Math.ceil(Math.max(0, clock - GRACE)) : ""}</span></div>
        <div key={s.i} className={`party-rise flex items-center text-[4.4rem] font-bold leading-[1.2] ${s.step === "vote" ? "flex-1" : "min-h-[15rem]"}`}>{say(text, lang)}</div>
        {s.step === "show" && (
          <div className="flex flex-1 flex-col gap-[1.1rem]">
            {!shown.length && <div className="text-[2.2rem] text-white/75">{t("Nobody voted")}</div>}
            {shown.map((p, n) => (
              <div key={p.id} className="party-rise relative flex h-[5.4rem] items-center gap-[1.4rem] overflow-hidden rounded-full bg-white/10 pe-[2rem] ps-[0.7rem] text-[2.1rem] font-bold" style={{ animationDelay: `${n * 160}ms` }}>
                <span className="absolute inset-y-0 start-0 rounded-full" style={{ width: `${(count[p.id] / Object.keys(s.votes).length) * 100}%`, background: s.top.includes(p.id) ? "#d9862c" : "rgb(255 255 255 / .16)" }} />
                <Face p={p} size={4} className="relative" /><bdi className="relative min-w-0 flex-1 truncate text-start">{p.name}</bdi><span className="relative tabular">{s.top.includes(p.id) ? "👑 " : ""}{count[p.id]}</span>
              </div>
            ))}
          </div>
        )}
      </div>
      <Scores list={list} mark={Object.fromEntries(party.players.map((p) => [p.id, s.step === "vote" && s.votes[p.id] ? "👍" : ""]))} />
    </div>
  );
}
