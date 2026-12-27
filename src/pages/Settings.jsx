import { memo, useEffect, useLayoutEffect, useRef, useState } from "react";
import { PartyPopper, Baby, Cctv, Palette, MapPin, MonitorPlay, House, AppWindow, Tv, Pencil, BellRing, Languages, Music, Image as ImageIcon, Newspaper, Cpu, Play, LocateFixed, Globe, RefreshCw, LogOut, Power, RotateCcw, Moon, Smartphone, MonitorCog, Accessibility, Search, FlaskConical, Download } from "lucide-react";
import { OptionRow, ToggleRow, SliderRow, ActionRow, SectionTitle } from "../components/controls";
import { BackupRows, LockRows, LiveProxyRows, MorningRows, PhoneSection, PipRows, UpdatesRows } from "./SettingsExtra";
import { CamerasSection, KidsSection, RamadanRows } from "./SettingsMore";
import TextEntry from "../components/TextEntry";
import CountryPicker from "../components/CountryPicker";
import { MosqueIcon } from "../components/icons";
import { ACCENTS, useI18n, useSettings } from "../lib/settings-store";
import { LANGUAGES } from "../i18n/languages";
import { UI_FONTS, ARABIC_FONTS } from "../lib/fonts";
import { AMBIENT } from "../lib/ambient";
import { findCountry } from "../lib/locations";
import { METHODS } from "../lib/prayer";
import { COLLECTIONS } from "../lib/wallpapers";
import { loadWorldCatalog } from "../lib/worldWallpapers";
import { hexToRgb, hslToRgb, rgbToHex, rgbToHsl } from "../lib/color";
import { android, system, setAutostart, isTauri, isAndroid, isWindows } from "../lib/platform";
import { AndroidRows } from "./SettingsAndroid";
import LayoutPicker from "../layouts/LayoutPicker";
import SettingsSearch from "./SettingsSearch";
import { THEMES } from "../lib/themes";
import { DEFAULT_APPS } from "../lib/apps";
import { focusEl } from "../lib/nav";
import { BUILTIN_VOICES, deviceVoices, speakDua } from "../lib/dua-voice";
import { DEFAULT_REGIONS, REGIONS, TYPE_ORDER, displayName } from "../lib/catalog";
import { SAT_CATEGORIES } from "../lib/satellite";
import { hasTuner } from "../lib/tuner";
import { canFalcon, falconOn } from "../lib/falcon";
import { nestAgain, nestOk, useNestThere } from "../lib/nest";
import { useUpdates } from "../lib/update-store";
import { keyLabel } from "../lib/remote";
import FunSection from "./SettingsFun";
import RemoteButtons from "./RemoteButtons";
import { PcControlsList } from "../components/PcHelp";
import SpeedTest from "../components/SpeedTest";
import { ChannelRows, MyCategories, StartupRow } from "./SettingsChannels";
import { NoteRows } from "./SettingsNotes";
import { SimpleSection, TvSection } from "./SettingsSimple";

const GROUPS = [
  {
    label: "Look",
    items: [
      { id: "appearance", label: "Appearance", Icon: Palette },
      { id: "home", label: "Home Screen", Icon: House },
      { id: "backgrounds", label: "Backgrounds", Icon: ImageIcon },
      { id: "screensaver", label: "Screensaver", Icon: MonitorPlay },
      { id: "language", label: "Language", Icon: Languages },
      { id: "fun", label: "Fun", Icon: PartyPopper },
    ],
  },
  {
    label: "TV and apps",
    items: [
      { id: "livetv", label: "Live TV", Icon: Tv },
      { id: "simple", label: "Simple mode", Icon: Accessibility },
      { id: "apps", label: "Apps", Icon: AppWindow },
      { id: "tv", label: "TV", Icon: MonitorCog },
    ],
  },
  {
    label: "Prayer and reminders",
    items: [
      { id: "prayer", label: "Prayer & Adhan", Icon: MosqueIcon },
      { id: "reminders", label: "Reminders", Icon: BellRing },
      { id: "location", label: "Location", Icon: MapPin },
    ],
  },
  {
    label: "Sound and news",
    items: [
      { id: "sound", label: "Ambient Sound", Icon: Music },
      { id: "news", label: "News", Icon: Newspaper },
    ],
  },
  {
    label: "Family",
    items: [
      { id: "phone", label: "Phone & Remote", Icon: Smartphone },
      { id: "kids", label: "Kids profile", Icon: Baby },
      { id: "cameras", label: "Cameras", Icon: Cctv },
    ],
  },
  {
    label: "This device",
    items: [
      { id: "updates", label: "Updates", Icon: Download },
      { id: "system", label: "System", Icon: Cpu },
      { id: "experimental", label: "Experimental", Icon: FlaskConical },
    ],
  },
];
const TITLES = Object.fromEntries(GROUPS.flatMap((g) => g.items.map((s) => [s.id, s.label])));

const VOICE_HINTS = {
  makkah: "Masjid al-Haram, Makkah",
  madinah: "Masjid an-Nabawi, Madinah",
  mishary: "Sheikh Mishary Rashid Alafasy",
  dubai: "Sheikh Abdulrahman Al Hindi",
  sheikhzayed: "Plays ~/Music/Adhan/sheikhzayed.mp3. Until you add it, the Dubai adhan plays",
};

const sign = (v) => (v > 0 ? `+${v}` : `${v}`);

function ColorWheel({ hex }) {
  const { t } = useI18n();
  const { h, s } = rgbToHsl(hexToRgb(hex));
  const r = (s / 100) * 46;
  const x = 50 + r * Math.cos(((h - 90) * Math.PI) / 180);
  const y = 50 + r * Math.sin(((h - 90) * Math.PI) / 180);
  return (
    <div className="flex items-center gap-[2rem] px-[1.5rem] py-[1rem]">
      <div
        className="relative h-[11rem] w-[11rem] rounded-full shadow-2xl"
        style={{ background: "radial-gradient(circle, white 0%, transparent 70%), conic-gradient(red, yellow, lime, cyan, blue, magenta, red)" }}
      >
        <div
          className="absolute h-[1.6rem] w-[1.6rem] -translate-x-1/2 -translate-y-1/2 rounded-full border-[0.25rem] border-white shadow-lg"
          style={{ left: `${x}%`, top: `${y}%`, background: hex }}
        />
      </div>
      <div>
        <div className="h-[4rem] w-[9rem] rounded-[1rem] shadow-lg" style={{ background: hex }} />
        <div className="tabular mt-[0.6rem] text-[1.2rem] font-semibold uppercase">{hex}</div>
        <div className="text-[0.95rem] text-ink-faint">{t("Use the sliders below")}</div>
      </div>
    </div>
  );
}

const every = (t, v) => (v < 60 ? t("Every {n} min", { n: v }) : t("Every {n} hr", { n: v / 60 }));

function Settings({ settings, update, section, setSection, actions, customCount, liveProxy, apps = [] }) {
  const { t, lang } = useI18n();
  const { replace: replaceSettings } = useSettings();
  const nestThere = useNestThere();
  const [status, setStatus] = useState("");
  useEffect(() => {
    if (!status) return;
    const t = setTimeout(() => setStatus(""), 4000);
    return () => clearTimeout(t);
  }, [status]);

  // Finding a setting by name.
  const [asking, setAsking] = useState(false);
  const fresh = useUpdates().phase === "available"; // a dot beside Updates
  const [query, setQuery] = useState("");
  const titles = Object.fromEntries(Object.entries(TITLES).filter(([id]) => id !== "tv" || isAndroid()).map(([id, l]) => [id, t(l)]));
  const openFound = (r) => {
    setQuery("");
    setSection(r.section);
    // The section draws itself, then its row takes the highlight.
    setTimeout(() => focusEl([...document.querySelectorAll("[data-nav-enter] [data-label]")].find((el) => el.dataset.label === r.label)), 260);
  };

  // Back from a setting returns to its section in the list.
  const panel = useRef(null);
  const sectionTimer = useRef();
  useLayoutEffect(() => {
    const el = panel.current;
    if (!el) return;
    const onBack = (e) => {
      e.preventDefault();
      focusEl(document.querySelector(query ? "[data-settings-search]" : `[data-settings-section="${section}"]`));
    };
    el.addEventListener("nav-back", onBack);
    return () => el.removeEventListener("nav-back", onBack);
  });

  // Server addresses (Jellyfin on your PC, Home Assistant, …).
  const [editing, setEditing] = useState(null);
  const appUrl = (id) => settings.appUrls?.[id] || DEFAULT_APPS.find((a) => a.id === id)?.url || "";
  const SERVER_PORTS = { jellyfin: 8096, homeassistant: 8123 };
  const saveUrl = (id, raw) => {
    let v = raw.trim().replace(/\/+$/, "");
    if (v && !/^https?:\/\//i.test(v)) v = "http://" + v;
    // No port given: add the app's usual one.
    if (v && SERVER_PORTS[id] && !/^https?:\/\/[^/]+:\d+/i.test(v)) v = v.replace(/^(https?:\/\/[^/]+)/i, `$1:${SERVER_PORTS[id]}`);
    update("appUrls", (cur = {}) => {
      const next = { ...cur };
      if (v) next[id] = v;
      else delete next[id];
      return next;
    });
    setEditing(null);
    setStatus(v ? t("Saved: {url}", { url: v }) : t("Back to the default address"));
  };
  const showApps = settings.showApps ?? settings.homeLayout !== "quran";
  const showQuran = settings.showQuran ?? settings.homeLayout !== "row";
  const country = findCountry(settings.location.country);
  const [pickingCountry, setPickingCountry] = useState(false);
  // Wallpapers: where they come from, and the country picker for them.
  const bgs = settings.backgrounds;
  const wallSource = bgs.source || (bgs.collection === "custom" ? "custom" : bgs.local ? "local" : "builtin");
  const setWallSource = (v) => update({ backgrounds: { source: v, local: v === "local" } });
  const [wallPick, setWallPick] = useState(null); // "country" | "countries"
  const [photoCountries, setPhotoCountries] = useState(null);
  const openWallPick = (kind) => loadWorldCatalog().then((cat) => {
    setPhotoCountries(new Set(Object.keys(cat).filter((c) => cat[c].length)));
    setWallPick(kind);
  });
  const countryLabel = (code) => {
    const c = findCountry(code);
    return (lang === "ar" && c.ar) || c.short || c.name || code;
  };
  const placeName = settings.location.city || (lang === "ar" && country.ar) || country.short;
  const worldHint = t("Photos of {place} and the rest of {country} from Wikimedia Commons, changing through the day (needs internet)", {
    place: placeName,
    country: (lang === "ar" && country.ar) || country.short,
  });
  const rgb = hexToRgb(settings.customAccent);
  const hsl = rgbToHsl(rgb);
  const setHsl = (k, v) => update("customAccent", rgbToHex(hslToRgb({ ...hsl, [k]: v })));
  const setRgb = (k, v) => update("customAccent", rgbToHex({ ...rgb, [k]: v }));

  const content = {
    language: (
      <>
        <SectionTitle>Language</SectionTitle>
        <OptionRow isDefault label="Language" hint="Interface language · لغة الواجهة" value={settings.language} onChange={(v) => update("language", v)}
          options={LANGUAGES.map((l) => ({ value: l.code, label: l.name }))} />
        <div className="px-[1.5rem] pt-[1rem] text-[1rem] leading-relaxed text-ink-faint">
          {t("Arabic, Urdu and Persian switch the whole screen to right-to-left. Qur'an and hadith always show in Arabic with an English translation.")}
        </div>
      </>
    ),
    appearance: (
      <>
        <SectionTitle>Layout</SectionTitle>
        <LayoutPicker isDefault value={settings.layout} onPick={(v) => update("layout", v)} />
        <SectionTitle>Theme</SectionTitle>
        <OptionRow label="Theme" value={settings.theme === "amoled" ? "onyx" : settings.theme} onChange={(v) => update("theme", v)}
          options={Object.entries(THEMES).map(([value, t]) => ({ value, label: t.label }))} />
        <OptionRow label="Accent colour" value={settings.accent} onChange={(v) => update("accent", v)}
          options={[{ value: "theme", label: "Match theme" }, ...Object.keys(ACCENTS).filter((k) => k !== "theme").map((k) => ({ value: k, label: k[0].toUpperCase() + k.slice(1) })), { value: "custom", label: "Custom" }]} />
        <SectionTitle>Cards & background</SectionTitle>
        <SliderRow label="Card opacity" hint="Lower = more see-through glass" value={settings.panelOpacity} min={5} max={100} step={5} format={(v) => `${v}%`} onChange={(v) => update("panelOpacity", v)} />
        <SliderRow label="Card blur" hint="Blur behind cards (off in Performance mode)" value={settings.blur} min={0} max={48} step={4} format={(v) => (v ? `${v}px` : "Off")} onChange={(v) => update("blur", v)} />
        <SliderRow label="Wallpaper dimming" value={settings.wallDim} min={0} max={70} step={5} format={(v) => `${v}%`} onChange={(v) => update("wallDim", v)} />
        <OptionRow label="Visual effects" hint={{ full: "Moving wallpapers and blurred pages (needs a good GPU)", balanced: "Recommended for most TVs", performance: "No blur at all: smoothest on slower laptops" }[settings.effects]}
          value={settings.effects} onChange={(v) => update("effects", v)}
          options={[{ value: "full", label: "Full" }, { value: "balanced", label: "Balanced" }, { value: "performance", label: "Performance" }]} />
        <SectionTitle>Text & clock</SectionTitle>
        <OptionRow label="Interface font" value={settings.uiFont} onChange={(v) => update("uiFont", v)}
          options={Object.entries(UI_FONTS).map(([value, f]) => ({ value, label: f.label }))} />
        <OptionRow label="Qur'an & hadith font" value={settings.arabicFont} onChange={(v) => update("arabicFont", v)}
          options={Object.entries(ARABIC_FONTS).map(([value, f]) => ({ value, label: f.label }))} />
        <SliderRow label="Interface size" hint="Scales everything, like zoom" value={settings.uiScale} min={80} max={130} step={5} format={(v) => `${v}%`} onChange={(v) => update("uiScale", v)} />
        <OptionRow label="Clock style" value={settings.clockWeight} onChange={(v) => update("clockWeight", v)}
          options={[{ value: 200, label: "Light" }, { value: 400, label: "Regular" }, { value: 700, label: "Bold" }]} />
        <OptionRow label="Clock format" value={settings.clock24} onChange={(v) => update("clock24", v)}
          options={[{ value: false, label: "12-hour" }, { value: true, label: "24-hour" }]} />
        {settings.accent === "custom" && (
          <>
            <SectionTitle>Custom colour</SectionTitle>
            <ColorWheel hex={settings.customAccent} />
            <SliderRow label="Hue" value={hsl.h} min={0} max={359} step={5} format={(v) => `${v}°`} onChange={(v) => setHsl("h", v)}
              track="linear-gradient(90deg, red, yellow, lime, cyan, blue, magenta, red)" />
            <SliderRow label="Saturation" value={hsl.s} min={0} max={100} step={5} format={(v) => `${v}%`} onChange={(v) => setHsl("s", v)} />
            <SliderRow label="Brightness" value={hsl.l} min={10} max={90} step={5} format={(v) => `${v}%`} onChange={(v) => setHsl("l", v)} />
            <SliderRow label="Red" value={rgb.r} min={0} max={255} step={5} onChange={(v) => setRgb("r", v)} track={`linear-gradient(90deg, ${rgbToHex({ ...rgb, r: 0 })}, ${rgbToHex({ ...rgb, r: 255 })})`} />
            <SliderRow label="Green" value={rgb.g} min={0} max={255} step={5} onChange={(v) => setRgb("g", v)} track={`linear-gradient(90deg, ${rgbToHex({ ...rgb, g: 0 })}, ${rgbToHex({ ...rgb, g: 255 })})`} />
            <SliderRow label="Blue" value={rgb.b} min={0} max={255} step={5} onChange={(v) => setRgb("b", v)} track={`linear-gradient(90deg, ${rgbToHex({ ...rgb, b: 0 })}, ${rgbToHex({ ...rgb, b: 255 })})`} />
          </>
        )}
      </>
    ),
    home: (
      <>
        <SectionTitle>Home screen</SectionTitle>
        <ToggleRow isDefault label="Show app cards" hint={showQuran && showApps ? "One large app card (← → to switch) next to the Ayah of the day" : "Your pinned apps"} value={showApps} onChange={(v) => update("showApps", v)} />
        <ToggleRow label="Show the Ayah of the day" hint="Qur'an verse with translation and tafsir" value={showQuran} onChange={(v) => update("showQuran", v)} />
        {showQuran && (
          <OptionRow label="Ayah of the day: text" value={settings.quranCardText || "both"} onChange={(v) => update("quranCardText", v)}
            options={[{ value: "both", label: "Arabic and English" }, { value: "ar", label: "Arabic only" }, { value: "en", label: "English only" }]} />
        )}
        <ToggleRow label="Show today's hadith" hint="A short authentic hadith that changes daily" value={settings.showHadith} onChange={(v) => update("showHadith", v)} />
        {settings.showHadith && (
          <OptionRow label="Today's hadith: text" value={settings.hadithCardText || "both"} onChange={(v) => update("hadithCardText", v)}
            options={[{ value: "both", label: "Arabic and English" }, { value: "ar", label: "Arabic only" }, { value: "en", label: "English only" }]} />
        )}
        <ToggleRow label="Show news ticker" value={settings.news.enabled} onChange={(v) => update("news.enabled", v)} />
        <ToggleRow label="Show weather" hint="Today's temperature for your location, under the clock" value={settings.showWeather !== false} onChange={(v) => update("showWeather", v)} />
      </>
    ),
    reminders: (
      <>
        <NoteRows settings={settings} update={update} preview={actions.previewNote} />
        <SectionTitle>Istighfar · أستغفر الله</SectionTitle>
        <ToggleRow label="Istighfar reminders" hint="A gentle reminder now and then to say Astaghfirullah" value={settings.reminders.istighfar} onChange={(v) => update("reminders.istighfar", v)} />
        <OptionRow label="How often" value={settings.reminders.istighfarEvery} onChange={(v) => update("reminders.istighfarEvery", v)}
          options={[5, 10, 15, 20, 30, 45, 60, 90, 120, 180].map((v) => ({ value: v, label: every(t, v) }))} />
        <ToggleRow label="Quiet at night" hint="None from an hour after Isha until Fajr" value={settings.reminders.quietAtNight} onChange={(v) => update("reminders.quietAtNight", v)} />
        <ToggleRow label="Soft chime" value={settings.reminders.chime} onChange={(v) => update("reminders.chime", v)} />
        <ActionRow label="Preview reminder" Icon={Play} onAction={actions.previewIstighfar} />
        <SectionTitle>Eid takbir · تكبيرات العيد</SectionTitle>
        <ToggleRow label="Eid takbir" hint="Eve of Eid al-Fitr until Dhuhr · Day of Arafah until Asr on 13 Dhul-Hijjah" value={settings.reminders.takbir} onChange={(v) => update("reminders.takbir", v)} />
        <OptionRow label="How often" value={settings.reminders.takbirEvery} onChange={(v) => update("reminders.takbirEvery", v)}
          options={[5, 10, 15, 20, 30, 45, 60, 120].map((v) => ({ value: v, label: every(t, v) }))} />
        <ToggleRow label="Play takbir audio" hint="Sheikh Ali Mullah, Masjid al-Haram" value={settings.reminders.takbirSound} onChange={(v) => update("reminders.takbirSound", v)} />
        <ActionRow label="Preview takbir" Icon={Play} onAction={actions.previewTakbir} />
        <div className="px-[1.5rem] pt-[1rem] text-[1rem] text-ink-faint">{t("Istighfar and takbir reminders never interrupt an open app or the Adhan.")}</div>
      </>
    ),
    sound: (
      <>
        <SectionTitle>Ambient sound</SectionTitle>
        <OptionRow isDefault label="Sound" hint={settings.ambient.sound.startsWith("quran") ? "Streams from quranicaudio.com" : "Created live on the device, never repeats"}
          value={settings.ambient.sound} onChange={(v) => update("ambient.sound", v)}
          options={AMBIENT.map((a) => ({ value: a.id, label: a.label }))} />
        <SliderRow label="Volume" value={settings.ambient.volume} min={5} max={100} step={5} format={(v) => `${v}%`} onChange={(v) => update("ambient.volume", v)} />
        <OptionRow label="Play on" value={settings.ambient.onlyHome} onChange={(v) => update("ambient.onlyHome", v)}
          options={[{ value: true, label: "Home & screensaver" }, { value: false, label: "All YousufOS screens" }]} />
        <div className="px-[1.5rem] pt-[1rem] text-[1rem] text-ink-faint">{t("Ambient sound pauses for the Adhan, takbir, Live TV and apps.")}</div>
      </>
    ),
    location: (
      <>
        <SectionTitle>Location</SectionTitle>
        <OptionRow isDefault label="Mode" hint={settings.location.mode === "auto" ? "Detected from your internet connection" : "Pick a country and city below"}
          value={settings.location.mode}
          onChange={(v) => (v === "auto" ? actions.detectLocation().then(setStatus) : update("location.mode", "manual"))}
          options={[{ value: "auto", label: "Auto Detect" }, { value: "manual", label: "Manual" }]} />
        {settings.location.mode === "manual" ? (
          <>
            <ActionRow label="Country" hint={(lang === "ar" && country.ar) || country.short} Icon={Globe} onAction={() => setPickingCountry(true)} />
            <OptionRow label="City" value={settings.location.city}
              onChange={(name) => {
                const city = country.cities.find((c) => c.name === name);
                update({ location: { city: name, lat: city.lat, lng: city.lng, label: `${name}, ${country.short}` } });
              }}
              options={country.cities.map((c) => ({ value: c.name, label: (lang === "ar" && c.ar) || c.name }))} />
          </>
        ) : (
          <ActionRow label="Detect again" hint={`Currently ${settings.location.label}`} Icon={LocateFixed} onAction={() => actions.detectLocation().then(setStatus)} />
        )}
        <SectionTitle>Wallpapers</SectionTitle>
        <ToggleRow label="Wallpapers from your location" hint={worldHint} value={wallSource === "local"} onChange={(v) => setWallSource(v ? "local" : "builtin")} />
        <div className="px-[1.5rem] pt-[1rem] text-[1rem] text-ink-faint">
          {t("Coordinates")} {settings.location.lat.toFixed(4)}, {settings.location.lng.toFixed(4)}
        </div>
      </>
    ),
    prayer: (
      <>
        <SectionTitle>Calculation</SectionTitle>
        <OptionRow isDefault label="Calculation method" value={settings.prayer.method} onChange={(v) => update("prayer.method", v)}
          options={Object.entries(METHODS).map(([value, m]) => ({ value, label: m.label }))} />
        <OptionRow label="Asr time" value={settings.prayer.madhab} onChange={(v) => update("prayer.madhab", v)}
          options={[{ value: "shafi", label: "Standard" }, { value: "hanafi", label: "Hanafi" }]} />
        <OptionRow label="Hijri date adjustment" hint="Match local moon sighting" value={settings.prayer.hijriOffset}
          onChange={(v) => update("prayer.hijriOffset", v)}
          options={[-2, -1, 0, 1, 2].map((v) => ({ value: v, label: v === 0 ? t("None") : t("{n} day", { n: sign(v) }) }))} />
        <SectionTitle>Adhan</SectionTitle>
        <ToggleRow label="Play Adhan at prayer times" value={settings.adhan.enabled} onChange={(v) => update("adhan.enabled", v)} />
        <OptionRow label="Adhan voice" hint={VOICE_HINTS[settings.adhan.voice] || (settings.adhan.customPath || "Set adhan.customPath in config.json")}
          value={settings.adhan.voice} onChange={(v) => update("adhan.voice", v)}
          options={[{ value: "makkah", label: "Makkah" }, { value: "madinah", label: "Madinah" }, { value: "sheikhzayed", label: "Sheikh Zayed Mosque" }, { value: "dubai", label: "Dubai" }, { value: "mishary", label: "Mishary Alafasy" }, { value: "custom", label: "Custom" }]} />
        <SliderRow label="Volume" value={Math.round(settings.adhan.volume * 100)} min={0} max={100} step={5} format={(v) => `${v}%`}
          onChange={(v) => update("adhan.volume", v / 100)} />
        <ToggleRow label="Pause other media during Adhan" hint="Pauses YouTube, Netflix etc. and brings YousufOS to the front" value={settings.adhan.muteMedia} onChange={(v) => update("adhan.muteMedia", v)} />
        <ToggleRow label="Carry on watching after the Adhan" hint="The same video continues from where it paused" value={settings.adhan.resumeMedia !== false} onChange={(v) => update("adhan.resumeMedia", v)} />
        <ToggleRow label="Dua after the Adhan" hint="اللهم رب هذه الدعوة التامة… shown and read aloud when the Adhan ends" value={settings.adhan.dua !== false} onChange={(v) => update("adhan.dua", v)} />
        {settings.adhan.dua !== false && <DuaVoiceRows settings={settings} update={update} />}
        <ToggleRow label="Special Fajr Adhan" hint="Mishary Alafasy, maqam Hijaz, with “prayer is better than sleep”" value={settings.adhan.useFajrFile} onChange={(v) => update("adhan.useFajrFile", v)} />
        <ActionRow label="Test Adhan" hint="Shows the fullscreen notification now" Icon={Play} onAction={actions.testAdhan} />
        <RamadanRows settings={settings} update={update} actions={actions} />
      </>
    ),
    screensaver: (
      <>
        <SectionTitle>Screensaver</SectionTitle>
        <OptionRow isDefault label="Start after" value={settings.screensaver.timeout} onChange={(v) => update("screensaver.timeout", v)}
          options={[1, 2, 5, 10, 15, 30, 60].map((v) => ({ value: v, label: v < 60 ? t("{n} min", { n: v }) : t("1 hour") })).concat([{ value: 0, label: "Never" }])} />
        <OptionRow label="Style" value={settings.screensaver.mode} onChange={(v) => update("screensaver.mode", v)}
          options={[{ value: "clock", label: "Clock" }, { value: "prayer", label: "Prayer Focus" }, { value: "photos", label: "UAE Photography" }]} />
        <ActionRow label="Preview" hint="Press any key to exit" Icon={Play} onAction={actions.previewScreensaver} />
        <div className="px-[1.5rem] pt-[1rem] text-[1rem] text-ink-faint">{t("OLED protection is always on: the screensaver content drifts slightly every minute.")}</div>
        <MorningRows settings={settings} update={update} preview={actions.previewMorning} />
      </>
    ),
    backgrounds: (
      <>
        <SectionTitle>Wallpapers</SectionTitle>
        <OptionRow isDefault label="Wallpapers from"
          hint={{
            local: worldHint,
            builtin: "The built-in 4K photos of the UAE (no internet needed)",
            world: "Photos from around the world, a new mix every day (needs internet)",
            country: "Photos of the country you choose (needs internet)",
            countries: "Photos of the countries you choose, mixed (needs internet)",
            custom: "Your own photos, from the folder below",
          }[wallSource]}
          value={wallSource} onChange={setWallSource}
          options={[
            { value: "local", label: "Your country" },
            { value: "builtin", label: "UAE collection" },
            { value: "world", label: "Around the world" },
            { value: "country", label: "A country" },
            { value: "countries", label: "Several countries" },
            { value: "custom", label: "Your own images" },
          ]} />
        {wallSource === "local" && (
          <div className="px-[1.5rem] pb-[0.4rem] text-[1rem] text-ink-faint">
            {t("Your country comes from Settings → Location ({how}). Change it there to see another one.", { how: settings.location.mode === "auto" ? t("detected automatically") : t("chosen by you") })}
          </div>
        )}
        {wallSource === "country" && (
          <ActionRow label="Country" hint={countryLabel(bgs.country || settings.location.country)} Icon={Globe} onAction={() => openWallPick("country")} />
        )}
        {wallSource === "countries" && (
          <ActionRow label="Countries"
            hint={(bgs.countries || []).length ? (bgs.countries || []).map(countryLabel).join(" · ") : t("None chosen yet: photos from around the world")}
            Icon={Globe} onAction={() => openWallPick("countries")} />
        )}
        {(wallSource === "builtin" || wallSource === "local") && (
          <OptionRow label="Collection" hint={wallSource === "local" ? "Used when your country's photos can't be loaded" : undefined} value={bgs.collection === "custom" ? "all" : bgs.collection} onChange={(v) => update("backgrounds.collection", v)} options={COLLECTIONS.filter((c) => c.value !== "custom")} />
        )}
        <OptionRow label="Change every" value={settings.backgrounds.interval} onChange={(v) => update("backgrounds.interval", v)}
          options={[30, 60, 120, 300, 600].map((v) => ({ value: v, label: v < 60 ? t("{n} sec", { n: v }) : t("{n} min", { n: v / 60 }) }))} />
{(wallSource === "custom" || wallSource === "builtin") && (
        <ActionRow label="Custom images folder" hint={`${settings.backgrounds.customDir || "~/Pictures/YousufOS"} · ${t("{n} found", { n: customCount })}`} Icon={RefreshCw}
          onAction={() => actions.rescanImages().then((n) => setStatus(t("Found {n} custom images", { n })))} />)}
        <div className="px-[1.5rem] pt-[1rem] text-[1rem] leading-relaxed text-ink-faint">
          {t("Night photos (file names containing “night”) are shown after Maghrib, daytime photos after sunrise.")}
        </div>
      </>
    ),
    news: (
      <>
        <SectionTitle>News ticker</SectionTitle>
        <ToggleRow label="Show news ticker on Home" value={settings.news.enabled} onChange={(v) => update("news.enabled", v)} />
        {settings.news.feeds.map((f) => (
          <div key={f.url} className="flex items-center justify-between px-[1.5rem] py-[0.8rem]">
            <span className="text-[1.15rem] font-semibold">{f.label}</span>
            <span className="arabic text-[1.15rem] text-ink-dim">{f.name}</span>
          </div>
        ))}
        <div className="px-[1.5rem] pt-[0.6rem] text-[1rem] text-ink-faint">{t("Feeds can be changed in config.json under news.feeds.")}</div>
      </>
    ),
    apps: (
      <>
        {!isAndroid() && (<>
        <SectionTitle>Opening apps</SectionTitle>
        <OptionRow isDefault label="Open apps" hint={settings.appView.mode === "chrome" ? "Every app opens in Google Chrome" : "Inside YousufOS, no extra windows. Netflix, Shahid and other protected services always use Chrome"}
          value={settings.appView.mode} onChange={(v) => update("appView.mode", v)}
          options={[{ value: "auto", label: "Inside YousufOS" }, { value: "chrome", label: "Always in Chrome" }]} />
        <div className="px-[1.5rem] pb-[0.6rem] pt-[0.4rem] text-[1rem] leading-relaxed text-ink-faint">
          {t("Cookie pop-ups are accepted automatically and links stay in the same screen. If an app doesn't work well inside YousufOS, set it to Chrome below (or press Y on its tile).")}
        </div>
        <ToggleRow label="On-screen keyboard in apps" hint="Opens when the controller selects a text box (X also opens it)" value={settings.osk !== false} onChange={(v) => update("osk", v)} />
        <ToggleRow
          label="Remote navigation in apps"
          hint="The D-pad and remote arrows jump between buttons, posters and links on web apps like Netflix, with a highlight. The left stick still moves a pointer."
          value={settings.dpad !== false}
          onChange={(v) => update("dpad", v)}
        />
        </>)}
        <SectionTitle>Servers on your network</SectionTitle>
        <ActionRow label="Jellyfin server" hint={appUrl("jellyfin")} Icon={Pencil} onAction={() => setEditing("jellyfin")} />
        <ToggleRow
          label="YousufOS Jellyfin app"
          hint={isAndroid() ? "Jellyfin in the YousufOS style, made for the remote." : "Jellyfin in the YousufOS style, made for the remote and controller. Off: Jellyfin's own web page (Y on the tile also opens it)."}
          value={settings.jellyfin?.native !== false}
          onChange={(v) => update("jellyfin", (cur = {}) => ({ ...cur, native: v }))}
        />
        {settings.jellyfin?.auth && (
          <ActionRow
            label="Sign out of Jellyfin"
            hint={t("Signed in as {name}", { name: settings.jellyfin.auth.userName || "?" })}
            Icon={LogOut}
            onAction={() => update("jellyfin", (cur = {}) => ({ ...cur, auth: null }))}
          />
        )}
        <ActionRow label="Home Assistant address" hint={appUrl("homeassistant")} Icon={Pencil} onAction={() => setEditing("homeassistant")} />
        {settings.appView.mode !== "chrome" && (
          <>
            <SectionTitle>Per app</SectionTitle>
            {(settings.apps || DEFAULT_APPS).filter((a) => !a.drm && !a.chrome).map((a) => {
              const chrome = (settings.appView.chromeApps || []).includes(a.id);
              return (
                <ToggleRow key={a.id} label={a.name} hint={chrome ? "Opens in Chrome" : "Opens inside YousufOS"} value={!chrome}
                  onChange={(inside) => update("appView.chromeApps", (list = []) => (inside ? list.filter((x) => x !== a.id) : [...new Set([...list, a.id])]))} />
              );
            })}
          </>
        )}
      </>
    ),
    simple: <SimpleSection settings={settings} update={update} apps={apps} />,
    tv: <TvSection />,
    livetv: (
      <>
        <SectionTitle>Live TV</SectionTitle>
        {!isAndroid() && <OptionRow isDefault label="Player" hint={{ auto: "The built-in player first; if a channel won't play, mpv takes over", builtin: "Only the built-in player", mpv: "mpv plays almost every stream (installed with YousufOS)" }[settings.iptv.player || "auto"]}
          value={settings.iptv.player || "auto"} onChange={(v) => update("iptv.player", v)}
          options={[{ value: "auto", label: "Automatic" }, { value: "builtin", label: "Built-in" }, { value: "mpv", label: "mpv" }]} />}
        <OptionRow isDefault={isAndroid()} label={isAndroid() ? "Holding OK on a channel" : "Y on a channel"}
          hint={(settings.iptv.holdOk || "fav") === "menu" ? (isAndroid() ? "A quick menu: play, favourite or small window" : "A quick menu: play, favourite, small window or record") : "Adds it to Favourites (or removes it)"}
          value={settings.iptv.holdOk || "fav"} onChange={(v) => update("iptv.holdOk", v)}
          options={[{ value: "fav", label: "Favourite" }, { value: "menu", label: "Quick menu" }]} />
        {hasTuner() && (
          <>
            <OptionRow label="Channels in Live TV" value={settings.iptv.show || "both"} onChange={(v) => update("iptv.show", v)}
              hint={{ both: "The satellite dish and the internet (IP-TV) lists", sat: "Only the channels from the satellite dish", net: "Only the internet (IP-TV) lists" }[settings.iptv.show || "both"]}
              options={[{ value: "both", label: "Both" }, { value: "sat", label: "Satellite" }, { value: "net", label: "Internet" }]} />
            <OptionRow label="Satellite channel order" value={settings.iptv.satOrder || "smart"} onChange={(v) => update("iptv.satOrder", v)}
              hint={(settings.iptv.satOrder || "smart") === "smart" ? "Qur'an, kids, Egypt, series, films, sports, news, then by country" : "The numbers the TV gave them when it scanned"}
              options={[{ value: "smart", label: "Sorted" }, { value: "tv", label: "The TV's own" }]} />
          </>
        )}
        {isAndroid() && (
          <OptionRow label="Live preview in Live TV" value={settings.iptv.preview || "picture"} onChange={(v) => update("iptv.preview", v)}
            hint="A small live picture of the highlighted channel, next to the list"
            options={[{ value: "picture", label: "Picture only" }, { value: "sound", label: "With sound" }, { value: "off", label: "Off" }]} />
        )}
        <OptionRow label="Sort the channel lists by" hint={{ type: "Kind of channel: News, Religious, Kids, Movies, Music…", country: "Country", language: "Language" }[settings.iptv.groupBy || "type"]}
          value={settings.iptv.groupBy || "type"} onChange={(v) => update("iptv.groupBy", v)}
          options={[{ value: "type", label: "Type" }, { value: "country", label: "Country" }, { value: "language", label: "Language" }]} />
        <ChannelRows settings={settings} update={update} setStatus={setStatus} />
        <MyCategories settings={settings} update={update} />
        <SectionTitle>Categories in Live TV</SectionTitle>
        <div className="px-[1.5rem] pb-[0.4rem] text-[1rem] leading-relaxed text-ink-faint">{t("Turn off what you don't want to see. In Live TV, {key} on a category hides it too.", { key: keyLabel("y", t) })}</div>
        {(() => {
          const hidden = settings.iptv.hidden || [];
          const byKey = new Map();
          if (hasTuner()) for (const label of [...SAT_CATEGORIES.map((c) => c[1]), "Radio"]) byKey.set(label.toLowerCase(), label);
          for (const label of TYPE_ORDER) byKey.set(label.toLowerCase(), label);
          // Countries and languages hidden from Live TV itself.
          for (const k of hidden) if (!byKey.has(k)) byKey.set(k, /^[a-z]{2}$/.test(k) ? displayName("region", k, lang) : k[0].toUpperCase() + k.slice(1));
          return [...byKey].map(([k, label]) => (
            <ToggleRow key={k} label={label} value={!hidden.includes(k)} onChange={(v) => update("iptv.hidden", (l = []) => (v ? l.filter((x) => x !== k) : [...new Set([...l, k])]))} />
          ));
        })()}
        <SectionTitle>Regions in your channel lists</SectionTitle>
        {REGIONS.map((r) => {
          const on = (settings.iptv.regions || DEFAULT_REGIONS).includes(r.id);
          const sample = r.id === "intl" ? t("Channels made for the whole world") : r.id === "other" ? t("Everywhere else") : r.id === "africa" ? displayName("region", "NG", lang) + ", " + displayName("region", "KE", lang) + ", " + displayName("region", "ZA", lang) + "…" : r.countries.slice(0, 5).map((c) => displayName("region", c, lang)).join(", ") + (r.countries.length > 5 ? "…" : "");
          return (
            <ToggleRow key={r.id} label={r.label} hint={sample} value={on}
              onChange={(v) => update("iptv.regions", (l = DEFAULT_REGIONS) => (v ? [...new Set([...l, r.id])] : l.filter((x) => x !== r.id)))} />
          );
        })}
        <div className="px-[1.5rem] pt-[0.6rem] text-[1rem] leading-relaxed text-ink-faint">
          {t("“Official channels” are the broadcasters' own live streams. Other lists are free streams collected by iptv-org; some are blocked outside their home country.")}
        </div>
        <div className="px-[1.5rem] pt-[0.8rem] text-[1rem] leading-relaxed text-ink-faint">
          {t("Add your own playlists in config.json under iptv.playlists, e.g. [{ \"label\": \"My list\", \"url\": \"https://…/list.m3u\" }].")}
        </div>
        <LiveProxyRows settings={settings} update={update} status={liveProxy || {}} />
        <PipRows settings={settings} update={update} />
      </>
    ),
    fun: <FunSection settings={settings} update={update} />,
    phone: <PhoneSection settings={settings} update={update} setStatus={setStatus} />,
    cameras: <CamerasSection settings={settings} update={update} actions={actions} />,
    kids: <KidsSection settings={settings} update={update} setStatus={setStatus} actions={actions} />,
    ...((canFalcon() || nestThere) && {
      experimental: (
        <>
          <p className="px-[1.5rem] pb-[1rem] text-[1.1rem] leading-relaxed text-ink-dim">{t("New things that are still being tried out. They come in the small updates (3.7.1, 3.7.2…); if one misbehaves, switch it off here.")}</p>
          {canFalcon() && <ToggleRow label="Falcon Mode" hint="The TV draws every screen itself, in Kotlin (Android's own language), instead of the web engine: much quicker with the remote."
            value={falconOn(settings)} onChange={(v) => update({ experimental: { falcon: v, homeOff: "", stops: null }, iptv: { nativeOff: "" } })} />}
          {nestThere && <ToggleRow label={isAndroid() ? "Kotlin only (early)" : "Falcon Mode (early)"}
            hint={isAndroid() ? "Without any web engine: so far Home (Classic and Guide), Prayer, Apps and News. Everything else opens as before." : "Written in Rust, without any web engine: so far Home (Classic and Guide), Prayer, Apps and News. Everything else opens as before."}
            value={settings.experimental?.nest === true} onChange={(v) => {
              nestAgain();
              update({ experimental: { nest: v } });
            }} />}
          <div className="px-[1.5rem] pt-[0.8rem] text-[1.05rem] leading-relaxed text-ink-dim">
            {canFalcon() && <div>{t("All the pages, menus and games, in every layout and language. Only a video that plays inside a page is still shown by the web engine.")}</div>}
            <div>{t("Everything looks the same. If something doesn't, switch it off to compare, and tell us with a bug report.")}</div>
            {((settings.experimental?.nest === true && nestThere && !nestOk()) || (canFalcon() && falconOn(settings) && settings.experimental?.homeOff === __APP_VERSION__)) && <div className="mt-[0.6rem] text-accent">{t("It's resting for now, because YousufOS stopped twice in it. Switch it off and on to try again.")}</div>}
          </div>
        </>
      ),
    }),
    ...(isTauri() && { updates: <UpdatesRows settings={settings} update={update} /> }),
    system: (
      <>
        {isAndroid() ? (<><StartupRow settings={settings} update={update} /><AndroidRows /><RemoteButtons settings={settings} update={update} /></>) : (<>
        <SectionTitle>Startup</SectionTitle>
        <ToggleRow label="Launch YousufOS at login" value={settings.autostart}
          onChange={(v) => {
            update("autostart", v);
            setAutostart(v).catch((e) => setStatus(String(e)));
          }} />
        <OptionRow label="Browser for protected apps" hint="Google Chrome is needed for Netflix and Prime Video (DRM)" value={settings.browser} onChange={(v) => update("browser", v)}
          options={[{ value: "", label: "Automatic" }, { value: "google-chrome", label: "Google Chrome" }, { value: "chromium", label: "Chromium" }, { value: "microsoft-edge", label: "Edge" }]} />
        </>)}
        {isTauri() && <BackupRows settings={settings} replace={replaceSettings} setStatus={setStatus} />}
        {!isAndroid() && (<>
        <PcControlsList />
        </>)}
        <LockRows settings={settings} update={update} />
        <SpeedTest settings={settings} />
        <SectionTitle>Setup</SectionTitle>
        <ActionRow label="Run the setup again" hint="Language, city, permissions, channels and Simple mode, step by step" Icon={RotateCcw} onAction={() => update("setup.done", false)} />
        <SectionTitle>Power</SectionTitle>
        {!isAndroid() && isTauri() && <ActionRow label="Window or full screen" hint="F11" Icon={AppWindow} onAction={() => system("window")} />}
        {!isAndroid() && <ActionRow label={isWindows() ? "Exit to the Windows desktop" : "Exit to Ubuntu desktop"} hint="Closes the launcher" Icon={LogOut} confirm onAction={() => system("exit")} />}
        <ActionRow label="Reload YousufOS" Icon={RotateCcw} onAction={() => location.reload()} />
        {!isAndroid() && (<>
        <ActionRow label="Sleep" Icon={Moon} confirm onAction={() => system("suspend")} />
        <ActionRow label="Restart computer" Icon={RotateCcw} confirm danger onAction={() => system("reboot")} />
        <ActionRow label="Shut down" Icon={Power} confirm danger onAction={() => system("poweroff")} />
        </>)}
        <div className="px-[1.5rem] pt-[1.2rem] text-[1rem] text-ink-faint">
          YousufOS {__APP_VERSION__} · {isAndroid() ? t("Android TV") : isTauri() ? t("Desktop runtime") : t("Browser preview")}
        </div>
      </>
    ),
  };

  return (
    <div data-keep={query ? "no" : undefined} className="flex h-full gap-[2.5rem] pb-[3rem] ps-[9rem] pe-[4rem] pt-[4rem]">
      <div className="flex w-[20rem] shrink-0 flex-col" data-nav-trap="y">
        <div className="mb-[1.2rem] flex items-center justify-between gap-[0.8rem]">
          <h1 className="text-[2.6rem] font-bold tracking-tight">{t("Settings")}</h1>
          {/* Android TV: the TV's own settings (Wi-Fi, picture, sound, inputs), one press away. */}
          {isAndroid() && (
            <button data-nav data-tv-settings onClick={() => android().openSettings("")} className="focus-row flex shrink-0 items-center gap-[0.5rem] rounded-full bg-ink/10 px-[1rem] py-[0.6rem] text-[1rem] font-semibold">
              <MonitorCog className="h-[1.3rem] w-[1.3rem]" /> {t("TV settings")}
            </button>
          )}
        </div>
        <div className="no-scrollbar -mx-[0.6rem] min-h-0 flex-1 space-y-[0.2rem] overflow-y-auto px-[0.6rem] pb-[0.6rem]">
          <button data-nav data-settings-search onClick={() => setAsking(true)} className={`focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.62rem] text-start text-[1.15rem] font-semibold ${query ? "bg-ink/10 text-ink" : "text-ink-dim"}`}>
            <Search className="h-[1.5rem] w-[1.5rem]" strokeWidth={1.8} />
            <span className="truncate">{query ? `“${query}”` : t("Find a setting")}</span>
          </button>
          {GROUPS.map((g) => (
            <div key={g.label}>
              <div className="px-[1.2rem] pb-[0.2rem] pt-[0.8rem] text-[0.85rem] font-bold uppercase tracking-[0.14em] text-ink-faint">{t(g.label)}</div>
              {g.items.filter((s) => (s.id !== "tv" || isAndroid()) && (s.id !== "experimental" || canFalcon() || nestThere) && (s.id !== "updates" || isTauri())).map(({ id, label, Icon }) => (
            <button
              key={id}
              data-nav
              data-nav-default={id === section || undefined}
              data-settings-section={id}
              onFocus={() => {
                // Show the section once you stop on it, so moving down the list stays quick.
                clearTimeout(sectionTimer.current);
                sectionTimer.current = setTimeout(() => {
                  setQuery("");
                  setSection(id);
                }, 160);
              }}
              className={`focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.62rem] text-start text-[1.15rem] font-semibold ${
                section === id && !query ? "bg-ink/10 text-ink" : "text-ink-dim"
              }`}
            >
              <Icon className="h-[1.5rem] w-[1.5rem]" strokeWidth={1.8} />
              {t(label)}
              {id === "updates" && fresh && <span className="ms-auto h-[0.8rem] w-[0.8rem] rounded-full bg-accent" />}
            </button>
              ))}
            </div>
          ))}
        </div>
      </div>
      <div ref={panel} data-nav-enter className="glass min-w-0 flex-1 overflow-y-auto rounded-[1.8rem] p-[1.2rem]" key={query ? `find-${query}` : section}>
        <div className="fade-up">{query ? <SettingsSearch query={query} content={content} titles={titles} onOpen={openFound} /> : content[section]}</div>
        {status && <div className="mx-[1.5rem] mt-[1rem] rounded-[0.8rem] bg-accent/15 px-[1rem] py-[0.7rem] text-[1rem] text-accent">{status}</div>}
        {wallPick && photoCountries && (
          <CountryPicker
            only={photoCountries}
            multi={wallPick === "countries"}
            title={wallPick === "countries" ? t("Choose countries for the wallpapers") : t("Choose a country for the wallpapers")}
            value={bgs.country || settings.location.country}
            values={bgs.countries || []}
            onClose={() => setWallPick(null)}
            onPick={(c) => {
              if (wallPick === "countries") {
                update("backgrounds.countries", (l = []) => (l.includes(c.code) ? l.filter((x) => x !== c.code) : [...l, c.code]));
                return;
              }
              update("backgrounds.country", c.code);
              setWallPick(null);
            }}
          />
        )}
        {pickingCountry && (
          <CountryPicker
            value={country.code}
            onClose={() => setPickingCountry(false)}
            onPick={(c) => {
              const city = c.cities[0];
              update({ location: { country: c.code, city: city.name, lat: city.lat, lng: city.lng, label: `${city.name}, ${c.short}` }, prayer: { method: c.method } });
              setPickingCountry(false);
              setStatus(t("Location set to {place}. Prayer times use the {method} method.", { place: `${city.name}, ${(lang === "ar" && c.ar) || c.short}`, method: t(METHODS[c.method]?.label || c.method) }));
            }}
          />
        )}
        {asking && (
          <TextEntry title={t("Find a setting")} hint={t("Part of its name is enough, e.g. adhan, clock, wallpaper")} value={query} layout="text" arabic={lang === "ar"} saveLabel={t("Search")} onClose={() => setAsking(false)}
            onSave={(v) => {
              setAsking(false);
              setQuery(v.trim());
              if (v.trim()) setTimeout(() => focusEl(document.querySelector("[data-found] [data-nav-default]")), 450);
            }} />
        )}
        {editing && (
          <TextEntry
            title={editing === "jellyfin" ? t("Jellyfin server") : t("Home Assistant address")}
            hint={editing === "jellyfin" ? t("The address of the PC running Jellyfin, e.g. 192.168.1.20 (Jellyfin on that PC: Dashboard → Networking)") : t("e.g. homeassistant.local or 192.168.1.30")}
            value={appUrl(editing)}
            port={SERVER_PORTS[editing]}
            onSave={(v) => saveUrl(editing, v)}
            onClose={() => setEditing(null)}
          />
        )}
      </div>
    </div>
  );
}

export default memo(Settings);

// The voice reading the dua after the Adhan: built-in recordings, the device's own Arabic voices, or none.
function DuaVoiceRows({ settings, update }) {
  const { t } = useI18n();
  const [device, setDevice] = useState([]);
  const preview = useRef(null);
  useEffect(() => {
    let live = true;
    deviceVoices().then((v) => live && setDevice(v));
    return () => {
      live = false;
      preview.current?.stop();
    };
  }, []);
  const value = settings.adhan.duaVoice || "kareem";
  const options = [
    ...BUILTIN_VOICES.map((v) => ({ value: v.id, label: v.label })),
    ...device.map((v) => ({ value: v.id, label: v.label })),
    { value: "off", label: "Text only (no voice)" },
  ];
  if (!options.some((o) => o.value === value)) options.splice(BUILTIN_VOICES.length, 0, { value, label: t("Device voice (not found)") });
  return (
    <>
      <OptionRow label="Dua voice" hint={device.length ? "Built-in voices, or this device's own Arabic voices" : "Built-in voices (this device has no Arabic voice of its own)"}
        value={value} onChange={(v) => update("adhan.duaVoice", v)} options={options} />
      <ActionRow label="Hear the dua" hint="Plays it now with this voice" Icon={Play} onAction={() => {
        preview.current?.stop();
        preview.current = speakDua(value === "off" ? "kareem" : value, settings.adhan.volume);
      }} />
    </>
  );
}
