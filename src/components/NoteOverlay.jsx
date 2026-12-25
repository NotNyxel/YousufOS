import { useEffect, useLayoutEffect, useRef } from "react";
import { BellRing } from "lucide-react";
import { focusDefault } from "../lib/nav";
import { adhanBegin, adhanEnd } from "../lib/platform";
import { formatTime } from "../lib/prayer";
import { playChime } from "../lib/reminders";
import { useI18n } from "../lib/settings-store";

const LEAVE = 30 * 60000; // nobody home: the TV goes back to what it was doing

// A reminder over everything: what's playing pauses, it rings, and it stays
// until OK. covered: the Adhan is showing on top (quiet until that's over).
export default function NoteOverlay({ note, settings, covered, onClose }) {
  const { t, locale } = useI18n();
  const closeRef = useRef(onClose);
  useLayoutEffect(() => {
    closeRef.current = onClose;
  });
  useEffect(() => {
    adhanBegin(true);
    const id = setTimeout(() => closeRef.current(), LEAVE);
    return () => {
      clearTimeout(id);
      adhanEnd(true);
    };
  }, []);
  const volume = Math.max(0.6, settings.adhan.volume);
  useEffect(() => {
    if (covered) return;
    const id = requestAnimationFrame(() => focusDefault());
    const timers = [];
    const ring = () => [0, 900, 1800].forEach((ms) => timers.push(setTimeout(() => playChime(volume), ms)));
    let again;
    if (note.sound !== false) {
      ring();
      again = setInterval(ring, 60000);
    }
    return () => {
      cancelAnimationFrame(id);
      clearInterval(again);
      timers.forEach(clearTimeout);
    };
  }, [covered, note.sound, volume]);

  return (
    <div data-nav-scope data-adhan-screen data-note className="fixed inset-0 z-[79] flex flex-col items-center justify-center bg-[radial-gradient(circle_at_50%_35%,#243b4a,#0b1216_70%)] px-[6rem] text-center text-white">
      <div className="breathe flex h-[9rem] w-[9rem] items-center justify-center rounded-full bg-accent/25 ring-1 ring-accent/60">
        <BellRing className="h-[4.8rem] w-[4.8rem] text-accent" strokeWidth={1.6} />
      </div>
      <div className="mt-[1.6rem] text-[2.6rem] font-semibold text-white/70">{formatTime(note.when || new Date(), settings.clock24, locale)}</div>
      <div dir="auto" className="mt-[0.6rem] max-w-[96rem] text-[6.4rem] font-bold leading-[1.2]">{t(note.text)}</div>
      <button data-nav data-nav-default onClick={onClose} className="mt-[4rem] rounded-full bg-white/15 px-[5rem] py-[1.4rem] text-[2.8rem] font-bold focus:bg-white focus:text-black">
        {t("OK, done")}
      </button>
    </div>
  );
}
