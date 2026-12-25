// "Call me" and "something's not working": someone at the TV reaches the
// family's phones, through ntfy, a Discord webhook, or both.
import { android, invoke, isAndroid, isTauri } from "./platform";
import { newTopic } from "./notify";

const base = (n) => (n?.server || "https://ntfy.sh").replace(/\/+$/, "");
const seenTopic = (n) => `${n.topic}-seen`;

/** What can be wrong, as big buttons on the TV. */
export const PROBLEMS = ["No picture", "No sound", "A channel is missing", "It's slow or stuck", "The remote isn't working", "Something else"];

/** A Discord webhook's address, or "" when it isn't one (nothing else is ever posted to). */
export function discordUrl(v) {
  const m = String(v || "").trim().match(/^https:\/\/(?:(?:ptb|canary)\.)?discord(?:app)?\.com\/api\/webhooks\/\d+\/[\w-]+$/);
  return m ? m[0] : "";
}

export const canCall = (s) => !!s.help?.call && (!!discordUrl(s.help.discord) || !!s.notify?.topic);

async function request(method, url, headers = [], body) {
  if (isTauri()) {
    const [status, text] = await invoke("http_request", { method, url, headers, body: body ?? null, timeoutMs: 12000 });
    return { ok: status >= 200 && status < 300, text };
  }
  const r = await fetch(url, { method, headers: Object.fromEntries(headers), body });
  return { ok: r.ok, text: await r.text() };
}

// ------------------------------------------------------------ errors, for the report
const errors = [];
// Links can hold keys and home addresses: only what went wrong is kept.
const clean = (e) => String(e?.message || e || "").replace(/\b(https?|wss?|rtsp):\/\/\S+/gi, "[link]").replace(/\b\d{1,3}(\.\d{1,3}){3}\b/g, "[address]").slice(0, 160);
export function watchErrors() {
  const add = (e) => {
    const m = clean(e);
    if (m && errors.at(-1)?.m !== m) errors.push({ m, at: new Date() });
    if (errors.length > 5) errors.shift();
  };
  window.addEventListener("error", (e) => add(e.error || e.message));
  window.addEventListener("unhandledrejection", (e) => add(e.reason));
}

function details(s, where) {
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
    ["Last channel", s.iptv?.lastWatched?.name || ""],
    ["Speed test", speed ? `${speed.fps} fps, longest pause ${speed.slow} ms` : ""],
    ["Free memory", isAndroid() && android().freeMemory ? `${android().freeMemory()} MB` : ""],
    ["App errors", errors.map((e) => `${e.at.toLocaleTimeString("en-GB")} ${e.m}`).join("\n") || "none"],
  ].filter(([, v]) => v);
}

/**
 * Sends it everywhere that's set up. problem: one of PROBLEMS, or "" for
 * "please call me". {sent, answers}: answers = tapping the ntfy notification
 * reports back (wasSeen).
 */
export async function callFamily(s, problem, where, t) {
  const { notify = {}, help = {} } = s;
  const who = help.name?.trim();
  const text = problem
    ? `${who || t("Someone at the TV")}: ${t(problem)}`
    : who ? t("{name} wants you to call", { name: who }) : t("Someone at the TV wants you to call");
  const jobs = [];
  if (notify.topic) {
    const seen = `${base(notify)}/${encodeURIComponent(seenTopic(notify))}/trigger?message=seen`;
    const headers = [["Priority", "urgent"], ["Tags", problem ? "warning" : "telephone_receiver"], ["Click", seen]];
    jobs.push(request("POST", `${base(notify)}/${encodeURIComponent(notify.topic)}`, headers, `${text}\n${t("Tap to show them that you saw this.")}`).then((r) => r.ok && "ntfy"));
  }
  const url = discordUrl(help.discord);
  if (url) {
    const embed = { title: text.slice(0, 250), color: problem ? 0xe8a33a : 0x4cb86a, timestamp: new Date().toISOString() };
    if (problem) embed.fields = details(s, where).map(([name, value]) => ({ name, value: String(value).slice(0, 1000), inline: name !== "App errors" }));
    // @everyone: that's what makes a phone ring. Nothing typed on the TV can mention anyone else.
    const body = JSON.stringify({ username: "YousufOS", content: `@everyone ${problem ? "⚠️" : "📞"}`, embeds: [embed], allowed_mentions: { parse: ["everyone"] } });
    jobs.push(request("POST", url, [["Content-Type", "application/json"]], body).then((r) => r.ok && "discord"));
  }
  const done = (await Promise.allSettled(jobs)).map((r) => r.value).filter(Boolean);
  return { sent: done.length > 0, answers: done.includes("ntfy") };
}

/** Has anyone tapped the notification since then (epoch seconds)? */
export async function wasSeen(notify, since) {
  try {
    const r = await request("GET", `${base(notify)}/${encodeURIComponent(seenTopic(notify))}/json?poll=1&since=${since}`);
    return r.ok && r.text.split("\n").some((l) => /"event":"message"/.test(l));
  } catch {
    return false;
  }
}

/** Turning the button on: with ntfy ready to use, whether or not other notifications are on. */
export const enableCall = (update, on) => {
  if (on) update("notify", (n = {}) => ({ ...n, topic: n.topic || newTopic() }));
  update("help.call", on);
};
