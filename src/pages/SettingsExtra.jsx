// Settings added in 1.7: phone remote / admin panel, phone notifications,
// morning screen, picture-in-picture, updates and backups.
import { useEffect, useState } from "react";
import QRCode from "qrcode";
import { Bug, Download, Globe, MessageCircle, KeyRound, RefreshCw, Save, Send, ShieldCheck, Sunrise, Trash2, Upload, Pencil } from "lucide-react";
import CountryPicker from "../components/CountryPicker";
import { findCountry } from "../lib/locations";
import { proxyUrl } from "../lib/live-proxy";
import { ActionRow, OptionRow, SectionTitle, ToggleRow } from "../components/controls";
import TextEntry from "../components/TextEntry";
import { invoke, isAndroid, isTauri, isWindows, listen } from "../lib/platform";
import { useI18n } from "../lib/settings-store";
import { keyLabel } from "../lib/remote";
import { newTopic, notifyPhones } from "../lib/notify";
import { discordUrl, enableReports, usePrivate } from "../lib/help";
import PinPad from "../components/PinPad";
import { makeBackup, backupName, readBackup } from "../lib/backup";
import { checkUpdate, installUpdate, installStatus, showUpdateHelp, CURRENT, DEFAULT_REPO, repoName, cleanToken } from "../lib/updates";

const newPin = () => {
  const a = new Uint32Array(1);
  crypto.getRandomValues(a);
  return String(a[0] % 1000000).padStart(6, "0");
};

function Qr({ text, size = 11 }) {
  const [src, setSrc] = useState(null);
  useEffect(() => {
    let alive = true;
    QRCode.toDataURL(text, { margin: 1, width: 360, color: { dark: "#0b0c10", light: "#ffffff" } }).then((u) => alive && setSrc(u), () => {});
    return () => {
      alive = false;
    };
  }, [text]);
  return src ? <img src={src} alt="" className="rounded-[0.8rem] bg-white p-[0.3rem]" style={{ width: `${size}rem`, height: `${size}rem` }} /> : null;
}

function Note({ children }) {
  return <div className="px-[1.5rem] pb-[0.6rem] pt-[0.2rem] text-[1rem] leading-relaxed text-ink-faint">{children}</div>;
}

// ------------------------------------------------------------- phone & remote
// Bug reports from this TV, to the phones that look after it.
function CallRows({ settings, update }) {
  const { t, lang } = useI18n();
  const [naming, setNaming] = useState(false);
  const { help = {}, notify = {} } = settings;
  const topicUrl = `${(notify.server || "https://ntfy.sh").replace(/\/+$/, "")}/${notify.topic}`;
  return (
    <>
      <SectionTitle>Bug reports</SectionTitle>
      <ToggleRow label="Report a bug" hint="A button anyone can press when something goes wrong: your phone gets the details" value={!!help.call} onChange={(v) => enableReports(update, v)} />
      {help.call && (
        <>
          {isAndroid() && <ToggleRow label="Send the last 30 seconds of the screen" hint="Kept in memory and thrown away unless someone sends a report. Never other apps, and nothing while a PIN or password is typed" value={help.clips !== false} onChange={(v) => update("help.clips", v)} />}
          <ActionRow label="This TV's name" hint={help.name || t("For example Living room: shown in the report")} Icon={Pencil} onAction={() => setNaming(true)} />
          <div className="mx-[1.5rem] my-[0.6rem] flex items-center gap-[2rem] rounded-[1.2rem] bg-white/[0.05] p-[1.4rem]">
            {notify.topic && <Qr text={topicUrl} size={9} />}
            <div className="min-w-0 text-[1.05rem] leading-relaxed text-ink-dim">
              <div>{t("With ntfy (it can answer “seen”): install it on your phone, tap + and subscribe to")}</div>
              <div className="my-[0.3rem] text-[1.5rem] font-bold text-accent" dir="ltr">{notify.topic}</div>
              <div>{t("Keep it private: anyone who knows it gets the messages. Tapping the notification tells the TV you saw it.")}</div>
            </div>
          </div>
          <ActionRow label="Discord messages to you" Icon={MessageCircle}
            hint={help.bot?.token ? t("On: {name} messages {who}. Press to turn it off", { name: help.bot.name, who: help.bot.userName || "Discord" }) : t("A message from your own bot, and your reply shows on the TV. Set it up from the phone panel, on its Settings tab")}
            confirm={!!help.bot?.token} onAction={() => help.bot?.token && update("help.bot", null)} />
          <ActionRow label="Discord webhook" Icon={Globe}
            hint={discordUrl(help.discord) ? t("On: reports also go to your Discord server. Press to turn it off") : t("Easiest from your phone: turn on the admin panel above, then paste it on its Settings tab")}
            confirm={!!help.discord} onAction={() => help.discord && update("help.discord", "")} />
          <ActionRow label="Report a bug now" Icon={Bug} onAction={() => window.dispatchEvent(new Event("yos-report"))} />
          <div className="px-[1.5rem] pt-[0.4rem] text-[1rem] leading-relaxed text-ink-faint">{t("Put it on the home screen in Settings → Simple mode → The big buttons, or on a remote button in Settings → System → Remote buttons.")}</div>
        </>
      )}
      {naming && (
        <TextEntry title={t("This TV's name")} value={help.name} layout="text" arabic={lang === "ar"} onClose={() => setNaming(false)}
          onSave={(v) => {
            update("help.name", v.trim().slice(0, 40));
            setNaming(false);
          }} />
      )}
    </>
  );
}

/** Settings -> System: a PIN on the settings, only if someone wants one. */
export function LockRows({ settings, update }) {
  const { t } = useI18n();
  const lock = settings.lock || {};
  const [first, setFirst] = useState(null); // null: closed, "": choose, "1234": repeat
  return (
    <>
      <SectionTitle>Settings lock</SectionTitle>
      <ToggleRow label="Lock the settings" hint="Optional: asks for a PIN, so nobody changes things by accident" value={!!lock.on} onChange={(v) => (v ? setFirst("") : update("lock.on", false))} />
      {lock.on && (
        <>
          <ToggleRow label="Also to leave Simple mode" value={!!lock.simple} onChange={(v) => update("lock.simple", v)} />
          <ActionRow label="Change the PIN" Icon={KeyRound} onAction={() => setFirst("")} />
        </>
      )}
      <div className="px-[1.5rem] pt-[0.4rem] text-[1rem] text-ink-faint">{t("Forgot it? A paired phone shows the PIN on its Settings tab.")}</div>
      {first !== null && (
        <PinPad key={first ? "again" : "new"} title={first ? t("Type it again") : t("Choose a PIN")} hint={t("4 numbers")} onCancel={() => setFirst(null)}
          onSubmit={(pin) => {
            if (!first) {
              setFirst(pin);
              return true;
            }
            if (pin !== first) return false;
            update({ lock: { on: true, pin } });
            setFirst(null);
            return true;
          }} />
      )}
    </>
  );
}
export function PhoneSection({ settings, update, setStatus }) {
  usePrivate(); // the PIN and the notification address
  const { t } = useI18n();
  const admin = settings.admin || {};
  const notify = settings.notify || {};
  const [info, setInfo] = useState(null);
  useEffect(() => {
    if (!isTauri()) return;
    const id = setTimeout(() => invoke("admin_info").then(setInfo, () => {}), 600);
    return () => clearTimeout(id);
  }, [admin.enabled, admin.pin]);
  const address = info?.addresses?.[0] ? `http://${info.addresses[0]}:${info.port}` : null;
  const ntfyUrl = `${(notify.server || "https://ntfy.sh").replace(/\/+$/, "")}/${notify.topic}`;

  return (
    <>
      <SectionTitle>Admin panel</SectionTitle>
      <ToggleRow
        label="Control YousufOS from your phone"
        hint="A remote, keyboard, apps, Live TV, recordings, settings and more, on any phone, tablet or computer on your Wi-Fi"
        value={!!admin.enabled}
        onChange={(v) => update("admin", (a = {}) => ({ ...a, enabled: v, pin: a.pin || newPin() }))}
      />
      {admin.enabled && (
        <>
          <div className="mx-[1.5rem] my-[0.6rem] flex items-center gap-[2rem] rounded-[1.2rem] bg-white/[0.05] p-[1.4rem]">
            {address && <Qr text={address} />}
            <div className="min-w-0">
              <div className="text-[1rem] text-ink-faint">{t("On your phone, scan the code or open")}</div>
              <div className="text-[1.6rem] font-bold tabular" dir="ltr">{address || t("(connecting to the network…)")}</div>
              <div className="mt-[0.8rem] text-[1rem] text-ink-faint">{t("PIN")}</div>
              <div className="text-[2.4rem] font-bold tracking-[0.3em] text-accent tabular" dir="ltr">{admin.pin}</div>
              <div className="mt-[0.4rem] text-[0.95rem] text-ink-faint">{t("Then Share → Add to Home Screen, and it opens like an app.")}</div>
            </div>
          </div>
          <ActionRow label="New PIN" hint="Phones already paired stay paired" Icon={KeyRound} onAction={() => update("admin.pin", newPin())} />
          {(admin.devices || []).length > 1 && (admin.devices || []).map((d) => (
            <ToggleRow key={`role-${d.token}`} label={t("{name}: full control", { name: d.name })} hint="Off: this phone can watch, send files and use the remote, but not change the TV"
              value={d.role !== "basic"} onChange={(v) => update("admin.devices", (l = []) => l.map((x) => (x.token === d.token ? { ...x, role: v ? "full" : "basic" } : x)))} />
          ))}
          {(admin.devices || []).map((d) => (
            <ActionRow
              key={d.token}
              label={d.name}
              hint={t("Paired {date} · OK to remove", { date: new Date(d.added).toLocaleDateString() })}
              Icon={Trash2}
              confirm
              danger
              onAction={() => update("admin.devices", (l = []) => l.filter((x) => x.token !== d.token))}
            />
          ))}
        </>
      )}

      <CallRows settings={settings} update={update} />

      <SectionTitle>Phone notifications</SectionTitle>
      <ToggleRow
        label="Send notifications to phones"
        hint="The adhan and finished recordings, through the free ntfy app (iPhone and Android)"
        value={!!notify.enabled}
        onChange={(v) => update("notify", (n = {}) => ({ ...n, enabled: v, topic: n.topic || newTopic() }))}
      />
      {notify.enabled && notify.topic && (
        <>
          <div className="mx-[1.5rem] my-[0.6rem] flex items-center gap-[2rem] rounded-[1.2rem] bg-white/[0.05] p-[1.4rem]">
            <Qr text={ntfyUrl} size={9} />
            <div className="min-w-0 text-[1.05rem] leading-relaxed text-ink-dim">
              <div>{t("1. Install “ntfy” from the App Store or Google Play.")}</div>
              <div>{t("2. Tap + and subscribe to this topic:")}</div>
              <div className="my-[0.3rem] text-[1.5rem] font-bold text-accent" dir="ltr">{notify.topic}</div>
              <div>{t("Or scan the code. Keep the topic private: anyone who knows it gets the notifications.")}</div>
            </div>
          </div>
          <ToggleRow label="When the adhan starts" value={notify.adhan !== false} onChange={(v) => update("notify.adhan", v)} />
          <ToggleRow label="When a recording finishes" value={notify.recordings !== false} onChange={(v) => update("notify.recordings", v)} />
          <ActionRow
            label="Send a test notification"
            Icon={Send}
            onAction={() => notifyPhones(notify, "YousufOS", t("Test notification from your TV"), "white_check_mark").then(() => setStatus(t("Sent. It should arrive in a few seconds.")))}
          />
          <ActionRow label="New topic" hint="Phones will need to subscribe again" Icon={RefreshCw} confirm onAction={() => update("notify.topic", newTopic())} />
        </>
      )}
    </>
  );
}

// ------------------------------------------------------------- morning screen
export function MorningRows({ settings, update, preview }) {
  const m = settings.morning || {};
  const times = [];
  for (let h = 4; h <= 11; h++) for (const mm of ["00", "30"]) times.push(`${String(h).padStart(2, "0")}:${mm}`);
  return (
    <>
      <SectionTitle>Morning screen</SectionTitle>
      <ToggleRow label="Morning screen" hint="Once a day: the date, weather, today's prayer times and a hadith" value={!!m.enabled} onChange={(v) => update("morning.enabled", v)} />
      {m.enabled && (
        <>
          <OptionRow label="Time" value={m.time || "07:00"} onChange={(v) => update("morning.time", v)} options={times.map((x) => ({ value: x, label: x }))} />
          <OptionRow
            label="Days"
            value={(m.days || []).length === 7 ? "all" : (m.days || []).join(",") === "1,2,3,4,5" ? "week" : (m.days || []).join(",") === "0,1,2,3,4" ? "uae" : "all"}
            onChange={(v) => update("morning.days", v === "week" ? [1, 2, 3, 4, 5] : v === "uae" ? [0, 1, 2, 3, 4] : [0, 1, 2, 3, 4, 5, 6])}
            options={[
              { value: "all", label: "Every day" },
              { value: "uae", label: "Sunday – Thursday" },
              { value: "week", label: "Monday – Friday" },
            ]}
          />
          <OptionRow label="Stays for" value={m.minutes ?? 10} onChange={(v) => update("morning.minutes", v)} options={[5, 10, 20, 30, 60].map((x) => ({ value: x, label: `${x} min` }))} />
          <ToggleRow label="Gentle chime" value={m.chime !== false} onChange={(v) => update("morning.chime", v)} />
          <ActionRow label="Show it now" Icon={Sunrise} onAction={preview} />
        </>
      )}
    </>
  );
}

// ------------------------------------------------------------- picture-in-picture
export function PipRows({ settings, update }) {
  const { t } = useI18n();
  const p = settings.pip || {};
  return (
    <>
      <SectionTitle>Small window (picture-in-picture)</SectionTitle>
      <Note>
        {t("{key} on a channel keeps it playing in a small window while you use the rest of YousufOS or another app. {key} on any channel again closes it.", { key: keyLabel("x", t) })}
      </Note>
      <OptionRow label="Corner" value={p.corner || "br"} onChange={(v) => update("pip.corner", v)} options={[{ value: "br", label: "Bottom right" }, { value: "bl", label: "Bottom left" }, { value: "tr", label: "Top right" }, { value: "tl", label: "Top left" }]} />
      <OptionRow label="Size" value={p.size || 480} onChange={(v) => update("pip.size", v)} options={[{ value: 400, label: "Small" }, { value: 480, label: "Medium" }, { value: 640, label: "Large" }]} />
      <ToggleRow label="Start it muted" value={!!p.muted} onChange={(v) => update("pip.muted", v)} />
    </>
  );
}

// ------------------------------------------------------------- updates
export function UpdatesRows({ settings, update, setStatus }) {
  const { t } = useI18n();
  const u = settings.updates || {};
  const [editing, setEditing] = useState(null);
  const [state, setState] = useState(null);
  const check = async (cfg = u) => {
    setState({ busy: true });
    const r = await checkUpdate(cfg);
    setState(r);
    update("updates.lastCheck", Date.now());
  };
  const install = async () => {
    if (!state?.release || state.busy) return;
    setState({ ...state, busy: true });
    try {
      await installUpdate(u, state.release, (step) => setStatus(step === "download" ? t("Downloading the update…") : isAndroid() || isWindows() ? t("Installing the update…") : t("Installing: enter your password when asked")));
    } catch (e) {
      setState({ ...state, busy: false });
      if (isAndroid()) showUpdateHelp(e?.code === "permission" ? "permission" : "failed", String(e?.message || e));
      else setStatus(String(e));
    }
  };
  // "Downloading: 42%" while an update comes in.
  const [progress, setProgress] = useState(null);
  useEffect(() => {
    const off = listen("update-progress", (e) => setProgress(e?.total ? e : null));
    return () => {
      off.then((f) => f());
    };
  }, []);
  const mb = (n) => Math.round(n / 1048576);
  const can = isAndroid() ? installStatus() : null;
  const status = progress && progress.done < progress.total && (state?.busy || !state)
    ? t("Downloading: {p}% ({done} of {total} MB)", { p: Math.floor((progress.done / progress.total) * 100), done: mb(progress.done), total: mb(progress.total) })
    : state?.busy
    ? t("Checking…")
    : state?.error
      ? state.error
      : state?.available
        ? t("Version {version} is available", { version: state.latest })
        : state
          ? t("Up to date")
          : t("This TV has {version}", { version: CURRENT });
  return (
    <>
      <SectionTitle>Updates</SectionTitle>
      <ActionRow label={state?.available ? "Install the update" : "Check for updates"} hint={status} Icon={state?.available ? Download : RefreshCw} onAction={state?.available ? install : () => check()} />
      <ToggleRow label="Check every day" value={u.auto !== false} onChange={(v) => update("updates.auto", v)} />
      {isAndroid() && (
        <ToggleRow label="Install updates automatically" hint={t("New versions install by themselves (never during a video or the Adhan)")} value={u.autoInstall !== false} onChange={(v) => update("updates.autoInstall", v)} />
      )}
      {can && (
        <ActionRow label="Can this TV update YousufOS?" Icon={ShieldCheck}
          hint={!can.allowed
            ? t("No: “Install unknown apps” is off for YousufOS. Press to fix it")
            : can.silent
              ? t("Yes, by itself")
              : t("Yes, after you press “Update” on Android's screen (this Android version always asks)")}
          onAction={() => !can.allowed && showUpdateHelp("permission")} />
      )}
      <ActionRow label="GitHub repository" hint={repoName(u.repo) || DEFAULT_REPO} Icon={Pencil} onAction={() => setEditing("repo")} />
      <ActionRow label="GitHub token" hint={u.token ? t("Saved ({tail})", { tail: "…" + cleanToken(u.token).slice(-4) }) : t("Not needed for a public repository. For a private one: a fine-grained token with read access to its contents")} Icon={KeyRound} onAction={() => setEditing("token")} />
      {editing && (
        <TextEntry
          layout="text"
          secret={editing === "token"}
          title={editing === "repo" ? t("GitHub repository") : t("GitHub token")}
          hint={editing === "repo" ? t("For example: yousuf/yousufos") : t("Typing is easier from the phone remote (Admin panel → Remote → Keyboard).")}
          value={editing === "repo" ? u.repo : ""}
          saveLabel={t("Save")}
          onClose={() => setEditing(null)}
          onSave={(v) => {
            const val = editing === "repo" ? repoName(v) : cleanToken(v);
            update(`updates.${editing}`, val);
            setEditing(null);
            // Try it straight away so a wrong token or name shows up now.
            check({ ...u, [editing]: val });
          }}
        />
      )}
    </>
  );
}

// ------------------------------------------------------------- backups
export function BackupRows({ settings, replace, setStatus }) {
  const { t } = useI18n();
  const [list, setList] = useState(null);
  const save = async () => {
    try {
      const targets = await invoke("backup_targets");
      const target = targets.find((x) => x.usb) || targets[0];
      const path = await invoke("backup_write", { dir: target.path, name: backupName(), contents: JSON.stringify(makeBackup(settings), null, 2) });
      setStatus(t("Backup saved: {path}", { path }));
    } catch (e) {
      setStatus(String(e));
    }
  };
  return (
    <>
      <SectionTitle>Backup</SectionTitle>
      <ActionRow label="Save a backup" hint="To a USB drive if one is plugged in, otherwise your home folder (YousufOS-Backups)" Icon={Save} onAction={save} />
      <ActionRow label="Restore a backup" hint={list ? t("{n} found. Choose one below.", { n: list.length }) : "Shows backups on this TV and USB drives"} Icon={Upload} onAction={() => invoke("backup_list").then(setList, (e) => setStatus(String(e)))} />
      {list?.map((b) => (
        <ActionRow
          key={b.path}
          label={b.name}
          hint={t("{where} · {date} · OK twice to restore", { where: b.where, date: new Date(b.modified * 1000).toLocaleString() })}
          Icon={Upload}
          confirm
          onAction={async () => {
            try {
              replace(readBackup(await invoke("backup_read", { path: b.path })));
              setStatus(t("Settings restored from the backup"));
            } catch (e) {
              setStatus(String(e));
            }
          }}
        />
      ))}
      <Note>{t("Backups can also be downloaded to a phone and restored from it: admin panel → Settings.")}</Note>
    </>
  );
}

// Settings → Live TV: channels through a computer in another country (Tailscale).
export function LiveProxyRows({ settings, update, status }) {
  const { t, lang } = useI18n();
  const p = settings.iptv.proxy || {};
  const [typing, setTyping] = useState(false);
  const [picking, setPicking] = useState(false);
  const countries = p.countries?.length ? p.countries : ["AE"];
  const name = (code) => {
    const c = findCountry(code);
    return (lang === "ar" && c.ar) || c.short || c.name || code;
  };
  const when = p.when || "off";
  const state = !p.url
    ? t("Not set up yet: add the address of the computer first (see docs/live-tv-proxy.md)")
    : status.active
      ? t("On now: Live TV goes through {url}", { url: proxyUrl(p.url) })
      : when === "auto"
        ? t("Off now: this TV's internet is in {country}", { country: status.country ? name(status.country) : "…" })
        : t("Off");
  return (
    <>
      <SectionTitle>Through another country (Tailscale)</SectionTitle>
      <OptionRow label="Use it" hint={state} value={when} onChange={(v) => update("iptv.proxy.when", v)}
        options={[{ value: "off", label: "Off" }, { value: "auto", label: "Automatic" }, { value: "always", label: "Always" }]} />
      <ActionRow label="Computer's address" hint={p.url ? proxyUrl(p.url) : t("Its Tailscale address and port, e.g. 100.101.102.103:8888")} Icon={Pencil} onAction={() => setTyping(true)} />
      {when === "auto" && <ActionRow label="Only in" hint={countries.map(name).join(" · ")} Icon={Globe} onAction={() => setPicking(true)} />}
      <Note>{t("For channels that only play in another country: Live TV (and its small window and recordings) goes through a computer there, over Tailscale. Everything else stays direct. Check the local rules before using it.")}</Note>
      {typing && (
        <TextEntry
          title={t("Computer's address")}
          hint={t("Its Tailscale address and port, e.g. 100.101.102.103:8888")}
          value={p.url || ""}
          layout="text"
          onSave={(v) => {
            update("iptv.proxy.url", v.trim());
            setTyping(false);
          }}
          onClose={() => setTyping(false)}
        />
      )}
      {picking && (
        <CountryPicker
          multi
          title={t("Use it while the TV is in")}
          values={countries}
          onClose={() => setPicking(false)}
          onPick={(c) => update("iptv.proxy.countries", (l = ["AE"]) => (l.includes(c.code) ? l.filter((x) => x !== c.code) : [...l, c.code]))}
        />
      )}
    </>
  );
}
