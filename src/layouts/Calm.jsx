// Calm: the picture, the time, and a short list of words. No menu: this is it.
import { memo } from "react";
import Weather from "../components/Weather";
import { formatHijri, toHijri } from "../lib/hijri";
import { formatCountdown, formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { useHomeTv } from "./useHomeTv";

function Calm({ now, settings, schedule, apps, onLaunch, go, eid, onPlayingChange, onSleep, family }) {
  const { t, lang, locale } = useI18n();
  const { channels, programs, play } = useHomeTv({ settings, onPlayingChange, go, limit: 3 });
  const usable = apps.filter((a) => !a.hidden);
  const some = [...usable.filter((a) => a.pinned), ...usable.filter((a) => !a.pinned)].slice(0, 5);
  const ch = channels[0];
  const p = ch?.tuner && programs[ch.tuner.id];
  const word = (key, label, act, sub, first) => (
    <button key={key} data-nav data-nav-default={first || undefined} onClick={act}
      className="calm-word flex w-[46rem] items-baseline gap-[1rem] py-[0.35rem] text-start text-[2.1rem] font-medium text-ink/55 focus:font-bold focus:text-ink">
      <span dir="auto" className="truncate">{label}</span>
      {sub && <span dir="auto" className="truncate text-[1.2rem] font-medium text-accent">{sub}</span>}
    </button>
  );
  return (
    <div className="flex h-full items-end justify-between px-[6rem] pb-[5rem] pt-[4rem]" style={{ textShadow: "0 0.1rem 1.4rem var(--hero-shadow), 0 0 0.4rem var(--hero-shadow)" }}>
      <div className="calm-veil" />
      <div className="flex flex-col items-start">
        <div data-nav-row className="flex flex-col items-start">
        {ch && word("tv", ch.name, () => play(ch), p?.now || t("Keep watching"), true)}
        {word("livetv", t("Live TV"), () => go("livetv"), "", !ch)}
        {some.map((a) => word(a.id, a.name, () => onLaunch(a)))}
        {family?.length > 0 && word("family", t("Family board"), () => window.dispatchEvent(new Event("yos-board")), family[0].title)}
        {word("quran", t("Qur'an"), () => go("quran"))}
        {word("prayer", t("Prayer"), () => go("prayer"))}
        </div>
        <div data-nav-row className="mt-[1.6rem] flex gap-[2.2rem]">
          {[["search", "Search"], ["apps", "Apps"], ["games", "Games"], ["news", "News"], ["cameras", "Cameras"], ["settings", "Settings"]].map(([id, label]) => (
            <button key={id} data-nav onClick={() => go(id)} className="calm-word text-[1.35rem] font-medium text-ink/60 focus:font-bold focus:text-ink">{t(label)}</button>
          ))}
          <button data-nav onClick={onSleep} className="calm-word text-[1.35rem] font-medium text-ink/60 focus:font-bold focus:text-ink">{t("Sleep timer")}</button>
        </div>
      </div>
      <div className="shrink-0 text-end">
        {eid && <div className="mb-[1rem] text-[1.6rem] font-bold text-accent">{t(`${eid} Mubarak`)}</div>}
        <div className="tabular text-[12rem] leading-[0.95] tracking-[-0.04em]" style={{ fontWeight: settings.clockWeight ?? 200 }}>{formatTime(now, settings.clock24, locale).replace(/\s?(AM|PM|ص|م)$/i, "")}</div>
        <div className="mt-[1rem] text-[1.6rem] font-medium">{now.toLocaleDateString(locale, { weekday: "long", month: "long", day: "numeric" })}</div>
        <div className="mt-[0.2rem] text-[1.3rem] font-semibold text-accent">{formatHijri(toHijri(now, settings.prayer.hijriOffset), lang)}</div>
        <div className="mb-[0.6rem] mt-[1rem] text-[1.4rem] font-medium">{t(schedule.next.en)} {formatTime(schedule.next.time, settings.clock24, locale)} <span className="text-ink-dim">· {t("in {time}", { time: formatCountdown(schedule.next.time - now, t) })}</span></div>
        {settings.showWeather !== false && <div className="flex justify-end"><Weather lat={settings.location.lat} lng={settings.location.lng} /></div>}
      </div>
    </div>
  );
}

export default memo(Calm);
