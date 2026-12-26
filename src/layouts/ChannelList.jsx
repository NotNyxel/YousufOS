// Live TV's channels: thin rows with a number, a name and what's on. Only the
// rows around the highlight exist, however long the list is: a dish has 700.
import { memo, useEffect, useImperativeHandle, useLayoutEffect, useRef, useState } from "react";
import { Heart } from "lucide-react";
import { focusEl } from "../lib/nav";
import { usePrograms } from "./useHomeTv";
import { useI18n } from "../lib/settings-store";
import { ChannelLogo } from "./shared";

const ROW = 4.1; // rem
const STEP = 12; // rows come and go in dozens
const PAGE = 9;

const Row = memo(function Row({ ch, i, fav, def, now, onOpen, radio }) {
  return (
    <button data-nav data-at={i} data-channel data-nav-default={def || undefined} onClick={() => onOpen(i)} style={{ height: `${ROW - 0.3}rem` }}
      className="focus-row mb-[0.3rem] flex w-full items-center gap-[1.2rem] rounded-[0.9rem] px-[1.3rem] text-start">
      <span className="tabular w-[3.4rem] shrink-0 text-end text-[1.2rem] opacity-55">{ch.number || i + 1}</span>
      {ch.logo && <span className={`flex h-[2.6rem] w-[3.8rem] shrink-0 items-center justify-center rounded-[0.4rem] ${ch.light ? "bg-white/85" : ""}`}><ChannelLogo ch={ch} className="max-h-[2.5rem] max-w-[3.7rem]" /></span>}
      <span className="min-w-0 max-w-[60%] shrink-0 truncate text-[1.4rem] font-semibold"><bdi>{ch.name}</bdi></span>
      {fav && <Heart className="h-[1.1rem] w-[1.1rem] shrink-0 fill-red-400 text-red-400" />}
      <span className="min-w-0 flex-1 truncate text-end text-[1.15rem] opacity-60"><bdi>{now || (ch.radio ? radio : "")}</bdi></span>
    </button>
  );
});

/** listRef: {go(i)} puts the highlight on row i. onAt(channel): the highlighted one. onKey(e, channel, i). */
function ChannelList({ channels, favs, listRef, onAt, onOpen, onKey }) {
  const { t } = useI18n();
  const box = useRef(null);
  const [at, setAt] = useState(0);
  const want = useRef(null);
  const scroll = useRef(null); // where it's going
  const on = Math.min(at, Math.max(0, channels.length - 1));
  const from = Math.max(0, (Math.floor(on / STEP) - 1) * STEP);
  const to = Math.min(channels.length, from + STEP * 4);
  const shown = channels.slice(from, to);
  const programs = usePrograms(shown);

  const go = (i) => {
    const n = Math.max(0, Math.min(channels.length - 1, i));
    const el = box.current?.querySelector(`[data-at="${n}"]`);
    if (el) return focusEl(el);
    want.current = n;
    setAt(n);
  };
  useImperativeHandle(listRef, () => ({ go }));
  // A row that wasn't there yet takes the highlight as soon as it is.
  useLayoutEffect(() => {
    if (want.current === null) return;
    const el = box.current?.querySelector(`[data-at="${want.current}"]`);
    want.current = null;
    if (!el) return;
    scroll.current = Math.max(0, Math.min(box.current.scrollHeight - box.current.clientHeight, el.offsetTop - box.current.clientHeight / 2));
    box.current.scrollTop = scroll.current;
    focusEl(el);
  }, [at]);
  // Another list: from its top.
  const first = channels[0]?.url;
  useEffect(() => {
    if (!box.current?.contains(document.activeElement)) {
      box.current.scrollTop = 0;
      scroll.current = null;
    }
    onAt(channels[0] || null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [first, onAt]);

  return (
    <div ref={box} data-channels data-falcon-keys="y" data-nav-own
      onFocus={(e) => {
        const i = +e.target.dataset?.at;
        if (Number.isNaN(i)) return;
        if (i !== at) setAt(i);
        onAt(channels[i]);
        // Every row is the same height, so where to scroll is known exactly, also in
        // the middle of a movement: the highlight stays between a quarter and three quarters.
        const el = box.current;
        const row = el.scrollHeight / channels.length;
        const y = i * row;
        const goal = scroll.current ?? el.scrollTop;
        const to = y < goal + el.clientHeight * 0.25 ? y - el.clientHeight * 0.25 : y + row > goal + el.clientHeight * 0.75 ? y + row - el.clientHeight * 0.75 : null;
        if (to === null) return;
        scroll.current = Math.max(0, Math.min(el.scrollHeight - el.clientHeight, to));
        el.scrollTo({ top: scroll.current, behavior: "smooth" });
      }}
      onKeyDown={(e) => {
        if (e.defaultPrevented) return;
        const i = +document.activeElement?.dataset?.at;
        if (Number.isNaN(i)) return;
        if (e.key === "PageUp" || e.key === "PageDown") {
          e.preventDefault();
          return go(i + (e.key === "PageDown" ? PAGE : -PAGE));
        }
        onKey(e, channels[i], i);
      }}
      className="no-scrollbar relative h-full overflow-y-auto px-[0.4rem]">
      <div style={{ height: `${from * ROW}rem` }} />
      {shown.map((ch, k) => (
        <Row key={ch.url} ch={ch} i={from + k} fav={favs.has(ch.url)} def={from + k === on} onOpen={onOpen} now={(ch.tuner && programs[ch.tuner.id]?.now) || ""} radio={t("Radio")} />
      ))}
      <div style={{ height: `${(channels.length - to) * ROW}rem` }} />
    </div>
  );
}
export default memo(ChannelList);
