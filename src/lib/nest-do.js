// What Falcon Mode's own pages still ask of this version: {what, args} -> the answer.
import { makeBackup, backupName, readBackup } from "./backup";
import { deviceVoices, speakDua } from "./dua-voice";
import { notifyPhones } from "./notify";
import { invoke } from "./platform";
import { playCategory } from "./simple";
import { checkChannels } from "./tuner-events";
import { showUpdateHelp } from "./updates";

let voice = null;
export async function nestDo({ what, args }, { actions, settings, replace, t, lang, ask, apps, onLaunch, report, setSleepTimer }) {
  const [kind, name] = what.split(/:(.*)/);
  if (kind === "action") return actions[name](args);
  if (kind === "sleep") return void setSleepTimer(args);
  if (kind === "report") return void report();
  if (kind === "simple") {
    try {
      return (await playCategory(name, settings, t, lang)) ? "" : t("No channels here. Check the dish cable, or ask someone to scan for channels.");
    } catch {
      return t("Couldn't load the channels. Check the internet connection.");
    }
  }
  if (kind === "ask") return ask[name](args);
  if (kind === "app") return onLaunch({ ...apps.find((a) => a.id === args.id), url: args.url });
  if (kind === "invoke") return invoke(name, args || undefined);
  if (kind === "event") return void window.dispatchEvent(new CustomEvent(name, { detail: args }));
  if (kind === "voices") return deviceVoices();
  if (kind === "dua") {
    voice?.stop();
    voice = speakDua(args, settings.adhan.volume);
    return;
  }
  if (kind === "ntfy") return notifyPhones(settings.notify, "YousufOS", args, "white_check_mark");
  if (kind === "check") return checkChannels(settings, t, lang) > 0;
  if (kind === "updatehelp") return showUpdateHelp(args);
  if (kind === "reload") return location.reload();
  try {
    if (kind === "backup") {
      const targets = await invoke("backup_targets");
      const target = targets.find((x) => x.usb) || targets[0];
      const path = await invoke("backup_write", { dir: target.path, name: backupName(), contents: JSON.stringify(makeBackup(settings), null, 2) });
      return t("Backup saved: {path}", { path });
    }
    if (kind === "restore") {
      replace(readBackup(await invoke("backup_read", { path: args })));
      return t("Settings restored from the backup");
    }
  } catch (e) {
    return String(e?.message || e);
  }
}
