// Guide: television first. Your channels, then all of them, with what's on;
// the time, the prayers and a few apps at the side.
import { memo, useMemo } from "react";
import PrayerWidget from "../components/PrayerWidget";
import RamadanCard from "../components/RamadanCard";
import FamilyStrip from "../components/FamilyStrip";
import Weather from "../components/Weather";
import { formatHijri, toHijri } from "../lib/hijri";
import { formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import GuideList from "./GuideList";
import { AppButton } from "./shared";
import { useHomeTv } from "./useHomeTv";

function Guide({ now, settings, schedule, apps, onLaunch, go, eid, ramadan, onPlayingChange, family }) {
  const { t, lang, locale } = useI18n();
  const { channels, dish, play } = useHomeTv({ settings, onPlayingChange, go });
  const mine = channels.length;
  const all = useMemo(() => {
    const has = new Set(channels.map((c) => c.url));
    return [...channels, ...dish.filter((c) => !c.radio && !has.has(c.url))];
  }, [channels, dish]);
  const favs = useMemo(() => new Set((settings.iptv.favorites || []).map((c) => c.url)), [settings.iptv.favorites]);
  const usable = apps.filter((a) => !a.hidden);
  const some = [...usable.filter((a) => a.pinned), ...usable.filter((a) => !a.pinned)].slice(0, 6);
  const title = (text) => <h2 className="px-[1.2rem] pb-[0.5rem] pt-[1rem] text-[1.1rem] font-bold uppercase tracking-[0.14em] text-accent">{text}</h2>;
  return (
    <div className="flex h-full gap-[2.4rem] pb-[2rem] ps-[9rem] pe-[3.5rem] pt-[2.4rem]">
      <div className="glass-strong flex min-w-0 flex-1 flex-col rounded-[1.6rem] p-[1rem]">
        <GuideList className="min-h-0 flex-1" channels={all} favs={favs} clock24={settings.clock24}
          header={(i) => (i === 0 ? title(t("My channels")) : i === mine ? title(t("All channels")) : null)}
          onPlay={(ch, i) => (i < mine ? play(ch) : play(ch, dish, t("Satellite")))} />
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
