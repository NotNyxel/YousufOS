// Discover: rows of things to watch, and the top of the screen tells you about
// whatever is highlighted: the programme on that channel, the app, the story.
import { memo, useCallback, useEffect, useRef, useState } from "react";
import FamilyStrip from "../components/FamilyStrip";
import Weather from "../components/Weather";
import JellyfinHomeRow from "../jellyfin/HomeRow";
import { formatHijri, toHijri } from "../lib/hijri";
import { useNews } from "../lib/news-store";
import { ADHAN_PRAYERS, formatCountdown, formatTime } from "../lib/prayer";
import { useI18n } from "../lib/settings-store";
import { AppButton, Bar, ChannelLogo, Row } from "./shared";
import { useHomeTv } from "./useHomeTv";

const CARD = "relative flex shrink-0 items-center justify-center overflow-hidden rounded-[1rem] ring-out focus:z-10 focus:scale-[1.05]";

function Discover({ now, settings, schedule, apps, onLaunch, go, eid, onJellyfin, ramadan, onPlayingChange, family }) {
  const { t, lang, locale } = useI18n();
  const { channels, programs, play } = useHomeTv({ settings, onPlayingChange, go });
  const news = useNews();
  const usable = apps.filter((a) => !a.hidden);
  const ordered = [...usable.filter((a) => a.pinned), ...usable.filter((a) => !a.pinned)];
  const [about, setAbout] = useState(null); // {kind, id}
  const timer = useRef();
  useEffect(() => () => clearTimeout(timer.current), []);
  // A moment after stopping on something, so running along a row stays smooth.
  const look = useCallback((kind, id) => {
    clearTimeout(timer.current);
    timer.current = setTimeout(() => setAbout({ kind, id }), 110);
  }, []);
  const time = (d) => formatTime(d, settings.clock24, locale);

  const describe = () => {
    const { kind, id } = about || {};
    if (kind === "app") {
      const a = usable.find((x) => x.id === id);
      if (a) return { kicker: t("App"), title: a.name, text: a.desc ? t(a.desc) : t("Press OK to open it") };
    }
    if (kind === "tv") {
      const c = channels.find((x) => x.url === id);
      const p = c?.tuner && programs[c.tuner.id];
      if (c && p?.now)
        return {
          kicker: `${t("On now")} · ${c.number ? `${c.number} ` : ""}${c.name}`,
          title: p.now,
          text: `${time(new Date(p.start))} – ${time(new Date(p.end))}${p.next ? ` · ${t("Next")}: ${p.next}` : ""}`,
          p,
        };
      if (c) return { kicker: c.tuner ? t("Satellite") : t("Live TV"), title: c.name, text: t("Press OK to watch") };
    }
    if (kind === "prayer") {
      const d = schedule.next.key === id ? schedule.next.time : schedule.today[id];
      const p = schedule.list.find((x) => x.key === id);
      if (d && p) return { kicker: ramadan ? t("Ramadan") : t("Prayer times"), title: `${t(p.en)} · ${time(d)}`, text: d > now ? t("{time} remaining", { time: formatCountdown(d - now, t) }) : t("Earlier today") };
    }
    if (kind === "news") {
      const n = news.items[id];
      if (n) return { kicker: `${t("News")} · ${n.source}`, title: n.title, long: true, text: n.date?.toLocaleTimeString?.(locale, { hour: "numeric", minute: "2-digit" }) };
    }
    const { next } = schedule;
    return { kicker: eid ? t(`${eid} Mubarak`) : t("Next prayer"), title: `${t(next.en)} · ${time(next.time)}`, text: t("{time} remaining", { time: formatCountdown(next.time - now, t) }) };
  };
  const d = describe();

  return (
    <div className="flex h-full flex-col">
      <div className="light-wash" />
      <div className="discover-veil" />
      <div className="flex h-[21rem] shrink-0 items-end justify-between gap-[3rem] ps-[5rem] pe-[4rem] pb-[1.6rem]">
        <div key={d.title} className="fade-up min-w-0 max-w-[66rem]" data-about>
          <div dir="auto" className="truncate text-[1.2rem] font-semibold text-accent">{d.kicker}</div>
          <div dir="auto" className={`mt-[0.5rem] line-clamp-2 font-bold leading-[1.15] tracking-tight ${d.long ? "text-[2.5rem]" : "text-[3.9rem]"}`}>{d.title}</div>
          <div dir="auto" className="mt-[0.7rem] line-clamp-2 min-h-[1.9rem] text-[1.35rem] text-ink-dim">{d.text}</div>
          <Bar p={d.p} className="mt-[0.9rem] w-[26rem]" />
        </div>
        <div className="shrink-0 self-start pt-[1.4rem] text-end">
          <div className="text-[1.35rem] font-semibold">{now.toLocaleDateString(locale, { weekday: "long", month: "long", day: "numeric" })}</div>
          <div className="mb-[0.3rem] text-[1.15rem] font-semibold text-accent">{formatHijri(toHijri(now, settings.prayer.hijriOffset), lang)}</div>
          {settings.showWeather !== false && <div className="flex justify-end"><Weather lat={settings.location.lat} lng={settings.location.lng} /></div>}
        </div>
      </div>

      <div data-nav-snap className="no-scrollbar min-h-0 flex-1 space-y-[0.9rem] overflow-y-auto ps-[5rem] pe-[4rem] pb-[32rem]">
        <Row title="Your apps">
          {ordered.map((app, i) => (
            <AppButton key={app.id} app={app} onLaunch={onLaunch} isDefault={i === 0} onFocus={() => look("app", app.id)} className={`${CARD} h-[7.6rem] w-[13.5rem]`} />
          ))}
        </Row>
        <FamilyStrip items={family} className="!flex-row gap-[1.3rem] py-[0.6rem]" card="w-[27rem]" />
        {channels.length > 0 && (
          <Row title="On now">
            {channels.map((ch) => {
              const p = ch.tuner && programs[ch.tuner.id];
              return (
                <button key={ch.url} data-nav onFocus={() => look("tv", ch.url)} onClick={() => play(ch)} className={`${CARD} h-[11.2rem] w-[19.8rem] flex-col ${ch.light ? "bg-white/90 text-black" : "bg-[color-mix(in_srgb,var(--canvas)_84%,var(--ink))]"}`}>
                  <span className="flex min-h-0 w-full flex-1 items-center justify-center"><ChannelLogo ch={ch} className="max-h-[5rem] max-w-[60%]" /></span>
                  {(p?.now || ch.logo) && (
                    <span className="block w-full bg-black/45 px-[0.9rem] py-[0.5rem] text-start text-white">
                      <span dir="auto" className="block truncate text-[1.05rem] font-semibold">{p?.now || ch.name}</span>
                      <Bar p={p} className="mt-[0.35rem]" />
                    </span>
                  )}
                </button>
              );
            })}
          </Row>
        )}
        {onJellyfin && <div data-nav-row className="layout-bleed"><JellyfinHomeRow settings={settings} onOpen={onJellyfin} /></div>}
        <Row title="Prayer times">
          {ADHAN_PRAYERS.map((k) => {
            const p = schedule.list.find((x) => x.key === k);
            const isNext = schedule.next.key === k;
            const at = isNext ? schedule.next.time : schedule.today[k];
            return p && at ? (
              <button key={k} data-nav onFocus={() => look("prayer", k)} onClick={() => go("prayer")} className={`${CARD} h-[8.4rem] flex-1 !shrink flex-col gap-[0.3rem] ${isNext ? "bg-accent text-on-accent" : "glass"}`}>
                <span className="text-[1.3rem] font-semibold">{t(p.en)}</span>
                <span className={`tabular text-[1.9rem] font-bold ${at < now && !isNext ? "opacity-50" : ""}`}>{time(at)}</span>
              </button>
            ) : null;
          })}
        </Row>
        {settings.news.enabled && news.items.length > 0 && (
          <Row title="News">
            {news.items.slice(0, 10).map((n, i) => (
              <button key={n.link || n.title} data-nav onFocus={() => look("news", i)} onClick={() => go("news")} className={`${CARD} glass h-[11.2rem] w-[23rem] flex-col !items-start !justify-between p-[1.2rem] text-start`}>
                <span dir="auto" className="line-clamp-3 w-full text-[1.2rem] font-semibold leading-snug">{n.title}</span>
                <span className="text-[1rem] text-accent">{n.source}</span>
              </button>
            ))}
          </Row>
        )}
      </div>
    </div>
  );
}

export default memo(Discover);
