// The first start of a new installation: language, city, what the TV has to
// allow, the dish's channels, and whether it's for someone who wants it simple.
// Settings -> System -> Run the setup again.
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Armchair, Check, Download, Globe, Languages, Layers, LayoutGrid, LocateFixed, MapPin, Radar, SatelliteDish, Tv } from "lucide-react";
import CountryPicker from "./CountryPicker";
import LayoutPicker from "../layouts/LayoutPicker";
import { MosqueIcon } from "./icons";
import { LANGUAGES } from "../i18n/languages";
import { findCountry } from "../lib/locations";
import { focusDefault } from "../lib/nav";
import { android, isAndroid, listen } from "../lib/platform";
import { useI18n } from "../lib/settings-store";
import { hasTuner, tunerChannels } from "../lib/tuner";

const readTv = () => {
  let info = {};
  try {
    info = isAndroid() ? JSON.parse(android().info()) : {};
  } catch {
    /* an older TV: everything stays "not yet" */
  }
  return { info, dish: tunerChannels() };
};

function Choice({ Icon, title, hint, on, done, onClick, isDefault }) {
  return (
    <button data-nav data-nav-default={isDefault || undefined} onClick={onClick}
      className={`focus-row flex w-full items-center gap-[1.4rem] rounded-[1.3rem] px-[1.6rem] py-[1.1rem] text-start ${on ? "bg-accent/20 ring-1 ring-accent/60" : "bg-ink/5"}`}>
      {Icon && <Icon className="accent-on-focus h-[2.2rem] w-[2.2rem] shrink-0 text-accent" />}
      <span className="min-w-0 flex-1">
        <span className="block text-[1.45rem] font-bold">{title}</span>
        {hint && <span className="dim-on-focus block text-[1.05rem] text-ink-dim">{hint}</span>}
      </span>
      {(done || on) && <Check className="h-[1.9rem] w-[1.9rem] shrink-0 text-emerald-400" strokeWidth={3} />}
    </button>
  );
}

export default function SetupWizard({ settings, update, detectLocation, onDone }) {
  const { t, lang } = useI18n();
  const steps = ["language", "look", "city", ...(isAndroid() ? ["allow"] : []), ...(hasTuner() ? ["dish"] : []), "who"];
  const [at, setAt] = useState(0);
  const step = steps[at];
  const [picking, setPicking] = useState(false);
  const [note, setNote] = useState("");
  const [tv, setTv] = useState(readTv);
  const country = findCountry(settings.location.country);
  const simple = !!settings.simple?.active;

  const back = useRef(null);
  useLayoutEffect(() => {
    back.current = () => setAt((n) => Math.max(0, n - 1));
  });
  useEffect(() => {
    const onKey = (e) => {
      if (document.querySelectorAll("[data-nav-scope]").length > 1) return;
      if (["Escape", "Backspace", "BrowserBack", "GoBack"].includes(e.key)) {
        e.preventDefault();
        e.stopImmediatePropagation();
        back.current();
      }
    };
    window.addEventListener("keydown", onKey, true);
    return () => window.removeEventListener("keydown", onKey, true);
  }, []);
  useEffect(() => {
    const id = requestAnimationFrame(() => focusDefault());
    return () => cancelAnimationFrame(id);
  }, [at]);
  // Back from one of the TV's own pages: see what was allowed.
  useEffect(() => {
    if (!isAndroid()) return;
    const again = () => setTv(readTv());
    const offs = [listen("tv-permission", again), listen("android-resume", again)];
    window.addEventListener("focus", again);
    return () => {
      offs.forEach((p) => p.then((f) => f()));
      window.removeEventListener("focus", again);
    };
  }, []);

  const last = at === steps.length - 1;
  const TITLES = {
    language: ["Welcome to YousufOS", "Choose your language"],
    look: ["How should it look?", "Pick one now; Settings → Appearance changes it at any time"],
    city: ["Where are you?", "For the prayer times and the weather"],
    allow: ["Two things to allow", "The TV opens a page for each: switch YousufOS on there, then press Back"],
    dish: ["Satellite channels", "If the dish cable is connected to this TV, its channels play right inside YousufOS"],
    who: ["Who is this TV for?", "You can change it at any time in Settings"],
  };
  const { status, channels } = tv.dish;
  return createPortal(
    <div data-nav-scope data-setup className="fixed inset-0 z-[78] flex items-center justify-center bg-[radial-gradient(circle_at_30%_20%,#20313c,#0a0f13_70%)] text-ink">
      <div className="flex max-h-[94vh] w-[68rem] flex-col">
        <div className="mb-[1.6rem] flex items-center gap-[1.2rem]">
          <MosqueIcon className="h-[3.4rem] w-[3.4rem] text-accent" strokeWidth={1.5} />
          <div>
            <h1 className="text-[2.6rem] font-bold leading-tight tracking-tight">{t(TITLES[step][0])}</h1>
            <p className="text-[1.25rem] text-ink-dim">{t(TITLES[step][1])}</p>
          </div>
        </div>
        <div key={step} className="page-in min-h-0 flex-1 space-y-[0.7rem] overflow-y-auto px-[0.6rem] py-[0.5rem]">
          {step === "language" && LANGUAGES.map((l) => (
            <Choice key={l.code} Icon={Languages} title={l.name} on={settings.language === l.code} isDefault={settings.language === l.code}
              onClick={() => (settings.language === l.code ? setAt(at + 1) : update("language", l.code))} />
          ))}
          {step === "look" && <LayoutPicker isDefault value={settings.layout} onPick={(v) => (v === (settings.layout || "classic") ? setAt(at + 1) : update("layout", v))} />}
          {step === "city" && (
            <>
              <Choice Icon={Globe} title={(lang === "ar" && country.ar) || country.short} hint={t("Press to change the country")} onClick={() => setPicking(true)} />
              <Choice Icon={LocateFixed} title={t("Find it automatically")} hint={note || t("From the internet connection")} onClick={() => detectLocation().then((m) => setNote(t(m)))} />
              <div className="flex flex-wrap gap-[0.6rem] pt-[0.5rem]">
                {country.cities.map((c, i) => {
                  const on = settings.location.city === c.name;
                  return (
                    <button key={c.name} data-nav data-nav-default={on || (i === 0 && !country.cities.some((x) => x.name === settings.location.city)) || undefined}
                      onClick={() => update({ location: { mode: "manual", city: c.name, lat: c.lat, lng: c.lng, label: `${c.name}, ${country.short}` } })}
                      className={`focus-row flex items-center gap-[0.5rem] rounded-full px-[1.4rem] py-[0.7rem] text-[1.2rem] font-semibold ${on ? "bg-accent text-on-accent" : "bg-ink/10"}`}>
                      {on && <MapPin className="h-[1.2rem] w-[1.2rem]" />}
                      {(lang === "ar" && c.ar) || c.name}
                    </button>
                  );
                })}
              </div>
            </>
          )}
          {step === "allow" && (
            <>
              <Choice Icon={Layers} title={t("Show over other apps")} hint={t("So the Adhan and reminders can come up over YouTube and Netflix")} done={tv.info.overlay} isDefault={!tv.info.overlay} onClick={() => android().openSettings("overlay")} />
              <Choice Icon={Download} title={t("Install updates")} hint={t("So YousufOS keeps itself up to date")} done={tv.info.installs} isDefault={tv.info.overlay && !tv.info.installs} onClick={() => android().openSettings("installs")} />
            </>
          )}
          {step === "dish" && (
            <>
              {status === "permission" ? (
                <Choice Icon={SatelliteDish} isDefault title={t("Allow the channel list")} hint={t("YousufOS needs it to show the TV's channels")} onClick={() => android().tvPermission()} />
              ) : (
                <Choice Icon={Tv} title={channels.length ? t("{n} channels found", { n: channels.length }) : t("No channels yet")} hint={channels.length ? t("They're in Live TV, sorted") : t("Scan once and they appear in Live TV")} done={channels.length > 0} isDefault={channels.length > 0} onClick={() => setAt(at + 1)} />
              )}
              <Choice Icon={Radar} title={t("Scan for channels")} hint={t("Choose Satellite, then Nilesat or Arabsat. It takes a few minutes")} isDefault={status !== "permission" && !channels.length} onClick={() => android().tvSetup()} />
            </>
          )}
          {step === "who" && (
            <>
              <Choice Icon={LayoutGrid} title={t("Everyone")} hint={t("The whole of YousufOS: apps, Live TV, games, the Qur'an")} on={!simple} isDefault={!simple} onClick={() => update("simple.active", false)} />
              <Choice Icon={Armchair} title={t("Someone who just wants to watch")} hint={t("Simple mode: a few big buttons and nothing to get lost in")} on={simple} isDefault={simple} onClick={() => update("simple.active", true)} />
              {isAndroid() && (
                <Choice Icon={Tv} title={t("Go straight to TV when it turns on")} hint={t("Opens the last channel, like an ordinary receiver")} on={settings.startup?.open === "last"} onClick={() => update("startup.open", settings.startup?.open === "last" ? "home" : "last")} />
              )}
            </>
          )}
        </div>
        <div className="mt-[1.4rem] flex items-center gap-[1rem] px-[0.6rem]">
          <button data-nav data-setup-next onClick={() => (last ? onDone() : setAt(at + 1))} className="focus-row rounded-full bg-accent px-[3rem] py-[0.9rem] text-[1.4rem] font-bold text-on-accent">
            {last ? t("Start") : t("Next step")}
          </button>
          {at > 0 && <button data-nav onClick={() => setAt(at - 1)} className="focus-row rounded-full bg-ink/10 px-[2rem] py-[0.9rem] text-[1.3rem] font-semibold">{t("Back")}</button>}
          <div className="flex-1" />
          <div className="flex gap-[0.5rem]">{steps.map((s, i) => <span key={s} className={`h-[0.6rem] rounded-full ${i === at ? "w-[2rem] bg-accent" : "w-[0.6rem] bg-ink/25"}`} />)}</div>
          {!last && <button data-nav onClick={onDone} className="focus-row rounded-full px-[1.6rem] py-[0.9rem] text-[1.15rem] text-ink-dim">{t("Skip setup")}</button>}
        </div>
      </div>
      {picking && (
        <CountryPicker value={settings.location.country} onClose={() => setPicking(false)}
          onPick={(c) => {
            const city = findCountry(c.code).cities[0];
            update({ location: { mode: "manual", country: c.code, city: city?.name || "", lat: city?.lat ?? 0, lng: city?.lng ?? 0, label: `${city?.name || c.name}, ${c.short || c.name}` } });
            setPicking(false);
          }} />
      )}
    </div>,
    document.body,
  );
}
