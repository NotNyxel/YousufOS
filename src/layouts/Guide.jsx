// Guide: television first. The channel you watched last, large, with what's on;
// your own channels as cards; the time, the prayers and a few apps at the side.
// The whole list is Live TV's: one press away, not here a second time.
import { memo } from "react";
import { Heart, LayoutGrid, Play } from "lucide-react";
import PrayerWidget from "../components/PrayerWidget";
import RamadanCard from "../components/RamadanCard";
import FamilyStrip from "../components/FamilyStrip";
import Weather from "../components/Weather";
import { formatHijri, toHijri } from "../lib/hijri";
import { formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { AppButton, Bar, ChannelLogo } from "./shared";
import { useHomeTv } from "./useHomeTv";

const CARDS = 8;
const CARD = "glass-strong ring-out relative flex min-w-0 flex-col rounded-[1.4rem] p-[1.3rem] text-start text-ink focus:z-10 focus:scale-[1.04]";

function Guide({ now, settings, schedule, apps, onLaunch, go, eid, ramadan, onPlayingChange, family }) {
  const { t, lang, locale } = useI18n();
  const { channels, dish, programs, play } = useHomeTv({ settings, onPlayingChange, go });
  const favs = new Set((settings.iptv.favorites || []).map((c) => c.url));
  const on = (ch) => ch?.tuner && programs[ch.tuner.id];
  const [first, ...rest] = channels;
  const p = on(first);
  const seen = !!first && (settings.iptv.recent || []).some((c) => c.url === first.url);
  const usable = apps.filter((a) => !a.hidden);
  const some = [...usable.filter((a) => a.pinned), ...usable.filter((a) => !a.pinned)].slice(0, 6);
  const clock = (at) => formatTime(new Date(at), settings.clock24, locale);
  return (
    <div className="flex h-full gap-[2.4rem] pb-[2.6rem] ps-[9rem] pe-[3.5rem] pt-[2.6rem]">
      <div className="light-wash" />
      <div className="flex min-w-0 flex-1 flex-col gap-[1.4rem]">
        <button data-nav data-nav-default data-channel onClick={() => (first ? play(first) : go("livetv"))}
          className="glass-strong ring-out relative flex min-h-0 flex-[1.15] items-stretch gap-[2rem] rounded-[1.8rem] p-[2.4rem] text-start text-ink focus:z-10 focus:scale-[1.015]">
          <span className="flex min-w-0 flex-1 flex-col">
            <span className="text-[1.25rem] font-bold text-accent">{seen ? t("Keep watching") : t("Live TV")}</span>
            <span className="mt-auto flex items-center gap-[1.2rem]">
              {first?.number && <span className="tabular text-[2.2rem] font-bold text-ink-faint">{first.number}</span>}
              <span dir="auto" className="min-w-0 truncate text-left text-[3.6rem] rtl:text-right font-extrabold leading-[1.2]">{first?.name || t("Live TV")}</span>
            </span>
            {p?.now ? (
              <>
                <span className="mt-[0.9rem] flex items-baseline justify-between gap-[2rem]"><span dir="auto" className="truncate text-left text-[1.7rem] rtl:text-right font-semibold">{p.now}</span><span className="tabular shrink-0 text-[1.25rem] text-ink-dim">{clock(p.end)}</span></span>
                <Bar p={p} className="mt-[0.9rem]" />
                {p.next && <span dir="auto" className="mt-[0.8rem] block truncate text-left text-[1.25rem] text-ink-dim rtl:text-right">{t("Next")}: {p.next}</span>}
              </>
            ) : <span className="mt-[0.9rem] text-[1.5rem] text-ink-dim">{first ? t("Watch") : t("All channels")}</span>}
          </span>
          <span className="flex w-[13rem] shrink-0 flex-col items-center justify-center gap-[1.6rem]">
            {first?.logo && <ChannelLogo ch={first} className="max-h-[6rem] max-w-[12rem]" />}
            <span className="flex h-[6.4rem] w-[6.4rem] items-center justify-center rounded-full bg-accent text-on-accent"><Play className="h-[2.8rem] w-[2.8rem] fill-current" /></span>
          </span>
        </button>
        <div className="grid min-h-0 flex-[1.6] grid-cols-3 grid-rows-3 gap-[1.2rem]">
          {rest.slice(0, CARDS).map((ch) => {
            const q = on(ch);
            return (
              <button key={ch.url} data-nav data-channel onClick={() => play(ch)} className={CARD}>
                <span className="flex w-full items-center gap-[0.8rem]">
                  {ch.logo ? <ChannelLogo ch={ch} className="max-h-[2.4rem] max-w-[4.6rem]" /> : ch.number && <span className="tabular text-[1.25rem] font-bold text-accent">{ch.number}</span>}
                  <span dir="auto" className="min-w-0 flex-1 truncate text-left text-[1.45rem] font-bold rtl:text-right">{ch.name}</span>
                  {favs.has(ch.url) && <Heart className="h-[1.2rem] w-[1.2rem] shrink-0 fill-red-400 text-red-400" />}
                </span>
                {q?.now && <span className="mt-auto block w-full"><span dir="auto" className="block truncate text-left text-[1.15rem] text-ink-dim rtl:text-right">{q.now}</span><Bar p={q} className="mt-[0.7rem]" /></span>}
              </button>
            );
          })}
          <button data-nav onClick={() => go("livetv")} className={`${CARD} justify-between`}>
            <LayoutGrid className="only-roomy h-[2rem] w-[2rem] shrink-0 text-accent" />
            <span className="block"><span className="block text-[1.45rem] font-bold">{t("All channels")}</span>{dish.length > 0 && <span className="tabular block text-[1.15rem] text-ink-dim">{dish.length}</span>}</span>
          </button>
        </div>
      </div>
      <div className="flex w-[25rem] shrink-0 flex-col gap-[1.6rem]">
        <div className="text-end" style={{ textShadow: "0 0.15rem 1.2rem var(--hero-shadow)" }}>
          {eid && <div className="mb-[0.6rem] inline-block rounded-full bg-accent px-[1.1rem] py-[0.35rem] font-bold text-on-accent">{t(`${eid} Mubarak`)}</div>}
          <div className="tabular text-[5.6rem] leading-none tracking-[-0.03em]" style={{ fontWeight: settings.clockWeight ?? 200 }}>{formatTime(now, settings.clock24, locale)}</div>
          <div className="mt-[0.8rem] text-[1.3rem] font-semibold">{now.toLocaleDateString(locale, { weekday: "long", month: "long", day: "numeric" })}</div>
          <div className="mb-[0.5rem] text-[1.15rem] font-semibold text-accent">{formatHijri(toHijri(now, settings.prayer.hijriOffset), lang)}</div>
          {settings.showWeather !== false && <div className="flex justify-end"><Weather lat={settings.location.lat} lng={settings.location.lng} /></div>}
        </div>
        <div className="[&>button]:w-full"><PrayerWidget schedule={schedule} now={now} clock24={settings.clock24} onOpen={() => go("prayer")} /></div>
        {ramadan && <RamadanCard info={ramadan} now={now} clock24={settings.clock24} onOpen={() => go("prayer")} />}
        <FamilyStrip items={family} card="w-full" max={ramadan ? 1 : 2} />
        <div className="mt-auto grid grid-cols-2 gap-[1.1rem]">
          {some.slice(0, (ramadan ? 4 : 6) - (family?.length ? 2 : 0)).map((app) => (
            <AppButton key={app.id} app={app} onLaunch={onLaunch} className="ring-out relative flex aspect-video items-center justify-center overflow-hidden rounded-[1rem] focus:z-10 focus:scale-[1.05]" />
          ))}
        </div>
      </div>
    </div>
  );
}

export default memo(Guide);
