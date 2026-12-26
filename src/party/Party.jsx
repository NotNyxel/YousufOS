// Games on the TV with phones as the controllers (src-tauri/src/game.rs is
// the door they come in through; src-tauri/play is their page).
import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import QRCode from "qrcode";
import { Award, CalendarHeart, Crown, Eye, Pause, Play, RotateCcw, Smartphone } from "lucide-react";
import { did } from "../fun/stats";
import Confetti from "../fun/Confetti";
import { focusDefault } from "../lib/nav";
import { invoke, listen } from "../lib/platform";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { own, ranked, say, skipAhead, sound, useInput, usePush } from "./kit";
import Bluff from "./Bluff";
import Bomb from "./Bomb";
import Bumpers from "./Bumpers";
import Chairs from "./Chairs";
import Count from "./Count";
import Draw from "./Draw";
import Football from "./Football";
import Intro from "./Intro";
import Likely from "./Likely";
import Ludo from "./Ludo";
import Paint from "./Paint";
import Race from "./Race";
import Recall from "./Recall";
import Spy from "./Spy";
import Tap from "./Tap";
import Tug from "./Tug";
import Trivia from "./Trivia";
import { PLAY } from "./games";
import { useMirror } from "./mirror";
import "./party.css";

const SCREENS = { trivia: Trivia, draw: Draw, race: Race, ludo: Ludo, spy: Spy, bluff: Bluff, tug: Tug, tap: Tap, football: Football, bumpers: Bumpers, bomb: Bomb, chairs: Chairs, paint: Paint, recall: Recall, count: Count, likely: Likely };

function useParty(paused, held) {
  const [door, setDoor] = useState(null); // {code, addresses, port} or {error}
  const [everyone, setPlayers] = useState([]);
  const players = useMemo(() => everyone.filter((p) => !p.watch), [everyone]);
  const watchers = useMemo(() => everyone.filter((p) => p.watch && p.here !== false), [everyone]);
  const [chosen, setChosen] = useState(null); // the one the leader handed it to
  const [hands, setHands] = useState({}); // those looking on who'd like to play
  const [flying, setFlying] = useState([]); // little pictures sent by the ones looking on
  const ears = useRef(new Set());
  const last = useRef([{ view: "lobby" }, {}]);
  const told = useRef({});
  const halt = useRef(null); // "adhan" or "pause": everything waits
  const manage = useRef(null); // what the leader's phone asks for
  const host = useRef(null); // {id, people, busy}

  // When the countdown on the screen ends, by the TV's clock: the phones have
  // the same clock, so theirs ends together with it.
  const ends = useRef({ key: "", at: 0, rest: null });

  // One at a time, always the newest: two on their way at once could swap places.
  const post = useRef({ busy: false, more: null });
  const deliver = useCallback((x) => {
    const p = post.current;
    p.more = x;
    if (p.busy) return;
    p.busy = true;
    (async () => {
      while (p.more) {
        const y = p.more;
        p.more = null;
        await invoke("game_push", y).catch(() => {});
      }
      p.busy = false;
    })();
  }, []);
  const send = useCallback(() => {
    const [shared, each] = last.current;
    // The leader's phone can say who plays, and what happens next.
    const h = host.current;
    if (halt.current) return deliver({ shared: halt.current === "adhan" ? { view: "wait", key: "adhan", en: "It's time for prayer. The game waits.", ar: "حان وقت الصلاة. اللعبة تنتظركم." } : { view: "wait", key: "pause", en: "Paused", ar: "توقفت اللعبة مؤقتاً" }, each: h ? { [h.id]: { people: h.people } } : {} });
    const out = { ...each };
    if (h) out[h.id] = { ...out[h.id], people: h.people };
    for (const [id, msg] of Object.entries(told.current)) out[id] = { ...out[id], msg };
    deliver({ shared: { ...shared, ...(ends.current.at ? { ends: Math.round(ends.current.at) } : {}) }, each: out });
  }, [deliver]);
  const push = useCallback((shared, each = {}) => {
    if (last.current[0].key !== shared.key) told.current = {};
    const key = `${shared.view}|${shared.key}`;
    if (ends.current.key !== key) ends.current = { key, at: shared.seconds ? Date.now() + shared.seconds * 1000 : 0, rest: null };
    last.current = [shared, each];
    send();
  }, [send]);
  const tell = useCallback((id, msg) => {
    told.current = { ...told.current, [id]: msg };
    send();
  }, [send]);
  useEffect(() => {
    halt.current = paused ? "adhan" : held ? "pause" : null;
    // It goes on with what was left.
    const e = ends.current;
    const still = paused || held;
    if (still && e.at && e.rest == null) ends.current = { ...e, rest: e.at - Date.now() };
    else if (!still && e.rest != null) ends.current = { ...e, at: Date.now() + e.rest, rest: null };
    send();
  }, [paused, held, send]);
  const on = useCallback((fn) => {
    ears.current.add(fn);
    return () => ears.current.delete(fn);
  }, []);

  useEffect(() => {
    let alive = true;
    const look = () => invoke("game_players").then((l) => alive && setPlayers((was) => (JSON.stringify(was) === JSON.stringify(l) ? was : l || [])), () => {});
    // Not while the menu only passes by.
    const open = setTimeout(() => invoke("game_open").then((d) => alive && setDoor(d || { error: true }), (e) => alive && setDoor({ error: String(e) })), 500);
    const off = listen("game-input", (m) => {
      if (m.type === "hand") return setHands((x) => ({ ...x, [m.id]: !!m.data }));
      if (m.type === "wow") {
        const face = String(m.data || "").slice(0, 4);
        return setFlying((l) => [...l.slice(-14), { id: `${m.id}${Date.now()}${Math.random()}`, face, x: 6 + Math.random() * 88 }]);
      }
      if (m.type === "manage") return manage.current?.(m.id, m.data);
      if (m.type === "people") {
        // Only from the host.
        const d = m.data || {};
        if (m.id !== host.current?.id || !d.id) return;
        if (d.do === "lead") return setChosen(d.id);
        const done = d.do === "swap" ? invoke("game_swap", { player: d.with, watcher: d.id }) : d.do === "remove" ? invoke("game_remove", { id: d.id }) : invoke("game_role", { id: d.id, watch: d.do === "watch" });
        setHands((x) => ({ ...x, [d.id]: false, ...(d.with ? { [d.with]: false } : {}) }));
        done.then(look, () => {});
        return;
      }
      if (m.type === "join") {
        sound("join");
        look();
      } else if (m.type === "leave" || m.type === "back") look();
      if (!halt.current) for (const f of [...ears.current]) f(m);
    });
    const id = setInterval(look, 1500);
    return () => {
      alive = false;
      clearTimeout(open);
      clearInterval(id);
      off.then((f) => f());
      invoke("game_close").catch(() => {});
    };
  }, []);

  const chief = players.find((p) => p.id === chosen && p.here !== false) || players.find((p) => p.here !== false) || null;
  // state: what the leader can do right now.
  const lead = useCallback((state) => {
    const people = chief && [...players.map((p) => ({ ...p })), ...watchers].map(({ id, name, face, color, watch, here }) => ({ id, name, face, color, watch, here, hand: !!hands[id] }));
    const now = chief ? { id: chief.id, people: { ...state, list: people } } : null;
    if (JSON.stringify(now) === JSON.stringify(host.current)) return;
    host.current = now;
    send();
  }, [chief, players, watchers, hands, send]);
  const onManage = useCallback((fn) => (manage.current = fn), []);
  const landed = useCallback((id) => setFlying((l) => l.filter((f) => f.id !== id)), []);
  const looking = everyone.some((p) => p.looks && p.here !== false);
  return useMemo(() => ({ onManage, door, players, watchers, chief, lead, looking, flying, landed, push, tell, on }), [door, players, watchers, chief, lead, looking, flying, landed, push, tell, on, onManage]);
}

function Code({ door, nudge }) {
  const { t } = useI18n();
  const [src, setSrc] = useState("");
  const site = door?.addresses?.[0] ? `http://${door.addresses[0]}:${door.port}` : "";
  useEffect(() => {
    let alive = true;
    if (site) QRCode.toDataURL(`${site}/?c=${door.code}`, { margin: 1, width: 420, color: { dark: "#0b0c10", light: "#ffffff" } }).then((u) => alive && setSrc(u), () => {});
    return () => {
      alive = false;
    };
  }, [site, door?.code]);
  if (door?.error || (door && !site)) return <div className="w-[34rem] text-[1.7rem] leading-snug">{t("Phones can't reach the TV. Check that the TV is on the home network, then open this again.")}</div>;
  return (
    <div className="flex w-[29rem] shrink-0 flex-col items-center text-center">
      <div key={nudge} className={`flex h-[26rem] w-[26rem] items-center justify-center rounded-[1.8rem] bg-white p-[1rem] ${nudge ? "party-nudge" : ""}`}>{src && <img src={src} alt="" className="h-full w-full" />}</div>
      <div className="mt-[1.4rem] text-[1.8rem] font-bold leading-tight">{t(nudge ? "Scan this first" : "Scan with your phone's camera")}</div>
      <div className="mt-[0.4rem] text-[1.25rem] text-ink-dim">{t("Nothing to install. Be on the same Wi-Fi as the TV.")}</div>
      <div dir="ltr" className="mt-[1rem] text-[1.3rem] text-ink-dim">{site.replace("http://", "")}<span className="mx-[1rem] opacity-40">|</span>{t("Code")} <b data-code className="tabular text-[1.8rem] tracking-[0.12em] text-accent">{door?.code}</b></div>
    </div>
  );
}

/** True after so many seconds of the same. */
function useIdle(seconds, what) {
  const [at, setAt] = useState(null);
  useEffect(() => {
    const id = setTimeout(() => setAt(what), seconds * 1000);
    return () => clearTimeout(id);
  }, [seconds, what]);
  return at === what;
}

/** The Games page itself: the code, who's here, and the games. */
function Lobby({ party, host, last, onStart }) {
  const { t, lang } = useI18n();
  const [nudge, setNudge] = useState(0);
  const here = party.players.filter((p) => p.here !== false);
  const start = (id) => {
    const g = PLAY.find((x) => x.id === id);
    if (g && here.length >= g.least) return onStart(id);
    setNudge((n) => n + 1);
  };
  const any = useIdle(20, `${here.length}${host?.id}`); // the leader isn't choosing: anyone can
  useInput(party, ({ id, type, data }) => type === "start" && (any || id === host?.id) && here.some((p) => p.id === id) && start(data));
  usePush(party, { view: "lobby", key: "lobby", any, players: here.map(({ id, name, face, color }) => ({ id, name, face, color })), host: host?.id, games: PLAY.map(({ id, en, ar, least }) => ({ id, en, ar, least })) }, {});
  useEffect(() => {
    // Back from a game: on that game. When the page is only opened, the menu keeps its place.
    if (last) focusDefault();
  }, [last]);
  return (
    <div className="flex h-full flex-col pb-[3rem] pe-[4rem] ps-[9rem] pt-[3.2rem]">
      <div className="flex items-center gap-[1.2rem]">
        <h1 className="me-auto text-[2.6rem] font-bold tracking-tight">{t("Games")}</h1>
        {[["badges", "Badges", Award], ["story", "Your family's year", CalendarHeart]].map(([id, label, Icon]) => (
          <button key={id} data-nav onClick={() => window.dispatchEvent(new CustomEvent("yos-fun", { detail: id }))} className="glass flex items-center gap-[0.8rem] rounded-full px-[1.6rem] py-[0.8rem] text-[1.2rem] font-semibold focus:ring-[0.22rem] focus:ring-ink"><Icon className="h-[1.5rem] w-[1.5rem] text-accent" />{t(label)}</button>
        ))}
      </div>
      <div className="flex min-h-0 flex-1 items-center gap-[4rem]">
        <Code door={party.door} nudge={here.length ? 0 : nudge} />
        <div className="flex min-w-0 flex-1 flex-col">
          <div className={`flex min-h-[5.2rem] flex-wrap items-center gap-y-[0.7rem] ${here.length > 14 ? "max-h-[11.5rem] gap-x-[1rem] overflow-hidden" : here.length > 7 ? "gap-x-[1.3rem]" : "gap-x-[1.8rem]"}`}>
            {here.length ? here.slice(0, here.length > 14 ? 18 : 24).map((p) => (
              <div key={p.id} data-player={p.name} className="party-pop flex items-center gap-[0.7rem] font-semibold" style={{ fontSize: here.length > 7 ? "1.2rem" : "1.5rem" }}><Face p={p} size={here.length > 7 ? 3.1 : 4} /><span dir="auto">{p.name}</span>{p.id === host?.id && <Crown className="h-[1.5rem] w-[1.5rem] text-accent" />}</div>
            )) : <div className="flex items-center gap-[1.1rem] text-[1.6rem] text-ink-dim"><Smartphone className="h-[2.2rem] w-[2.2rem]" />{t("Waiting for the first phone…")}</div>}
            {party.watchers.length > 0 && <div className="flex items-center gap-[0.7rem] rounded-full bg-ink/10 px-[1.3rem] py-[0.5rem] text-[1.2rem] font-semibold text-ink-dim"><Eye className="h-[1.5rem] w-[1.5rem]" />{t("{n} watching", { n: party.watchers.length })}</div>}
          </div>
          <div className="mt-[1.4rem] grid grid-cols-4 gap-[1.1rem]">
            {PLAY.map((g, i) => {
              const few = here.length > 0 && here.length < g.least;
              return (
                <button key={g.id} data-nav data-game={g.id} data-nav-default={(last ? g.id === last : i === 0) || undefined} onClick={() => start(g.id)} className="flex h-[10.2rem] flex-col justify-between rounded-[1.4rem] p-[1.2rem] text-start text-white transition-transform duration-200 focus:scale-[1.05] focus:ring-[0.25rem] focus:ring-ink" style={{ background: `linear-gradient(150deg, color-mix(in srgb, ${g.color} 88%, white), ${g.color} 45%, color-mix(in srgb, ${g.color} 72%, black))`, opacity: few ? 0.45 : 1 }}>
                  <g.Icon className="h-[2.2rem] w-[2.2rem] shrink-0" />
                  <span><span className="block text-[1.5rem] font-bold leading-tight">{lang === "ar" ? g.ar : g.en}</span><span className="mt-[0.2rem] line-clamp-2 text-[1rem] leading-snug text-white/85">{few ? t("Needs {n} phones", { n: g.least }) : t(g.hint)}</span></span>
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}

function Over({ party, host, list, game, team, onAgain, onLobby }) {
  const { t, lang } = useI18n();
  const scored = PLAY.find((g) => g.id === game)?.points;
  const any = useIdle(8, "over"); // nobody has to look for the remote
  useInput(party, ({ id, type }) => {
    if (!any && id !== host?.id) return;
    if (type === "again") onAgain();
    if (type === "lobby") onLobby();
  });
  usePush(party, { view: "over", key: "over", any, host: host?.id, list: list.map(({ id, name, face, color, points }) => ({ id, name, face, color, points })), counts: scored, team }, {});
  useEffect(() => {
    sound("win");
    focusDefault();
  }, []);
  return (
    <div className="flex h-full flex-col items-center justify-center">
      <Confetti />
      <div className="flex">{(team ? list.filter((p) => p.points === list[0].points) : [list[0]]).map((p) => <Face key={p.id} p={{ ...p, here: true }} size={team ? 8 : 11} className={team ? "-mx-[0.6rem] ring-[0.3rem] ring-white" : ""} />)}</div>
      {!team && <div className="mt-[1.4rem] text-[1.8rem] text-white/75">{t("The winner")}</div>}
      <div dir="auto" data-winner className="mt-[0.4rem] text-[5rem] font-extrabold leading-tight">{team ? say(team, lang) : list[0].name}</div>
      <div className="mt-[2rem] flex max-w-[110rem] flex-wrap justify-center gap-[1.2rem]">
        {!team && list.slice(1).map((p, i) => <div key={p.id} className="flex items-center gap-[1rem] rounded-full bg-white/10 py-[0.5rem] pe-[1.8rem] ps-[0.6rem] text-[1.6rem] font-semibold"><Face p={{ ...p, here: true }} size={3.6} />{["🥈", "🥉"][i]} <span dir="auto">{p.name}</span>{scored && <span className="tabular text-white/70">{p.points}</span>}</div>)}
      </div>
      <div className="mt-[3.4rem] flex gap-[1.4rem]">
        {[[t("Again"), RotateCcw, onAgain], [t("Another game"), Play, onLobby]].map(([label, Icon, on], i) => (
          <button key={label} data-nav data-nav-default={i === 0 || undefined} onClick={on} className="flex items-center gap-[1rem] rounded-full bg-white/15 px-[2.6rem] py-[1.2rem] text-[1.6rem] font-bold focus:bg-white focus:text-black"><Icon className="h-[1.8rem] w-[1.8rem]" />{label}</button>
        ))}
      </div>
    </div>
  );
}

export default function Party({ paused, onPlayingChange }) {
  const { t } = useI18n();
  const [held, setHeld] = useState(false); // the leader has stopped it for a moment
  const party = useParty(paused, held);
  const [on, setOn] = useState({ step: "lobby", n: 0 });
  const [sure, setSure] = useState(false);
  const host = party.chief;
  const { lead, looking, onManage } = party;
  useEffect(() => lead({ step: on.step, held, busy: on.step === "game" }), [lead, on.step, held]);
  const root = useRef(null);
  const shown = useCallback(() => root.current, []);
  // The lobby is a page like any other, with the menu beside it; a game takes the whole screen.
  const full = on.step !== "lobby";
  useMirror(shown, looking, full);
  const busy = full || party.players.length > 0;
  useEffect(() => onPlayingChange?.(busy), [busy, onPlayingChange]);
  useEffect(() => () => onPlayingChange?.(false), [onPlayingChange]);
  const lobby = () => {
    setHeld(false);
    setOn((o) => ({ step: "lobby", last: o.game, n: o.n + 1 }));
  };
  const start = (game) => {
    setHeld(false);
    setOn((o) => ({ step: "intro", game, n: o.n + 1 }));
  };
  const begin = () => setOn((o) => (o.step === "intro" ? { ...o, step: "game", n: o.n + 1 } : o));
  const over = (points, bots = [], team = null) => {
    const list = ranked([...party.players.filter((p) => points[p.id] != null || PLAY.find((g) => g.id === on.game)?.points), ...bots], points);
    if (!list.length) return lobby();
    did("game");
    if (!team && !list[0].bot && list.length > 1 && list[0].points > 0) did("win", list[0].name);
    setOn({ ...on, step: "over", list, team });
  };
  useLayoutEffect(() => {
    onManage((id, d) => {
      if (id !== host?.id || paused || !full) return;
      if (d === "end") lobby();
      else if (d === "again") start(on.game);
      else if (d === "pause" && on.step === "game") setHeld(true);
      else if (d === "resume") setHeld(false);
      else if (d === "skip" && !held && on.step === "game") skipAhead();
    });
  });
  // Nobody left: back to the code.
  const empty = on.step === "game" && !host;
  const back = useRef(null);
  useLayoutEffect(() => {
    // During the Adhan, Back belongs to the Adhan.
    back.current = paused || !full ? null : () => {
      if (on.step === "intro") return lobby();
      if (on.step === "game" && !sure && !empty) return setSure(true);
      setSure(false);
      lobby();
    };
  });
  useEffect(() => {
    if (!sure) return;
    const id = setTimeout(() => setSure(false), 3500);
    return () => clearTimeout(id);
  }, [sure]);
  useEffect(() => {
    const key = (e) => {
      if (!["Escape", "Backspace", "BrowserBack", "GoBack"].includes(e.key) || !back.current) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      back.current();
    };
    window.addEventListener("keydown", key, true);
    return () => window.removeEventListener("keydown", key, true);
  }, []);
  // All the games are to fit on one screen, so a very big interface is held back a little here.
  useLayoutEffect(() => {
    const html = document.documentElement;
    const own = html.style.getPropertyValue("--ui-scale");
    if (!(+own > 1.12)) return;
    html.style.setProperty("--ui-scale", "1.12");
    return () => html.style.setProperty("--ui-scale", own);
  }, []);
  const game = PLAY.find((g) => g.id === on.game);
  const Screen = SCREENS[on.game];
  const flying = party.flying.map((f) => <span key={f.id} onAnimationEnd={() => party.landed(f.id)} className="party-fly pointer-events-none absolute bottom-[1rem] text-[4.4rem]" style={{ left: `${f.x}%` }}>{f.face}</span>);
  if (!full)
    return (
      <div ref={root} data-party="lobby" className="relative h-full w-full overflow-hidden text-ink">
        <Lobby key={on.n} party={party} host={host} last={on.last} onStart={start} />
        {flying}
      </div>
    );
  return createPortal(
    <div ref={root} data-nav-scope data-party={on.step} className="fixed inset-0 z-[72] overflow-hidden text-white" style={{ background: `radial-gradient(120% 90% at 50% 0%, color-mix(in srgb, ${game.color} 42%, #0d1020), #0a0c16)` }}>
      <div key={`${on.step}${on.n}`} className="party-in absolute inset-x-[5rem] bottom-[3.5rem] top-[3.5rem]">
        {on.step === "intro" && <Intro party={party} paused={paused || held} game={game} onDone={begin} />}
        {on.step === "game" && <Screen key={on.n} party={party} paused={paused || held} onOver={over} />}
        {on.step === "over" && <Over party={party} host={host} list={on.list} game={on.game} team={on.team} onAgain={() => start(on.game)} onLobby={lobby} />}
      </div>
      {flying}
      {on.step === "game" && party.watchers.length > 0 && <div className="absolute bottom-[0.7rem] start-[5rem] flex items-center gap-[0.6rem] text-[1.2rem] font-semibold text-white/55"><Eye className="h-[1.4rem] w-[1.4rem]" />{party.watchers.length}</div>}
      {held && !paused && <div className="absolute inset-0 flex flex-col items-center justify-center bg-black/65 text-center"><Pause className="party-pop h-[12rem] w-[12rem]" /><div className="mt-[1rem] text-[5rem] font-black">{t("Paused")}</div><div className="mt-[0.4rem] text-[1.8rem] text-white/75">{t("{name} can go on from their phone", { name: own(host?.name) })}</div></div>}
      {(sure || empty) && <div className="glass-strong absolute bottom-[3rem] left-1/2 -translate-x-1/2 rounded-full px-[2.4rem] py-[1rem] text-[1.5rem] font-semibold">{empty ? t("Everyone has left. Back: another game") : t("Press Back again to stop the game")}</div>}
    </div>,
    document.body,
  );
}
