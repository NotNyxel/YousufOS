import { Activity, lazy, memo, Suspense, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import Background from "./components/Background";
import Sidebar from "./components/Sidebar";
import TopNav from "./layouts/TopNav";
import { LAYOUTS, layoutOf } from "./layouts";
import NewsTicker from "./components/NewsTicker";
import Screensaver from "./components/Screensaver";
import AdhanOverlay from "./components/AdhanOverlay";
import LaunchSplash from "./components/LaunchSplash";
import Home from "./pages/Home";
import Page from "./components/Page";
import { loadAhead, loadPage } from "./lib/pages";
import NowReciting from "./quran/NowReciting";
import { pause as pauseRecitation, useRecitation } from "./quran/audio";
import { indexOf, loadQuran } from "./quran/data";
import { ramadanInfo, IFTAR_DUA, QADR_DUA, SUHOOR_HADITH } from "./lib/ramadan";
import { KIDS_PAGES, kidsAllowsApp, kidsLock, today as todayKey } from "./lib/kids";
import KidsLock from "./components/KidsLock";
import PinPad from "./components/PinPad";
import { SleepMenu, SleepScreen, SleepWarning } from "./components/SleepTimer";
import DoorbellBanner from "./components/DoorbellBanner";
import { popupCamera, snapshot as cameraSnapshot, useDoorbell, watchCamera } from "./lib/cameras";
import { normalizeServer } from "./jellyfin/api";
import MorningScreen from "./components/MorningScreen";
import { useAdminBridge, useAdminServer, useRecordingScheduler } from "./lib/admin-bridge";
import { notifyPhones } from "./lib/notify";
import { CURRENT, showUpdateHelp } from "./lib/updates";
import { lookForUpdate, startUpdate } from "./lib/update-store";
import UpdateHelp from "./components/UpdateHelp";
import PcHelp from "./components/PcHelp";
import { usePcControls } from "./lib/pc-controls";
import SimpleHome from "./components/SimpleHome";
import FamilyBoard from "./components/FamilyBoard";
import MatchSoon from "./components/MatchSoon";
import { createAsk } from "./lib/ask-run";
import { birthdays } from "./lib/board";
import { useCounting, zapped } from "./fun/stats";
import { useFamily, whenWords } from "./lib/family";
import { dueMatches, matchName, usualChannel } from "./lib/matches";
import ReportBug from "./components/ReportBug";
import { findAnswer, freezeClip, step, useClips, lastHang } from "./lib/help";
import { inFront, panelActions, watchChannel } from "./lib/panel-actions";
import SettingsLocked from "./components/SettingsLocked";
import NoteOverlay from "./components/NoteOverlay";
import { dueNotes, isPast, nextNotes } from "./lib/notes";
import { useTunerEvents } from "./lib/tuner-events";
import { playAtStart } from "./lib/simple";
import { useSettings } from "./lib/settings-store";
import { applyFonts } from "./lib/fonts";
import { startAmbient, stopAmbient, setAmbientVolume } from "./lib/ambient";
import { formatCountdown, formatTime } from "./lib/prayer";
import { useNow } from "./lib/useNow";
import { ADHAN_PRAYERS, prayerSchedule } from "./lib/prayer";
import { pickWallpapers } from "./lib/wallpapers";
import { loadWorldCatalog, mixedPhotos, worldPhotos } from "./lib/worldWallpapers";
import { focusDefault, focusEl, pressKey, restoreMain, useGamepad, useSpatialNav } from "./lib/nav";
import { android, closeApp, invoke, isAndroid, isTauri, launchApp, listImages, listen, playExternal, playedAt, playedChannel, playerCommand, system } from "./lib/platform";
import { androidAppList, openAndroidApp, useAndroidApps } from "./lib/android-apps";
import { useLiveProxy } from "./lib/live-proxy";
import { appOpensInside } from "./lib/apps";
import VolumeHud from "./components/VolumeHud";
import { detectLocation } from "./lib/location";
import { onColor } from "./lib/color";
import { nativeLive } from "./lib/tuner";
import { falconAll, falconOn, useFalcon } from "./lib/falcon";
import { NESTED, nestHush, nestOn, nestRead, useNest } from "./lib/nest";
import { nestDo } from "./lib/nest-do";
import { useBackdrop } from "./lib/backdrop";
import { applyTheme, themeOf } from "./lib/themes";
import ReminderBanner from "./components/ReminderBanner";
import { ISTIGHFAR, TAKBIR, eidToday, isQuietTime, playChime, takbirPeriod } from "./lib/reminders";

const Fun = lazy(() => import("./fun/Fun"));
const Sky = lazy(() => import("./fun/Sky"));
const Pet = lazy(() => import("./fun/Pet"));
const Intro = lazy(() => import("./fun/Intro"));
const SpeedRun = lazy(() => import("./components/SpeedRun"));
const SharedView = lazy(() => import("./components/SharedView"));
const DEFAULT_IMAGE_DIR = "~/Pictures/YousufOS";
// Red, green, yellow and blue on the TV remote.
const COLOR_PAGES = { ColorRed: "livetv", ColorGreen: "quran", ColorYellow: "prayer", ColorBlue: "apps" };

// Pages a Simple mode button can open.
const SIMPLE_PAGES = ["home", "quran", "prayer"];
// Android key codes that can never be set up: arrows, OK, Back, Home, numbers, volume, power.
const FIXED_KEYS = /^k(3|4|[7-9]|1\d|2[0-6]|66|160|164|177)$/;
// Ctrl+1, Ctrl+2... on a PC.
const PC_PAGES = ["home", "livetv", "apps", "games", "prayer", "quran", "cameras", "news", "settings"];

const KEEP = ["home", "livetv", "apps", "prayer", "quran", "settings"];
/** What's inside is drawn again only while it's showing. */
const Still = memo(({ children }) => children, (_, next) => !next.on);

export default function App() {
  const { settings, update, replace, accent, apps: catalogApps, loaded, i18n } = useSettings();
  // Live TV through another country when set up (docs/live-tv-proxy.md).
  const liveProxy = useLiveProxy(settings.iptv, settings.location.country);
  // Android TV: the TV's own apps (known ones keep YousufOS's logos).
  const androidInstalled = useAndroidApps();
  const { apps: allApps, more: moreApps } = useMemo(
    () => (isAndroid() ? androidAppList(catalogApps, androidInstalled) : { apps: catalogApps, more: [] }),
    [catalogApps, androidInstalled],
  );
  // ---- Kids profile: only the apps, pages and time a parent allowed --------
  const kids = settings.kids || {};
  const kidsOn = !!kids.active;
  // Simple mode: a few big buttons instead of the whole interface (not in the Kids profile).
  const simpleOn = !!settings.simple?.active && !kidsOn;
  const kidsAccount = kidsOn && kids.jellyfin ? (settings.jellyfin?.accounts || []).find((a) => a.userId === kids.jellyfin) || null : null;
  const kidsMay = useCallback((a) => kidsAllowsApp(kids, a) || (a.id === "jellyfin" && !!kidsAccount), [kids, kidsAccount]);
  const apps = useMemo(() => (kidsOn ? allApps.filter(kidsMay) : allApps), [kidsOn, allApps, kidsMay]);
  const kidsPages = useMemo(
    () => KIDS_PAGES.filter((p) => (p === "livetv" ? kids.tv !== false : p === "games" ? kids.games !== false : p === "quran" ? kids.quran !== false : true)),
    [kids.tv, kids.games, kids.quran],
  );
  const [kidsPin, setKidsPin] = useState(false);
  // Jellyfin in the Kids profile signs in as the child's account only.
  const jfSettings = useMemo(
    () => (kidsOn ? { ...settings, jellyfin: { ...settings.jellyfin, auth: kidsAccount, accounts: kidsAccount ? [kidsAccount] : [], askProfile: false } } : settings),
    [kidsOn, kidsAccount, settings],
  );
  const { t } = i18n;
  // How it looks: the home screen and the way around (not in Simple mode).
  // (The Kids profile needs a menu: that's where a parent leaves it.)
  const chosen = layoutOf(settings.layout);
  const layout = kidsOn && chosen.nav === "none" ? layoutOf("classic") : chosen;
  // Checks run every 5 s; pages only re-render when the minute changes.
  const now = useNow(5000);
  const [page, setPage] = useState("home");
  const [section, setSection] = useState("appearance");
  const [screensaver, setScreensaver] = useState(null);
  const [adhan, setAdhan] = useState(null);
  const [notes, setNotes] = useState([]); // waiting for OK, the first one showing
  // First-time setup, on a new installation.
  const setupOpen = loaded && settings.setup?.done === false && !kidsOn;
  const [launching, setLaunching] = useState(null);
  const [appOpen, setAppOpen] = useState(false);
  const [wallpaper, setWallpaper] = useState(null);
  const [custom, setCustom] = useState([]);
  const [toast, setToast] = useState("");
  const [reminder, setReminder] = useState(null);
  const [liveTvPlaying, setTvPlaying] = useState(false);
  // Built-in Jellyfin app: the server address while it's open.
  const [jellyfin, setJellyfin] = useState(null);
  const [jfPlaying, setJfPlaying] = useState(false);
  // Opening Jellyfin at an item (home row, search): { item, play }.
  const [jfStart, setJfStart] = useState(null);
  const [shared, setShared] = useState(null); // photos or a document from a phone
  const sharedCtl = useRef(null);
  const sharedNow = useRef(null); // {at, count, playing}
  const onSharedState = useCallback((v) => {
    sharedNow.current = v;
  }, []);
  const media = useRef(null); // the film or video playing: {pos, duration, paused, at}
  const live = useRef(null); // the internet channel playing
  const sentVideo = useRef([]); // files the player is reading from a phone
  useEffect(() => {
    const over = () => {
      media.current = null;
      live.current = null;
      for (const id of sentVideo.current) invoke("share_stop", { id }).catch(() => {});
      sentVideo.current = [];
    };
    const offs = [
      listen("media-progress", (p) => {
        media.current = { pos: p.pos || 0, duration: p.duration || 0, paused: !!p.paused, at: Date.now() };
      }),
      listen("player-channel", ({ index, url }) => {
        live.current = (url ? playedChannel(url) : playedAt(index)) || null;
      }),
      listen("media-closed", over),
      listen("player-closed", over),
    ];
    return () => offs.forEach((o) => o.then((f) => f()));
  }, []);
  const closeShared = useCallback(() => {
    setShared((v) => {
      for (const x of v?.items || []) invoke("share_stop", { id: x.id }).catch(() => {});
      return null;
    });
    requestAnimationFrame(() => focusDefault(document.querySelector("[data-main]")));
  }, []);
  const [morning, setMorning] = useState(false);
  const [lastApp, setLastApp] = useState(null);
  // Opening the Qur'an reader from elsewhere: { index, play }.
  const [quranOpen, setQuranOpen] = useState(null);
  const recitation = useRecitation();
  // Falcon Mode's own reader recites (its page and its controls are there).
  const [nestRecites, setNestRecites] = useState(false);
  useEffect(() => {
    const off = listen("nest-recite", (on) => setNestRecites(!!on));
    return () => off.then((f) => f());
  }, []);
  const reciting = recitation.active || nestRecites;
  // Something is playing (Live TV, a film, music): no screensaver or reminders.
  const tvPlaying = liveTvPlaying || jfPlaying;
  const [gamePlaying, setGamePlaying] = useState(false);
  const [volume, setVolume] = useState(null);
  const lastIstighfar = useRef(0);
  const lastTakbir = useRef(0);
  const istighfarIndex = useRef(0);
  const lastInput = useRef(0);
  const fired = useRef(new Set());
  // The page that takes the focus when it opens (null: none, e.g. a preview from the sidebar).
  const pendingFocus = useRef("home");

  // ---- Theme ------------------------------------------------------------
  useEffect(() => {
    const root = document.documentElement;
    applyTheme(root, settings, accent);
    applyFonts(root, settings);
    root.style.setProperty("--on-accent", onColor(accent));
  }, [settings, accent]);

  useEffect(() => {
    const root = document.documentElement;
    root.dataset.layout = simpleOn ? "simple" : layout.id;
    root.dataset.bar = simpleOn ? "none" : layout.nav;
  }, [layout.id, layout.nav, simpleOn]);

  const look = themeOf(settings.theme);
  useBackdrop(settings.fun?.sky ? "" : wallpaper?.url, look.canvas, look.scheme === "light", settings.effects === "performance");

  // ---- Language ------------------------------------------------------------
  useEffect(() => {
    // The browser start page (same origin) reads this.
    try {
      localStorage.setItem("yousufos.lang", i18n.lang);
    } catch {
      /* storage unavailable */
    }
    document.documentElement.lang = i18n.lang;
    document.documentElement.dir = i18n.dir;
  }, [i18n.lang, i18n.dir]);

  // ---- Prayer schedule & wallpapers --------------------------------------
  // Prayer maths once a minute, not every second.
  const minute = Math.floor(now.getTime() / 60000);
  const minuteNow = useMemo(() => new Date(minute * 60000), [minute]);
  const schedule = useMemo(
    () => prayerSchedule(new Date(minute * 60000 + 500), settings.location, settings.prayer),
    [minute, settings.location, settings.prayer],
  );
  const ramadan = useMemo(() => ramadanInfo(new Date(minute * 60000), schedule, settings), [minute, schedule, settings]);
  const hour = Math.floor(minute / 60);
  const eid = useMemo(() => eidToday(new Date(hour * 3600000), settings.prayer.hijriOffset), [hour, settings.prayer.hijriOffset]);
  // Where the wallpapers come from (Settings → Wallpapers):
  //   builtin: the built-in UAE photos (collection) · local: photos of your country
  //   world: from around the world · country: one chosen country
  //   countries: a chosen group · custom: your own folder
  const bg = settings.backgrounds;
  const wallSource = bg.source || (bg.collection === "custom" ? "custom" : bg.local ? "local" : "builtin");
  const usesWorld = ["local", "world", "country", "countries"].includes(wallSource);
  const [world, setWorld] = useState(null);
  useEffect(() => {
    if (usesWorld && !world) loadWorldCatalog().then(setWorld);
  }, [usesWorld, world]);
  const day = Math.floor(minute / 1440);
  const builtIn = useMemo(
    () => pickWallpapers(wallSource === "custom" ? "custom" : bg.collection === "custom" ? "all" : bg.collection, custom, schedule.isNight),
    [wallSource, bg.collection, custom, schedule.isNight],
  );
  const wallpapers = useMemo(() => {
    if (!usesWorld || !world) return builtIn;
    let here;
    let country = null;
    if (wallSource === "local") {
      country = settings.location.country;
      here = worldPhotos(world, country, settings.location.city, schedule.isNight, day);
    } else if (wallSource === "country") {
      country = bg.country || settings.location.country;
      here = worldPhotos(world, country, "", schedule.isNight, day);
    } else here = mixedPhotos(world, wallSource === "countries" ? bg.countries || [] : null, schedule.isNight, day);
    // UAE: the built-in 4K photos join the mix.
    const pool = country === "AE" ? [...here, ...builtIn] : here;
    return pool.length ? pool : builtIn;
  }, [usesWorld, world, builtIn, wallSource, bg.country, bg.countries, settings.location.country, settings.location.city, schedule.isNight, day]);

  const imageDir = settings.backgrounds.customDir || DEFAULT_IMAGE_DIR;
  const rescanImages = useCallback(async () => {
    const list = await listImages(imageDir);
    setCustom(list);
    return list.length;
  }, [imageDir]);
  useEffect(() => {
    listImages(imageDir).then(setCustom);
  }, [imageDir]);

  const runDetect = useCallback(async () => {
    try {
      const loc = await detectLocation();
      update({ location: loc });
      return `Location set to ${loc.label}`;
    } catch (e) {
      return `Could not detect location (${e.message || e}). Using ${settings.location.label}.`;
    }
  }, [update, settings.location.label]);

  useEffect(() => {
    if (loaded && settings.location.mode === "auto") runDetect();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loaded]);

  // ---- Navigation --------------------------------------------------------
  const previewTimer = useRef();
  const pageRef = useRef(page);
  useLayoutEffect(() => {
    pageRef.current = page;
  });
  const allowedRef = useRef(null);
  useLayoutEffect(() => {
    allowedRef.current = kidsOn ? kidsPages : simpleOn ? SIMPLE_PAGES : null;
  });
  const go = useCallback((p, sec) => {
    clearTimeout(previewTimer.current);
    if (allowedRef.current && !allowedRef.current.includes(p)) p = "home";
    if (sec) setSection(sec);
    if (p === pageRef.current) {
      // Already here, another section: its name in the list takes the highlight.
      if (sec) requestAnimationFrame(() => focusEl(document.querySelector(`[data-main] [data-settings-section="${sec}"]`)));
      else restoreMain();
      return;
    }
    pendingFocus.current = p;
    setPage(p);
  }, []);
  // Moving through the sidebar previews pages after a short pause, so
  // scrolling past entries doesn't build every page on the way.
  const preview = useCallback((p) => {
    clearTimeout(previewTimer.current);
    if (allowedRef.current && !allowedRef.current.includes(p)) return;
    // Only passing by: the sidebar keeps the focus.
    pendingFocus.current = null;
    previewTimer.current = setTimeout(() => setPage(p), 260);
  }, []);

  useEffect(() => {
    if (!loaded || pendingFocus.current !== page) return;
    let id = 0;
    let alive = true;
    // Once the page is there: at its first opening it still has to load.
    loadPage(page === "home" ? `home:${layout.id}` : page).finally(() => {
      if (!alive) return;
      id = requestAnimationFrame(() => {
        id = requestAnimationFrame(() => {
          if (pendingFocus.current !== page) return;
          pendingFocus.current = null;
          // Some pages have nothing to focus until their data is there.
          const land = (tries) => {
            focusDefault(document.querySelector("[data-main]"));
            if (tries && alive && document.activeElement === document.body) setTimeout(() => alive && document.activeElement === document.body && land(tries - 1), 150);
          };
          land(12);
        });
      });
    });
    return () => {
      alive = false;
      cancelAnimationFrame(id);
    };
  }, [page, loaded, layout.id]);
  // The main pages stay built behind the one that's showing, so opening one is
  // showing it, not making it. Made ahead, one at a time, while nobody is
  // pressing anything, and only with memory to spare.
  const [kept, setKept] = useState(["home"]);
  const nested0 = nestOn(settings);
  const roomy = () => !isAndroid() || !android().freeMemory || (+android().freeMemory() || 0) > 260;
  useEffect(() => {
    if (!loaded) return;
    let alive = true;
    const quiet = async () => {
      do await new Promise((r) => setTimeout(r, 900));
      while (alive && (Date.now() - lastInput.current < 2500 || document.hidden));
    };
    const stop = loadAhead(async (name) => {
      // (What Falcon Mode shows by itself needn't be made here too: more room for the others.)
      if (!KEEP.includes(name) || (nested0 && NESTED.includes(name))) return;
      if (name === "quran") await loadQuran().catch(() => {});
      await quiet();
      if (alive && roomy()) setKept((l) => (l.includes(name) ? l : [...l, name]));
    });
    return () => {
      alive = false;
      stop();
    };
  }, [loaded, nested0]);
  // When the home screen was first on screen (the speed test shows it).
  useEffect(() => {
    if (loaded) requestAnimationFrame(() => requestAnimationFrame(() => (window.__yosStarted ??= performance.now())));
  }, [loaded]);

  // Coming back from an app (or any window switch): make sure something is focused.
  useEffect(() => {
    const onWindowFocus = () => {
      const a = document.activeElement;
      if (!a || a === document.body || !a.matches?.("[data-nav]")) focusDefault(document.querySelector("[data-main]"));
    };
    window.addEventListener("focus", onWindowFocus);
    return () => window.removeEventListener("focus", onWindowFocus);
  }, []);

  // Back: page content -> its sidebar entry -> Home. On Home, Back from the
  // sidebar returns to the page. (Pages handle their own sub-views first
  // through the "nav-back" event.)
  const onBack = useCallback(() => {
    if (adhan) return setAdhan(null);
    if (notes.length) return; // a reminder waits for OK
    // Back while an app is still loading cancels it.
    if (launching) {
      setLaunching(null);
      closeApp();
      return;
    }
    if (simpleOn) {
      if (page !== "home") return go("home");
      return restoreMain();
    }
    const inSidebar = document.activeElement?.closest("[data-sidebar]");
    if (inSidebar) {
      if (page !== "home") return go("home");
      return restoreMain();
    }
    if (page !== "home") {
      const entry = document.querySelector(`[data-sidebar] [data-page="${page}"]`);
      return entry ? focusEl(entry) : go("home");
    }
    const def = document.querySelector("[data-main] [data-nav-default]");
    if (def && document.activeElement !== def) focusEl(def);
    else focusEl(document.querySelector(`[data-sidebar] [data-page="home"]`));
  }, [adhan, notes.length, page, go, launching, simpleOn]);

  useSpatialNav({ onBack, enabled: !screensaver });
  // In the desktop app controllers are read natively (works inside apps too);
  // the browser preview uses the web Gamepad API.
  useGamepad(!isTauri());
  useEffect(() => {
    const off = listen("gamepad-key", (key) => pressKey(key));
    return () => {
      off.then((f) => f());
    };
  }, []);

  // LB / RB (PageUp / PageDown) switch sidebar pages; Menu jumps to the sidebar.
  useEffect(() => {
    const ORDER = kidsOn ? kidsPages : simpleOn ? ["home"] : ["search", "home", "livetv", "apps", "games", "prayer", "quran", "cameras", "news", "settings"];
    const onKey = (e) => {
      if (e.defaultPrevented || document.querySelector("[data-nav-scope]")) return;
      if (e.key === "PageUp" || e.key === "PageDown") {
        const i = ORDER.indexOf(page);
        const next = ORDER[(i + (e.key === "PageDown" ? 1 : ORDER.length - 1)) % ORDER.length];
        e.preventDefault();
        go(next);
      } else if (e.key === "ContextMenu") {
        e.preventDefault();
        focusEl(document.querySelector(`[data-sidebar] [data-page="${page}"]`));
      } else if (e.key === "Home" || e.key === "BrowserHome") {
        e.preventDefault();
        go("home");
      } else if (COLOR_PAGES[e.key]) {
        // The TV remote's coloured buttons jump straight to a page.
        e.preventDefault();
        if (ORDER.includes(COLOR_PAGES[e.key])) go(COLOR_PAGES[e.key]);
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [page, go, kidsOn, kidsPages, simpleOn]);

  // ---- Idle detection & screensaver -------------------------------------
  useEffect(() => {
    lastInput.current = Date.now();
    let cursorTimer;
    const activity = (e) => {
      lastInput.current = Date.now();
      if (e.type === "mousemove") {
        document.body.classList.add("show-cursor");
        clearTimeout(cursorTimer);
        cursorTimer = setTimeout(() => document.body.classList.remove("show-cursor"), 3000);
      } else if (e.type === "keydown") {
        // Using the remote: a resting mouse pointer must not grab focus as lists scroll under it.
        document.body.classList.remove("show-cursor");
      }
    };
    const hover = (e) => {
      const el = e.target.closest?.("[data-nav]");
      if (el && el !== document.activeElement && document.body.classList.contains("show-cursor")) el.focus({ preventScroll: true });
    };
    const evs = ["keydown", "mousemove", "pointerdown", "wheel", "yos-active"]; // (yos-active: the remote, in Falcon Mode)
    evs.forEach((ev) => window.addEventListener(ev, activity, true));
    window.addEventListener("mouseover", hover);
    return () => {
      evs.forEach((ev) => window.removeEventListener(ev, activity, true));
      window.removeEventListener("mouseover", hover);
      clearTimeout(cursorTimer);
    };
  }, []);

  // Any key wakes the screen without triggering anything else.
  useEffect(() => {
    if (!screensaver) return;
    const wake = (e) => {
      e.preventDefault();
      e.stopImmediatePropagation();
      setScreensaver(null);
    };
    const t = setTimeout(() => {
      window.addEventListener("keydown", wake, true);
      window.addEventListener("pointerdown", wake, true);
      window.addEventListener("mousemove", wake, true);
    }, 600);
    return () => {
      clearTimeout(t);
      window.removeEventListener("keydown", wake, true);
      window.removeEventListener("pointerdown", wake, true);
      window.removeEventListener("mousemove", wake, true);
    };
  }, [screensaver]);

  useEffect(() => {
    const timeout = settings.screensaver.timeout;
    if (!timeout || screensaver || adhan || notes.length || setupOpen || appOpen || launching || tvPlaying || gamePlaying) return;
    if (Date.now() - lastInput.current > timeout * 60000 && document.hasFocus()) {
      setScreensaver(settings.screensaver.mode);
    }
  }, [now, settings.screensaver, screensaver, adhan, notes.length, setupOpen, appOpen, launching, tvPlaying, gamePlaying]);

  // ---- Ambient sound ----------------------------------------------------
  const amb = settings.ambient;
  const ambientOn =
    amb.sound !== "off" &&
    loaded &&
    !appOpen &&
    !jellyfin &&
    !adhan &&
    !tvPlaying &&
    !reciting &&
    !(reminder?.kind === "takbir" && reminder.sound) &&
    (amb.onlyHome ? page === "home" || !!screensaver : true);
  useEffect(() => {
    if (ambientOn) startAmbient(amb.sound, amb.volume / 100);
    else stopAmbient();
  }, [ambientOn, amb.sound, amb.volume]);
  useEffect(() => {
    setAmbientVolume(amb.volume / 100);
  }, [amb.volume]);
  useEffect(() => () => stopAmbient(), []);

  // ---- Adhan -------------------------------------------------------------
  useEffect(() => {
    if (!settings.adhan.enabled || adhan) return;
    for (const p of schedule.list) {
      if (!ADHAN_PRAYERS.includes(p.key)) continue;
      const diff = now - p.time;
      const id = `${p.time.toDateString()}-${p.key}`;
      if (diff >= 0 && diff < 90000 && !fired.current.has(id)) {
        fired.current.add(id);
        setScreensaver(null);
        setAdhan(p);
        const iftar = ramadan && p.key === "maghrib";
        if (iftar && settings.ramadan?.notify !== false) notifyPhones(settings.notify, t("Iftar time"), `${IFTAR_DUA.ar}\n${t(IFTAR_DUA.en)}`, "crescent_moon");
        else if (settings.notify?.adhan !== false) notifyPhones(settings.notify, t("Adhan · {prayer}", { prayer: t(p.en) }), t("It's time for {prayer}.", { prayer: t(p.en) }), "mosque");
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [now, schedule, settings.adhan.enabled, adhan]);

  // ---- Reminders at a set time (Settings → Reminders) -----------------------
  const noteList = settings.notes?.list;
  useEffect(() => {
    if (!loaded || !noteList?.length) return;
    if (noteList.some((n) => isPast(n, now))) update("notes.list", (l = []) => l.filter((n) => !isPast(n, now)));
    const due = dueNotes(noteList, now).filter((n) => !fired.current.has(n.fire));
    if (!due.length) return;
    due.forEach((n) => fired.current.add(n.fire));
    // Once is once: it leaves the list as it shows.
    if (due.some((n) => n.date)) update("notes.list", (l = []) => l.filter((n) => !due.some((d) => d.date && d.id === n.id)));
    setScreensaver(null);
    setNotes((l) => [...l, ...due]);
  }, [now, noteList, loaded, update]);

  const watchKept = (ch) => watchChannel(ch, settings, t, i18n.lang).then((ok) => !ok && setToast(t("This channel isn't in the list any more")), (e) => setToast(String(e?.message || e)));
  // ---- The family board, and football ----------------------------------------
  const family = useFamily(settings, minute, i18n);
  const [board, setBoard] = useState(false);
  const [soonMatch, setSoonMatch] = useState(null);
  const told = useRef(new Set());
  useEffect(() => {
    const open = () => setBoard(true);
    window.addEventListener("yos-board", open);
    return () => window.removeEventListener("yos-board", open);
  }, []);
  // ---- Updates: the page, and a word about it after one -------------------------
  const [updates, setUpdates] = useState(false);
  useEffect(() => {
    const open = () => setUpdates(true);
    window.addEventListener("yos-updates", open);
    return () => window.removeEventListener("yos-updates", open);
  }, []);
  useEffect(() => {
    if (!loaded || !isTauri() || settings.updates?.seen === CURRENT) return;
    const was = settings.updates?.seen;
    update("updates.seen", CURRENT);
    if (was && settings.setup?.done !== false) setTimeout(() => setToast(t("YousufOS is now {version}. What's new: Settings → Updates", { version: CURRENT })), 6000);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loaded]);
  const before = settings.matches?.before ?? 15;
  const toPhones = !!settings.matches?.phones;
  useEffect(() => {
    if (!loaded || !before) return;
    const due = dueMatches(family.matches, minute * 60000, before, told.current);
    if (!due.length) return;
    due.forEach((m) => told.current.add(m.id));
    const [m] = due;
    const left = Math.max(0, Math.round((m.at - Date.now()) / 60000));
    const text = `⚽ ${matchName(m, i18n.lang)} · ${left ? t("Starts in {n} min", { n: left }) : t("Starting now")}`;
    if (toPhones) notifyPhones(settings.notify, "YousufOS", text, "soccer");
    // Over a channel or a film: a line at the top. In YousufOS itself: a window, with a way to the channel.
    const front = isAndroid() ? android().front?.() : "";
    if (front === "tuner") android().tunerMessage(text);
    else if (front === "player") playerCommand("show-text", text, "8000").catch(() => {});
    else if (front !== "other") setSoonMatch(m);
  }, [family.matches, minute, before, toPhones, loaded, settings.notify, i18n.lang, t]);

  // ---- The speed test ---------------------------------------------------------
  const [speeding, setSpeeding] = useState(false);
  useEffect(() => {
    const on = () => setSpeeding(true);
    window.addEventListener("yos-speed", on);
    return () => window.removeEventListener("yos-speed", on);
  }, []);

  // ---- For fun ----------------------------------------------------------------
  const petOn = !!settings.fun?.pet && settings.fun.pet !== "off" && !simpleOn;
  const bornToday = useMemo(() => birthdays(settings.board?.birthdays, minuteNow).filter((b) => b.in === 0).map((b) => b.name), [settings.board?.birthdays, minuteNow]);
  const nextMatch = family.matches[0];
  const mood = useMemo(() => {
    const h = minuteNow.getHours();
    const soon = nextMatch && nextMatch.at - minuteNow < 3 * 3600e3;
    return { asleep: h >= 23 || h < 6, birthday: bornToday[0], match: soon ? matchName(nextMatch, i18n.lang) : "", live: soon && nextMatch.at <= minuteNow };
  }, [minuteNow, bornToday, nextMatch, i18n.lang]);
  const [intro, setIntro] = useState(null);
  const welcome = useRef(() => {});
  useEffect(() => {
    welcome.current = () => {
      const d = new Date();
      const flag = d.getMonth() === 11 && (d.getDate() === 2 || d.getDate() === 3);
      const kind = eid ? "eid" : bornToday.length ? "birthday" : flag ? "flag" : "plain";
      setIntro({ id: Date.now(), kind, words: eid ? t(`${eid} Mubarak`) : bornToday.length ? t("Happy birthday, {name}!", { name: bornToday[0] }) : flag ? t("Happy National Day") : "" });
    };
  });
  const introOn = !!settings.fun?.intro;
  useEffect(() => {
    const now = () => welcome.current();
    window.addEventListener("yos-intro", now);
    return () => window.removeEventListener("yos-intro", now);
  }, []);
  useEffect(() => {
    if (!loaded || !introOn) return;
    // The TV has just started, or woke up after a while.
    if (!isAndroid() || +android().upTime?.() < 4 * 60000) welcome.current();
    const off = listen("tv-on", (s) => +s > 300 && (android().front?.() ?? "main") === "main" && welcome.current());
    return () => off.then((f) => f());
    // Only for how it was when it started: turning it on in Settings shows nothing by itself.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loaded]);
  const watchedUrl = settings.iptv?.lastWatched?.url;
  const lastUrl = useRef(watchedUrl);
  useEffect(() => {
    if (lastUrl.current && watchedUrl !== lastUrl.current) zapped();
    lastUrl.current = watchedUrl;
  }, [watchedUrl]);

  // Android TV: come to the front at prayer time even when another app is open.
  const alarmKey = settings.adhan.enabled ? schedule.today.fajr.getTime() + "-" + schedule.tomorrow.fajr.getTime() : "off";
  const today = minuteNow.toDateString();
  useEffect(() => {
    if (!isAndroid() || !loaded) return;
    const at = settings.adhan.enabled
      ? [schedule.today, schedule.tomorrow].flatMap((d) => ADHAN_PRAYERS.map((k) => d[k]?.getTime())).filter((x) => x > Date.now()).sort((a, b) => a - b)
      : [];
    try {
      const all = [...at.map((x) => ({ at: x + 1000, kind: "adhan" })), ...nextNotes(noteList, new Date()).map((x) => ({ at: x + 1000, kind: "note" }))];
      android().setAlarms(JSON.stringify(all.sort((a, b) => a.at - b.at).slice(0, 24)));
    } catch (e) {
      console.warn("alarms", e);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [alarmKey, noteList, today, loaded]);

  // ---- Istighfar reminders & Eid takbir -----------------------------------
  useEffect(() => {
    const r = settings.reminders;
    if (adhan || reminder || launching) return;
    const t = Date.now();
    if (!lastIstighfar.current) lastIstighfar.current = t;
    if (!lastTakbir.current) lastTakbir.current = t - 10 * 60000; // first takbir soon after Eid begins
    const period = r.takbir ? takbirPeriod(now, settings.prayer.hijriOffset, schedule.today) : null;
    if (period && !appOpen && !tvPlaying && t - lastTakbir.current >= r.takbirEvery * 60000) {
      lastTakbir.current = t;
      setReminder({ kind: "takbir", eid: period, sound: r.takbirSound, ...TAKBIR });
      return;
    }
    if (r.istighfar && t - lastIstighfar.current >= r.istighfarEvery * 60000) {
      lastIstighfar.current = t;
      if (appOpen || tvPlaying || (r.quietAtNight && isQuietTime(now, schedule.today))) return;
      const p = ISTIGHFAR[istighfarIndex.current++ % ISTIGHFAR.length];
      if (r.chime) playChime(settings.adhan.volume);
      setReminder({ kind: "istighfar", ...p });
    }
  }, [now, settings.reminders, settings.prayer.hijriOffset, settings.adhan.volume, schedule, adhan, reminder, launching, appOpen, tvPlaying]);

  // ---- Ramadan: suhoor alarm, iftar (when the Adhan is off), Laylat al-Qadr ----
  useEffect(() => {
    if (!ramadan || !loaded) return;
    const r = settings.ramadan || {};
    const fire = (id, make) => {
      if (fired.current.has(id)) return false;
      fired.current.add(id);
      make();
      return true;
    };
    const within = (time) => now - time >= 0 && now - time < 90000;
    const day = schedule.today.fajr.toDateString();
    const alarmAt = new Date(ramadan.suhoorEnds - (r.suhoorMinutes ?? 30) * 60000);
    if (r.suhoorAlarm !== false && within(alarmAt))
      fire(`suhoor-${alarmAt.toDateString()}`, () => {
        const title = t("Suhoor ends in {m} min", { m: r.suhoorMinutes ?? 30 });
        setScreensaver(null);
        playChime(settings.adhan.volume);
        setReminder({ kind: "suhoor", title, ar: SUHOOR_HADITH.ar, en: SUHOOR_HADITH.en, duration: 60000 });
        if (r.notify !== false) notifyPhones(settings.notify, title, `${SUHOOR_HADITH.ar}\n${t(SUHOOR_HADITH.en)}`, "crescent_moon");
      });
    if (!settings.adhan.enabled && within(schedule.today.maghrib))
      fire(`iftar-${day}`, () => {
        playChime(settings.adhan.volume);
        setReminder({ kind: "iftar", title: t("Iftar time"), ar: IFTAR_DUA.ar, en: IFTAR_DUA.en, duration: 45000 });
        if (r.notify !== false) notifyPhones(settings.notify, t("Iftar time"), `${IFTAR_DUA.ar}\n${t(IFTAR_DUA.en)}`, "crescent_moon");
      });
    const qadrAt = new Date(schedule.today.isha.getTime() + 30 * 60000);
    if (r.qadr !== false && ramadan.oddNight && within(qadrAt))
      fire(`qadr-${day}`, () => {
        setReminder({ kind: "qadr", title: t("Tonight may be Laylat al-Qadr (night {n})", { n: ramadan.night }), ar: QADR_DUA.ar, en: QADR_DUA.en, duration: 30000 });
      });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [now, ramadan, loaded]);

  // ---- Kids profile: daily minutes and bedtime ------------------------------
  const lockReason = useMemo(() => kidsLock(new Date(minute * 60000), kids), [minute, kids]);
  // Counted for the badges and the year's story: what's on, while someone is there.
  useCounting(minute, () => {
    if (screensaver || lockReason || (isAndroid() && android().screenOn?.() === false)) return null;
    const front = isAndroid() ? android().front?.() : "";
    if (front === "tuner") return { channel: settings.iptv?.lastWatched?.name };
    if (front === "player") return { channel: live.current?.name };
    if (front === "other") return { app: lastApp?.name };
    if (jfPlaying) return { app: "Jellyfin" };
    if (liveTvPlaying) return { channel: settings.iptv?.lastWatched?.name };
    if (appOpen) return { app: lastApp?.name };
    return {};
  });
  const counted = useRef(0);
  useEffect(() => {
    if (!kidsOn || !loaded || lockReason || screensaver || counted.current === minute) return;
    if (!counted.current) {
      counted.current = minute; // start counting from the next minute
      return;
    }
    counted.current = minute;
    const day = todayKey(new Date(minute * 60000));
    update("kids.usage", (u = {}) => ({ date: day, minutes: (u.date === day ? u.minutes || 0 : 0) + 1 }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [minute, kidsOn, loaded, lockReason, screensaver]);
  // Locked: everything that's playing stops.
  useEffect(() => {
    if (!lockReason) return;
    closeApp();
    playerCommand("quit").catch(() => {});
    invoke("pip_stop").catch(() => {});
    pauseRecitation();
    nestHush();
  }, [lockReason]);
  // ---- "Report a bug", and the optional lock on the settings ---------------------
  const [answer, setAnswer] = useState(null);
  const [reporting, setReporting] = useState(null); // what was set aside: {seconds, keys, steps}
  const report = useCallback(() => {
    setAnswer(null);
    setReporting((v) => v || freezeClip());
  }, []);
  useClips(!!settings.help?.call && settings.help.clips !== false);
  const [asked, setAsked] = useState(null); // sent, waiting for someone to answer
  useEffect(() => {
    if (!asked) return;
    let alive = true;
    const until = Date.now() + 20 * 60000;
    const id = setInterval(async () => {
      if (Date.now() > until) return clearInterval(id);
      const a = await findAnswer(settings, asked).catch(() => null);
      if (!a || !alive) return;
      setAsked(null);
      // The message box is closed by now: shown over what's on, when there's something to read.
      if (reporting) setAnswer(a);
      else if (a.text) setNotes((l) => [...l, { text: a.text, sound: true, when: new Date(), fire: `answer-${Date.now()}` }]);
      else setToast(t("They saw your report"));
    }, 8000);
    return () => {
      alive = false;
      clearInterval(id);
    };
  }, [asked, reporting, settings, t]);
  useEffect(() => {
    window.addEventListener("yos-report", report);
    return () => window.removeEventListener("yos-report", report);
  }, [report]);
  const lock = settings.lock || {};
  const locked = !!lock.on && !!lock.pin;
  const [unlocked, setUnlocked] = useState(false); // until the settings are left
  const [leavePin, setLeavePin] = useState(false);
  if (unlocked && page !== "settings") setUnlocked(false);
  // A page the Kids profile doesn't have shows Home instead.
  const shownPage = (kidsOn && !kidsPages.includes(page)) || (simpleOn && !SIMPLE_PAGES.includes(page)) ? "home" : page;
  // Leaving a page: kept for next time, unless it was in the middle of
  // something (a search, a window that was open).
  const wasShown = useRef(shownPage);
  useEffect(() => {
    const old = wasShown.current;
    if (old === shownPage) return;
    wasShown.current = shownPage;
    const busy = document.querySelector(`[data-body="${old}"] [data-keep="no"]`) || document.querySelector("[data-nav-scope]");
    setKept((l) => {
      const next = [...l.filter((id) => id !== old || (KEEP.includes(id) && !busy)), ...[old, shownPage].filter((id, i) => KEEP.includes(id) && !l.includes(id) && (i || !busy) && roomy())];
      return next.join() === l.join() ? l : next;
    });
  }, [shownPage]);
  const setKids = useCallback(
    (on) => {
      update("kids.active", on);
      setToast(on ? t("Kids profile is on") : t("Kids profile is off"));
      if (on) go("home");
    },
    [update, go, t],
  );
  const setSimple = useCallback(
    (on) => {
      update("simple.active", on);
      setToast(on ? t("Simple mode is on") : t("Simple mode is off"));
      pendingFocus.current = null;
      setPage("home");
      requestAnimationFrame(() => requestAnimationFrame(() => focusDefault(document.querySelector("[data-main]"))));
    },
    [update, t],
  );
  const ringRef = useRef(null);
  const setKidsRef = useRef(setKids);
  useLayoutEffect(() => {
    setKidsRef.current = setKids;
  });

  // ---- Sleep timer ------------------------------------------------------------
  // sleep: { until } (a time) or { end: true } (when what's playing finishes).
  const [sleep, setSleep] = useState(null);
  const [sleepMenu, setSleepMenu] = useState(false);
  const [sleepDark, setSleepDark] = useState(false);
  // The TV remote's own buttons (Live TV, Apps, profile...) and the ones set up in Settings.
  const remoteKeys = settings.remote?.keys;
  // The subtitle button, set up as Simple mode before 2.8.2: held for that from now on, so it does subtitles too.
  const heldDone = !!settings.remote?.held;
  useEffect(() => {
    if (!loaded || heldDone || !isAndroid()) return;
    update("remote", (r = {}) => ({
      ...r,
      held: true,
      keys: Object.fromEntries(Object.entries(r.keys || {}).map(([id, k]) => [id, k.action === "simple" && (id === "k175" || /caption|subt/i.test(k.name || "")) ? { ...k, action: "subs-simple" } : k])),
    }));
  }, [loaded, heldDone, update]);
  useEffect(() => {
    const off = listen("subs-hint", () => setToast(t("Subtitles work while something plays. Hold for Simple mode")));
    return () => off.then((f) => f());
  }, [t]);
  useEffect(() => {
    if (!isAndroid() || !android().setRemoteKeys) return;
    android().setRemoteKeys(JSON.stringify(Object.fromEntries(Object.entries(remoteKeys || {}).filter(([, k]) => k.action !== "remove").map(([id, k]) => [id, k.action]))));
    // Buttons marked "Forget" go once Settings is closed; arrows, OK, Back...
    // (possible to set up before 1.11.2) go straight away.
    const gone = ([id, k]) => FIXED_KEYS.test(id) || (page !== "settings" && k.action === "remove");
    if (Object.entries(remoteKeys || {}).some(gone)) update("remote.keys", (m = {}) => Object.fromEntries(Object.entries(m).filter((x) => !gone(x))));
  }, [remoteKeys, page, update]);
  useEffect(() => {
    const off = listen("remote-action", (a) => {
      if (document.querySelector("[data-nav-scope]")) {
        // Typing: on some remotes this button and the real 0 look the same.
        if (a === "simple" && !document.querySelector("[data-tester]")) {
          pressKey("0");
          window.__yaEmit?.("remote-text", JSON.stringify("0"));
        }
        return;
      }
      if (a === "board") setBoard(true);
      else if (a === "call") report();
      else if (a === "simple") {
        if (kidsOn) return;
        if (simpleOn && locked && lock.simple) setLeavePin(true);
        else setSimple(!simpleOn);
      } else if (simpleOn) {
        // Only what can't confuse: home, the sleep timer.
        if (a === "sleep") setSleepMenu(true);
        else go("home");
      } else if (a === "kids") {
        if (kidsOn) setKidsPin(true);
        else if (settings.kids?.pin) setKids(true);
        else go("settings", "kids");
      } else if (a === "sleep") setSleepMenu(true);
      else if (a === "layout") {
        if (kidsOn) return;
        const next = LAYOUTS[(LAYOUTS.findIndex((l) => l.id === layout.id) + 1) % LAYOUTS.length];
        update("layout", next.id);
        setToast(t("Layout: {name}", { name: t(next.label) }));
        go("home");
      } else if (a === "tvsettings") {
        if (kidsOn) return;
        if (locked) go("settings");
        else android().openSettings("");
      } else go(a);
    });
    return () => {
      off.then((f) => f());
    };
  }, [go, kidsOn, settings.kids?.pin, setKids, simpleOn, setSimple, locked, lock.simple, layout.id, update, t]);
  // Back held on the TV remote: a countdown, then every button is back to normal.
  useEffect(() => {
    const offs = [
      listen("remote-reset-in", (n) => setToast(+n > 0 ? t("Keep holding Back to reset the remote's buttons: {n}", { n }) : "")),
      listen("remote-reset", () => {
        update("remote.keys", () => ({}));
        setToast(t("The remote's buttons are back to normal"));
      }),
    ];
    return () => offs.forEach((p) => p.then((f) => f()));
  }, [update, t]);
  // A button pressed before the interface was up.
  useEffect(() => {
    if (!loaded || !isAndroid() || android().pendingAction?.() !== "simple") return;
    const id = setTimeout(() => setSimple(true), 300);
    return () => clearTimeout(id);
  }, [loaded, setSimple]);
  // Favourites, hidden channels and dead ones, reported by the TV's players.
  useTunerEvents({ settings, update, t, lang: i18n.lang, toast: setToast });

  // ---- When the TV turns on: straight to a channel (Settings → System) --------
  const startRef = useRef(null);
  useLayoutEffect(() => {
    startRef.current = async () => {
      const what = settings.startup?.open || "home";
      if (what === "home" || kidsOn || setupOpen || adhan || notes.length || document.hidden || android().playerOpen()) return;
      setScreensaver(null);
      try {
        if (await playAtStart(what, settings, t, i18n.lang)) setTvPlaying(true);
      } catch {
        /* no internet yet: the home screen it is */
      }
    };
  });
  useEffect(() => {
    if (!loaded || !isAndroid() || !android().upTime) return;
    // YousufOS starting because the TV did (not because it was opened or updated).
    const id = +android().upTime() < 4 * 60000 ? setTimeout(() => startRef.current(), 2500) : 0;
    // Or the TV woke up after being off for a while.
    const off = listen("tv-on", (seconds) => +seconds > 300 && setTimeout(() => startRef.current(), 2000));
    return () => {
      clearTimeout(id);
      off.then((f) => f());
    };
  }, [loaded]);

  // Keyboard shortcuts and mouse buttons on Windows and Linux (F1 shows them).
  const [pcHelp, setPcHelp] = useState(false);
  usePcControls({
    enabled: !isAndroid() && !screensaver,
    pages: kidsOn ? kidsPages : simpleOn ? ["home"] : PC_PAGES,
    go,
    onBack,
    onHelp: () => setPcHelp((v) => !v),
    onSimple: () => !kidsOn && (simpleOn && locked && lock.simple ? setLeavePin(true) : setSimple(!simpleOn)),
  });
  const sleepAction = settings.sleepAction || "screen";
  const stopEverything = useCallback(() => {
    closeApp();
    playerCommand("quit").catch(() => {});
    invoke("pip_stop").catch(() => {});
    pauseRecitation();
    nestHush();
    setJellyfin(null);
    go("home");
  }, [go]);
  const goToSleep = useCallback(() => {
    setSleep(null);
    stopEverything();
    if (sleepAction === "suspend") system("suspend").catch(() => {});
    else if (sleepAction === "screen") {
      setSleepDark(true);
      system("screen-off").catch(() => {});
      // Android TV: let the TV switch itself off as it normally would.
      if (isAndroid()) android().keepScreenOn(false);
    }
  }, [sleepAction, stopEverything]);
  const goToSleepRef = useRef(goToSleep);
  useLayoutEffect(() => {
    goToSleepRef.current = goToSleep;
  });
  useEffect(() => {
    if (!sleep?.until) return;
    const id = setTimeout(() => goToSleepRef.current(), Math.max(0, sleep.until - Date.now()));
    return () => clearTimeout(id);
  }, [sleep]);
  // "At the end of what's playing": the next film / episode starting, the
  // player closing, or the recitation finishing.
  useEffect(() => {
    if (!sleep?.end) return;
    let index = null;
    const offs = [
      listen("media-progress", (p) => {
        if (index === null) index = p.index;
        else if (p.index !== index) goToSleepRef.current();
      }),
      listen("media-closed", () => goToSleepRef.current()),
      listen("player-closed", () => goToSleepRef.current()),
    ];
    return () => offs.forEach((o) => o.then((f) => f()));
  }, [sleep]);
  const recWasActive = useRef(false);
  useEffect(() => {
    if (sleep?.end && recWasActive.current && !reciting) goToSleepRef.current();
    recWasActive.current = reciting;
  }, [reciting, sleep]);
  const setSleepTimer = useCallback(
    (choice) => {
      if (choice === "off") setSleep(null);
      else if (choice === "end") setSleep({ end: true });
      else setSleep({ until: Date.now() + choice * 60000, minutes: choice });
      setSleepMenu(false);
      setToast(choice === "off" ? t("Sleep timer off") : choice === "end" ? t("Sleep timer: at the end of what's playing") : t("Sleep timer: {n} min", { n: choice }));
    },
    [t],
  );
  const sleepLeft = sleep?.until ? sleep.until - now : null;
  const mediaPlaying = jfPlaying || liveTvPlaying || reciting;

  // ---- Doorbell -----------------------------------------------------------------
  const [doorbell, setDoorbell] = useState(null); // { name, seconds, at }
  const lastRing = useRef(0);
  useEffect(() => {
    if (loaded && !settings.cameras?.doorbell?.key) update("cameras.doorbell.key", Math.random().toString(36).slice(2, 12));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loaded]);
  const ringDoorbell = useCallback(
    (cameraId, test = false) => {
      const c = settings.cameras || {};
      const d = c.doorbell || {};
      if (d.enabled === false && !test) return;
      if (Date.now() - lastRing.current < 15000 && !test) return;
      lastRing.current = Date.now();
      const cam = (c.list || []).find((x) => x.id === (cameraId || d.camera));
      const seconds = d.seconds ?? 45;
      setScreensaver(null);
      if (sleepDark) {
        setSleepDark(false);
        if (isAndroid()) android().keepScreenOn(true);
        system("screen-on").catch(() => {});
      }
      if (d.chime !== false) {
        playChime(Math.max(0.5, settings.adhan.volume));
        setTimeout(() => playChime(Math.max(0.5, settings.adhan.volume)), 700);
      }
      setDoorbell({ name: cam?.name || "", seconds, at: Date.now() });
      if (cam && isTauri()) {
        popupCamera(cam, settings, "tr").catch((e) => setToast(String(e)));
        setTimeout(() => invoke("pip_stop").catch(() => {}), seconds * 1000);
      }
      if (d.notify !== false) notifyPhones(settings.notify, t("Doorbell"), t("Someone's at the door"), "bell");
    },
    [settings, sleepDark, t],
  );
  useDoorbell(settings, ringDoorbell);
  useLayoutEffect(() => {
    ringRef.current = ringDoorbell;
  });

  // The Adhan, Live TV and films pause a recitation.
  useEffect(() => {
    if (adhan || tvPlaying || appOpen) {
      pauseRecitation();
      nestHush();
    }
  }, [adhan, tvPlaying, appOpen]);

  const closeAdhan = useCallback(() => {
    setAdhan(null);
    lastInput.current = Date.now();
    go("home");
  }, [go]);

  const closeNote = useCallback(() => {
    setNotes((l) => l.slice(1));
    lastInput.current = Date.now();
    requestAnimationFrame(() => restoreMain());
  }, [setNotes]);

  // ---- Apps --------------------------------------------------------------
  useEffect(() => {
    const offs = [
      listen("app-closed", () => {
        setAppOpen(false);
        setLaunching(null);
        lastInput.current = Date.now();
        requestAnimationFrame(() => focusDefault(document.querySelector("[data-main]")));
      }),
      listen("go-home", () => {
        setScreensaver(null);
        setJellyfin(null);
        go("home");
      }),
      listen("app-shown", () => setLaunching(null)),
      // Android TV: phone-remote buttons go to Android (YousufOS or its player),
      // and YousufOS comes to the front when asked (Adhan, Home on the phone).
      listen("remote-button", (b) => isAndroid() && android().key(String(b))),
      listen("bring-to-front", () => isAndroid() && android().toFront()),
      listen("android-alarm", () => setScreensaver(null)),
      // Android shows its own help for this (components/UpdateHelp).
      listen("update-failed", (e) => !isAndroid() && setToast(t("The update didn't install: {error}", { error: e?.error || "" }))),
      listen("volume", (level) => setVolume({ level, at: Date.now() })),
      listen("gamepad-connected", (name) => setToast(t("Controller connected: {name}", { name }))),
      listen("app-moved-to-chrome", () => setToast(t("This video is protected, so it opened in Chrome"))),
      listen("app-error", (msg) => setToast(String(msg))),
    ];
    return () => offs.forEach((p) => p.then((off) => off()));
  }, [go, t]);

  // opts.chrome: open in Chrome even if the app normally opens inside.
  const onLaunch = useCallback(
    async (app, opts = {}) => {
      if (kidsOn && app.id !== "cast" && !kidsMay(app)) {
        setToast(t("Ask a parent to allow {name}", { name: app.name }));
        return;
      }
      // Jellyfin opens in YousufOS's own Jellyfin app (Y on the tile: its web page).
      if (app.id === "jellyfin" && settings.jellyfin?.native !== false && !opts.chrome && !opts.web) {
        setJfStart(opts.jfStart || null);
        setJellyfin(app.url || "http://localhost:8096");
        return;
      }
      if (isAndroid()) {
        setLastApp(app);
        step(`App: ${app.name}`);
      step(`App: ${app.name}`);
        try {
          openAndroidApp(app);
        } catch (e) {
          setToast(t("Couldn't open {name}: {error}", { name: app.name, error: e.message || String(e) }));
        }
        return;
      }
      const inside = !opts.chrome && appOpensInside(app, settings.appView);
      setLaunching(app);
      setLastApp(app);
      try {
        await launchApp(app, { browser: settings.browser, embed: inside, t, osk: settings.osk !== false, dpad: settings.dpad !== false, lang: i18n.lang, ...opts });
        if (isTauri()) setAppOpen(true);
      } catch (e) {
        setToast(t("Couldn't open {name}: {error}", { name: app.name, error: String(e) }));
      }
      // Apps inside YousufOS stay behind this loading screen until their page
      // has loaded ("app-shown"); Chrome apps cover it after a few seconds.
      setTimeout(() => setLaunching(null), isTauri() ? (inside ? 12000 : 4000) : 1200);
    },
    [settings.browser, settings.appView, settings.osk, settings.dpad, settings.jellyfin?.native, i18n.lang, t, kidsOn, kidsMay],
  );

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(""), Math.max(6000, toast.length * 90));
    return () => clearTimeout(t);
  }, [toast]);

  const actions = useMemo(() => ({
    testAdhan: () => setAdhan({ ...schedule.next, time: new Date() }),
    previewIstighfar: () => {
      const p = ISTIGHFAR[istighfarIndex.current++ % ISTIGHFAR.length];
      if (settings.reminders.chime) playChime(settings.adhan.volume);
      setReminder({ kind: "istighfar", ...p });
    },
    previewTakbir: () => setReminder({ kind: "takbir", eid: "Eid al-Adha", sound: settings.reminders.takbirSound, ...TAKBIR }),
    previewNote: (n) => setNotes((l) => [...l, { ...n, when: new Date(), fire: `preview-${Date.now()}` }]),
    previewScreensaver: () => setTimeout(() => setScreensaver(settings.screensaver.mode), 300),
    previewMorning: () => setTimeout(() => setMorning(true), 200),
    previewSuhoor: () => {
      playChime(settings.adhan.volume);
      setReminder({ kind: "suhoor", title: t("Suhoor ends in {m} min", { m: settings.ramadan?.suhoorMinutes ?? 30 }), ar: SUHOOR_HADITH.ar, en: SUHOOR_HADITH.en, duration: 20000 });
    },
    previewIftar: () => setAdhan({ ...schedule.list.find((p) => p.key === "maghrib"), time: new Date(), preview: "iftar" }),
    detectLocation: runDetect,
    rescanImages,
    setKids: (on) => setKidsRef.current(on),
    ringDoorbell: () => ringRef.current(null, true),
  }), [schedule.next, schedule.list, settings.reminders, settings.ramadan, settings.adhan.volume, settings.screensaver.mode, runDetect, rescanImages, setNotes, t]);

  // Where people have been, for a bug report.
  useEffect(() => step(`Page: ${page}`), [page]);
  useEffect(() => step(toast && `Shown: ${toast}`), [toast]);
  useEffect(() => step(jellyfin ? "Jellyfin opened" : ""), [jellyfin]);

  // It stopped responding, or the plug had to be pulled, while Live TV was
  // opening: go on without the parts that touch the tuner by themselves, and say
  // where it stopped (also in the next bug report).
  useEffect(() => {
    if (!loaded || !isAndroid()) return;
    const h = lastHang();
    const trail = android().lastTrail?.() || "";
    const hung = h?.at > (settings.hangSeen || 0);
    if (!hung && !trail) return;
    // (A trail alone can also mean the plug, or an update that was put in at that
    // moment: Falcon Mode only counts what the TV itself noticed. Twice is once too often.)
    const falcon = falconOn(settings) && !/Live TV/i.test(trail) && h?.where !== "livetv";
    const was = settings.experimental?.stops;
    const stops = falcon && hung ? { v: __APP_VERSION__, n: (was?.v === __APP_VERSION__ ? was.n : 0) + 1 } : was;
    const off = falcon && hung && stops.n >= 2;
    const live = !falcon && ((trail && /Live TV/i.test(trail)) || h?.where === "livetv");
    if (!hung && !live) return;
    update({ hangSeen: h?.at || 0, ...(trail ? { trail: { at: Date.now(), text: trail } } : {}), ...(live ? { iptv: { nativeOff: __APP_VERSION__, preview: "off" } } : {}), ...(falcon ? { experimental: { stops, ...(off ? { homeOff: __APP_VERSION__ } : {}) } } : {}) });
    const where = trail.trim().split("\n").pop().replace(/^\d+ ms: /, "");
    setTimeout(() => setToast(live ? `${t("The TV stopped while opening Live TV. The live preview is off now, and the older page is used.")}${where ? ` (${where})` : ""}` : off ? t("YousufOS stopped twice in Falcon Mode, so it's off until the next update.") : t("YousufOS stopped responding and was started again.")), 2500);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loaded]);

  // ---- Phone remote / admin panel ----------------------------------------
  useAdminServer(settings.admin);
  useRecordingScheduler(settings, update, now);
  const screen = useCallback(() => {
    const over = inFront(settings, lastApp, t);
    if (over) return over;
    if (jfPlaying) return { title: "Jellyfin", detail: t("Playing") };
    if (jellyfin) return { title: "Jellyfin" };
    if (appOpen && lastApp) return { title: lastApp.name };
    if (liveTvPlaying) return { title: t("Live TV") };
    return { title: t({ home: "Home", livetv: "Live TV", apps: "Apps", games: "Games", prayer: "Prayer", quran: "Qur'an", cameras: "Cameras", news: "News", settings: "Settings", search: "Search" }[page] || "Home") };
  }, [jfPlaying, jellyfin, appOpen, lastApp, liveTvPlaying, page, settings, t]);
  const cast = useCallback(
    async (raw) => {
      let url = raw.trim();
      if (!/^https?:\/\//i.test(url)) url = "https://" + url;
      let u;
      try {
        u = new URL(url);
      } catch {
        return { error: "That isn't a link." };
      }
      const yt = (() => {
        if (/(^|\.)youtu\.be$/.test(u.hostname)) return u.pathname.slice(1).split("/")[0];
        if (/(^|\.)youtube\.com$/.test(u.hostname)) return u.searchParams.get("v") || u.pathname.match(/\/(shorts|live|embed)\/([^/?]+)/)?.[2];
        return null;
      })();
      setScreensaver(null);
      setJellyfin(null);
      if (yt) {
        const app = apps.find((a) => a.id === "youtube");
        if (app) onLaunch({ ...app, url: `https://www.youtube.com/tv#/watch?v=${encodeURIComponent(yt)}` });
        return { ok: true, opened: "youtube" };
      }
      if (/\.(m3u8|mp4|mkv|webm|mov|mp3|m4a|ts|mpd)(\?|$)/i.test(u.pathname)) {
        await playExternal([{ name: u.hostname, url: u.href }], 0);
        return { ok: true, opened: "player" };
      }
      onLaunch({ id: "cast", name: u.hostname.replace(/^www\./, ""), url: u.href, inside: true, bg: "#1b1d24" });
      return { ok: true, opened: "web" };
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [apps],
  );
  // Everything a phone may ask for, and "Ask the TV" (here and on phones), made when it's needed.
  const askRef = useRef(null);
  const makeActs = (ask) =>
    panelActions({
      ask,
      settings, update, apps, t, lang: i18n.lang, setSimple, toast: setToast,
      go: (to) => {
        if (appOpen) closeApp();
        setScreensaver(null);
        setJellyfin(null);
        go(to);
      },
      report,
      family: () => family.matches,
      onNote: (by, text) => setToast(`${by ? `${by}: ` : ""}${text}`),
      where: () => screen().title,
      media: () => media.current,
      share: {
        show: (v) => {
          if (appOpen) closeApp();
          if (isAndroid()) android().toFront();
          else if (media.current) playerCommand("quit").catch(() => {});
          setScreensaver(null);
          sharedNow.current = null;
          setShared(v);
        },
        play: async (ids, start) => {
          setShared(null);
          setScreensaver(null);
          sentVideo.current = [];
          await start();
          sentVideo.current = ids;
        },
        act: (act, i) => {
          const c = sharedCtl.current;
          if (!c || !["next", "prev", "go", "play", "stop", "close"].includes(act)) return false;
          if (act === "go") c.go(i);
          else if (act === "play" || act === "stop") c.play(act === "play");
          else c[act]();
          return true;
        },
      },
      showNote: (n) => {
        if (isAndroid()) android().toFront();
        setScreensaver(null);
        setNotes((l) => [...l, { ...n, when: new Date(), fire: `phone-${Date.now()}` }]);
      },
    });
  useLayoutEffect(() => {
    const front = () => {
      if (appOpen) closeApp();
      setScreensaver(null);
      setJellyfin(null);
    };
    const asker = createAsk({
      settings, update, apps, schedule, onLaunch, setSleepTimer, setSimple, report,
      tvT: t, tvLang: i18n.lang, matches: family.matches, locked: locked && !kidsOn,
      acts: () => acts(),
      showBoard: () => setBoard(true),
      go: (to) => {
        front();
        go(to);
      },
      openQuran: async (surah, ayah) => {
        const q = await loadQuran();
        if (isAndroid()) android().toFront();
        front();
        const index = indexOf(q, surah, Math.min(ayah, q.surahs[surah - 1].count));
        go("quran");
        if (!nestRead(index)) setQuranOpen({ index });
      },
    });
    const acts = () => makeActs(asker.run);
    askRef.current = { ...asker, acts };
  });
  const [askTv] = useState(() => ({ run: (...a) => askRef.current.run(...a), look: (...a) => askRef.current.look(...a) }));
  useAdminBridge({
    settings,
    update,
    apps,
    t,
    screen,
    cast,
    onLaunch: (app) => onLaunch(app),
    toast: setToast,
    restore: (cfg) => {
      replace(cfg);
      setToast(t("Settings restored from the backup"));
    },
    status: () => ({
      share: shared ? { kind: shared.kind, name: shared.items[shared.kind === "photos" ? sharedNow.current?.at || 0 : 0]?.name || "", by: shared.by, ...sharedNow.current } : null,
      media: media.current?.duration ? { pos: media.current.pos + (media.current.paused ? 0 : (Date.now() - media.current.at) / 1000), duration: media.current.duration, paused: media.current.paused } : null,
      // The channel on the TV now, for "Watch here".
      channel: isAndroid() && android().front?.() === "tuner" ? settings.iptv?.lastWatched?.url : live.current?.url,
      kids: kidsOn, kidsLocked: lockReason || null, sleep: sleep ? (sleep.end ? "end" : Math.round((sleep.until - Date.now()) / 60000)) : null,
    }),
    more: () => askRef.current.acts(),
    extra: {
      "cameras.list": () => ({ cameras: (settings.cameras?.list || []).map((c) => ({ id: c.id, name: c.name })), doorbell: settings.cameras?.doorbell?.camera || "" }),
      "camera.snapshot": async ({ id }) => {
        const cam = (settings.cameras?.list || []).find((c) => c.id === id);
        if (!cam) return { error: "No such camera" };
        const r = await cameraSnapshot(cam, settings);
        return { ok: true, at: r.at };
      },
      "camera.show": async ({ id }) => {
        const cam = (settings.cameras?.list || []).find((c) => c.id === id);
        if (!cam) return { error: "No such camera" };
        await watchCamera(cam, settings);
        return { ok: true };
      },
      "doorbell.test": () => {
        ringDoorbell(null, true);
        return { ok: true };
      },
      "sleep.set": ({ minutes }) => {
        setSleepTimer(minutes === "end" || minutes === "off" ? minutes : Math.max(1, Math.min(600, +minutes || 30)));
        return { ok: true };
      },
      "kids.set": ({ on }) => {
        if (on && !kids.pin) return { error: "Set a parent PIN on the TV first (Settings → Kids profile)." };
        setKids(!!on);
        return { ok: true };
      },
      "kids.more": ({ minutes = 30 }) => {
        update("kids.unlockUntil", Date.now() + Math.min(240, +minutes || 30) * 60000);
        return { ok: true };
      },
    },
  });

  // Phones hear when a recording is done.
  const jobStates = useRef({});
  useEffect(() => {
    const off = listen("media-jobs", (list) => {
      for (const j of list || []) {
        const before = jobStates.current[j.id];
        jobStates.current[j.id] = j.state;
        if (before === "running" && j.state !== "running" && j.kind === "record") {
          const msg = j.state === "done" ? t("Recording finished: {name}", { name: j.name }) : t("Recording stopped: {name}", { name: j.name });
          setToast(msg);
          if (settings.notify?.recordings !== false) notifyPhones(settings.notify, "YousufOS", msg, "red_circle");
        }
      }
    });
    return () => off.then((f) => f());
  }, [settings.notify, t]);

  // ---- Morning screen -----------------------------------------------------
  const morningShown = useRef("");
  useEffect(() => {
    const m = settings.morning;
    if (!m?.enabled || !loaded) return;
    const d = new Date(minute * 60000);
    const hhmm = `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
    const day = d.toDateString();
    if (hhmm === m.time && (m.days || [0, 1, 2, 3, 4, 5, 6]).includes(d.getDay()) && morningShown.current !== day && !jfPlaying && !liveTvPlaying && !adhan) {
      morningShown.current = day;
      setScreensaver(null);
      setMorning(true);
      if (m.chime) playChime(settings.adhan.volume);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [minute, settings.morning, loaded]);

  // ---- Daily update check -------------------------------------------------
  // "Try again" in the update help: check (and install) at the next minute.
  useEffect(() => {
    const retry = () => update("updates.lastCheck", 0);
    window.addEventListener("yos-update-retry", retry);
    return () => window.removeEventListener("yos-update-retry", retry);
  }, [update]);
  useEffect(() => {
    const u = settings.updates;
    // Android TV installs updates by itself, so it looks more often.
    const every = isAndroid() ? 6 : 20;
    if (!isTauri() || !loaded || !u?.auto || Date.now() - (u.lastCheck || 0) < every * 3600000) return;
    update("updates.lastCheck", Date.now());
    lookForUpdate(u).then((r) => {
      if (!r.available || r.latest === u.skip) return;
      if (isAndroid() && u.autoInstall !== false) {
        // Not in the middle of a video or the Adhan; the next check tries again.
        if (android().playerOpen() || adhan) {
          update("updates.lastCheck", 0);
          return;
        }
        setToast(t("Updating YousufOS to {version}…", { version: r.latest }));
        // The download can take a while: if a video, another app or the Adhan is
        // on by then, the install waits until it's over.
        const busyNow = () => android().playerOpen() || document.hidden || !!document.querySelector("[data-adhan-screen]");
        const whenFree = async () => {
          while (busyNow()) await new Promise((ok) => setTimeout(ok, 20000));
          // Android closes YousufOS in a moment: this says why.
          setUpdates(true);
          await new Promise((ok) => setTimeout(ok, 1200));
        };
        startUpdate(u, r.release, whenFree).catch((e) => {
          // Never fail quietly: say what's wrong and how to fix it.
          if (e?.code === "permission") showUpdateHelp("permission");
          else showUpdateHelp("failed", String(e?.message || e));
        });
        return;
      }
      setToast(t("YousufOS {version} is available: Settings → Updates", { version: r.latest }));
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [minute, loaded]);

  const common = { now: minuteNow, settings, schedule, go };
  const homeProps = {
    onSleep: () => setSleepMenu(true),
    settings: jfSettings,
    apps,
    wallpaper: settings.fun?.sky ? null : wallpaper,
    onLaunch,
    eid,
    ramadan,
    family: kidsOn ? [] : family.items,
    onJellyfin: kidsOn && !kidsAccount ? null : (item) => {
      setJfStart({ item, play: true });
      setJellyfin(normalizeServer(settings.appUrls?.jellyfin || "http://localhost:8096"));
    },
  };
  const Nav = layout.nav === "top" ? TopNav : Sidebar;
  // Falcon Mode: its own pages in front, unless something is on top of them or this page has more to say than they can yet.
  const nested = useNest({
    loaded, on: loaded && nestOn(settings), page: shownPage, settings,
    covered: !!((!isAndroid() && (toast || launching || volume || sleep)) || shared || morning || screensaver || reminder || doorbell || pcHelp || sleepMenu || sleepDark || lockReason || kidsPin || updates || board || soonMatch || reporting || leavePin || setupOpen || notes.length || adhan || intro || speeding || jellyfin || (!isAndroid() && (appOpen || tvPlaying)))
      || ((kidsOn || simpleOn) && !isAndroid()) || !!settings.fun?.sky || recitation.active || wallSource === "custom"
      || (!!ramadan && shownPage === "prayer" && !isAndroid())
      || (shownPage === "home" && (petOn
        || (["classic", "cinema", "discover"].includes(layout.id) && settings.jellyfin?.homeRow !== false && settings.jellyfin?.native !== false && !!settings.jellyfin?.auth))),
    photo: wallSource === "builtin" ? null : wallpaper, family: family.items, toast, loud: volume,
    state: {
      sleep: sleep ? (sleep.end ? t("At the end") : formatCountdown(Math.max(60000, sleepLeft), t)) : "", sleepEnd: !!sleep?.end, sleepUntil: sleep?.until || 0, canEnd: mediaPlaying,
      matches: kidsOn ? [] : family.matches.slice(0, 5).map((m) => {
        const own = settings.matches?.channels?.[m.league];
        const usual = usualChannel(m.league);
        return { id: m.id, title: matchName(m, i18n.lang), sub: [t(m.league), own ? own.name : usual && t("Usually on {name}", { name: usual })].filter(Boolean).join(" · "), when: m.at <= minute * 60000 ? t("Playing now") : whenWords(m.at, new Date(minute * 60000), t, i18n.locale, settings.clock24, m.noTime), own };
      }),
    },
    onSet: update, onDo: (ask) => nestDo(ask, { actions, settings, replace, t, lang: i18n.lang, ask: askTv, apps, onLaunch, report, setSleepTimer }),
    quick: falconAll(settings),
    onPage: (p) => {
      pendingFocus.current = null;
      setPage(p);
    },
    onAsk: (w) => {
      const app = w.app && [...apps, ...moreApps].find((a) => a.id === w.app);
      if (app) onLaunch(app);
      else if (w.read) onLaunch({ id: "news", name: t("News"), url: w.read, bg: "#0b0d12" });
      else if (w.watch) watchKept(w.watch);
      else if (w.film) {
        setJfStart({ item: w.film, play: false });
        setJellyfin(normalizeServer(settings.appUrls?.jellyfin || "http://localhost:8096"));
      }
      else if (w.page === "sleep") setSleepMenu(true);
      else if (w.page === "board") window.dispatchEvent(new Event("yos-board"));
      else if (w.page) go(w.page, w.section);
    },
  });
  useFalcon({ on: loaded && falconAll(settings) && !nested, name: jellyfin ? "jellyfin" : simpleOn ? "simple" : shownPage });
  const pages = {
    home: simpleOn ? (
      <SimpleHome {...common} update={update} apps={apps} onLaunch={onLaunch} onPlayingChange={setTvPlaying} onExit={() => (locked && lock.simple ? setLeavePin(true) : setSimple(false))} onReport={report} />
    ) : (
      loaded && (layout.load ? <Page key={layout.id} name={`home:${layout.id}`} onPlayingChange={setTvPlaying} {...common} {...homeProps} /> : <Home {...common} {...homeProps} />)
    ),
    apps: <Page name="apps" apps={apps} more={kidsOn ? [] : moreApps} onLaunch={onLaunch} />,
    search: nested && isAndroid() ? null : (
      <Page name="search"
        ask={askTv}
        settings={settings}
        apps={apps}
        onLaunch={onLaunch}
        onJellyfin={(item) => {
          setJfStart({ item, play: false });
          setJellyfin(normalizeServer(settings.appUrls?.jellyfin || "http://localhost:8096"));
        }}
      />
    ),
    livetv: nested && isAndroid() ? null : <Page name="livetv" settings={settings} update={update} paused={!!adhan} onPlayingChange={setTvPlaying} kids={kidsOn} />,
    games: <Page name="games" settings={settings} update={update} paused={!!adhan} onPlayingChange={setGamePlaying} />,
    prayer: (
      <Page name="prayer"
        {...common}
        ramadan={ramadan}
        update={update}
        onReadJuz={async (j) => {
          const q = await loadQuran();
          go("quran");
          if (!nestRead(q.juzStart[j - 1])) setQuranOpen({ index: q.juzStart[j - 1] });
        }}
      />
    ),
    quran: nested && isAndroid() ? null : <Page name="quran" key={quranOpen ? "open" : "index"} settings={settings} update={update} open={quranOpen} onOpened={() => setQuranOpen(null)} />,
    news: <Page name="news" settings={settings} onOpen={onLaunch} />,
    cameras: nested && isAndroid() ? null : <Page name="cameras" settings={settings} go={go} />,
    settings: nested && isAndroid() ? null : locked && !unlocked ? <SettingsLocked pin={lock.pin} onOpen={() => {
      setUnlocked(true);
      requestAnimationFrame(() => requestAnimationFrame(() => focusDefault(document.querySelector("[data-main]"))));
    }} /> : (
      <Page name="settings" settings={settings} update={update} section={section} setSection={setSection} actions={actions} customCount={custom.length} liveProxy={liveProxy} apps={apps} />
    ),
  };

  return (
    <div className="relative h-full w-full overflow-hidden">
      {settings.fun?.sky && !simpleOn ? <Suspense fallback={null}><Sky now={minuteNow} schedule={schedule} location={settings.location} still={settings.effects === "performance"} /></Suspense>
        : <Background images={wallpapers} fallback={builtIn} interval={settings.backgrounds.interval} onChange={setWallpaper} />}
      {page !== "home" && <div className="page-veil pointer-events-none absolute inset-0" style={{ animation: "page-in 300ms ease backwards" }} />}

      {!simpleOn && layout.nav !== "none" && <Nav
        look={layout.look}
        page={page}
        kids={kidsOn ? kidsPages : null}
        onExitKids={() => setKidsPin(true)}
        sleepLabel={sleep ? (sleep.end ? t("At the end") : formatCountdown(Math.max(60000, sleepLeft), t)) : null}
        onSleep={() => setSleepMenu(true)}
        onPreview={preview}
        onChoose={go}
        clock={formatTime(new Date(minute * 60000), settings.clock24, i18n.locale)}
        nextPrayer={t(schedule.next.en)}
        now={t("in {time}", { time: formatCountdown(schedule.next.time - minute * 60000, t) })}
      />}

      <main className="relative z-10 h-full">
        {(kept.includes(shownPage) ? kept : [...kept, shownPage]).map((id) => {
          const on = id === shownPage;
          return (
            <Activity key={id === "home" && simpleOn ? "simple" : id} mode={on ? "visible" : "hidden"}>
              <div data-main={on || undefined} data-body={id} className="page-body flex h-full flex-col">
                <div data-shown={on ? id : undefined} className="page-in min-h-0 flex-1">
                  <Still on={on}>{pages[id]}</Still>
                </div>
                {on && id === "home" && layout.ticker && settings.news.enabled && !kidsOn && !simpleOn && <NewsTicker />}
              </div>
            </Activity>
          );
        })}
      </main>

      {toast && (
        <div className="glass-strong fixed bottom-[5rem] start-1/2 z-[90] -translate-x-1/2 rtl:translate-x-1/2 rounded-full px-[1.8rem] py-[0.9rem] text-[1.1rem] shadow-2xl fade-up">
          {toast}
        </div>
      )}
      {jellyfin && !lockReason && (
        <Page name="jellyfin"
          server={jellyfin}
          start={jfStart}
          settings={jfSettings}
          update={update}
          timeLabel={formatTime(new Date(minute * 60000), settings.clock24)}
          onPlayingChange={setJfPlaying}
          onClose={() => {
            setJellyfin(null);
            setJfStart(null);
            lastInput.current = Date.now();
            requestAnimationFrame(() => restoreMain());
          }}
          onOpenWeb={() => {
            const app = apps.find((a) => a.id === "jellyfin") || { id: "jellyfin", name: "Jellyfin", url: jellyfin };
            setJellyfin(null);
            onLaunch({ ...app, url: jellyfin }, { web: true });
          }}
        />
      )}
      {page !== "quran" && !jellyfin && <NowReciting onOpen={() => go("quran")} />}
      <Suspense fallback={null}>
        {loaded && <Fun settings={settings} update={update} home={shownPage === "home" && !simpleOn && !jellyfin} quiet={!!(adhan || lockReason || screensaver || intro || gamePlaying)} />}
        {petOn && shownPage === "home" && !jellyfin && !screensaver && <Pet kind={settings.fun.pet} name={settings.fun.petName || t(settings.fun.pet === "oryx" ? "Reem" : "Saqr")} layout={layout.id} mood={mood} />}
        {intro && !adhan && <Intro key={intro.id} kind={intro.kind} words={intro.words} volume={isQuietTime(new Date(), schedule.today) ? 0 : 0.7} onDone={() => setIntro(null)} />}
      </Suspense>
      {speeding && !adhan && (
        <Suspense fallback={null}>
          <SpeedRun go={go} native={nativeLive(settings)} onDone={(r) => {
            // The last few versions, to compare.
            update("speed", (old = {}) => Object.fromEntries([...Object.entries(old).filter(([v]) => v !== __APP_VERSION__), [__APP_VERSION__, r]].slice(-6)));
            setSpeeding(false);
            go("settings", "system");
          }} />
        </Suspense>
      )}
      {shared && (
        <Suspense fallback={null}>
          <SharedView key={shared.key} share={shared} controlRef={sharedCtl} onState={onSharedState} onClose={closeShared} />
        </Suspense>
      )}
      {morning && <MorningScreen now={now} settings={settings} schedule={schedule} onClose={() => setMorning(false)} />}
      {launching && !(nested && isAndroid()) && <LaunchSplash app={launching} />}
      {volume && !(nested && isAndroid()) && <VolumeHud key={volume.at} level={volume.level} onDone={() => setVolume(null)} />}
      {screensaver && !lockReason && <Screensaver mode={screensaver} fallback={builtIn} settings={settings} schedule={schedule} wallpapers={wallpapers} />}
      {isAndroid() && <UpdateHelp onToast={setToast} />}
      {reminder && !adhan && <ReminderBanner reminder={reminder} volume={settings.adhan.volume} onDone={() => setReminder(null)} />}
      {doorbell && <DoorbellBanner key={doorbell.at} name={doorbell.name} seconds={doorbell.seconds} onDone={() => setDoorbell(null)} />}
      {pcHelp && <PcHelp onClose={() => setPcHelp(false)} />}
      {sleepMenu && (
        <SleepMenu
          sleep={sleep}
          canEnd={mediaPlaying}
          action={sleepAction}
          onSet={setSleepTimer}
          onAction={(a) => update("sleepAction", a)}
          onClose={() => {
            setSleepMenu(false);
            requestAnimationFrame(() => restoreMain());
          }}
        />
      )}
      {sleep?.until && sleepLeft <= 60000 && !sleepMenu && !(nested && isAndroid()) && (
        <SleepWarning
          seconds={Math.max(0, Math.round(sleepLeft / 1000))}
          onMore={() => setSleep({ until: Date.now() + 15 * 60000, minutes: 15 })}
          onCancel={() => setSleepTimer("off")}
        />
      )}
      {sleepDark && (
        <SleepScreen
          onWake={() => {
            setSleepDark(false);
            if (isAndroid()) android().keepScreenOn(true);
        if (isAndroid()) android().keepScreenOn(true);
            system("screen-on").catch(() => {});
          }}
        />
      )}
      {lockReason && (
        <KidsLock
          reason={lockReason}
          kids={kids}
          onMore={() => update("kids.unlockUntil", Date.now() + 30 * 60000)}
          onExit={() => setKids(false)}
        />
      )}
      {kidsPin && (
        <PinPad
          title={t("Parent PIN")}
          hint={t("Back to the full YousufOS")}
          onCancel={() => setKidsPin(false)}
          onSubmit={(pin) => {
            if (pin !== kids.pin) return false;
            setKidsPin(false);
            setKids(false);
            return true;
          }}
        />
      )}
      {updates && <Page name="updates" settings={settings} update={update} onClose={() => {
        setUpdates(false);
        requestAnimationFrame(() => restoreMain());
      }} />}
      {board && <FamilyBoard settings={settings} update={update} matches={family.matches} now={minuteNow} onClose={() => setBoard(false)}
          onWatch={(ch) => {
            setBoard(false);
            watchKept(ch);
          }} />}
      {soonMatch && !adhan && <MatchSoon key={soonMatch.id} match={soonMatch} now={now} channel={settings.matches?.channels?.[soonMatch.league]} clock24={settings.clock24} onClose={() => setSoonMatch(null)}
          onWatch={(ch) => {
            setSoonMatch(null);
            watchKept(ch);
          }} />}
      {reporting && <ReportBug settings={settings} before={reporting} where={screen().title} answer={answer} onClose={() => setReporting(null)}
          onSent={(sent) => {
            setAnswer(null);
            setAsked(sent);
          }} />}
      {leavePin && (
        <PinPad title={t("Settings PIN")} hint={t("To leave Simple mode")} onCancel={() => setLeavePin(false)}
          onSubmit={(pin) => {
            if (pin !== lock.pin) return false;
            setLeavePin(false);
            setSimple(false);
            return true;
          }} />
      )}
      {setupOpen && (
        <Page name="setup" settings={settings} update={update} detectLocation={runDetect} onDone={() => {
          update("setup.done", true);
          pendingFocus.current = null;
          setPage("home");
          requestAnimationFrame(() => requestAnimationFrame(() => focusDefault(document.querySelector("[data-main]"))));
        }} />
      )}
      {notes[0] && <NoteOverlay key={notes[0].fire} note={notes[0]} settings={settings} covered={!!adhan} onClose={closeNote} />}
      {adhan && <AdhanOverlay prayer={adhan} settings={settings} onClose={closeAdhan} iftar={adhan.preview === "iftar" || (!!ramadan && settings.ramadan?.iftarDua !== false && adhan.key === "maghrib")} />}
    </div>
  );
}
