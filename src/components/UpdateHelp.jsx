// Android TV: when an update can't install by itself, say so on screen
// (instead of failing quietly) and show how to fix it.
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Download, Settings2, ShieldAlert } from "lucide-react";
import { focusDefault } from "../lib/nav";
import { useI18n } from "../lib/settings-store";
import { android, isAndroid, listen } from "../lib/platform";
import { installStatus, lastDownload } from "../lib/updates";

export default function UpdateHelp({ onToast }) {
  const { t } = useI18n();
  const [help, setHelp] = useState(null);
  const toastRef = useRef(onToast);
  useLayoutEffect(() => {
    toastRef.current = onToast;
  });

  useEffect(() => {
    if (!isAndroid()) return;
    const open = (e) => setHelp({ ...e.detail, status: installStatus() });
    window.addEventListener("yos-update-help", open);
    const offs = [
      listen("update-confirm", () => toastRef.current?.(t("Press “Update” (or “Install”) on the next screen to finish updating YousufOS"))),
      listen("update-failed", (e) => setHelp({ reason: "failed", error: e?.error || "", code: e?.code, status: installStatus() })),
    ];
    return () => {
      window.removeEventListener("yos-update-help", open);
      offs.forEach((p) => p.then((off) => off()));
    };
  }, [t]);

  useEffect(() => {
    if (!help) return;
    const id = requestAnimationFrame(() => focusDefault());
    const onKey = (e) => {
      if (["Escape", "Backspace", "BrowserBack", "GoBack"].includes(e.key)) {
        e.preventDefault();
        e.stopImmediatePropagation();
        setHelp(null);
      }
    };
    window.addEventListener("keydown", onKey, true);
    return () => {
      cancelAnimationFrame(id);
      window.removeEventListener("keydown", onKey, true);
    };
  }, [help]);

  if (!help) return null;
  const s = help.status || {};
  const permission = help.reason === "permission" || (s.allowed === false && help.reason !== "failed");
  const otherWay = () => {
    const path = lastDownload();
    if (!path) return setHelp(null);
    const r = android().installApkScreen?.(path);
    if (r === "permission") setHelp({ ...help, reason: "permission", status: installStatus() });
    else setHelp(null);
  };
  const steps = permission
    ? s.restricted
      ? [
          t("Press “Open the setting” below (or open the TV's Settings)."),
          t("Go to Device Preferences → Security & restrictions → Unknown sources."),
          t("Turn it on for YousufOS, then come back and press “Try again”."),
        ]
      : [
          t("Press “Open the setting” below."),
          t("Find YousufOS in the list and turn on “Allow from this source” (also called “Install unknown apps”)."),
          t("Come back and press “Try again”."),
        ]
    : [t("Press “Install another way”: Android's own install screen opens. Press “Update” (or “Install”) there.")];

  return createPortal(
    <div data-nav-scope className="fixed inset-0 z-[90] flex items-center justify-center bg-black/70">
      <div className="glass-strong w-[min(56rem,92vw)] rounded-[1.8rem] p-[2.4rem] shadow-2xl">
        <div className="flex items-center gap-[1rem] text-[1.6rem] font-bold">
          <ShieldAlert className="h-[2rem] w-[2rem] text-accent" />
          {permission ? t("YousufOS needs permission to update itself") : t("The update didn't install")}
        </div>
        <p className="mt-[0.8rem] text-[1.15rem] text-ink-dim">
          {permission
            ? t("This TV doesn't accept updates from apps outside the Play Store until you allow it once. This is a one-time setting.")
            : t("Android said: {error}", { error: help.error || "—" })}
        </p>
        <ol className="mt-[1.2rem] list-decimal space-y-[0.5rem] ps-[1.6rem] text-[1.15rem]">
          {steps.map((x) => (
            <li key={x}>{x}</li>
          ))}
        </ol>
        {permission && (
          <p className="mt-[1rem] text-[0.95rem] text-ink-faint" dir="ltr">
            {t("Or from a computer:")} <span className="font-mono">adb shell appops set com.nyxel.yousufos REQUEST_INSTALL_PACKAGES allow</span>
          </p>
        )}
        <div className="mt-[1.8rem] flex flex-wrap gap-[0.9rem]">
          {permission ? (
            <button data-nav data-nav-default className="focus-row flex items-center gap-[0.6rem] rounded-full bg-accent px-[1.6rem] py-[0.8rem] text-[1.1rem] font-semibold text-black"
              onClick={() => android().openSettings(s.restricted ? "security" : "installs")}>
              <Settings2 className="h-[1.3rem] w-[1.3rem]" /> {t("Open the setting")}
            </button>
          ) : (
            <button data-nav data-nav-default className="focus-row flex items-center gap-[0.6rem] rounded-full bg-accent px-[1.6rem] py-[0.8rem] text-[1.1rem] font-semibold text-black" onClick={otherWay}>
              <Download className="h-[1.3rem] w-[1.3rem]" /> {t("Install another way")}
            </button>
          )}
          {permission && (
            <button data-nav className="focus-row rounded-full border border-white/25 bg-white/10 px-[1.6rem] py-[0.8rem] text-[1.1rem] font-semibold"
              onClick={() => {
                const st = installStatus();
                if (st && st.allowed === false) return setHelp({ ...help, status: st });
                setHelp(null);
                window.dispatchEvent(new CustomEvent("yos-update-retry"));
              }}>
              {t("Try again")}
            </button>
          )}
          <button data-nav className="focus-row rounded-full border border-white/25 bg-white/10 px-[1.6rem] py-[0.8rem] text-[1.1rem] font-semibold" onClick={() => setHelp(null)}>
            {t("Later")}
          </button>
        </div>
      </div>
    </div>,
    document.body,
  );
}
