// Pieces the home screens are made of.
import { logoClass, logoOf } from "../lib/apps";
import { androidImage } from "../lib/android-apps";
import { fileSrc, isAndroid } from "../lib/platform";
import { useI18n } from "../lib/settings-store";

export function AppFace({ app, big = false }) {
  const logo = app.icon ? fileSrc(app.icon) : logoOf(app);
  const own = !logo && app.android ? androidImage(app.pkg) : null;
  if (own) return <img src={own.src} alt="" draggable={false} className={own.banner ? "h-full w-full object-cover" : "h-[56%] object-contain"} />;
  if (logo) return <img src={logo} alt="" draggable={false} className={`object-contain ${logoClass(app)}`} />;
  return <span className={`px-[0.8rem] text-center font-extrabold tracking-tight text-white ${big ? "text-[2rem]" : "text-[1.4rem]"}`}>{app.wordmark || app.name}</span>;
}

/** An app: OK opens it, Y / hold OK opens it in Chrome on a PC. className: the layout's own shape. */
export function AppButton({ app, onLaunch, isDefault, onFocus, className = "", children }) {
  return (
    <button
      data-nav
      data-nav-default={isDefault || undefined}
      data-app-id={app.id}
      aria-label={app.name}
      onFocus={onFocus}
      onClick={() => onLaunch(app)}
      onKeyDown={(e) => {
        if ((e.key === "y" || e.key === "Y") && !isAndroid()) {
          e.preventDefault();
          onLaunch(app, { chrome: true });
        }
      }}
      className={className}
      style={{ background: app.bg || "#1b1d24" }}
    >
      {children || <AppFace app={app} />}
    </button>
  );
}

export function ChannelLogo({ ch, className = "" }) {
  if (ch.logo) return <img src={ch.logo} alt="" loading="lazy" draggable={false} className={`object-contain ${className}`} onError={(e) => (e.currentTarget.style.visibility = "hidden")} />;
  // No logo (most of the dish's channels): the name does it better than an icon.
  return <span dir="auto" className="line-clamp-2 px-[1.2rem] text-center text-[1.6rem] font-extrabold leading-tight opacity-85">{ch.name}</span>;
}

const share = (p) => (p?.end > p?.start ? Math.max(3, Math.min(100, ((Date.now() - p.start) / (p.end - p.start)) * 100)) : 0);

export function Bar({ p, className = "" }) {
  const k = share(p);
  if (!k) return null;
  return (
    <div className={`h-[0.25rem] overflow-hidden rounded-full bg-current/20 ${className}`}>
      <div className="h-full bg-accent" style={{ width: `${k}%` }} />
    </div>
  );
}

/** A titled row that scrolls sideways; the page scrolls to show all of it. */
export function Row({ title, children, className = "" }) {
  const { t } = useI18n();
  return (
    <section data-nav-row className={className}>
      <h2 className="mb-[0.5rem] text-[1.45rem] font-bold text-ink">{t(title)}</h2>
      <div className="no-scrollbar -mx-[1.2rem] flex gap-[1.3rem] overflow-x-auto px-[1.2rem] py-[1.1rem]">{children}</div>
    </section>
  );
}
