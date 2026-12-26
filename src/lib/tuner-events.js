// What the satellite tuner and the internet player report while they're on
// screen: favourites and hidden channels (coloured buttons), channels that
// don't play, and the channel watched last.
import { useEffect, useLayoutEffect, useRef } from "react";
import { android, isAndroid, listen, playedChannel } from "./platform";
import { organise, satelliteChannels } from "./satellite";
import { addRecent, chKey, countFailure, countSuccess, isDead } from "./tv-tidy";
import { hasTuner, playTuner, tunerChannels } from "./tuner";

export function useTunerEvents({ settings, update, t, lang, toast }) {
  const ref = useRef({});
  useLayoutEffect(() => {
    ref.current = { settings, t, lang };
  });
  const works = useRef(0); // when a channel last played
  useEffect(() => {
    if (!isAndroid()) return;
    // The channel as shown (its sorted number, Arabic name), else as scanned.
    const find = (id) => {
      const scanned = tunerChannels().channels;
      return satelliteChannels(scanned, ref.current.settings.iptv, ref.current.lang).find((c) => c.tuner.id === id) || scanned.find((c) => c.tuner.id === id);
    };
    const toggle = (ch) => {
      const { settings: s, t: tr } = ref.current;
      const had = (s.iptv?.favorites || []).some((c) => c.url === ch.url);
      update("iptv.favorites", (l = []) => (l.some((c) => c.url === ch.url) ? l.filter((c) => c.url !== ch.url) : [...l, ch]));
      return had ? tr("{name} removed from favourites", { name: ch.name }) : tr("{name} added to favourites", { name: ch.name });
    };
    const offs = [
      listen("tuner-fav", ({ id }) => {
        const ch = find(id);
        if (ch) android().tunerMessage(toggle(ch));
      }),
      listen("player-fav", ({ url }) => {
        const ch = playedChannel(url);
        if (!ch) return;
        const said = toggle(ch);
        android().tunerMessage?.(said);
      }),
      listen("tuner-hide", ({ id }) => {
        const ch = find(id);
        if (ch) update("iptv.hiddenChannels", (l = []) => [...l.filter((h) => h.key !== chKey(ch)), { key: chKey(ch), name: ch.name }]);
      }),
      // An internet channel opened in the native Live TV page.
      listen("player-channel", ({ url }) => {
        const ch = url && playedChannel(url);
        if (!ch) return;
        update("iptv.lastWatched", () => ({ url: ch.url, name: ch.name, ...(ch.ua ? { ua: ch.ua } : {}) }));
        update("iptv.recent", (l) => addRecent(l, ch));
      }),
      // preview: only the small picture, not watched.
      listen("tuner-status", ({ id, ok, why, preview }) => {
        const iptv = ref.current.settings.iptv || {};
        if (ok) works.current = Date.now();
        else if (iptv.skipDead === false) return;
        const ch = find(id);
        if (!ch) return;
        if (ok) {
          if (iptv.dead?.[chKey(ch)]) update("iptv.dead", (d) => countSuccess(d, ch));
          if (!preview && iptv.lastWatched?.url !== ch.url) {
            update("iptv.lastWatched", () => ({ url: ch.url, name: ch.name }));
            update("iptv.recent", (l) => addRecent(l, ch));
          }
        } else update("iptv.dead", (d) => countFailure(d, ch, why, Date.now() - works.current < 10 * 60000));
      }),
      // Settings -> Live TV -> Check every channel.
      listen("tuner-check", ({ ok, bad }) => {
        const tr = ref.current.t;
        const failed = Object.keys(bad || {});
        if (ok.length + failed.length === 0) return;
        const works2 = ok.length >= 5 || ok.length > failed.length;
        if (!works2) return toast(tr("Hardly any channel played, so nothing was hidden. Check the dish cable."));
        const byId = new Map(tunerChannels().channels.map((c) => [c.tuner.id, c]));
        update("iptv.dead", (d = {}) => {
          const next = { ...d };
          for (const id of ok) if (byId.has(id)) delete next[chKey(byId.get(id))];
          for (const id of failed) {
            const c = byId.get(+id);
            if (c) next[chKey(c)] = { n: 9, why: bad[id], name: c.name };
          }
          return next;
        });
        toast(tr("{ok} channels work. {bad} don't, and are hidden now.", { ok: ok.length, bad: failed.length }));
      }),
    ];
    return () => offs.forEach((p) => p.then((f) => f()));
  }, [update, toast]);
}

/** Tries every scanned channel for a few seconds each; the answer is "tuner-check". */
export function checkChannels(settings, t, lang) {
  if (!hasTuner()) return 0;
  // Every copy, without the test channels; radio has no picture to wait for.
  const list = organise(tunerChannels().channels, { lang, tidy: settings.iptv?.noTest !== false }).filter((c) => !c.radio);
  if (list.length) playTuner(list, 0, t, { check: true });
  return list.length;
}

/** Channels hidden because they don't play: [{key, name, why}]. */
export const deadList = (iptv = {}) => Object.entries(iptv.dead || {}).filter(([k]) => isDead(k, iptv.dead)).map(([key, d]) => ({ key, name: d.name, why: d.why }));
