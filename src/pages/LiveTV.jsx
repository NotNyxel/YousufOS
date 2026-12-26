import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { CheckCircle2, Circle, CircleDot, EyeOff, FolderHeart, Heart, LoaderCircle, PictureInPicture2, Play, Radio, SatelliteDish, Search, TvMinimal, X } from "lucide-react";
import TextEntry from "../components/TextEntry";
import Sheet from "../components/Sheet";
import Page from "../components/Page";
import GuideList from "../layouts/GuideList";
import { allChannels, matchChannels, normalize } from "../lib/channels";
import { OFFICIAL, SOURCES, loadSource } from "../lib/iptv";
import { DEFAULT_REGIONS, loadCatalog } from "../lib/catalog";
import { satLabel, satelliteChannels, satelliteGroups } from "../lib/satellite";
import { addRecent, chKey, customChannels, visible } from "../lib/tv-tidy";
import { formatTime } from "../lib/prayer";
import { hasTuner, playTuner, playerWords, tunerChannels } from "../lib/tuner";
import { focusDefault, focusEl } from "../lib/nav";
import { android, invoke, isAndroid, isTauri, listen, playExternal } from "../lib/platform";
import { keyLabel, useRemote } from "../lib/remote";
import { useI18n } from "../lib/settings-store";

// Hold OK (TV remote) / Y (controller) on a channel: what to do with it.
function ChannelMenu({ ch, now, isFav, custom, onPlay, onFav, onPip, onRecord, onHide, onCategory, onClose }) {
  const { t, locale } = useI18n();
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

function ChannelCard({ ch, now, onOpen, isDefault, isFav, onFav, onPip }) {
  const { t } = useI18n();
  return (
    <button
      data-nav
      data-nav-default={isDefault || undefined}
      data-channel
      onClick={onOpen}
      onKeyDown={(e) => {
        if (e.key === "y" || e.key === "Y") {
          e.preventDefault();
          onFav();
        } else if ((e.key === "x" || e.key === "X") && onPip && !ch.tuner) {
          e.preventDefault();
          onPip();
        }
      }}
      className="group glass relative flex flex-col items-stretch overflow-hidden rounded-[1.1rem] text-start transition-transform duration-200 focus:z-10 focus:scale-[1.07] focus:ring-[0.2rem] focus:ring-ink"
    >
      <div className={`flex h-[7.5rem] items-center justify-center px-[1rem] ${ch.light ? "bg-white/85" : "bg-black/25"}`}>
        {ch.logo ? (
          <img src={ch.logo} alt="" loading="lazy" className="max-h-[5.5rem] max-w-[85%] object-contain" onError={(e) => (e.currentTarget.style.display = "none")} />
        ) : ch.radio ? (
          <Radio className="h-[2.4rem] w-[2.4rem] text-ink-faint" />
        ) : (
          <TvMinimal className="h-[2.4rem] w-[2.4rem] text-ink-faint" />
        )}
      </div>
      <div className="px-[0.9rem] py-[0.6rem]">
        <div className="truncate text-[1rem] font-semibold">{ch.name}</div>
        <div className="truncate text-[0.8rem] text-ink-faint">{now?.now ? `${ch.number ? ch.number + " · " : ""}${now.now}` : ch.tuner ? (ch.number ? `${ch.number} · ${t("Satellite")}` : t("Satellite")) : ch.group ? t(ch.group) : " "}</div>
      </div>
      {isFav && <Heart className="absolute end-[0.6rem] top-[0.6rem] h-[1.1rem] w-[1.1rem] fill-red-400 text-red-400" />}
    </button>
  );
}

// What hides a chip: "kids" for both the satellite's and the internet's Kids (null: always shown).
const hideKey = (s) => (s.id && s.id !== "sat:all" && /^(sat|type|country|language):/.test(s.id) ? s.id.slice(s.id.indexOf(":") + 1) : null);

const FIRST_CARDS = 48;

function LiveTV({ settings, update, paused, onPlayingChange, kids = false }) {
  const { t, lang } = useI18n();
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
    if (source.id === "fav") return;
    let cancelled = false;
    loadSource(source)
      .then((channels) => !cancelled && setLoaded({ key, status: "ok", channels }))
      .catch(() => !cancelled && setLoaded({ key, status: "error", channels: [] }));
    return () => {
      cancelled = true;
    };
  }, [key, source]);
  const state =
    source.id === "fav"
      ? { status: "ok", channels: (iptv.favorites || []).filter((c) => !c.web) }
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
  const chooseSource = (id) => {
    clearTimeout(sourceTimer.current);
    sourceTimer.current = setTimeout(() => {
      setSourceId(id);
      if (!kids) update({ iptv: { source: id, v13: true } });
    }, 250);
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
  const favUrls = new Set((iptv.favorites || []).map((c) => c.url));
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
      if (error) setNotice(t("This channel couldn't be played. It may be offline or not available in your country."));
      // Not while someone is in the side menu.
      if (document.activeElement?.closest("[data-sidebar]")) return;
      requestAnimationFrame(() => focusEl(document.querySelector("[data-main] [data-channel]:focus") || document.querySelector("[data-main] [data-channel]")));
    });
    return () => off.then((f) => f());
  }, [onPlayingChange, t]);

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

  // What's on now, for the satellite cards on screen (when the broadcaster sends it).
  const [programs, setPrograms] = useState({});
  useEffect(() => {
    if (!hasTuner()) return;
    const off = listen("tv-programs", (p) => setPrograms((old) => ({ ...old, ...p })));
    return () => {
      off.then((f) => f());
    };
  }, []);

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

  // Cards are added as you go down: hundreds at once freeze a TV for seconds.
  const listKey = `${key}|${query}`;
  const [grown, setGrown] = useState({ list: "", n: FIRST_CARDS });
  const cardCount = grown.list === listKey ? grown.n : FIRST_CARDS;
  const growTo = (n) => {
    if (n > cardCount && cardCount < channels.length) setGrown({ list: listKey, n: Math.min(channels.length, n) });
  };

  const shownIds = useMemo(() => channels.slice(0, cardCount).filter((c) => c.tuner && !c.radio).map((c) => c.tuner.id).join(","), [channels, cardCount]);
  useEffect(() => {
    if (!shownIds || !android().tvPrograms) return;
    const ask = () => !document.hidden && android().tvPrograms(`[${shownIds}]`);
    ask();
    const id = setInterval(ask, 5 * 60000);
    return () => clearInterval(id);
  }, [shownIds]);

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
    requestAnimationFrame(() => requestAnimationFrame(() => {
      const cards = document.querySelectorAll("[data-main] [data-channel]");
      focusEl(cards[Math.min(at, cards.length - 1)] || document.querySelector("[data-main] [data-source-active]"));
    }));
  };
  const favNotice = (ch) => {
    toggleFav(ch);
    setNotice(favUrls.has(ch.url) ? t("{name} removed from favourites", { name: ch.name }) : t("{name} added to favourites", { name: ch.name }));
  };
  const remote = useRemote();
  const colours = isAndroid() && remote.color && !kids;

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

  // Back from the channel grid goes to the list chips first.
  const grid = useRef(null);
  useLayoutEffect(() => {
    const el = grid.current;
    if (!el) return;
    const onBack = (e) => {
      e.preventDefault();
      focusEl(document.querySelector("[data-main] [data-source-active]"));
    };
    el.addEventListener("nav-back", onBack);
    return () => el.removeEventListener("nav-back", onBack);
  });

  return (
    <div data-keep={query || playing !== null || menuFor !== null ? "no" : undefined} className="flex h-full flex-col pb-[2rem] ps-[9rem] pe-[4rem] pt-[3.5rem]">
      <div className="flex items-end justify-between">
        <div>
          <h1 className="text-[2.6rem] font-bold tracking-tight">{t("Live TV")}</h1>
          <p className="mt-[0.3rem] text-[1.1rem] text-ink-dim">
            {source.sat
              ? t("From your satellite dish, through the TV's own tuner. ▲ ▼ change channel while watching.")
              : source.id === "official"
              ? t("Live streams straight from the broadcasters. ▲ ▼ change channel while watching.")
              : t("Free channels from around the world. Some may be offline at times.")}
          </p>
        </div>
        {(status === "ok" || query) && <div className="text-[1.05rem] text-ink-faint">{t("{n} channels", { n: channels.length })}</div>}
      </div>

      {/* Many chips (countries, languages): one row that scrolls sideways. */}
      <div className={`mt-[1.4rem] flex gap-[0.6rem] ${sources.length > 16 ? "no-scrollbar -mx-[0.6rem] overflow-x-auto px-[0.6rem] py-[0.5rem] [&>*]:shrink-0" : "flex-wrap"}`}>
        <button
          data-nav
          onClick={() => setTyping(true)}
          className={`focus-row flex items-center gap-[0.5rem] rounded-full px-[1.3rem] py-[0.6rem] text-[1.05rem] font-semibold ${query ? "bg-accent text-on-accent" : "glass text-ink-dim"}`}
        >
          <Search className="h-[1.1rem] w-[1.1rem]" />
          {query ? `“${query}”` : t("Search")}
        </button>
        {query && (
          <button data-nav onClick={() => setQuery("")} aria-label={t("Clear search")} className="focus-row flex items-center rounded-full px-[0.9rem] py-[0.6rem] glass text-ink-dim">
            <X className="h-[1.1rem] w-[1.1rem]" />
          </button>
        )}
        {sources.map((s) => {
          const id = s.id || s.url;
          const active = id === sourceId;
          return (
            <button
              key={id}
              data-nav
              data-source-active={(active && !query) || undefined}
              data-nav-default={(active && status !== "ok") || (active && channels.length === 0) || undefined}
              onFocus={() => {
                if (query) return;
                chooseSource(id);
              }}
              onClick={() => {
                setQuery("");
                chooseSource(id);
              }}
              onKeyDown={(e) => {
                // Hold OK (Y): take this category out of the row.
                if ((e.key !== "y" && e.key !== "Y") || !hideKey(s)) return;
                e.preventDefault();
                clearTimeout(sourceTimer.current);
                update("iptv.hidden", (l = []) => [...new Set([...l, hideKey(s)])]);
                setNotice(t("“{name}” is hidden. Bring it back in Settings → Live TV.", { name: t(s.label) }));
                requestAnimationFrame(() => focusDefault());
              }}
              className={`focus-row flex items-center gap-[0.5rem] rounded-full px-[1.3rem] py-[0.6rem] text-[1.05rem] font-semibold ${active ? "bg-accent text-on-accent" : "glass text-ink-dim"}`}
            >
              {s.id === "fav" && <Heart className="h-[1.1rem] w-[1.1rem]" />}
              {s.id === "official" && <Radio className="h-[1.1rem] w-[1.1rem]" />}
              {s.mine && <FolderHeart className="h-[1.1rem] w-[1.1rem]" />}
              {s.sat && <SatelliteDish className="h-[1.1rem] w-[1.1rem]" />}
              {t(s.label)}
            </button>
          );
        })}
        {!kids && show !== "sat" && catalogStatus !== "ok" && (
          <div className="flex items-center gap-[0.5rem] px-[0.8rem] py-[0.6rem] text-[1rem] text-ink-faint">
            {catalogStatus === "loading" ? <LoaderCircle className="h-[1.1rem] w-[1.1rem] animate-spin" /> : null}
            {catalogStatus === "loading" ? t("Loading channel lists…") : t("Couldn't load the channel lists. Check the internet connection.")}
          </div>
        )}
      </div>

      {notice && <div className="mt-[1rem] rounded-[0.9rem] bg-black/70 px-[1.1rem] py-[0.7rem] text-[1.05rem] text-accent">{notice}</div>}

      <div
        ref={grid}
        onFocus={(e) => {
          if (!e.target.matches?.("[data-channel]")) return;
          const at = [...grid.current.querySelectorAll("[data-channel]")].indexOf(e.target);
          if (at > cardCount - 25) growTo(cardCount + 48);
        }}
        onScroll={(e) => {
          const g = e.currentTarget;
          if (g.scrollTop + g.clientHeight * 2 > g.scrollHeight) growTo(cardCount + 48);
        }}
        onKeyDown={(e) => {
          if (e.defaultPrevented) return;
          // The coloured buttons work on the channel (elsewhere they open pages).
          const on = [...grid.current.querySelectorAll("[data-channel]")].indexOf(document.activeElement);
          if (on >= 0 && !kids && /^Color/.test(e.key)) {
            e.preventDefault();
            if (e.key === "ColorRed") favNotice(channels[on]);
            else if (e.key === "ColorGreen") setTyping(true);
            else if (e.key === "ColorYellow") setMenuFor(on);
            else hide(channels[on]);
            return;
          }
          // P+ / P-: a screenful of channels up or down (elsewhere they switch pages).
          if (e.key !== "PageUp" && e.key !== "PageDown") return;
          const cards = [...grid.current.querySelectorAll("[data-channel]")];
          const at = cards.indexOf(document.activeElement);
          if (at < 0) return;
          e.preventDefault();
          focusEl(cards[Math.max(0, Math.min(cards.length - 1, at + (e.key === "PageDown" ? 18 : -18)))]);
        }}
        className="mt-[1.6rem] min-h-0 flex-1 overflow-y-auto px-[0.6rem] pb-[1rem] pt-[0.4rem]">
        {status === "loading" && (
          <div className="flex items-center gap-[0.8rem] text-[1.2rem] text-ink-dim">
            <LoaderCircle className="h-[1.6rem] w-[1.6rem] animate-spin" /> {t("Loading channels…")}
          </div>
        )}
        {status === "error" && <div className="text-[1.2rem] text-ink-dim">{t("Couldn't load channels. Check the internet connection.")}</div>}
        {status === "ok" && channels.length === 0 && !query && source.satStatus && (
          <div className="max-w-[56rem] text-[1.2rem] leading-relaxed text-ink-dim">
            {source.satStatus === "permission" ? (
              <>
                <p>{t("Allow YousufOS to read the TV's channel list to show the satellite channels here.")}</p>
                <button data-nav data-nav-default onClick={() => android().tvPermission()} className="focus-row mt-[1rem] rounded-full bg-accent px-[1.6rem] py-[0.7rem] text-[1.1rem] font-semibold text-on-accent">
                  {t("Allow")}
                </button>
              </>
            ) : (
              <>
                <p>{t("No satellite channels yet. Connect the dish cable to the TV's SAT socket, then scan for channels (choose Satellite, then Nilesat or Arabsat).")}</p>
                <button data-nav data-nav-default onClick={() => android().tvSetup()} className="focus-row mt-[1rem] rounded-full bg-accent px-[1.6rem] py-[0.7rem] text-[1.1rem] font-semibold text-on-accent">
                  {t("Scan for channels")}
                </button>
              </>
            )}
          </div>
        )}
        {status === "ok" && channels.length === 0 && (query || !source.satStatus) && (
          <div className="text-[1.2rem] text-ink-dim">
            {query
              ? t("No channels match “{q}”.", { q: query })
              : source.id === "fav"
                ? t("No favourites yet. {key} on a channel adds it (or choose “Add to favourites” while watching).", { key: keyLabel("y", t) })
                : t("No channels found.")}
          </div>
        )}
        {iptv.view === "list" && status === "ok" && channels.length > 0 && (
          <GuideList className="glass-strong h-full rounded-[1.4rem] py-[0.7rem]" channels={channels} favs={favUrls} clock24={settings.clock24} onPlay={(ch, i) => open(i)}
            onKey={(e, ch, i) => {
              if (e.key === "y" || e.key === "Y") {
                e.preventDefault();
                if (holdMenu) setMenuFor(i);
                else favNotice(ch);
              } else if ((e.key === "x" || e.key === "X") && !ch.tuner) {
                e.preventDefault();
                togglePip(ch);
              }
            }} />
        )}
        <div className="grid grid-cols-6 gap-[1.1rem]">
          {(iptv.view === "list" ? [] : channels).slice(0, cardCount).map((ch, i) => (
            <ChannelCard
              key={ch.url}
              ch={ch}
              now={ch.tuner && programs[ch.tuner.id]}
              isDefault={i === 0}
              isFav={favUrls.has(ch.url)}
              onFav={() => {
                if (holdMenu) return setMenuFor(i);
                favNotice(ch);
              }}
              onOpen={() => open(i)}
              onPip={() => togglePip(ch)}
            />
          ))}
        </div>
        {status === "ok" && channels.length > 0 && iptv.view !== "list" && (
          <div className="mt-[1.4rem] text-[0.95rem] text-ink-faint">
            {holdMenu ? t("{key} on a channel: more options", { key: keyLabel("y", t) }) : t("{key} on a channel: add or remove a favourite", { key: keyLabel("y", t) })}
            {isTauri() && " · " + t("{key}: small window", { key: keyLabel("x", t) })}
          </div>
        )}
      </div>

      {colours && status === "ok" && channels.length > 0 && (
        <div className="flex items-center gap-[2rem] px-[0.6rem] pt-[0.7rem] text-[1.05rem] font-semibold text-ink-dim">
          {[["#e05252", t("Favourite")], ["#4cb86a", t("Search")], ["#e8c23a", t("Options")], ["#4a90e2", t("Hide")]].map(([c, label]) => (
            <span key={c} className="flex items-center gap-[0.6rem]"><i className="h-[0.7rem] w-[1.5rem] rounded-full" style={{ background: c }} />{label}</span>
          ))}
        </div>
      )}

      {digits && <div className="glass-strong tabular fixed end-[3rem] top-[3rem] z-[70] rounded-[1.2rem] px-[2rem] py-[1rem] text-[3rem] font-bold text-accent">{digits}</div>}

      {typing && (
        <TextEntry
          title={t("Search channels")}
          hint={t("Any part of the name works, even with a typo")}
          value={query}
          layout="text"
          saveLabel={t("Search")}
          onSave={(v) => {
            setQuery(v.trim());
            setTyping(false);
            requestAnimationFrame(() => focusEl(document.querySelector("[data-main] [data-channel]")));
          }}
          onClose={() => setTyping(false)}
        />
      )}
      {menuFor !== null && channels[menuFor] && (
        <ChannelMenu
          ch={channels[menuFor]}
          now={channels[menuFor].tuner && programs[channels[menuFor].tuner.id]}
          custom={custom}
          onHide={() => {
            const ch = channels[menuFor];
            setMenuFor(null);
            hide(ch, true);
          }}
          onCategory={(c, on) => {
            const ch = channels[menuFor];
            const key = chKey(ch);
            const keep = { name: ch.name, url: ch.url, logo: ch.logo || "", ...(ch.ua ? { ua: ch.ua } : {}), ...(ch.tuner ? { tuner: ch.tuner } : {}) };
            update("iptv.custom", (l = []) => l.map((x) => (x.id !== c.id ? x : { ...x, channels: [...(x.channels || []).filter((y) => y.key !== key), ...(on ? [{ key, ch: keep }] : [])] })));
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
