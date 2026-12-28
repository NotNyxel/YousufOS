// Falcon Mode on a computer: what its settings ask this version to do.
import { invoke, setAutostart, system } from "./platform";
import { deviceVoices, speakDua } from "./dua-voice";
import { backupName, makeBackup, readBackup } from "./backup";
import { allChannels, matchChannels, quickChannels } from "./channels";
import { nestAgain, nestRaise } from "./nest";
import { notifyPhones } from "./notify";

let pipUrl = "";
/** Text that comes back is shown along the bottom. */
export async function nestDo(what, args, { actions, settings, replace, t, ask }) {
  const [kind, name] = what.split(":");
  switch (kind) {
    case "action": return actions[name]?.(args ?? undefined);
    case "event": return void window.dispatchEvent(new CustomEvent(name, { detail: args }));
    case "dua": return void speakDua(args, settings.adhan.volume);
    case "ask": return ask[name](args);
    case "search": {
      if (name === "quick") return matchChannels(quickChannels(settings), args, 12);
      if (name === "channels") return matchChannels(await allChannels(settings).catch(() => quickChannels(settings)), args, 24);
      const { createClient, episodeCode, normalizeServer } = await import("../jellyfin/api");
      const server = normalizeServer(settings.appUrls?.jellyfin || "http://localhost:8096");
      const auth = settings.jellyfin?.auth;
      if (auth?.server !== server || settings.jellyfin?.native === false) return [];
      const j = createClient(server, auth);
      const r = await j.items({ searchTerm: args, recursive: true, includeItemTypes: "Movie,Series,Episode,MusicAlbum", limit: 16 }).catch(() => null);
      return (r?.Items || []).map((it) => ({
        id: it.Id, item: it, src: j.image(it, "Primary", { height: 330 }) || j.image(it, "Primary", { height: 330, fromSeries: true }) || "",
        title: it.Type === "Episode" ? it.SeriesName : it.Name,
        sub: it.Type === "Episode" ? `${episodeCode(it)} · ${it.Name}` : String(it.ProductionYear || t(it.Type === "Series" ? "Shows" : it.Type === "MusicAlbum" ? "Music" : "Films")),
      }));
    }
    case "record": return void (await invoke("record_start", args));
    // A channel in a small window over everything; once more: it's closed.
    case "pip": {
      if ((await invoke("pip_running")) && pipUrl === args.url) {
        await invoke("pip_stop");
        pipUrl = "";
        return "closed";
      }
      const p = settings.pip || {};
      await invoke("pip_start", { url: args.url, title: args.name, corner: p.corner || "br", size: p.size || 480, muted: !!p.muted, userAgent: args.ua || null, live: true });
      pipUrl = args.url;
      nestRaise();
      return;
    }
    case "panel": return invoke("admin_info").catch(() => null);
    case "voices": return deviceVoices();
    case "ntfy": return void (await notifyPhones(settings.notify, "YousufOS", args, "white_check_mark"));
    case "autostart": return void (await setAutostart(args));
    case "system": return void (await system(args));
    case "restart": return void nestAgain();
    case "backups": return invoke("backup_list");
    case "backup": {
      const targets = await invoke("backup_targets");
      const target = targets.find((x) => x.usb) || targets[0];
      return t("Backup saved: {path}", { path: await invoke("backup_write", { dir: target.path, name: backupName(), contents: JSON.stringify(makeBackup(settings), null, 2) }) });
    }
    case "restore":
      replace(readBackup(await invoke("backup_read", { path: args })));
      return t("Settings restored from the backup");
    default: throw new Error(`unknown: ${what}`);
  }
}
