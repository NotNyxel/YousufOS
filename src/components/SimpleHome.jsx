// Simple mode's home screen: the time, the next prayer and a few big buttons.
// No sidebar and nothing to get lost in; Home always comes back here.
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { BookOpenText, Bug, Heart, LayoutGrid, LoaderCircle, Newspaper, Tv } from "lucide-react";
import { MosqueIcon } from "./icons";
import HeroClock from "./HeroClock";
import { logoClass, logoOf } from "../lib/apps";
import { androidImage } from "../lib/android-apps";
import { fileSrc, isAndroid, listen } from "../lib/platform";
import { formatTime } from "../lib/prayer";
import { DEFAULT_TILES, playCategory, playNumber, tileOf } from "../lib/simple";
import { useI18n } from "../lib/settings-store";

const COLORS = { help: "#1f7a3d", news: "#1f4e8c", quran: "#1d6b4f", fav: "#8c2f45", all: "#3b3f8f", kids: "#a15a17", sports: "#2c6e2f", movies: "#6b2a7a", series: "#7a3b2a", egypt: "#8a6a1c" };
const ICONS = { news: Newspaper, quran: MosqueIcon, fav: Heart };

function Face({ tile }) {
  if (tile.app) {
    const logo = tile.app.icon ? fileSrc(tile.app.icon) : logoOf(tile.app);
    const own = !logo && tile.app.android ? androidImage(tile.app.pkg) : null;
    if (own || logo) return <img src={own ? own.src : logo} alt="" draggable={false} className={own?.banner ? "h-full w-full object-cover" : own ? "h-[60%] object-contain" : `object-contain ${logoClass(tile.app)}`} />;
    return <LayoutGrid className="h-[6rem] w-[6rem]" strokeWidth={1.6} />;
  }
  const Icon = tile.kind === "help" ? Bug : tile.page ? (tile.page === "quran" ? BookOpenText : MosqueIcon) : ICONS[tile.cat] || Tv;
  return <Icon className="h-[6.5rem] w-[6.5rem]" strokeWidth={1.6} />;
}

export default function SimpleHome({ now, settings, update, schedule, apps, go, onLaunch, onPlayingChange, onExit, onReport }) {
  const { t, lang, locale } = useI18n();
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const [digits, setDigits] = useState("");
  const playingCat = useRef("");
  const tiles = (settings.simple?.tiles || DEFAULT_TILES).map((id) => tileOf(id, apps, settings.iptv?.custom)).filter(Boolean);

  useEffect(() => {
    if (!notice) return;
    const id = setTimeout(() => setNotice(""), 7000);
    return () => clearTimeout(id);
  }, [notice]);

  useEffect(() => {
    const offs = [
      listen("player-closed", ({ error } = {}) => {
        onPlayingChange?.(false);
        if (error) setNotice(t("This channel isn't working right now. Try another."));
      }),
      // Remembered per button, for "Start with: the last channel".
      listen("tuner-channel", ({ id }) => {
        const cat = playingCat.current;
        if (cat) update("simple.last", (m = {}) => ({ ...m, [cat]: `tv:${id}` }));
      }),
    ];
    return () => offs.forEach((p) => p.then((f) => f()));
  }, [onPlayingChange, update, t]);

  const press = async (tile) => {
    if (busy) return;
    if (tile.app) return onLaunch(tile.app);
    if (tile.page) return go(tile.page);
    if (tile.kind === "help") return onReport();
    setBusy(tile.id);
    playingCat.current = tile.cat;
    try {
      if (await playCategory(tile.cat, settings, t, lang)) onPlayingChange?.(true);
      else setNotice(tile.cat === "fav" ? t("No favourite channels yet.") : t("No channels here. Check the dish cable, or ask someone to scan for channels."));
    } catch {
      setNotice(t("Couldn't load the channels. Check the internet connection."));
    }
    setBusy("");
  };

  // The number keys, like on a receiver.
  useEffect(() => {
    const onKey = (e) => {
      if (!/^\d$/.test(e.key) || document.querySelector("[data-nav-scope]")) return;
      e.preventDefault();
      setDigits((d) => (d + e.key).slice(-4));
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);
  useEffect(() => {
    if (!digits) return;
    const id = setTimeout(() => {
      setDigits("");
      playingCat.current = "";
      if (playNumber(digits, settings, t, lang)) onPlayingChange?.(true);
      else setNotice(t("There's no channel {n}", { n: digits }));
    }, 1600);
    return () => clearTimeout(id);
  }, [digits, settings, t, lang, onPlayingChange]);

  // Whatever the number of buttons and the interface size, everything stays on the screen.
  const outer = useRef(null);
  const inner = useRef(null);
  useLayoutEffect(() => {
    const fit = () => {
      const o = outer.current;
      const i = inner.current;
      if (!o || !i) return;
      const k = Math.min(1, (o.clientHeight * 0.95) / i.offsetHeight, (o.clientWidth * 0.97) / i.offsetWidth);
      i.style.transform = k < 1 ? `scale(${k.toFixed(3)})` : "";
    };
    fit();
    const watch = new ResizeObserver(fit);
    watch.observe(outer.current);
    watch.observe(inner.current);
    return () => watch.disconnect();
  }, []);
  const rows = tiles.length > 3;

  return (
    <div ref={outer} data-simple className="flex h-full items-center justify-center overflow-hidden">
    <div className="light-wash" />
    <div ref={inner} className={`flex shrink-0 flex-col items-center px-[1rem] ${rows ? "gap-[2.2rem]" : "gap-[3.2rem]"}`}>
      <div className={`flex items-center ${rows ? "gap-[2.6rem]" : "flex-col"}`}>
        <HeroClock now={now} settings={settings} size={rows ? "row" : "md"} />
        <div className={`${rows ? "" : "mt-[1rem]"} rounded-full bg-black/45 px-[1.8rem] py-[0.7rem] text-[1.7rem] font-semibold text-white`}>
          {t(schedule.next.en)} <span className="text-accent">{formatTime(schedule.next.time, settings.clock24, locale)}</span>
        </div>
      </div>
      <div className={`flex flex-wrap justify-center ${tiles.length === 4 ? "w-[62rem]" : "w-max max-w-[108rem]"} ${rows ? "gap-x-[2.4rem] gap-y-[1.6rem]" : "gap-[2.4rem]"}`}>
        {tiles.map((tile, i) => (
          <button
            key={`${tile.id}-${i}`}
            data-nav
            data-nav-default={i === 0 || undefined}
            onClick={() => press(tile)}
            className={`group flex flex-col items-center gap-[1.1rem] rounded-[2.2rem] p-[0.7rem] text-white transition-transform duration-200 focus:z-10 focus:scale-[1.06] ${tiles.length > 3 ? "w-[27rem]" : "w-[32rem]"}`}
          >
            <span
              className={`flex w-full items-center justify-center overflow-hidden rounded-[1.8rem] shadow-2xl ring-1 ring-white/20 group-focus:ring-[0.45rem] group-focus:ring-white ${tiles.length > 3 ? "h-[12rem]" : "h-[17rem]"}`}
              style={{ background: tile.app ? tile.app.bg || "#1b1d24" : COLORS[tile.kind === "help" ? "help" : tile.cat] || (tile.page ? "#1d6b4f" : "#2b4a63") }}
            >
              {busy === tile.id ? <LoaderCircle className="h-[6rem] w-[6rem] animate-spin" /> : <Face tile={tile} />}
            </span>
            <span className="rounded-full bg-black/50 px-[1.8rem] py-[0.4rem] text-[2.3rem] font-bold leading-tight group-focus:bg-white group-focus:text-black">{t(tile.label)}</span>
          </button>
        ))}
      </div>
      <button
        data-nav
        onClick={() => (isAndroid() ? setNotice(t("Hold OK to open the full menu")) : onExit())}
        onKeyDown={(e) => {
          // Held, so it isn't left by accident.
          if (e.key !== "y" && e.key !== "Y") return;
          e.preventDefault();
          onExit();
        }}
        className="focus-row rounded-full bg-black/35 px-[1.4rem] py-[0.5rem] text-[1.05rem] text-white/70"
      >
        {isAndroid() ? t("Full menu (hold OK)") : t("Full menu")}
      </button>
    </div>
      {notice && <div className="fixed bottom-[7rem] left-1/2 z-[70] -translate-x-1/2 rounded-[1.4rem] bg-black/85 px-[2.4rem] py-[1.2rem] text-center text-[1.8rem] font-semibold text-white">{notice}</div>}
      {digits && <div className="tabular fixed end-[3rem] top-[3rem] z-[70] rounded-[1.4rem] bg-black/80 px-[2.4rem] py-[1rem] text-[4.5rem] font-bold text-accent">{digits}</div>}
    </div>
  );
}
