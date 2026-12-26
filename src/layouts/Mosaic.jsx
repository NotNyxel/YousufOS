// Mosaic: everything at once, on tiles that keep themselves up to date.
import { memo } from "react";
import { BookOpenText, Newspaper, Play, Tv, Users } from "lucide-react";
import { MosqueIcon } from "../components/icons";
import Weather from "../components/Weather";
import { ayahOfTheDay } from "../data/quran";
import { formatHijri, toHijri } from "../lib/hijri";
import { useNews } from "../lib/news-store";
import { formatCountdown, formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { AppButton, Bar } from "./shared";
import { useHomeTv } from "./useHomeTv";

function Tile({ area, Icon, label, onClick, isDefault, style, className = "", children }) {
  return (
    <button data-nav data-nav-default={isDefault || undefined} onClick={onClick} style={{ gridArea: area, ...style }}
      className={`ring-out relative flex min-w-0 flex-col overflow-hidden rounded-[1.4rem] p-[1.5rem] text-start focus:z-10 focus:scale-[1.025] ${className}`}>
      <span className="flex items-center gap-[0.6rem] text-[1.05rem] font-bold uppercase tracking-[0.12em] opacity-85">
        <Icon className="h-[1.4rem] w-[1.4rem]" strokeWidth={2} />
        {label}
      </span>
      {children}
    </button>
  );
}

function Mosaic({ now, settings, schedule, apps, onLaunch, go, eid, ramadan, onPlayingChange, family }) {
  const { t, lang, locale } = useI18n();
  const { channels, programs, play } = useHomeTv({ settings, onPlayingChange, go });
  const news = useNews();
  const usable = apps.filter((a) => !a.hidden);
  const some = [...usable.filter((a) => a.pinned), ...usable.filter((a) => !a.pinned)].slice(0, 6);
  const ch = channels[0];
  const p = ch?.tuner && programs[ch.tuner.id];
  const { next, progress } = schedule;
  const a = ayahOfTheDay(now);
  const story = settings.news.enabled ? news.items[Math.floor(now.getTime() / 60000) % Math.max(1, news.items.length)] : null;
  return (
    <div className="h-full pb-[2.6rem] ps-[9rem] pe-[3.5rem] pt-[2.6rem]">
      <div className="light-wash" />
      <div className="grid h-full gap-[1.2rem]" style={{ gridTemplateColumns: "repeat(12, minmax(0, 1fr))", gridTemplateRows: "repeat(7, minmax(0, 1fr))" }}>
        <Tile area="1 / 1 / 4 / 6" Icon={Tv} label={ch ? t("Keep watching") : t("Live TV")} isDefault onClick={() => (ch ? play(ch) : go("livetv"))} className="text-white" style={{ background: "linear-gradient(140deg,#1f4e8c,#142c54)" }}>
          <span className="mt-auto block w-full">
            <span dir="auto" className="line-clamp-2 text-[2.7rem] font-bold leading-[1.2]">{p?.now || ch?.name || t("Live TV")}</span>
            <span dir="auto" className="mt-[0.4rem] flex items-center gap-[0.7rem] text-[1.3rem] opacity-80"><Play className="h-[1.2rem] w-[1.2rem] fill-current" />{p?.now ? ch.name : t("Watch")}</span>
            <Bar p={p} className="mt-[1rem]" />
          </span>
        </Tile>

        <div style={{ gridArea: "1 / 6 / 3 / 10" }} className="glass-strong flex flex-col justify-center rounded-[1.4rem] px-[1.8rem]">
          <div className="tabular text-[5rem] leading-none tracking-[-0.03em]" style={{ fontWeight: settings.clockWeight ?? 200 }}>{formatTime(now, settings.clock24, locale)}</div>
          <div className="mt-[0.7rem] flex items-end justify-between gap-[1rem]">
            <div className="min-w-0">
              <div className="truncate text-[1.25rem] font-semibold">{now.toLocaleDateString(locale, { weekday: "long", month: "long", day: "numeric" })}</div>
              <div className="truncate text-[1.1rem] font-semibold text-accent">{eid ? t(`${eid} Mubarak`) : formatHijri(toHijri(now, settings.prayer.hijriOffset), lang)}</div>
            </div>
            {settings.showWeather !== false && <Weather lat={settings.location.lat} lng={settings.location.lng} />}
          </div>
        </div>

        <Tile area="1 / 10 / 3 / 13" Icon={MosqueIcon} label={ramadan ? t("Ramadan") : t("Next prayer")} onClick={() => go("prayer")} className="bg-accent text-on-accent">
          <span className="mt-auto block w-full">
            <span className="flex items-baseline justify-between text-[2.2rem] font-bold leading-tight"><span>{t(next.en)}</span><span className="tabular text-[1.7rem]">{formatTime(next.time, settings.clock24, locale)}</span></span>
            <span className="mt-[0.6rem] block h-[0.3rem] overflow-hidden rounded-full bg-current/25"><span className="block h-full bg-current" style={{ width: `${progress * 100}%` }} /></span>
            <span className="mt-[0.5rem] block text-[1.1rem] font-medium opacity-80">{t("{time} remaining", { time: formatCountdown(next.time - now, t) })}</span>
          </span>
        </Tile>

        <Tile area="3 / 6 / 6 / 13" Icon={BookOpenText} label={`${t("Ayah of the day")} · ${lang === "ar" ? a.surahAr : a.surah} ${a.ref}`} onClick={() => go("quran")} className="text-white" style={{ background: "linear-gradient(140deg,#1d6b4f,#0f3a2c)" }}>
          <span className="flex min-h-0 w-full flex-1 flex-col justify-center">
            <span dir="rtl" className="-mt-[0.9em] line-clamp-3 pt-[0.9em] text-start text-[2.1rem] leading-[1.85]" style={{ fontFamily: "var(--mushaf-font)" }}>{a.ar}</span>
            {lang !== "ar" && <span dir="ltr" className="mt-[0.5rem] line-clamp-2 text-[1.15rem] opacity-80">{a.en}</span>}
          </span>
        </Tile>

        {family?.length > 0 ? (
          <Tile area="4 / 1 / 6 / 6" Icon={Users} label={t("Family board")} onClick={() => window.dispatchEvent(new Event("yos-board"))} className="glass-strong text-ink">
            <span className="mt-auto block w-full space-y-[0.3rem]">
              {family.slice(0, 3).map((x, i) => <span key={x.id} dir="auto" className={`block truncate font-semibold ${i ? "text-[1.2rem] text-ink-dim" : "text-[1.7rem]"}`}>{x.title}{x.sub && x.kind !== "shopping" ? ` · ${x.sub}` : ""}</span>)}
            </span>
          </Tile>
        ) : <Tile area="4 / 1 / 6 / 6" Icon={Newspaper} label={story ? `${t("News")} · ${story.source}` : t("News")} onClick={() => go("news")} className="glass-strong text-ink">
          <span dir="auto" className="mt-auto line-clamp-2 w-full text-[1.7rem] font-semibold leading-snug">{story?.title || t("All the news")}</span>
        </Tile>}

        {some.map((app, i) => (
          <div key={app.id} className="min-w-0" style={{ gridArea: `6 / ${1 + i * 2} / 8 / ${3 + i * 2}` }}>
            <AppButton app={app} onLaunch={onLaunch} className="ring-out relative flex h-full w-full items-center justify-center overflow-hidden rounded-[1.4rem] focus:z-10 focus:scale-[1.04]" />
          </div>
        ))}
      </div>
    </div>
  );
}

export default memo(Mosaic);
