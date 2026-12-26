// "Report a bug": what went wrong, the last 30 seconds of the screen (Android
// TV) and the details needed to fix it. It goes to Discord (a direct message
// from your own bot, or a webhook in a server) and to ntfy, and stays on the
// phone panel: More -> Bug reports.
import { useEffect } from "react";
import { android, invoke, isAndroid, isTauri, listen } from "./platform";
import { newTopic } from "./notify";
import { dmAnswer, sendDm } from "./discord";
import { request } from "./request";

const base = (n) => (n?.server || "https://ntfy.sh").replace(/\/+$/, "");
const seenTopic = (n) => `${n.topic}-seen`;

/** What can be wrong, as big buttons on the TV. */
export const PROBLEMS = ["No picture", "No sound", "A channel is missing", "It's slow or stuck", "The remote isn't working"];

/** A Discord webhook's address, or "" when it isn't one (nothing else is ever posted to). */
export function discordUrl(v) {
  const m = String(v || "").trim().match(/^https:\/\/(?:(?:ptb|canary)\.)?discord(?:app)?\.com\/api\/webhooks\/\d+\/[\w-]+$/);
  return m ? m[0] : "";
}

export const canReport = (s) => !!s.help?.call;

// ------------------------------------------------------------ what happened before
const trail = []; // {at, text}
// Links can hold keys and home addresses: only what went wrong is kept.
const clean = (e) => String(e?.message || e || "").replace(/\b(https?|wss?|rtsp):\/\/\S+/gi, "[link]").replace(/\b\d{1,3}(\.\d{1,3}){3}\b/g, "[address]").slice(0, 160);
/** Notes a step ("Page: livetv") for the next report. */
export function step(text) {
  const x = clean(text);
  if (!x || trail.at(-1)?.text === x) return;
  trail.push({ at: Date.now(), text: x });
  if (trail.length > 30) trail.shift();
}
export function watchErrors() {
  window.addEventListener("error", (e) => step(`Error: ${clean(e.error || e.message)}`));
  window.addEventListener("unhandledrejection", (e) => step(`Error: ${clean(e.reason)}`));
}

// ------------------------------------------------------------ the clip
const canClip = () => isAndroid() && !!android().clipFreeze;
/** Keeps the last 30 seconds in memory while bug reports are on. */
export function useClips(on) {
  useEffect(() => {
    if (!canClip()) return;
    android().clipHide(false);
    android().clipOn(!!on);
  }, [on]);
}
let secrets = 0;
/** While this is on screen (a PIN, a password), nothing is kept. */
export function usePrivate(on = true) {
  useEffect(() => {
    if (!on || !canClip()) return;
    if (secrets++ === 0) android().clipHide(true);
    return () => {
      // A moment later: the last picture mustn't catch it closing.
      setTimeout(() => --secrets === 0 && android().clipHide(false), 700);
    };
  }, [on]);
}
/** Someone is starting a report: what came before it, {seconds, keys, steps}. */
export function freezeClip() {
  let c = {};
  try {
    if (canClip()) c = JSON.parse(android().clipFreeze() || "{}");
  } catch {
    /* without the clip */
  }
  const time = (ms) => new Date(ms).toLocaleTimeString("en-GB");
  return { seconds: c.seconds || 0, keys: c.keys || [], steps: trail.slice(-12).map((x) => `${time(x.at)} ${x.text}`) };
}
export const dropClip = () => canClip() && android().clipDrop();
/** The clip as a file on the TV, or null. */
function saveClip() {
  if (!canClip()) return Promise.resolve(null);
  return new Promise((done) => {
    const off = listen("clip-ready", (r) => finish(r?.path || null));
    const timer = setTimeout(() => finish(null), 45000);
    const finish = (path) => {
      clearTimeout(timer);
      off.then((f) => f());
      done(path);
    };
    android().clipSave();
  });
}

/** The last time the TV app stopped responding and was started again (Watch.kt): {at, what, where, text}. */
export function lastHang() {
  try {
    return JSON.parse(android().lastHang() || "null");
  } catch {
    return null;
  }
}
function hang() {
  const h = isAndroid() ? lastHang() : null;
  return h && Date.now() - h.at < 3 * 86400000 ? `${new Date(h.at).toISOString()} · ${h.what}${h.where ? ` · ${h.where}` : ""}\n${h.text.slice(0, 1500)}` : "";
}

function details(s, where, before) {
  let tv = {};
  try {
    tv = isAndroid() ? JSON.parse(android().info()) : {};
  } catch {
    /* without the model */
  }
  const speed = s.speed?.[__APP_VERSION__];
  return [
    ["YousufOS", __APP_VERSION__],
    ["Device", [tv.model, tv.release && `Android ${tv.release}`].filter(Boolean).join(" · ") || "Computer"],
    ["Screen", where + (s.simple?.active ? " (Simple mode)" : "")],
    ["Layout", s.layout || "classic"],
    ["Last channel", s.iptv?.lastWatched?.name || ""],
    ["Stopped responding", hang()],
    ["Last steps before it stopped", s.trail && Date.now() - s.trail.at < 7 * 86400000 ? s.trail.text.slice(-900) : ""],
    ["Speed test", speed ? [`${speed.fps} fps, longest pause ${speed.slow} ms`, speed.step && `press ${speed.step} ms, worst ${speed.worst} ms`, speed.opens && `pages ${Object.entries(speed.opens).map(([k, v]) => `${k} ${v}`).join(", ")} ms`, speed.gpu && `${speed.gpu}, WebView ${speed.web}, ×${speed.dpr}`, `effects ${s.effects}`].filter(Boolean).join("\n") : ""],
    ["Free memory", isAndroid() && android().freeMemory ? `${android().freeMemory()} MB` : ""],
    ["Buttons pressed", (before.keys || []).slice(-15).join("\n")],
    ["What happened before", (before.steps || []).join("\n")],
  ].filter(([, v]) => v);
}
const LONG = new Set(["Speed test", "Buttons pressed", "What happened before"]);

/**
 * Sends a report everywhere that's set up, and keeps it on the TV.
 * {problem, where, before, clip, by?}. Returns {sent, saved, since, ntfy, dm,
 * error}: give it to findAnswer to hear whether someone saw it.
 */
export async function sendReport(s, { problem, where, before, clip, by }, t) {
  const { notify = {}, help = {} } = s;
  const who = by || help.name?.trim();
  const text = who ? `${who}: ${t(problem)}` : t(problem);
  const info = details(s, where, before);
  const since = Math.floor(Date.now() / 1000) - 2;
  const path = clip ? await saveClip() : null;
  const id = isTauri() ? await invoke("report_add", { report: { at: Date.now(), problem: t(problem), by: who || "", info }, clip: path }).catch((e) => (console.warn("report", e), null)) : null;
  const film = path && id;

  const plain = text.replace(/[*_~`|\\]/g, "");
  const embed = { color: 0xe8a33a, timestamp: new Date().toISOString(), fields: info.map(([name, value]) => ({ name, value: String(value).slice(-1000), inline: !LONG.has(name) })) };
  // With the clip when there is one; without it if Discord doesn't take it.
  const upload = film && (async (url, headers, message) => {
    const [status, answer] = await invoke("report_send", { id, url, headers, message: JSON.stringify(message) });
    return { ok: status >= 200 && status < 300, status, text: answer };
  });
  const jobs = [];
  if (help.bot?.token) jobs.push(sendDm(help.bot, { content: `🐞 **${plain}**\n${t("Write back here and it shows on the TV.")}`, embeds: [embed] }, upload).then((r) => (r.ok ? { dm: r } : { error: r.error })));
  const url = discordUrl(help.discord);
  if (url) {
    // @everyone: that's what makes a phone ring. Nothing typed on the TV can mention anyone else.
    const message = { username: "YousufOS", content: "@everyone 🐞", embeds: [{ ...embed, title: text.slice(0, 250) }], allowed_mentions: { parse: ["everyone"] } };
    const post = () => request("POST", url, [["Content-Type", "application/json"]], JSON.stringify(message));
    jobs.push((upload ? upload(url, [], message).then((r) => (r.ok ? r : post()), post) : post()).then((r) => r.ok && { webhook: true }));
  }
  if (notify.topic) {
    const seen = `${base(notify)}/${encodeURIComponent(seenTopic(notify))}/trigger?message=seen`;
    const headers = [["Priority", "urgent"], ["Tags", "lady_beetle"], ["Click", seen]];
    jobs.push(request("POST", `${base(notify)}/${encodeURIComponent(notify.topic)}`, headers, `${text}\n${t("Tap to show them that you saw this.")}`).then((r) => r.ok && { ntfy: true }));
  }
  const done = (await Promise.allSettled(jobs)).map((r) => r.value).filter(Boolean);
  const got = Object.assign({}, ...done);
  return { sent: !!(got.dm || got.ntfy || got.webhook), saved: !!id, clip: !!film, since, ntfy: !!got.ntfy, dm: got.dm || null, error: got.error || "" };
}

/** Has anyone seen it? null, or {text}: what they wrote back ("" when they only tapped or reacted). */
export async function findAnswer(s, sent) {
  const said = sent.dm && s.help?.bot?.token ? await dmAnswer(s.help.bot, sent.dm).catch(() => null) : null;
  if (said) return said;
  return sent.ntfy && (await wasSeen(s.notify, sent.since)) ? { text: "" } : null;
}

/** Has anyone tapped the notification since then (epoch seconds)? */
async function wasSeen(notify, since) {
  try {
    const r = await request("GET", `${base(notify)}/${encodeURIComponent(seenTopic(notify))}/json?poll=1&since=${since}`);
    return r.ok && r.text.split("\n").some((l) => /"event":"message"/.test(l));
  } catch {
    return false;
  }
}

/** Turning the button on: with ntfy ready to use, whether or not other notifications are on. */
export const enableReports = (update, on) => {
  if (on) update("notify", (n = {}) => ({ ...n, topic: n.topic || newTopic() }));
  update("help.call", on);
};
