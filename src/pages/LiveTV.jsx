import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { CheckCircle2, Circle, CircleDot, EyeOff, FolderHeart, Heart, History, LoaderCircle, PictureInPicture2, Play, Radio, Search, TvMinimal, X } from "lucide-react";
import TextEntry from "../components/TextEntry";
import Sheet from "../components/Sheet";
import Page from "../components/Page";
import ChannelInfo from "../layouts/ChannelInfo";
import ChannelList from "../layouts/ChannelList";
import { usePrograms } from "../layouts/useHomeTv";
import { share } from "../lib/programs";
import { allChannels, matchChannels, normalize } from "../lib/channels";
import { OFFICIAL, SOURCES, loadSource } from "../lib/iptv";
import { DEFAULT_REGIONS, loadCatalog } from "../lib/catalog";
import { satLabel, satelliteChannels, satelliteGroups } from "../lib/satellite";
import { addRecent, chKey, customChannels, visible } from "../lib/tv-tidy";
import { formatTime } from "../lib/prayer";
import { browseList, browseSources, hasTuner, nativeLive, openBrowse, playTuner, playerWords, tunerChannels } from "../lib/tuner";
import { focusDefault, focusEl, pressKey } from "../lib/nav";
import { android, currentStreamProxy, invoke, isAndroid, isTauri, listen, nowPlayable, playExternal } from "../lib/platform";
import { nativeGround } from "../lib/native-ground";
import { keyLabel, useRemote } from "../lib/remote";
import { useI18n } from "../lib/settings-store";

// Hold OK (TV remote) / Y (controller) on a channel: what to do with it.
function ChannelMenu({ ch, isFav, custom, onPlay, onFav, onPip, onRecord, onHide, onCategory, onClose }) {
  const { t, locale } = useI18n();
  const now = usePrograms([ch])[ch.tuner?.id];
  const [cats, setCats] = useState(false); // choosing one of your categories
  const canRecord = isTauri() && !isAndroid();
  const item = (key, Icon, label, act, def) => (
    <button key={key} data-nav data-nav-default={def || undefined} onClick={act} className="focus-row flex items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.85rem] text-start text-[1.2rem] font-semibold">
      <Icon className="accent-on-focus h-[1.5rem] w-[1.5rem] shrink-0 text-accent" />
      <span className="truncate">{label}</span>
    </button>
  );
  return (
    <Sheet key={cats ? "cats" : "menu"} onClose={cats ? () => setCats(false) : onClose} width="38rem">
      <div className="mb-[1rem] flex items-center gap-[1.1rem] border-b border-ink/10 px-[0.4rem] pb-[1.1rem]">
        <div className={`flex h-[4.2rem] w-[6rem] shrink-0 items-center justify-center rounded-[0.9rem] ${ch.light ? "bg-white/85" : "bg-black/30"}`}>
          {ch.logo ? <img src={ch.logo} alt="" className="max-h-[3.2rem] max-w-[5rem] object-contain" /> : ch.radio ? <Radio className="h-[2rem] w-[2rem] text-ink-faint" /> : <TvMinimal className="h-[2rem] w-[2rem] text-ink-faint" />}
        </div>
        <div className="min-w-0">
          <div className="truncate text-[1.55rem] font-bold">{ch.tuner && ch.number ? <span className="text-accent">{ch.number} </span> : null}{ch.name}</div>
          {now?.now && <div className="truncate text-[1.05rem] text-ink-dim">{now.now}</div>}
          {now?.next && <div className="truncate text-[0.95rem] text-ink-faint">{t("Next")}: {now.next} · {formatTime(new Date(now.nextAt), false, locale)}</div>}
        </div>
      </div>
      <div className="flex flex-col gap-[0.25rem]">
        {cats ? (
          <>
            {custom.map((c, i) => {
              const on = (c.channels || []).some((x) => x.key === chKey(ch));
              return item(c.id, on ? CheckCircle2 : Circle, c.name, () => onCategory(c, !on), i === 0);
            })}
          </>
        ) : (
          <>
            {item("play", Play, t("Play"), onPlay, true)}
            {item("fav", Heart, isFav ? t("Remove from favourites") : t("Add to favourites"), onFav)}
            {custom.length > 0 && item("cat", FolderHeart, t("Add to one of my categories"), () => setCats(true))}
            {isTauri() && !ch.tuner && item("pip", PictureInPicture2, t("Small window"), onPip)}
            {item("hide", EyeOff, t("Hide this channel"), onHide)}
            {canRecord && !ch.tuner && (
              <div className="mt-[0.4rem] flex items-center gap-[0.5rem] px-[0.4rem]">
                <CircleDot className="h-[1.4rem] w-[1.4rem] shrink-0 text-red-400" />
                <span className="me-[0.4rem] text-[1.05rem] text-ink-dim">{t("Record")}</span>
                {[30, 60, 120, 180].map((m) => (
                  <button key={m} data-nav onClick={() => onRecord(m)} className="focus-row rounded-full bg-current/10 px-[1rem] py-[0.5rem] text-[1rem] font-semibold">
                    {m < 60 ? t("{n} min", { n: m }) : t("{n} h", { n: m / 60 })}
                  </button>
                ))}
              </div>
            )}
          </>
        )}
      </div>
    </Sheet>
  );
}

/** One of your categories with a channel put in or taken out. */
function inCategory(cat, ch, on) {
  const key = chKey(ch);
  const keep = { name: ch.name, url: ch.url, logo: ch.logo || "", ...(ch.ua ? { ua: ch.ua } : {}), ...(ch.tuner ? { tuner: ch.tuner } : {}) };
  return { ...cat, channels: [...(cat.channels || []).filter((y) => y.key !== key), ...(on ? [{ key, ch: keep }] : [])] };
}

// What hides a chip: "kids" for both the satellite's and the internet's Kids (null: always shown).
const hideKey = (s) => (s.id && s.id !== "sat:all" && /^(sat|type|country|language):/.test(s.id) ? s.id.slice(s.id.indexOf(":") + 1) : null);

// Live TV on Android TV is a native screen (Browse.kt). This is what's behind it:
// the same page standing still, for passing by in the menu (with a menu on top
// all of it shows). It has everything the native one opens with, in the same
// place, so that going in only moves the highlight.
const SOURCE_ICONS = { search: Search, fav: Heart, recent: History, official: Radio, mine: FolderHeart };
const Still = memo(function Still({ title, sources, active, label, total, channels, favs, note, keys, clock24, onOpen }) {
  const { t, locale } = useI18n();
  const ch = channels[0];
  const programs = usePrograms(channels);
  const on = (c) => (c?.tuner && programs[c.tuner.id]?.now ? programs[c.tuner.id] : null);
  const p = on(ch);
  const at = (ms) => formatTime(new Date(ms), clock24, locale);
  return (
    <button data-nav data-nav-default data-open-live onFocus={onOpen} onClick={onOpen}
      onKeyDown={(e) => {
        // It should be open already; if something was in the way, a press opens it.
        if (!/^(Arrow(Up|Down)|Page)/.test(e.key)) return;
        e.preventDefault();
        onOpen();
      }}
      className="flex h-full w-full gap-[2.4rem] overflow-hidden pb-[2.4rem] ps-[9rem] pe-[3.4rem] pt-[3.5rem] text-start outline-none">
      <span className="flex w-[18.5rem] shrink-0 flex-col">
        <span data-at-title className="h-[3.4rem] shrink-0 px-[1.1rem] text-[2.4rem] font-bold leading-[3.2rem] tracking-tight">{title}</span>
        <span data-at-cats className="mt-[0.6rem] block min-h-0 flex-1 overflow-hidden">
          {sources.map((s) => {
            const Icon = SOURCE_ICONS[s.icon];
            return (
              <span key={s.id} className={`mb-[0.23rem] flex h-[3.12rem] items-center gap-[0.8rem] rounded-[0.9rem] px-[1.1rem] text-[1.25rem] font-semibold ${s.id === active ? "bg-accent/20 text-accent" : "text-ink-dim"}`}>
                {Icon && <Icon className="h-[1.3rem] w-[1.3rem] shrink-0" />}<span className="truncate">{s.label}</span>
              </span>
            );
          })}
        </span>
      </span>
      <span className="flex min-w-0 flex-1 flex-col">
        <span className="flex h-[3.4rem] shrink-0 items-center justify-between px-[1.3rem] text-[1.15rem] text-ink-dim"><span className="truncate">{label}</span><span className="tabular">{total || ""}</span></span>
        <span data-at-list className="mt-[0.6rem] block min-h-0 flex-1 overflow-hidden">
          {note && <span className="block whitespace-pre-line px-[1.3rem] pt-[0.6rem] text-[1.25rem] leading-[1.7] text-ink-dim">{note}</span>}
          {channels.map((c, i) => (
            <span key={c.url} className={`mb-[0.29rem] flex h-[3.81rem] items-center rounded-[0.9rem] pe-[1.3rem] ${i ? "" : "bg-ink/8"}`}>
              <span className="tabular me-[1.3rem] w-[4.7rem] shrink-0 text-end text-[1.2rem] opacity-55">{c.number || i + 1}</span>
              {c.logo && <span className={`me-[1.2rem] flex h-[2.6rem] w-[3.8rem] shrink-0 items-center justify-center rounded-[0.4rem] ${c.light ? "bg-white/85" : ""}`}><img src={c.logo} alt="" className="max-h-[2.6rem] max-w-[3.8rem] object-contain" onError={(e) => (e.currentTarget.style.visibility = "hidden")} /></span>}
              <span className="min-w-0 truncate text-[1.4rem] font-semibold"><bdi>{c.name}</bdi></span>
              {favs.has(c.url) && <span className="ms-[0.9rem] shrink-0 text-[1.1rem] text-red-400">♥</span>}
              {(on(c) || c.radio) && <span className="ms-auto max-w-[45%] shrink-0 truncate ps-[2rem] text-[1.15rem] opacity-60"><bdi>{on(c)?.now || t("Radio")}</bdi></span>}
            </span>
          ))}
        </span>
      </span>
      <span className="flex w-[31rem] shrink-0 flex-col ps-[2.4rem] pt-[0.4rem]">
        <span data-at-info className="block">
          {ch && (
            <span className="flex items-start gap-[1.2rem]">
              <span className="min-w-0 flex-1">
                <span className="block text-[1.4rem] font-semibold leading-[1.35] text-accent">{ch.number || (ch.tuner ? "" : t("Internet"))}</span>
                <span className="line-clamp-2 text-[2.2rem] font-bold leading-[1.3]"><bdi>{ch.name}</bdi></span>
              </span>
              {ch.logo && <span className={`flex h-[5rem] w-[7rem] shrink-0 items-center justify-center ${ch.light ? "rounded-[0.8rem] bg-white/85" : ""}`}><img src={ch.logo} alt="" className="max-h-[5rem] max-w-[7rem] object-contain" /></span>}
            </span>
          )}
          {ch && <span className="mt-[1.8rem] flex justify-between text-[1.05rem] leading-[1.35] text-ink-dim"><span>{p ? t("On now") : ch.radio ? t("Radio") : ch.group || ""}</span>{p && <span className="tabular">{at(p.start)} – {at(p.end)}</span>}</span>}
          {p && <span className="mt-[0.5rem] line-clamp-2 text-[1.6rem] font-semibold leading-[1.3]"><bdi>{p.now}</bdi></span>}
          {p && p.end > p.start && <span className="mt-[0.9rem] block h-[0.35rem] bg-ink/15"><span className="block h-full bg-accent" style={{ width: `${share(p)}%` }} /></span>}
          {p?.next && <span className="mt-[1rem] block truncate text-[1.15rem] text-ink-dim">{t("Next")}: {p.next}&nbsp;&nbsp; {at(p.nextAt)}</span>}
        </span>
        <span className="mt-auto flex h-[1.5rem] items-center justify-between text-[1.05rem] text-ink-dim"><span>{keys[0]}</span><span>{keys[1]}</span></span>
      </span>
    </button>
  );
});

/** Where its parts are, for the native screen: [from the start side, top, width] in the TV's pixels. */
function measure(rtl) {
  const k = window.devicePixelRatio || 1;
  const at = {};
  for (const n of ["title", "cats", "list", "info"]) {
    const r = document.querySelector(`[data-main] [data-at-${n}]`)?.getBoundingClientRect();
    if (r?.width) at[n] = [(rtl ? window.innerWidth - r.right : r.left) * k, r.top * k, r.width * k];
  }
  return at;
}

function LiveTV({ settings, update, paused, onPlayingChange, kids = false }) {
  const { t, lang, dir, locale } = useI18n();
  const native = !kids && nativeLive(settings);
  const iptv = settings.iptv;
  // The catalogue's chips: by type, country or language (Settings → Live TV).
  const groupBy = iptv.groupBy || "type";
  const regionsKey = (iptv.regions || DEFAULT_REGIONS).join(",");
  const [catalog, setCatalog] = useState({ key: "", status: "loading", groups: [] });
  const catalogKey = `${groupBy}|${regionsKey}|${lang}`;
  useEffect(() => {
    if (kids) return;
    let alive = true;
    loadCatalog(groupBy, regionsKey.split(",").filter(Boolean), lang)
      .then((groups) => alive && setCatalog({ key: catalogKey, status: "ok", groups }))
      .catch(() => alive && setCatalog({ key: catalogKey, status: "error", groups: [] }));
    return () => {
      alive = false;
    };
  }, [kids, groupBy, regionsKey, lang, catalogKey]);
  const groups = catalog.key === catalogKey ? catalog.groups : [];
  const catalogStatus = catalog.key === catalogKey ? catalog.status : "loading";

  // The dish: channels the TV's own satellite tuner scanned (Android TV).
  const [sat, setSat] = useState(() => (kids ? { status: "none", channels: [] } : tunerChannels()));
  useEffect(() => {
    if (kids || !hasTuner()) return;
    const reload = () => setSat(tunerChannels());
    // Again after the Allow box, and when coming back from the TV's channel scan.
    const off = listen("tv-permission", reload);
    const onVisible = () => document.visibilityState === "visible" && reload();
    document.addEventListener("visibilitychange", onVisible);
    window.addEventListener("focus", reload);
    return () => {
      off.then((f) => f());
      document.removeEventListener("visibilitychange", onVisible);
      window.removeEventListener("focus", reload);
    };
  }, [kids]);
  // Satellite, internet or both (Settings → Live TV), for TVs with their own tuner.
  const show = !kids && sat.status !== "none" ? iptv.show || "both" : "net";
  // The dish's channels in YousufOS's order (or the TV's), with logos from the internet lists.
  const satChannels = useMemo(() => {
    if (show === "net" || sat.status !== "ok") return [];
    // "MBC 1 HD" and "MBC1" are the same channel.
    const key = (n) => normalize(n).replace(/\b(hd|fhd|uhd|sd|4k|tv)\b/g, "").replace(/\s+/g, "");
    const logoOf = new Map();
    for (const g of groups) for (const c of g.channels) if (c.logo && !logoOf.has(key(c.name))) logoOf.set(key(c.name), c.logo);
    return satelliteChannels(sat.channels, iptv, lang).map((c) => ({ ...c, logo: logoOf.get(key(c.name)) || logoOf.get(key(c.alt)) || "" }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [show, sat, groups, iptv.satOrder, iptv.noTest, iptv.merge, iptv.skipDead, iptv.dead, iptv.hiddenChannels, lang]);
  const satSources = useMemo(() => {
    if (show === "net") return [];
    if (sat.status !== "ok") return [{ id: "sat:all", label: "Satellite", sat: true, satStatus: sat.status, channels: [] }];
    return satelliteGroups(satChannels, { by: groupBy, lang }).map((g) => ({ ...g, sat: true }));
  }, [show, sat.status, satChannels, groupBy, lang]);
  // Your own categories (Settings → Live TV) draw on the internet lists by type.
  const custom = useMemo(() => (kids ? [] : iptv.custom || []), [kids, iptv.custom]);
  const needTypes = custom.length > 0 && show !== "sat";
  const [byType, setByType] = useState([]);
  useEffect(() => {
    if (!needTypes) return;
    let alive = true;
    loadCatalog("type", regionsKey.split(",").filter(Boolean), lang).then((g) => alive && setByType(g), () => {});
    return () => {
      alive = false;
    };
  }, [needTypes, regionsKey, lang]);
  const mySources = useMemo(
    () => custom.map((c) => ({ id: `my:${c.id}`, label: c.name, mine: true, channels: customChannels(c, satChannels, needTypes ? byType : [], (id) => satLabel[id]) })),
    [custom, satChannels, byType, needTypes],
  );
  // Android TV: always the TV's own video player (plays nearly every stream).
  const player = isAndroid() ? "mpv" : iptv.player || "auto";
  const sources = useMemo(
    () =>
      kids
        ? // Kids profile: children's channels and the Qur'an channels only.
          [SOURCES.find((x) => x.id === "kids"), { id: "kidsquran", label: "Qur'an & Sunnah", channels: OFFICIAL.filter((c) => c.group === "Islamic") }]
        : [
            { id: "fav", label: "Favourites" },
            { id: "recent", label: "Recent" },
            ...mySources,
            ...(show === "sat" ? [] : [SOURCES[0]]), // official channels
            ...satSources,
            ...(show === "sat" ? [] : groups.map((g) => ({ id: g.key, label: g.label, channels: g.channels }))),
            ...(iptv.playlists || []),
          ].filter((s) => !(iptv.hidden || []).includes(hideKey(s))),
    [iptv.playlists, iptv.hidden, kids, groups, satSources, mySources, show],
  );
  // 1.3 opens on the new official channels once; after that, the last list used.
  const [sourceId, setSourceId] = useState(kids ? "kids" : iptv.v13 && iptv.source ? iptv.source : "official");
  const [loaded, setLoaded] = useState({ key: null, status: "loading", channels: [] });
  const [playing, setPlaying] = useState(null); // index into channels (built-in player)
  const [notice, setNotice] = useState("");
  const source = sources.find((s) => (s.id || s.url) === sourceId) || sources[1];
  const sourceTimer = useRef();

  const key = source.id || source.url;
  useEffect(() => {
    if (source.id === "fav" || source.id === "recent") return;
    let cancelled = false;
    loadSource(source)
      .then((channels) => !cancelled && setLoaded({ key, status: "ok", channels }))
      .catch(() => !cancelled && setLoaded({ key, status: "error", channels: [] }));
    return () => {
      cancelled = true;
    };
  }, [key, source]);
  // Kept channels as the dish has them today (number, name); one that's gone isn't shown.
  const mineNow = useMemo(() => {
    const now = new Map(satChannels.map((c) => [c.url, c]));
    const pick = (list) => (list || []).filter((c) => !c.web).map((c) => now.get(c.url) || (c.tuner && satChannels.length ? null : c)).filter(Boolean);
    return { fav: pick(iptv.favorites), recent: pick(iptv.recent) };
  }, [satChannels, iptv.favorites, iptv.recent]);
  // The dish's are there already: shown at once, not a moment later.
  const state =
    source.id === "fav" || source.id === "recent"
      ? { status: "ok", channels: mineNow[source.id] }
      : source.channels
        ? { status: "ok", channels: source.channels }
      : loaded.key === key
        ? loaded
        : { status: "loading", channels: [] };

  useEffect(() => {
    onPlayingChange?.(playing !== null);
  }, [playing, onPlayingChange]);
  useEffect(() => () => onPlayingChange?.(false), [onPlayingChange]);

  useEffect(() => {
    if (!notice) return;
    const id = setTimeout(() => setNotice(""), 9000);
    return () => clearTimeout(id);
  }, [notice]);

  // Switch lists a moment after a chip is focused, so passing over chips is smooth.
  // enter: OK on one goes on to its channels.
  const chooseSource = (id, enter = false) => {
    clearTimeout(sourceTimer.current);
    sourceTimer.current = setTimeout(() => {
      setSourceId(id);
      if (!kids) update({ iptv: { source: id, v13: true } });
      if (enter) setTimeout(() => focusEl(document.querySelector("[data-main] [data-channel][data-nav-default]")), 80);
    }, enter ? 0 : 250);
  };

  // Search: this list plus the official channels, favourites and the big free lists.
  const [query, setQuery] = useState("");
  const [typing, setTyping] = useState(false);
  const [pool, setPool] = useState([]);
  useEffect(() => {
    if (!query) return;
    let alive = true;
    allChannels(settings)
      .then((l) => alive && setPool(l))
      .catch(() => {});
    return () => {
      alive = false;
    };
  }, [query, settings]);
  const results = useMemo(() => {
    if (!query) return null;
    const seen = new Set();
    const list = [...state.channels, ...satChannels, ...(show === "sat" ? [] : pool)].filter((c) => c.url && !c.web && !seen.has(c.url) && seen.add(c.url));
    return matchChannels(list, query, 120);
  }, [query, pool, state.channels, satChannels, show]);
  const [menuFor, setMenuFor] = useState(null); // index of the channel with the quick menu open
  const holdMenu = (iptv.holdOk || "fav") === "menu";

  const { status } = state;
  // Internet lists: without the test and hidden channels (the dish's are done already).
  const tidy = useCallback((list) => (kids ? list : visible(list, { hiddenChannels: iptv.hiddenChannels, noTest: iptv.noTest, skipDead: false })), [kids, iptv.hiddenChannels, iptv.noTest]);
  const channels = useMemo(() => tidy(results || state.channels), [tidy, results, state.channels]);
  const favUrls = useMemo(() => new Set((iptv.favorites || []).map((c) => c.url)), [iptv.favorites]);
  const current = playing !== null ? channels[playing] : null;

  const toggleFav = useCallback(
    (ch) => {
      if (!ch) return;
      update("iptv.favorites", (list = []) => (list.some((c) => c.url === ch.url) ? list.filter((c) => c.url !== ch.url) : [...list, ch]));
    },
    [update],
  );

  // mpv plays streams the built-in player can't.
  const playInMpv = useCallback(
    async (list, i) => {
      try {
        // Only what the internet player can open: the dish's channels are the tuner's.
        const net = list.filter((c) => !c.tuner);
        await playExternal(net, Math.max(0, net.indexOf(list[i])), { favs: (iptv.favorites || []).map((c) => c.url), words: playerWords(t, t(source.label)) });
        if (!kids) update("iptv.lastWatched", () => ({ url: list[i].url, name: list[i].name, ...(list[i].ua ? { ua: list[i].ua } : {}) }));
        if (!kids) update("iptv.recent", (l) => addRecent(l, list[i]));
        onPlayingChange?.(true);
      } catch (e) {
        setNotice(String(e));
      }
    },
    [onPlayingChange, iptv.favorites, source.label, t, update, kids],
  );
  useEffect(() => {
    const off = listen("player-closed", ({ error }) => {
      onPlayingChange?.(false);
      if (native) return;
      if (error) setNotice(t("This channel couldn't be played. It may be offline or not available in your country."));
      // Not while someone is in the side menu.
      if (document.activeElement?.closest("[data-sidebar]")) return;
      requestAnimationFrame(() => focusEl(document.querySelector("[data-main] [data-channel]:focus") || document.querySelector("[data-main] [data-channel]")));
    });
    return () => off.then((f) => f());
  }, [onPlayingChange, t, native]);

  // X: this channel in a small window on top of everything (X again: close).
  const togglePip = useCallback(
    async (ch) => {
      if (!isTauri()) return;
      try {
        const running = await invoke("pip_running");
        if (running && pipUrl.current === ch.url) {
          await invoke("pip_stop");
          pipUrl.current = null;
          setNotice(t("Small window closed"));
          return;
        }
        const p = settings.pip || {};
        await invoke("pip_start", { url: ch.url, title: ch.name, corner: p.corner || "br", size: p.size || 480, muted: !!p.muted, userAgent: ch.ua || null, live: true });
        pipUrl.current = ch.url;
        setNotice(t("{name} in a small window. {key} on it again closes it.", { name: ch.name, key: keyLabel("x", t) }));
      } catch (e) {
        setNotice(String(e));
      }
    },
    [settings.pip, t],
  );
  const pipUrl = useRef(null);

  // The dish's channels in the TV's tuner, with the categories for its menu.
  const playDish = useCallback(
    (list, i, label) => {
      const menu = [
        { label: t("Favourites"), channels: satChannels.filter((c) => (iptv.favorites || []).some((f) => f.url === c.url)) },
        ...sources.filter((s) => s.sat || s.mine).map((s) => ({ label: t(s.label), channels: s.channels })),
      ];
      if (playTuner(list, i, t, { every: satChannels, groups: menu, label, favs: (iptv.favorites || []).map((c) => c.url), skip: iptv.skipDead !== false })) onPlayingChange?.(true);
    },
    [satChannels, sources, iptv.favorites, iptv.skipDead, onPlayingChange, t],
  );

  // Number keys: straight to that satellite channel, like on a receiver.
  const [digits, setDigits] = useState("");
  useEffect(() => {
    if (!satChannels.length) return;
    const onKey = (e) => {
      if (!/^\d$/.test(e.key) || e.ctrlKey || e.metaKey || document.querySelector("[data-nav-scope]")) return;
      e.preventDefault();
      setDigits((d) => (d + e.key).slice(-4));
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [satChannels]);
  useEffect(() => {
    if (!digits) return;
    const id = setTimeout(() => {
      setDigits("");
      const i = satChannels.findIndex((c) => c.number === digits);
      if (i < 0) setNotice(t("There's no channel {n}", { n: digits }));
      else playDish(satChannels, i, t("Satellite"));
    }, 1500);
    return () => clearTimeout(id);
  }, [digits, satChannels, playDish, t]);

  // Blue: hide a channel. Asked twice, so a slip doesn't lose one.
  const hideAsked = useRef({ key: "", at: 0 });
  const hide = (ch, sure = false) => {
    const k = chKey(ch);
    if (!sure && (hideAsked.current.key !== k || Date.now() - hideAsked.current.at > 5000)) {
      hideAsked.current = { key: k, at: Date.now() };
      return setNotice(t("Press again to hide {name}", { name: ch.name }));
    }
    hideAsked.current = { key: "", at: 0 };
    update("iptv.hiddenChannels", (l = []) => [...l.filter((h) => h.key !== k), { key: k, name: ch.name }]);
    setNotice(t("“{name}” is hidden. Bring it back in Settings → Live TV.", { name: ch.name }));
    // The next channel takes its place.
    const at = channels.indexOf(ch);
    requestAnimationFrame(() => requestAnimationFrame(() => (channels.length > 1 ? listCtl.current?.go(at) : focusEl(document.querySelector("[data-main] [data-source-active]")))));
  };
  const favNotice = (ch) => {
    toggleFav(ch);
    setNotice(favUrls.has(ch.url) ? t("{name} removed from favourites", { name: ch.name }) : t("{name} added to favourites", { name: ch.name }));
  };
  useRemote(); // the names of the buttons follow the remote in use

  const open = (i) => {
    // A satellite channel: the TV's own tuner.
    if (channels[i]?.tuner) {
      playDish(channels, i, query ? t("Search") : t(source.label));
      return;
    }
    if (isTauri() && player === "mpv") return playInMpv(channels, i);
    setPlaying(i);
  };

  // The built-in player gave up on a channel: hand it to mpv (Automatic mode).
  const onFailed = useCallback(
    (i, reason) => {
      if (isTauri() && player === "auto") {
        setPlaying(null);
        setNotice(t("Trying the other player…") + (reason ? ` (${t(reason)})` : ""));
        playInMpv(channels, i);
        return true;
      }
      return false;
    },
    [player, channels, playInMpv, t],
  );

  // Each step on the TV's disk while the page opens, in case it never gets further (Trail.kt).
  useEffect(() => {
    if (!isAndroid() || !android().trail) return;
    android().trail(native ? "Live TV: page" : "Live TV: older page");
    let id = requestAnimationFrame(() => {
      id = requestAnimationFrame(() => android().trail("Live TV: page drawn"));
    });
    return () => cancelAnimationFrame(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // ------------------------------------------------------------- the native screen
  const [up, setUp] = useState(false);
  const upNow = useRef(false);
  const sent = useRef(new Map()); // link -> channel, for what it says about one
  const listKey = query ? "query" : key;
  const nativeSources = useMemo(
    () =>
      !native
        ? []
        : [
            ...(query ? [{ id: "query", label: `“${query}”` }] : []),
            ...sources.map((s) => ({ id: s.id || s.url, label: t(s.label || s.name), icon: { fav: "fav", recent: "recent", official: "official" }[s.id] || (s.mine ? "mine" : ""), ...(s.sat && !s.satStatus ? { channels: s.channels } : {}) })),
          ],
    [native, query, sources, t],
  );
  // When it opened last, and how often it closed again at once without anyone
  // asking. Opening it over and over keeps a TV so busy that nothing works.
  const tries = useRef({ at: 0, failed: 0 });
  const openNative = () => {
    if (tries.current.failed >= 2 || Date.now() - tries.current.at < 1500) return;
    if (upNow.current || paused || typing || document.querySelector("[data-nav-scope], [data-speed]")) return;
    upNow.current = true;
    tries.current.at = Date.now();
    onPlayingChange?.(true);
    const at = measure(dir === "rtl");
    setUp(true);
    openBrowse({
      at, ground: nativeGround(),
      settings, t, lang, dir, locale, sources: nativeSources, source: listKey, every: satChannels, proxy: currentStreamProxy(),
      groups: sources.filter((s) => s.sat || s.mine).map((s) => ({ label: t(s.label), channels: s.channels })),
      custom: custom.map((c) => ({ id: c.id, name: c.name, urls: (mySources.find((m) => m.id === `my:${c.id}`)?.channels || []).map((x) => x.url) })),
      keys: { ok: keyLabel("ok", t), hold: keyLabel("y", t) },
    });
  };
  const openLive = useRef(openNative);
  useLayoutEffect(() => {
    openLive.current = openNative;
  });
  const onEnter = useCallback(() => openLive.current(), []);
  const focusStill = () => setTimeout(() => focusEl(document.querySelector("[data-main] [data-open-live]")), 120);
  // The highlight is on the page but something was over it (a reminder, the start): open once it's gone.
  useEffect(() => {
    if (!native || up) return;
    let front = true;
    const offs = [listen("android-pause", () => (front = false)), listen("android-resume", () => (front = true))];
    // Once: after that it takes a press.
    const id = setInterval(() => {
      if (!front || document.hidden || tries.current.at || !document.activeElement?.matches("[data-open-live]")) return;
      onEnter();
    }, 700);
    return () => {
      clearInterval(id);
      offs.forEach((o) => o.then((f) => f()));
    };
  }, [native, up, onEnter]);
  // Why there's nothing in the list.
  const why = status === "error" ? t("Couldn't load channels. Check the internet connection.")
    : query ? t("No channels match “{q}”.", { q: query })
    : source.satStatus === "permission" ? `${t("Allow YousufOS to read the TV's channel list to show the satellite channels here.")}\n${keyLabel("ok", t)}: ${t("Allow")}`
    : source.satStatus ? `${t("No satellite channels yet. Connect the dish cable to the TV's SAT socket, then scan for channels (choose Satellite, then Nilesat or Arabsat).")}\n${keyLabel("ok", t)}: ${t("Scan for channels")}`
    : source.id === "fav" ? t("No favourites yet. {key} on a channel adds it (or choose “Add to favourites” while watching).", { key: keyLabel("y", t) })
    : source.id === "recent" ? t("The channels you watch show up here.") : t("No channels found.");
  // The channels of the category it's on, whenever they change.
  const told = useRef({});
  useEffect(() => {
    if (!up) return;
    for (const c of [...satChannels, ...channels]) sent.current.set(c.url, c);
    nowPlayable([...sent.current.values()]);
    const words = why;
    const list = status === "loading" && !query ? null : channels.filter((c) => !c.web);
    // Settings change often (what was watched, a favourite); the list seldom does.
    const now = `${listKey}|${words}|${list && list.map((c) => `${c.number || ""}${c.url}${c.logo ? 1 : 0}`).join()}`;
    if (told.current.list === now) return;
    told.current.list = now;
    browseList(listKey, list, words, query || !source.satStatus ? "" : source.satStatus === "permission" ? "allow" : "scan");
  }, [up, listKey, channels, status, query, why, source.satStatus, satChannels, t]);
  // More categories (the internet's lists can arrive later), logos, a hidden category.
  useEffect(() => {
    if (!up) {
      told.current = {};
      return;
    }
    const now = `${nativeSources.map((s) => `${s.id}${s.label}${s.channels?.length ?? ""}`).join()}|${satChannels.map((c) => c.url + (c.logo ? 1 : 0)).join()}`;
    const before = told.current.sources;
    told.current.sources = now;
    if (before && before !== now) browseSources(nativeSources, satChannels);
  }, [up, nativeSources, satChannels]);
  useEffect(() => {
    if (!native) return;
    const offs = [
      listen("browse-source", ({ id }) => {
        if (id === "query") return;
        setQuery("");
        setSourceId(id);
        update({ iptv: { source: id, v13: true } });
      }),
      listen("browse-hide", ({ url }) => {
        const ch = sent.current.get(url);
        if (ch) update("iptv.hiddenChannels", (l = []) => [...l.filter((h) => h.key !== chKey(ch)), { key: chKey(ch), name: ch.name }]);
      }),
      listen("browse-category", ({ url, cat, on }) => {
        const ch = sent.current.get(url);
        if (!ch) return;
        update("iptv.custom", (l = []) => l.map((x) => (x.id === cat ? inCategory(x, ch, on) : x)));
        const name = custom.find((c) => c.id === cat)?.name || "";
        android().tunerMessage(on ? t("{name} is in “{cat}” now", { name: ch.name, cat: name }) : t("{name} was taken out of “{cat}”", { name: ch.name, cat: name }));
      }),
      listen("browse-closed", ({ to }) => {
        upNow.current = false;
        setUp(false);
        onPlayingChange?.(false);
        // Into the menu: coming back opens it again. Closed by itself: that takes a press.
        if (to === "menu") tries.current.at = 0;
        if (to !== "gone") tries.current.failed = 0;
        else if (Date.now() - tries.current.at < 6000 && ++tries.current.failed >= 2) {
          // This TV won't have it: the older page from here on, in this version.
          android().trail?.("native Live TV: given up");
          update({ iptv: { nativeOff: __APP_VERSION__ } });
        }
        if (to === "search") setTyping(true);
        else if (to === "allow") android().tvPermission();
        else if (to === "scan") android().tvSetup();
        // Out of the page, like Back in any other one: to the side menu.
        else if ((to === "menu" || to === "idle") && document.activeElement?.matches("[data-open-live]")) pressKey("GoBack");
      }),
    ];
    return () => offs.forEach((o) => o.then((f) => f()));
  }, [native, update, t, custom, onPlayingChange]);
  // Another page was opened (by voice, from a phone): the native screen goes too.
  useEffect(
    () => () => {
      if (upNow.current) android().tvBrowseClose();
      upNow.current = false;
    },
    [],
  );

  const infoCtl = useRef(null);
  const listCtl = useRef(null);
  const onAt = useCallback((ch) => infoCtl.current?.set(ch), []);
  const openRef = useRef(open);
  useLayoutEffect(() => {
    openRef.current = open;
  });
  const onOpen = useCallback((i) => openRef.current(i), []);
  // The buttons that do something with the highlighted channel.
  const onKey = (e, ch, i) => {
    const k = e.key;
    if (/^[yY]$/.test(k)) {
      e.preventDefault();
      if (holdMenu) setMenuFor(i);
      else favNotice(ch);
    } else if (/^[xX]$/.test(k) && !ch.tuner && isTauri()) {
      e.preventDefault();
      togglePip(ch);
    } else if (/^Color/.test(k) && !kids) {
      // The coloured buttons work on the channel (elsewhere they open pages).
      e.preventDefault();
      if (k === "ColorRed") favNotice(ch);
      else if (k === "ColorGreen") setTyping(true);
      else if (k === "ColorYellow") setMenuFor(i);
      else hide(ch);
    }
  };
  // Back from the channels goes to the categories first.
  const listBox = useRef(null);
  useLayoutEffect(() => {
    const el = listBox.current;
    if (!el) return;
    const onBack = (e) => {
      e.preventDefault();
      focusEl(document.querySelector("[data-main] [data-source-active]"));
    };
    el.addEventListener("nav-back", onBack);
    return () => el.removeEventListener("nav-back", onBack);
  });
  const empty = status === "ok" && channels.length === 0;
  const ITEM = "focus-row flex w-full items-center gap-[0.8rem] rounded-[0.9rem] px-[1.1rem] py-[0.72rem] text-start text-[1.25rem] font-semibold";

  const entry = typing && (
    <TextEntry
      title={t("Search channels")}
      hint={t("Any part of the name works, even with a typo")}
      value={query}
      layout="text"
      saveLabel={t("Search")}
      onSave={(v) => {
        setQuery(v.trim());
        setTyping(false);
        if (native) focusStill();
        else setTimeout(() => focusEl(document.querySelector("[data-main] [data-channel]")), 120);
      }}
      onClose={() => {
        setTyping(false);
        if (native) focusStill();
      }}
    />
  );
  const first = channels.filter((c) => !c.web).slice(0, 14);
  if (native)
    return (
      <>
        <Still title={t("Live TV")} sources={[{ id: "", label: t("Search"), icon: "search" }, ...nativeSources.slice(0, 13)]} active={listKey} label={query ? `“${query}”` : t(source.label || source.name)} total={channels.length} channels={first}
          favs={favUrls} note={channels.length ? "" : status === "loading" && !query ? t("Loading channels…") : why} clock24={settings.clock24}
          keys={[`${keyLabel("ok", t)}: ${t("Watch")}`, `${keyLabel("y", t)}: ${t(holdMenu ? "Options" : "Favourite")}`]} onOpen={onEnter} />
        {entry}
      </>
    );
  return (
    <div data-keep={query || playing !== null || menuFor !== null ? "no" : undefined} className="flex h-full gap-[2.4rem] pb-[2.4rem] ps-[9rem] pe-[3.4rem] pt-[3.5rem]">
      {/* The channels come first for the highlight; the order on screen is set by "order". */}
      <div ref={listBox} data-nav-trap="y" data-nav-enter className="order-2 flex min-w-0 flex-1 flex-col">
        <div className="flex h-[3.4rem] shrink-0 items-center justify-between gap-[1.4rem] px-[1.7rem] text-[1.15rem] text-ink-dim">
          <span dir="auto" data-notice={notice ? "" : undefined} className={`truncate ${notice ? "font-semibold text-accent" : ""}`}>{notice || (query ? `“${query}”` : t(source.label || source.name))}</span>
          {(status === "ok" || query) && channels.length > 0 && <span className="tabular shrink-0">{channels.length}</span>}
        </div>
        <div className="mt-[0.6rem] min-h-0 flex-1">
          {status === "loading" && (
            <div className="flex items-center gap-[0.8rem] px-[1.7rem] text-[1.2rem] text-ink-dim">
              <LoaderCircle className="h-[1.6rem] w-[1.6rem] animate-spin" /> {t("Loading channels…")}
            </div>
          )}
          {status === "error" && <div className="px-[1.7rem] text-[1.2rem] text-ink-dim">{t("Couldn't load channels. Check the internet connection.")}</div>}
          {empty && !query && source.satStatus && (
            <div className="max-w-[56rem] px-[1.7rem] text-[1.2rem] leading-relaxed text-ink-dim">
              <p>{source.satStatus === "permission" ? t("Allow YousufOS to read the TV's channel list to show the satellite channels here.") : t("No satellite channels yet. Connect the dish cable to the TV's SAT socket, then scan for channels (choose Satellite, then Nilesat or Arabsat).")}</p>
              <button data-nav data-nav-default onClick={() => (source.satStatus === "permission" ? android().tvPermission() : android().tvSetup())} className="focus-row mt-[1rem] rounded-full bg-accent px-[1.6rem] py-[0.7rem] text-[1.1rem] font-semibold text-on-accent">
                {source.satStatus === "permission" ? t("Allow") : t("Scan for channels")}
              </button>
            </div>
          )}
          {empty && (query || !source.satStatus) && (
            <div className="px-[1.7rem] text-[1.2rem] leading-relaxed text-ink-dim">
              {query
                ? t("No channels match “{q}”.", { q: query })
                : source.id === "fav"
                  ? t("No favourites yet. {key} on a channel adds it (or choose “Add to favourites” while watching).", { key: keyLabel("y", t) })
                  : source.id === "recent"
                    ? t("The channels you watch show up here.")
                    : t("No channels found.")}
            </div>
          )}
          {status === "ok" && channels.length > 0 && <ChannelList key={`${key}|${query}`} channels={channels} favs={favUrls} listRef={listCtl} onAt={onAt} onOpen={onOpen} onKey={onKey} />}
        </div>
      </div>

      <div data-nav-trap="y" data-nav-enter className="order-1 flex w-[18.5rem] shrink-0 flex-col">
        <h1 className="h-[3.4rem] shrink-0 px-[1.1rem] text-[2.4rem] font-bold leading-[3.2rem] tracking-tight">{t("Live TV")}</h1>
        <div className="no-scrollbar mt-[0.6rem] min-h-0 flex-1 space-y-[0.15rem] overflow-y-auto">
          <button data-nav onClick={() => setTyping(true)} className={`${ITEM} ${query ? "bg-accent/20 text-accent" : "text-ink-dim"}`}>
            <Search className="h-[1.3rem] w-[1.3rem] shrink-0" /><span dir="auto" className="truncate">{query || t("Search")}</span>
          </button>
          {query && <button data-nav onClick={() => setQuery("")} className={`${ITEM} text-ink-dim`}><X className="h-[1.3rem] w-[1.3rem] shrink-0" />{t("Clear search")}</button>}
          {sources.map((s) => {
            const id = s.id || s.url;
            const active = id === sourceId;
            const Icon = { fav: Heart, recent: History, official: Radio }[s.id] || (s.mine ? FolderHeart : null);
            return (
              <button
                key={id}
                data-nav
                data-source-active={(active && !query) || undefined}
                data-nav-default={(active && !query) || undefined}
                onFocus={() => !query && chooseSource(id)}
                onClick={() => {
                  setQuery("");
                  chooseSource(id, true);
                }}
                onKeyDown={(e) => {
                  // Hold OK (Y): take this category out of the list.
                  if ((e.key !== "y" && e.key !== "Y") || !hideKey(s)) return;
                  e.preventDefault();
                  clearTimeout(sourceTimer.current);
                  update("iptv.hidden", (l = []) => [...new Set([...l, hideKey(s)])]);
                  setNotice(t("“{name}” is hidden. Bring it back in Settings → Live TV.", { name: t(s.label) }));
                  requestAnimationFrame(() => focusDefault());
                }}
                className={`${ITEM} ${active && !query ? "bg-accent/20 text-accent" : "text-ink-dim"}`}
              >
                {Icon && <Icon className="h-[1.3rem] w-[1.3rem] shrink-0" />}<span dir="auto" className="truncate">{t(s.label || s.name)}</span>
              </button>
            );
          })}
          {!kids && show !== "sat" && catalogStatus !== "ok" && (
            <div className="flex items-center gap-[0.6rem] px-[1.1rem] py-[0.6rem] text-[1rem] text-ink-faint">
              {catalogStatus === "loading" && <LoaderCircle className="h-[1.1rem] w-[1.1rem] shrink-0 animate-spin" />}
              {catalogStatus === "loading" ? t("Loading channel lists…") : t("Couldn't load the channel lists. Check the internet connection.")}
            </div>
          )}
        </div>
      </div>

      <div className="order-3 w-[31rem] shrink-0 ps-[2.4rem] pt-[0.4rem]">
        {status === "ok" && channels.length > 0 && (
          <ChannelInfo infoRef={infoCtl} preview={kids ? "off" : iptv.preview || "picture"} paused={paused} clock24={settings.clock24}
            okLabel={`${keyLabel("ok", t)}: ${t("Watch")}`} holdLabel={`${keyLabel("y", t)}: ${holdMenu ? t("Options") : t("Favourite")}`} />
        )}
      </div>

      {digits && <div className="glass-strong tabular fixed end-[3rem] top-[3rem] z-[70] rounded-[1.2rem] px-[2rem] py-[1rem] text-[3rem] font-bold text-accent">{digits}</div>}

      {entry}
      {menuFor !== null && channels[menuFor] && (
        <ChannelMenu
          ch={channels[menuFor]}
          custom={custom}
          onHide={() => {
            const ch = channels[menuFor];
            setMenuFor(null);
            hide(ch, true);
          }}
          onCategory={(c, on) => {
            const ch = channels[menuFor];
            update("iptv.custom", (l = []) => l.map((x) => (x.id === c.id ? inCategory(x, ch, on) : x)));
            setMenuFor(null);
            setNotice(on ? t("{name} is in “{cat}” now", { name: ch.name, cat: c.name }) : t("{name} was taken out of “{cat}”", { name: ch.name, cat: c.name }));
          }}
          isFav={favUrls.has(channels[menuFor].url)}
          onClose={() => setMenuFor(null)}
          onPlay={() => {
            const i = menuFor;
            setMenuFor(null);
            open(i);
          }}
          onFav={() => {
            toggleFav(channels[menuFor]);
            setMenuFor(null);
          }}
          onPip={() => {
            togglePip(channels[menuFor]);
            setMenuFor(null);
          }}
          onRecord={(minutes) => {
            const ch = channels[menuFor];
            setMenuFor(null);
            invoke("record_start", { url: ch.url, name: ch.name, minutes, userAgent: ch.ua || null })
              .then(() => setNotice(t("Recording {name} for {n} minutes. Find it in the Videos folder (YousufOS → Recordings) or on the phone remote's page.", { name: ch.name, n: minutes })))
              .catch((e) => setNotice(String(e?.message || e)));
          }}
        />
      )}
      {current && (
        <Page
          name="player"
          channels={channels}
          index={playing}
          onIndex={setPlaying}
          onClose={() => setPlaying(null)}
          onFailed={onFailed}
          isFav={favUrls.has(current.url)}
          onToggleFav={() => toggleFav(current)}
          paused={paused}
        />
      )}
    </div>
  );
}

export default memo(LiveTV);
