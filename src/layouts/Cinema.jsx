// Cinema: one picture, few words. A slide at the top (what you watched last,
// the next prayer, today's verse, the news), the apps in a dock, and rows below.
import { memo, useEffect, useMemo, useRef, useState } from "react";
import { Play } from "lucide-react";
import FamilyStrip from "../components/FamilyStrip";
import Weather from "../components/Weather";
import JellyfinHomeRow from "../jellyfin/HomeRow";
import { ayahOfTheDay } from "../data/quran";
import { formatHijri, toHijri } from "../lib/hijri";
import { useNews } from "../lib/news-store";
import { formatCountdown, formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { AppButton, Bar, ChannelLogo, Row } from "./shared";
import { useHomeTv } from "./useHomeTv";

// Down in the rows the picture steps back, so the words read well.
const shade = (e) => e.currentTarget.previousElementSibling.classList.toggle("on", e.currentTarget.scrollTop > 60);
const TURN = 14000; // ms a slide stays

function Slides({ slides }) {
  const { t } = useI18n();
  const [at, setAt] = useState(0);
  const n = slides.length;
  const i = at % n;
  const ref = useRef(null);
  const s = slides[i];
  useEffect(() => {
    const id = setTimeout(() => setAt((x) => (x + 1) % n), TURN);
    return () => clearTimeout(id);
  }, [at, n]);
  useEffect(() => {
    const el = ref.current;
    const h = (e) => {
      setAt((x) => (x + e.detail * (document.documentElement.dir === "rtl" ? -1 : 1) + n) % n);
      e.preventDefault();
    };
    el.addEventListener("nav-adjust", h);
    return () => el.removeEventListener("nav-adjust", h);
  }, [n]);
  return (
    <div className="flex min-w-0 flex-1 flex-col items-start justify-end">
      <div key={s.id} className="fade-up max-w-[62rem]">
        <div className="text-[1.15rem] font-bold uppercase tracking-[0.16em] text-accent">{s.kicker}</div>
        <div dir="auto" className={`mt-[0.6rem] line-clamp-2 font-bold leading-[1.15] tracking-tight text-ink ${s.long ? "text-[2.6rem]" : "text-[4.4rem]"}`} style={{ textShadow: "0 0.2rem 1.6rem var(--hero-shadow)", ...(s.quran ? { fontFamily: "var(--mushaf-font)", lineHeight: 1.7, fontWeight: 400, paddingTop: "0.8em", marginTop: "-0.4em" } : null) }}>{s.title}</div>
        {s.text && <div dir="auto" className="mt-[0.6rem] line-clamp-2 text-[1.45rem] text-ink-dim">{s.text}</div>}
        {s.bar}
      </div>
      <div className="mt-[1.5rem] flex items-center gap-[1.6rem]">
        <button ref={ref} data-nav data-adjust onClick={s.act} className="focus-row flex items-center gap-[0.7rem] rounded-full bg-ink/20 px-[2rem] py-[0.8rem] text-[1.35rem] font-bold">
          {s.play && <Play className="h-[1.3rem] w-[1.3rem] fill-current" />}
          {t(s.button)}
        </button>
        <span className="flex gap-[0.45rem]">
          {slides.map((x, k) => <i key={x.id} className={`h-[0.5rem] rounded-full ${k === i ? "w-[1.7rem] bg-ink" : "w-[0.5rem] bg-ink/35"}`} />)}
        </span>
      </div>
    </div>
  );
}

function Cinema({ now, settings, schedule, apps, onLaunch, go, eid, onJellyfin, ramadan, onPlayingChange, family }) {
  const { t, lang, locale } = useI18n();
  const { channels, programs, play } = useHomeTv({ settings, onPlayingChange, go });
  const news = useNews();
  const usable = apps.filter((a) => !a.hidden);
  const pinned = [...usable.filter((a) => a.pinned), ...usable.filter((a) => !a.pinned)].slice(0, 7);
  const rest = usable.filter((a) => !pinned.includes(a));
  const last = channels[0];
  const slides = useMemo(() => {
    const out = [];
    if (last) {
      const p = last.tuner && programs[last.tuner.id];
      out.push({ id: "tv", kicker: t("Keep watching"), title: p?.now || last.name, text: p?.now ? last.name : "", bar: p?.now ? <Bar p={p} className="mt-[1rem] w-[24rem]" /> : null, button: "Watch", play: true, act: () => play(last) });
    }
    const { next } = schedule;
    out.push({ id: "prayer", kicker: ramadan ? t("Ramadan") : t("Next prayer"), title: `${t(next.en)} · ${formatTime(next.time, settings.clock24, locale)}`, text: t("{time} remaining", { time: formatCountdown(next.time - now, t) }), button: "Prayer times", act: () => go("prayer") });
    const a = ayahOfTheDay(now);
    out.push({ id: "ayah", kicker: `${t("Ayah of the day")} · ${lang === "ar" ? a.surahAr : a.surah}`, title: a.ar, text: lang === "ar" ? "" : a.en, long: true, quran: true, button: "Read the Qur'an", act: () => go("quran") });
    const story = settings.news.enabled && news.items[0];
    if (story) out.push({ id: "news", kicker: `${t("News")} · ${story.source}`, title: story.title, long: true, button: "All the news", act: () => go("news") });
    return out;
  }, [last, programs, schedule, now, news.items, settings.news.enabled, settings.clock24, ramadan, t, lang, locale, play, go]);

  return (
    <>
    <div className="light-wash" />
    <div className="shade" />
    <div className="no-scrollbar h-full overflow-y-auto ps-[5rem] pe-[4rem]" onScroll={shade}>
      <div className="flex h-[min(35rem,calc(100vh-21.5rem))] items-end gap-[3rem] pt-[1rem]" data-nav-top>
        <Slides slides={slides} />
        <div className="shrink-0 pb-[0.4rem] text-end" style={{ textShadow: "0 0.15rem 1.2rem var(--hero-shadow)" }}>
          {eid && <div className="mb-[0.8rem] inline-block rounded-full bg-accent px-[1.2rem] py-[0.4rem] text-[1.05rem] font-bold text-on-accent">{t(`${eid} Mubarak`)}</div>}
          <div className="text-[1.45rem] font-semibold text-ink">{now.toLocaleDateString(locale, { weekday: "long", month: "long", day: "numeric" })}</div>
          <div className="mb-[0.3rem] mt-[0.1rem] text-[1.2rem] font-semibold text-accent">{formatHijri(toHijri(now, settings.prayer.hijriOffset), lang)}</div>
          {settings.showWeather !== false && <div className="flex justify-end"><Weather lat={settings.location.lat} lng={settings.location.lng} /></div>}
          <FamilyStrip items={family} className="mt-[1.4rem] items-end" card="w-[24rem]" />
        </div>
      </div>

      {/* (With only a few apps the tiles keep their size, or one alone would fill the screen.) */}
      <div data-nav-top style={pinned.length < 5 ? { width: `${pinned.length * 20}%` } : undefined} className="glass mt-[2.4rem] grid auto-cols-fr grid-flow-col gap-[1.2rem] rounded-[2rem] p-[1.4rem]">
        {pinned.map((app, i) => (
          <AppButton key={app.id} app={app} onLaunch={onLaunch} isDefault={i === 0}
            className="relative flex aspect-video items-center justify-center overflow-hidden rounded-[1.25rem] shadow-lg focus:z-10 focus:scale-[1.12] focus:shadow-[0_1.6rem_3rem_rgb(0_0_0/0.55)] focus:ring-[0.2rem] focus:ring-white" />
        ))}
      </div>

      <div className="space-y-[1.4rem] pb-[6rem] pt-[2.2rem]">
        {channels.length > 0 && (
          <Row title="My channels">
            {channels.map((ch) => {
              const p = ch.tuner && programs[ch.tuner.id];
              return (
                <button key={ch.url} data-nav onClick={() => play(ch)} className="group w-[19rem] shrink-0 text-start transition-transform focus:z-10 focus:scale-[1.07]">
                  <span className={`flex h-[10.7rem] items-center justify-center rounded-[1.25rem] group-focus:ring-[0.2rem] group-focus:ring-white ${ch.light ? "bg-white/90 text-black" : "bg-[color-mix(in_srgb,var(--canvas)_72%,var(--ink)_10%)]"}`}>
                    <ChannelLogo ch={ch} className="max-h-[6rem] max-w-[70%]" />
                  </span>
                  <span dir="auto" className="mt-[0.7rem] block truncate text-[1.2rem] font-semibold">{ch.name}</span>
                  <span dir="auto" className="block h-[1.4rem] truncate text-[1rem] text-ink-dim">{p?.now || ""}</span>
                  <Bar p={p} className="mt-[0.35rem]" />
                </button>
              );
            })}
          </Row>
        )}
        {onJellyfin && <div data-nav-row className="layout-bleed"><JellyfinHomeRow settings={settings} onOpen={onJellyfin} /></div>}
        {rest.length > 0 && (
          <Row title="More apps">
            {rest.map((app) => (
              <div key={app.id} className="w-[14.5rem] shrink-0">
                <AppButton app={app} onLaunch={onLaunch} className="peer relative flex aspect-video w-full items-center justify-center overflow-hidden rounded-[1.1rem] focus:z-10 focus:scale-[1.1] focus:ring-[0.2rem] focus:ring-white" />
                <div className="mt-[0.8rem] truncate text-center text-[1.05rem] font-semibold text-ink-dim peer-focus:text-ink">{app.name}</div>
              </div>
            ))}
          </Row>
        )}
      </div>
    </div>
    </>
  );
}

export default memo(Cinema);
