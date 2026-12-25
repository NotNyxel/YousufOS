// Live TV for the home screens: favourites and the channels watched last, with
// what's on now, and playing one straight from there.
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { android, isAndroid, isTauri, listen, playExternal } from "../lib/platform";
import { satelliteChannels, satelliteGroups } from "../lib/satellite";
import { hasTuner, playTuner, playerWords, tunerChannels } from "../lib/tuner";
import { OFFICIAL } from "../lib/iptv";
import { focusDefault } from "../lib/nav";
import { useI18n } from "../lib/settings-store";

// Sorting 900 channels takes a moment on a TV: kept until something changes.
let kept = { key: "", list: [] };
export function dishChannels(iptv, lang) {
  if (!hasTuner() || iptv.show === "net") return [];
  const scanned = tunerChannels().channels;
  const key = JSON.stringify([scanned.length, scanned[0]?.url, lang, iptv.satOrder, iptv.noTest, iptv.merge, iptv.skipDead, iptv.dead, iptv.hiddenChannels]);
  if (key !== kept.key) kept = { key, list: satelliteChannels(scanned, iptv, lang) };
  return kept.list;
}

/** What's on now on these satellite channels: {tunerId: {now, start, end, next, nextAt}}. */
export function usePrograms(channels) {
  const [programs, setPrograms] = useState({});
  const ids = channels.filter((c) => c.tuner && !c.radio).map((c) => c.tuner.id).join(",");
  useEffect(() => {
    if (!ids || !hasTuner() || !android().tvPrograms) return;
    const off = listen("tv-programs", (p) => setPrograms((old) => ({ ...old, ...p })));
    const ask = () => !document.hidden && android().tvPrograms(`[${ids}]`);
    ask();
    const id = setInterval(ask, 5 * 60000);
    return () => {
      clearInterval(id);
      off.then((f) => f());
    };
  }, [ids]);
  return programs;
}

/** {channels, dish, programs, play}: channels = watched last, then favourites, then a few to start with. */
export function useHomeTv({ settings, onPlayingChange, go, limit = 14 }) {
  const { t, lang } = useI18n();
  const iptv = settings.iptv;
  const [dish, setDish] = useState(kept.list);
  const [asked, setAsked] = useState(!hasTuner() || kept.list.length > 0);
  useEffect(() => {
    // After the home screen is up.
    const id = setTimeout(() => {
      setDish(dishChannels(iptv, lang));
      setAsked(true);
    }, 250);
    return () => clearTimeout(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [iptv.show, iptv.satOrder, iptv.noTest, iptv.merge, iptv.skipDead, iptv.dead, iptv.hiddenChannels, lang]);
  const channels = useMemo(() => {
    const now = new Map(dish.map((c) => [c.url, c]));
    const seen = new Set();
    const out = [];
    const add = (c) => {
      const ch = now.get(c.url) || (/^tv:/.test(c.url) ? null : c);
      if (ch && !ch.web && !seen.has(ch.url)) {
        seen.add(ch.url);
        out.push(ch);
      }
    };
    [...(iptv.recent || []).slice(0, 5), ...(iptv.favorites || [])].forEach(add);
    if (out.length < 6 && asked) (dish.length ? dish.filter((c) => !c.radio).slice(0, 10) : OFFICIAL).forEach(add);
    return out.slice(0, limit);
  }, [dish, asked, iptv.recent, iptv.favorites, limit]);
  // The list changed under the highlight (the dish's channels arrived): put it
  // back, or, if no button has been pressed yet, start at the right place.
  const touched = useRef(false);
  useEffect(() => {
    const key = () => (touched.current = true);
    window.addEventListener("keydown", key, true);
    return () => window.removeEventListener("keydown", key, true);
  }, []);
  useEffect(() => {
    if (!channels.length) return;
    const id = requestAnimationFrame(() => {
      const at = document.activeElement;
      const lost = at === document.body || (!touched.current && at?.closest("[data-main]"));
      if (lost && !document.querySelector("[data-nav-scope]")) focusDefault(document.querySelector("[data-main]"));
    });
    return () => cancelAnimationFrame(id);
  }, [channels]);
  const programs = usePrograms(channels);
  const play = useCallback(
    (ch, list = channels, label = t("My channels")) => {
      if (ch.tuner) {
        const all = dishChannels(iptv, lang);
        const groups = satelliteGroups(all).map((g) => ({ label: t(g.label), channels: g.channels }));
        const from = list.filter((c) => c.tuner);
        if (playTuner(from, from.indexOf(ch), t, { every: all, groups, label, favs: (iptv.favorites || []).map((c) => c.url), skip: iptv.skipDead !== false })) onPlayingChange?.(true);
        return;
      }
      // A PC without the desktop app: the Live TV page has its own player.
      if (!isTauri()) return go("livetv");
      const net = list.filter((c) => !c.tuner);
      playExternal(net, Math.max(0, net.indexOf(ch)), isAndroid() ? { favs: (iptv.favorites || []).map((c) => c.url), words: playerWords(t, label) } : undefined)
        .then(() => onPlayingChange?.(true))
        .catch(() => go("livetv"));
    },
    [channels, iptv, lang, t, onPlayingChange, go],
  );
  useEffect(() => {
    const off = listen("player-closed", () => onPlayingChange?.(false));
    return () => {
      off.then((f) => f());
    };
  }, [onPlayingChange]);
  return { channels, dish, programs, play };
}
