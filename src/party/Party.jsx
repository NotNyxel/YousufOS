// Games on the TV with phones as the controllers (src-tauri/src/game.rs is
// the door they come in through; src-tauri/play is their page).
import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import QRCode from "qrcode";
import { Brain, Crown, Dices, Flag, Pencil, Play, RotateCcw, Smartphone } from "lucide-react";
import { did } from "../fun/stats";
import Confetti from "../fun/Confetti";
import { focusDefault } from "../lib/nav";
import { invoke, listen } from "../lib/platform";
import { useI18n } from "../lib/settings-store";
import { Face } from "./Face";
import { ranked, sound, useInput, usePush } from "./kit";
import Draw from "./Draw";
import Ludo from "./Ludo";
import Race from "./Race";
import Trivia from "./Trivia";
import "./party.css";

const PLAY = [
  { id: "trivia", C: Trivia, Icon: Brain, color: "#2f74d0", least: 1, en: "Quiz", ar: "مسابقة", hint: "Ten questions. Quick answers earn more" },
  { id: "draw", C: Draw, Icon: Pencil, color: "#c2456f", least: 2, en: "Draw and guess", ar: "ارسم وخمّن", hint: "One draws on the phone, the others guess" },
  { id: "race", C: Race, Icon: Flag, color: "#c07a1d", least: 1, en: "Camel race", ar: "سباق الهجن", hint: "Tap as fast as you can" },
  { id: "ludo", C: Ludo, Icon: Dices, color: "#2a8a5f", least: 1, en: "Ludo", ar: "لودو", hint: "For up to four. The TV fills in when you're alone" },
];

function useParty(paused) {
  const [door, setDoor] = useState(null); // {code, addresses, port} or {error}
  const [players, setPlayers] = useState([]);
  const ears = useRef(new Set());
  const last = useRef([{ view: "lobby" }, {}]);
  const told = useRef({});
  const held = useRef(paused);

  const send = useCallback(() => {
    const [shared, each] = last.current;
    if (held.current) return invoke("game_push", { shared: { view: "wait", key: "adhan", en: "It's time for prayer. The game waits.", ar: "حان وقت الصلاة. اللعبة تنتظركم." }, each: {} }).catch(() => {});
    const out = { ...each };
    for (const [id, msg] of Object.entries(told.current)) out[id] = { ...out[id], msg };
    invoke("game_push", { shared, each: out }).catch(() => {});
  }, []);
  const push = useCallback((shared, each = {}) => {
    if (last.current[0].key !== shared.key) told.current = {};
    last.current = [shared, each];
    send();
  }, [send]);
  const tell = useCallback((id, msg) => {
    told.current = { ...told.current, [id]: msg };
    send();
  }, [send]);
  useEffect(() => {
    held.current = paused;
    send();
  }, [paused, send]);
  const on = useCallback((fn) => {
    ears.current.add(fn);
    return () => ears.current.delete(fn);
  }, []);

  useEffect(() => {
    let alive = true;
    const look = () => invoke("game_players").then((l) => alive && setPlayers((was) => (JSON.stringify(was) === JSON.stringify(l) ? was : l || [])), () => {});
    invoke("game_open").then((d) => alive && setDoor(d || { error: true }), (e) => alive && setDoor({ error: String(e) }));
    const off = listen("game-input", (m) => {
      if (m.type === "join") {
        sound("join");
        look();
      } else if (m.type === "leave") look();
      if (!held.current) for (const f of [...ears.current]) f(m);
    });
    const id = setInterval(look, 1500);
    return () => {
      alive = false;
      clearInterval(id);
      off.then((f) => f());
      invoke("game_close").catch(() => {});
    };
  }, []);
  return useMemo(() => ({ door, players, push, tell, on }), [door, players, push, tell, on]);
}

function Code({ door }) {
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
    <div className="flex w-[34rem] shrink-0 flex-col items-center text-center">
      <div className="flex h-[28rem] w-[28rem] items-center justify-center rounded-[1.8rem] bg-white p-[1rem]">{src && <img src={src} alt="" className="h-full w-full" />}</div>
      <div className="mt-[1.6rem] text-[1.9rem] font-bold">{t("Scan with your phone's camera")}</div>
      <div className="mt-[0.4rem] text-[1.35rem] text-white/65">{t("Nothing to install. Be on the same Wi-Fi as the TV.")}</div>
      <div dir="ltr" className="mt-[1.2rem] text-[1.35rem] text-white/80">{site.replace("http://", "")}<span className="mx-[1rem] text-white/35">|</span>{t("Code")} <b data-code className="tabular text-[1.9rem] tracking-[0.12em] text-accent">{door?.code}</b></div>
    </div>
  );
}

function Lobby({ party, host, onStart }) {
  const { t } = useI18n();
  const here = party.players.filter((p) => p.here !== false);
  const start = (id) => {
    const g = PLAY.find((x) => x.id === id);
    if (g && here.length >= g.least) onStart(id);
  };
  useInput(party, ({ id, type, data }) => type === "start" && id === host?.id && start(data));
  usePush(party, { view: "lobby", key: "lobby", players: here.map(({ id, name, face, color }) => ({ id, name, face, color })), host: host?.id, games: PLAY.map(({ id, en, ar, least }) => ({ id, en, ar, least })) }, {});
  useEffect(() => {
    focusDefault();
  }, []);
  return (
    <div className="flex h-full items-center gap-[6rem]">
      <Code door={party.door} />
      <div className="min-w-0 flex-1">
        <div className="flex min-h-[8.6rem] flex-wrap items-center gap-x-[2rem] gap-y-[1rem]">
          {here.length ? here.map((p) => (
            <div key={p.id} data-player={p.name} className="fade-up flex items-center gap-[0.8rem] text-[1.6rem] font-semibold"><Face p={p} size={4.4} /><span dir="auto">{p.name}</span>{p.id === host?.id && <Crown className="h-[1.6rem] w-[1.6rem] text-accent" />}</div>
          )) : <div className="flex items-center gap-[1.2rem] text-[1.9rem] text-white/70"><Smartphone className="h-[2.6rem] w-[2.6rem]" />{t("Waiting for the first phone…")}</div>}
        </div>
        <div className="mt-[2rem] grid grid-cols-2 gap-[1.6rem]">
          {PLAY.map((g, i) => {
            const can = here.length >= g.least;
            return (
              <button key={g.id} data-nav data-play={g.id} data-nav-default={i === 0 || undefined} onClick={() => start(g.id)} className="flex min-h-[13rem] flex-col justify-between rounded-[1.6rem] p-[1.8rem] text-start transition-transform duration-200 focus:scale-[1.04] focus:ring-[0.25rem] focus:ring-white" style={{ background: can ? g.color : "rgb(255 255 255 / .09)" }}>
                <g.Icon className="h-[3rem] w-[3rem]" />
                <span><span className="block text-[2rem] font-bold leading-tight">{t(g.en)}</span><span className="mt-[0.3rem] block text-[1.2rem] leading-snug text-white/80">{can || !here.length ? t(g.hint) : t("Needs {n} phones", { n: g.least })}</span></span>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}

function Over({ party, host, list, game, onAgain, onLobby }) {
  const { t } = useI18n();
  useInput(party, ({ id, type }) => {
    if (id !== host?.id) return;
    if (type === "again") onAgain();
    if (type === "lobby") onLobby();
  });
  usePush(party, { view: "over", key: "over", host: host?.id, list: list.map(({ id, name, face, color, points }) => ({ id, name, face, color, points })), counts: game === "trivia" || game === "draw" }, {});
  useEffect(() => {
    sound("win");
    focusDefault();
  }, []);
  return (
    <div className="flex h-full flex-col items-center justify-center">
      <Confetti />
      <Face p={{ ...list[0], here: true }} size={11} />
      <div className="mt-[1.4rem] text-[1.8rem] text-white/75">{t("The winner")}</div>
      <div dir="auto" data-winner className="text-[5rem] font-extrabold leading-tight">{list[0].name}</div>
      <div className="mt-[2rem] flex max-w-[110rem] flex-wrap justify-center gap-[1.2rem]">
        {list.slice(1).map((p, i) => <div key={p.id} className="flex items-center gap-[1rem] rounded-full bg-white/10 py-[0.5rem] pe-[1.8rem] ps-[0.6rem] text-[1.6rem] font-semibold"><Face p={{ ...p, here: true }} size={3.6} />{["🥈", "🥉"][i]} <span dir="auto">{p.name}</span>{(game === "trivia" || game === "draw") && <span className="tabular text-white/70">{p.points}</span>}</div>)}
      </div>
      <div className="mt-[3.4rem] flex gap-[1.4rem]">
        {[[t("Again"), RotateCcw, onAgain], [t("Another game"), Play, onLobby]].map(([label, Icon, on], i) => (
          <button key={label} data-nav data-nav-default={i === 0 || undefined} onClick={on} className="flex items-center gap-[1rem] rounded-full bg-white/15 px-[2.6rem] py-[1.2rem] text-[1.6rem] font-bold focus:bg-white focus:text-black"><Icon className="h-[1.8rem] w-[1.8rem]" />{label}</button>
        ))}
      </div>
    </div>
  );
}

export default function Party({ paused, onExit }) {
  const { t } = useI18n();
  const party = useParty(paused);
  const [on, setOn] = useState({ step: "lobby", n: 0 });
  const [sure, setSure] = useState(false);
  const host = party.players.find((p) => p.here !== false) || null;
  const lobby = () => setOn((o) => ({ step: "lobby", n: o.n + 1 }));
  const start = (game) => setOn((o) => ({ step: "game", game, n: o.n + 1 }));
  const over = (points, bots = []) => {
    const list = ranked([...party.players.filter((p) => points[p.id] != null || on.game === "trivia" || on.game === "draw"), ...bots], points);
    if (!list.length) return lobby();
    did("game");
    if (!list[0].bot && list.length > 1 && list[0].points > 0) did("win", list[0].name);
    setOn({ ...on, step: "over", list });
  };
  // Nobody left: back to the code.
  const empty = on.step === "game" && !party.players.length;
  const back = useRef(null);
  useLayoutEffect(() => {
    // During the Adhan, Back belongs to the Adhan.
    back.current = paused ? null : () => {
      if (on.step === "lobby") return onExit();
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
  const game = PLAY.find((g) => g.id === on.game);
  return createPortal(
    <div data-nav-scope data-party={on.step} className="fixed inset-0 z-[72] text-white" style={{ background: `radial-gradient(120% 90% at 50% 0%, color-mix(in srgb, ${on.step === "lobby" ? "#28407a" : game.color} 42%, #0d1020), #0a0c16)` }}>
      <div className="absolute inset-x-[5rem] bottom-[3.5rem] top-[3.5rem]">
        {on.step === "lobby" && <Lobby party={party} host={host} onStart={start} />}
        {on.step === "game" && <game.C key={on.n} party={party} paused={paused} onOver={over} />}
        {on.step === "over" && <Over party={party} host={host} list={on.list} game={on.game} onAgain={() => start(on.game)} onLobby={lobby} />}
      </div>
      {(sure || empty) && <div className="glass-strong absolute bottom-[3rem] left-1/2 -translate-x-1/2 rounded-full px-[2.4rem] py-[1rem] text-[1.5rem] font-semibold">{empty ? t("Everyone has left. Back: another game") : t("Press Back again to stop the game")}</div>}
    </div>,
    document.body,
  );
}
