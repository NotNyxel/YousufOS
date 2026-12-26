// Updates, on the whole screen: how far it is, what it's doing, and what's new, one thing after another.
import { useEffect, useMemo, useRef } from "react";
import { createPortal } from "react-dom";
import { Check, CircleAlert, Download, LoaderCircle, RefreshCw } from "lucide-react";
import { LogoMark } from "./icons";
import { focusDefault } from "../lib/nav";
import { isAndroid, isWindows } from "../lib/platform";
import { useI18n } from "../lib/settings-store";
import { CURRENT, showUpdateHelp } from "../lib/updates";
import { lookForUpdate, startUpdate, updateNow, useUpdates } from "../lib/update-store";

const mb = (n) => (n / 1048576).toFixed(n < 10485760 ? 1 : 0);

export default function UpdatePage({ settings, update, onClose }) {
  const { t } = useI18n();
  const u = useUpdates();
  const cfg = settings.updates || {};
  const box = useRef(null);
  const list = useRef(null);
  const close = useRef(onClose);
  useEffect(() => {
    close.current = onClose;
  });
  const look = () => {
    update("updates.lastCheck", Date.now());
    lookForUpdate(cfg);
  };
  const start = useRef(look);
  useEffect(() => {
    // Something found a while ago is looked at again.
    if (!["checking", "download", "install"].includes(updateNow().phase)) start.current();
    const id = requestAnimationFrame(() => focusDefault(box.current));
    const key = (e) => {
      if (!["Escape", "Backspace", "BrowserBack", "GoBack"].includes(e.key)) return;
      const open = document.querySelectorAll("[data-nav-scope]");
      if (open[open.length - 1] !== box.current) return;
      e.preventDefault();
      e.stopImmediatePropagation();
      close.current();
    };
    window.addEventListener("keydown", key, true);
    return () => {
      cancelAnimationFrame(id);
      window.removeEventListener("keydown", key, true);
    };
  }, []);
  // A button that went away (Install, once it's installing) leaves the highlight with the next one.
  useEffect(() => {
    if (!box.current?.contains(document.activeElement)) focusDefault(box.current);
  }, [u.phase]);

  const part = u.total ? Math.min(1, u.done / u.total) : 0;
  const busy = u.phase === "download" || u.phase === "install";
  const whole = u.phase === "install" ? 1 : part;
  const things = useMemo(() => (u.news || []).flatMap((v) => v.groups.flatMap((g) => g.items)), [u.news]);
  // While it comes in, what's in it goes by: the thing it has got to is the bright one.
  const at = busy ? Math.min(things.length - 1, Math.floor(whole * things.length)) : -1;
  useEffect(() => {
    if (at < 0 || list.current?.contains(document.activeElement)) return;
    const e = list.current?.querySelector(`[data-thing="${at}"]`);
    if (e) list.current.scrollTo({ top: Math.max(0, e.offsetTop - list.current.clientHeight * 0.35), behavior: "smooth" });
  }, [at]);

  const left = u.phase === "download" && part > 0.04 ? Math.round(((u.heard - u.began) / part) * (1 - part) / 1000) : 0;
  const install = () => startUpdate(cfg, u.release).catch((e) => isAndroid() && showUpdateHelp(e?.code === "permission" ? "permission" : "failed", String(e?.message || e)));
  const where = u.phase === "install" ? 3 : u.phase === "download" ? (part >= 1 ? 2 : 1) : u.phase === "available" ? 1 : 0;
  const steps = [t("Look for a new version"), t("Download it"), t("Check that it's complete and genuine"), isAndroid() ? t("Install it and open YousufOS again") : t("Install it")];
  const fresh = ["available", "download", "install"].includes(u.phase) || (u.phase === "failed" && u.release);
  const say = {
    "": "", checking: t("Looking for a new version…"), none: t("Up to date"), available: t("A new version is here"), download: t("Downloading the update…"),
    install: isAndroid() ? t("Installing. YousufOS closes and opens again by itself.") : isWindows() ? t("Installing the update…") : t("Installing: enter your password when asked"),
    failed: u.release ? t("The update didn't install") : t("Couldn't look for updates"),
  }[u.phase];
  const button = "focus-row flex items-center gap-[0.7rem] rounded-full px-[1.8rem] py-[0.9rem] text-[1.25rem] font-semibold";
  let n = -1;
  return createPortal(
    <div ref={box} data-nav-scope data-updates={u.phase} className="fixed inset-0 z-[80] flex gap-[5rem] overflow-hidden bg-canvas py-[4.5rem] pe-[4.5rem] ps-[5.5rem] text-ink"
      style={{ backgroundImage: "radial-gradient(90% 110% at 0% 0%, color-mix(in srgb, var(--accent) 13%, var(--canvas)), var(--canvas) 62%)" }}>
      <div className="flex w-[44rem] shrink-0 flex-col">
        <div className="flex items-center gap-[1rem] text-accent">
          <LogoMark className="h-[2.6rem] w-[2.6rem]" />
          <span className="text-[1.7rem] font-bold tracking-tight text-ink">{t("Updates")}</span>
        </div>
        <div dir="ltr" className="tabular mt-[3.4rem] text-[11rem] leading-[0.95] tracking-[-0.045em] rtl:text-right" style={{ fontWeight: 200 }}>{fresh ? u.latest : CURRENT}</div>
        <div className="mt-[1.4rem] text-[1.9rem] font-semibold">{say}</div>
        <div className="mt-[0.4rem] min-h-[1.9rem] text-[1.25rem] text-ink-dim">
          {u.phase === "failed" ? <span dir="auto">{u.error}</span> : fresh ? t("This TV has {version}", { version: CURRENT }) : ""}
        </div>

        {(fresh || busy) && u.phase !== "failed" && (
          <div className="mt-[2.4rem]">
            <div className="h-[1.1rem] overflow-hidden rounded-full bg-ink/12">
              <div data-part className="h-full rounded-full bg-accent" style={{ width: `${(whole * 100).toFixed(1)}%` }} />
            </div>
            <div className="tabular mt-[0.9rem] flex justify-between text-[1.2rem]">
              <span className="font-bold">{Math.floor(whole * 100)}%</span>
              <span className="text-ink-dim">
                {u.total ? t("{done} of {total} MB", { done: mb(u.done), total: mb(u.total) }) : ""}
                {left > 2 ? ` · ${left > 90 ? t("about {n} min left", { n: Math.round(left / 60) }) : t("about {n} s left", { n: left })}` : ""}
              </span>
            </div>
          </div>
        )}
        {fresh && u.phase !== "failed" && (
          <ol className="mt-[2.2rem] space-y-[0.9rem]">
            {steps.map((s, i) => (
              <li key={s} className={`flex items-center gap-[1rem] text-[1.3rem] ${i < where ? "text-ink-dim" : i === where && busy ? "font-semibold" : "text-ink-faint"}`}>
                <span className={`flex h-[2rem] w-[2rem] shrink-0 items-center justify-center rounded-full ${i < where ? "bg-accent text-on-accent" : "border border-ink/25"}`}>
                  {i < where ? <Check className="h-[1.3rem] w-[1.3rem]" strokeWidth={3} /> : i === where && busy ? <LoaderCircle className="h-[1.4rem] w-[1.4rem] animate-spin" /> : null}
                </span>
                {s}
              </li>
            ))}
          </ol>
        )}
        {u.phase === "failed" && <CircleAlert className="mt-[2rem] h-[4rem] w-[4rem] text-red-400" strokeWidth={1.6} />}

        <div data-nav-row className="mt-auto flex gap-[1rem]">
          {u.phase === "available" && <button data-nav data-nav-default onClick={install} className={`${button} bg-accent text-on-accent`}><Download className="h-[1.5rem] w-[1.5rem]" />{t("Install the update")}</button>}
          {["none", "failed", ""].includes(u.phase) && <button data-nav data-nav-default onClick={look} className={`${button} bg-ink/10`}><RefreshCw className="h-[1.5rem] w-[1.5rem]" />{t("Look again")}</button>}
          <button data-nav data-nav-default={busy || u.phase === "checking" || undefined} onClick={onClose} className={`${button} bg-ink/10`}>{busy ? t("Carry on in the background") : t("Close")}</button>
        </div>
      </div>

      <div className="flex min-w-0 flex-1 flex-col">
        <div className="text-[1.7rem] font-bold tracking-tight">{fresh ? t("What's coming") : t("What's new")}</div>
        <div ref={list} data-nav-trap="y" className="no-scrollbar relative -mx-[1.2rem] mt-[1.2rem] min-h-0 flex-1 overflow-y-auto px-[1.2rem] pb-[4rem]">
          {!u.news && <div className="px-[1.2rem] text-[1.25rem] text-ink-dim">{u.phase === "failed" ? "" : t("Loading…")}</div>}
          {u.news?.map((v) => (
            <section key={v.version} className="mb-[2.6rem]">
              <div className="flex items-baseline gap-[1rem] px-[1.2rem]">
                <span dir="ltr" className="tabular text-[1.5rem] font-bold text-accent">{v.version}</span>
                <span className="text-[1.1rem] text-ink-faint">{v.date}</span>
              </div>
              {v.groups.map((g, i) => (
                <div key={i} className="mt-[1rem]">
                  {g.title && <div dir="auto" className="px-[1.2rem] text-[1.3rem] font-bold">{g.title}</div>}
                  {g.items.map((x) => {
                    n++;
                    const i2 = n;
                    const got = at >= 0 && i2 < at;
                    return (
                      <button key={x} data-nav data-thing={i2} className={`focus-row mt-[0.3rem] flex w-full items-start gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.7rem] text-start text-[1.22rem] leading-[1.5] ${at < 0 ? "text-ink-dim" : i2 === at ? "bg-ink/10 font-semibold text-ink" : got ? "text-ink-dim" : "text-ink-faint"}`}>
                        <span className="mt-[0.3rem] flex h-[1.3rem] w-[1.3rem] shrink-0 items-center justify-center">
                          {got ? <Check className="h-[1.3rem] w-[1.3rem] text-accent" strokeWidth={2.6} /> : <span className={`h-[0.5rem] w-[0.5rem] rounded-full ${i2 === at ? "bg-accent" : "bg-current opacity-50"}`} />}
                        </span>
                        <span dir="auto" className="min-w-0 flex-1">{x}</span>
                      </button>
                    );
                  })}
                </div>
              ))}
            </section>
          ))}
        </div>
      </div>
    </div>,
    document.body,
  );
}
