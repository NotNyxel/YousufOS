// Direct messages through the family's own Discord bot. The TV talks to
// Discord itself: nothing has to run anywhere else. Set up from the phone
// panel; the bot's token stays on the TV and is never shown again.
import { request } from "./request";

const API = "https://discord.com/api/v10";
const AGENT = `DiscordBot (https://github.com/NotNyxel/YousufOS, ${__APP_VERSION__})`;

/** Looks like a bot token (three parts with dots)? Trimmed, or "". */
export function botToken(v) {
  const s = String(v || "").trim().replace(/^Bot\s+/i, "");
  return /^[\w-]{20,40}\.[\w-]{4,10}\.[\w-]{25,60}$/.test(s) ? s : "";
}

async function api(token, method, path, body) {
  const r = await request(method, API + path, [["Authorization", `Bot ${token}`], ["User-Agent", AGENT], ["Content-Type", "application/json"]], body && JSON.stringify(body));
  let data = {};
  try {
    data = JSON.parse(r.text);
  } catch {
    /* no answer, or not JSON */
  }
  return { ok: r.ok, status: r.status, data };
}

/** Why it didn't work, in words. */
function why({ status, data }) {
  if (status === 401) return "Discord doesn't know this token. Copy it again: Bot → Reset Token.";
  if (data?.code === 50007 || data?.code === 50278) return "Discord won't let the bot message you yet. Add it to a server you're in, and allow direct messages from that server.";
  if (status === 429) return "Discord says that was too many messages. Try again in a minute.";
  if (!status) return "The TV couldn't reach Discord. Check its internet connection.";
  return `Discord refused (${status}${data?.message ? `: ${String(data.message).slice(0, 80)}` : ""}).`;
}

/** Whose bot is it? {bot: {token, app, name, user, userName}} or {error}. The messages go to its owner. */
export async function readBot(raw) {
  const token = botToken(raw);
  if (!token) return { error: "That isn't a bot token. It's the long text under Bot → Reset Token." };
  const r = await api(token, "GET", "/oauth2/applications/@me");
  if (!r.ok) return { error: why(r) };
  const { id, name, owner, team } = r.data;
  // A bot that belongs to a team: its owner on the team.
  const user = team?.owner_user_id || owner?.id;
  if (!/^\d+$/.test(id || "") || !/^\d+$/.test(user || "")) return { error: "Discord didn't say whose bot this is." };
  const who = team ? team.members?.find((m) => m.user?.id === user)?.user : owner;
  return { bot: { token, app: id, name: String(name || "").slice(0, 60), user, userName: String(who?.global_name || who?.username || "").slice(0, 60) } };
}

/** The page that adds the bot to a server. It asks for no permissions there. */
export const inviteLink = (bot) => `https://discord.com/oauth2/authorize?client_id=${bot.app}&scope=bot&permissions=0`;

/** Sends a direct message: {ok, channel, message} or {error}. upload(url, headers, message): sends it with a file. */
export async function sendDm(bot, body, upload) {
  const ch = await api(bot.token, "POST", "/users/@me/channels", { recipient_id: bot.user });
  if (!ch.ok) return { error: why(ch) };
  const path = `/channels/${ch.data.id}/messages`;
  const message = { ...body, allowed_mentions: { parse: [] } };
  if (upload) {
    const r = await upload(API + path, [["Authorization", `Bot ${bot.token}`], ["User-Agent", AGENT]], message).catch(() => null);
    if (r?.ok) return { ok: true, channel: ch.data.id, message: JSON.parse(r.text).id };
  }
  const m = await api(bot.token, "POST", path, message);
  return m.ok ? { ok: true, channel: ch.data.id, message: m.data.id } : { error: why(m) };
}

/** Did they react to the message or write back? null, or {text} (empty for a reaction). */
export async function dmAnswer(bot, { channel, message }) {
  const r = await api(bot.token, "GET", `/channels/${channel}/messages?limit=20&after=${BigInt(message) - 1n}`);
  if (!r.ok || !Array.isArray(r.data)) return null;
  const said = r.data.filter((m) => m.author?.id === bot.user).sort((a, b) => (BigInt(a.id) < BigInt(b.id) ? -1 : 1)).at(-1);
  if (said) return { text: String(said.content || "").trim().slice(0, 200) };
  return r.data.find((m) => m.id === message)?.reactions?.length ? { text: "" } : null;
}
