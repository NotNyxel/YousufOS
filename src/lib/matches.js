// Football: the next matches of the teams the family follows, and a word
// before they start. Fixtures: ESPN's public feed (every competition a team is
// in); the UAE league, which ESPN doesn't have, from TheSportsDB. Neither says
// which channel shows a match here, so that is the family's to choose.
import { useEffect, useState } from "react";
import { fetchText } from "./platform";

const ESPN = "https://site.api.espn.com/apis/site/v2/sports/soccer";
const TSDB = "https://www.thesportsdb.com/api/v1/json/123";
const badge = (f) => `https://r2.thesportsdb.com/images/media/team/badge/${f}.png`;

const UAE = [
  ["137832", "Al Ain", "0w2bk51747334688"], ["137828", "Shabab Al-Ahli", "k21gkm1617893374"], ["137829", "Sharjah", "kccfg11753982654"], ["137835", "Al Wasl", "s3o3ew1578859398"],
  ["137836", "Al Wahda", "99xc7w1578858847"], ["137830", "Al Jazira", "uknsoq1642708421"], ["137831", "Al Nasr", "oy1zwv1753982526"], ["137838", "Ajman", "zohyna1677576452"],
  ["137839", "Baniyas", "ps3a4d1578859691"], ["137842", "Khorfakkan", "kah4n11578860369"], ["137837", "Ittihad Kalba", "lwjc661718210928"], ["137834", "Al Dhafra", "613mvk1753982733"],
  ["137841", "Hatta", "lyeqae1613546070"], ["156157", "United FC Dubai", "ko3xtx1783529180"],
].map(([id, name, b]) => ({ id: `t${id}`, name, logo: badge(b) }));

export const LEAGUES = [
  { id: "uae", name: "UAE Pro League" },
  { id: "afc.asian.cup", name: "National teams" },
  { id: "ksa.1", name: "Saudi Pro League" },
  { id: "eng.1", name: "Premier League" },
  { id: "esp.1", name: "La Liga" },
  { id: "ita.1", name: "Serie A" },
  { id: "ger.1", name: "Bundesliga" },
  { id: "fra.1", name: "Ligue 1" },
  { id: "uefa.champions", name: "Champions League" },
  { id: "afc.champions", name: "AFC Champions League" },
  { id: "fifa.world", name: "World Cup teams" },
];

/** Where a competition is usually shown in the UAE, as a hint only (checked December 2026). */
export function usualChannel(league) {
  if (/UAE/i.test(league)) return "Abu Dhabi Sports, Dubai Sports, Sharjah Sports";
  if (/English Premier League/i.test(league)) return "beIN Sports";
  return "";
}

const img = (u) => (/^https:\/\/(a\.espncdn\.com|r2\.thesportsdb\.com)\//.test(u || "") ? u : "");

/** The teams of one league: [{id, name, logo}]. */
export async function teamsOf(league) {
  if (league === "uae") return UAE;
  if (!LEAGUES.some((l) => l.id === league)) return [];
  const d = JSON.parse(await fetchText(`${ESPN}/${league}/teams`));
  return (d.sports?.[0]?.leagues?.[0]?.teams || []).map(({ team: x }) => ({ id: `e${x.id}`, name: x.displayName, logo: img(x.logos?.[0]?.href) })).filter((x) => /^e\d+$/.test(x.id));
}

/** A team's next matches: [{id, at, home: {name, logo}, away, league}]. */
export async function matchesOf(team) {
  const id = String(team.id).slice(1);
  if (!/^\d+$/.test(id)) return [];
  if (team.id[0] === "t") {
    const d = JSON.parse(await fetchText(`${TSDB}/eventsnext.php?id=${id}`));
    return (d.events || []).map((e) => ({
      id: `t${e.idEvent}`,
      at: Date.parse(`${e.strTimestamp || ""}Z`.replace(/(Z|\+00:00)Z$/, "Z")),
      home: { name: e.strHomeTeam, logo: img(e.strHomeTeamBadge) },
      away: { name: e.strAwayTeam, logo: img(e.strAwayTeamBadge) },
      league: e.strLeague || "",
    })).filter((m) => m.at);
  }
  const d = JSON.parse(await fetchText(`${ESPN}/all/teams/${id}/schedule?fixture=true`));
  return (d.events || []).slice(0, 8).map((e) => {
    const side = (w) => {
      const c = e.competitions?.[0]?.competitors?.find((x) => x.homeAway === w)?.team || {};
      return { name: c.displayName || "", logo: img(c.logos?.[0]?.href) };
    };
    // timeValid false: the day is known, the hour isn't yet.
    return { id: `e${e.id}`, at: Date.parse(e.date), home: side("home"), away: side("away"), league: e.league?.name || "", noTime: e.timeValid === false };
  }).filter((m) => m.at && m.home.name && m.away.name);
}

/** The next matches of these teams, soonest first. A team that can't be fetched keeps what it had. */
async function gather(teams, old) {
  const lists = await Promise.all(teams.map((x) => matchesOf(x).then((l) => l.map((m) => ({ ...m, team: x.id })), () => old.filter((m) => m.team === x.id))));
  const byId = new Map(lists.flat().map((m) => [m.id, m]));
  return [...byId.values()].sort((a, b) => a.at - b.at).slice(0, 40);
}

const KEEP = "yousufos.matches";
const read = () => {
  try {
    return JSON.parse(localStorage.getItem(KEEP)) || [];
  } catch {
    return [];
  }
};

/** The followed teams' next matches, checked every three hours. */
export function useMatches(settings) {
  const teams = settings.matches?.teams;
  const key = (teams || []).map((x) => x.id).join();
  const [list, setList] = useState(read);
  useEffect(() => {
    if (!key) return;
    let alive = true;
    const load = async () => {
      const next = await gather(key.split(",").map((id) => ({ id })), read());
      if (!alive) return;
      try {
        localStorage.setItem(KEEP, JSON.stringify(next));
      } catch {
        /* not kept */
      }
      setList(next);
    };
    load();
    const id = setInterval(load, 3 * 3600e3);
    return () => {
      alive = false;
      clearInterval(id);
    };
  }, [key]);
  return key ? list : [];
}

export const LONG = 2 * 3600e3; // a match and its break
/** Not over yet, for teams still followed. */
export const coming = (matches, teams, now) => {
  const ids = new Set((teams || []).map((x) => x.id));
  return matches.filter((m) => ids.has(m.team) && m.at + LONG > now);
};
/** Starting within `before` minutes, and not told yet. */
export const dueMatches = (list, now, before, told) => list.filter((m) => !m.noTime && !told.has(m.id) && m.at - now <= before * 60000 && m.at - now > -5 * 60000);

// The feeds are in English: the names people here know, in Arabic.
export const AR = {
  "Al Ain": "العين", "Shabab Al-Ahli": "شباب الأهلي", "Shabab Al-Ahli Dubai": "شباب الأهلي", Sharjah: "الشارقة", "Al Wasl": "الوصل", "Al Wahda": "الوحدة", "Al Jazira": "الجزيرة", "Al Nasr": "النصر", Ajman: "عجمان", Baniyas: "بني ياس",
  Khorfakkan: "خورفكان", "Ittihad Kalba": "اتحاد كلباء", "Al Dhafra": "الظفرة", Hatta: "حتا", "United FC Dubai": "يونايتد دبي", "United Arab Emirates": "الإمارات", "Saudi Arabia": "السعودية", Qatar: "قطر", Kuwait: "الكويت", Bahrain: "البحرين", Oman: "عُمان", Iraq: "العراق",
  Jordan: "الأردن", Palestine: "فلسطين", Syria: "سوريا", Lebanon: "لبنان", Yemen: "اليمن", Egypt: "مصر", Morocco: "المغرب", Algeria: "الجزائر", Tunisia: "تونس", Iran: "إيران", Japan: "اليابان", "South Korea": "كوريا الجنوبية", Australia: "أستراليا", Uzbekistan: "أوزبكستان",
  Argentina: "الأرجنتين", Brazil: "البرازيل", France: "فرنسا", Spain: "إسبانيا", England: "إنجلترا", Germany: "ألمانيا", Portugal: "البرتغال", Italy: "إيطاليا", Netherlands: "هولندا",
  "Al Hilal": "الهلال", "Al Nassr": "النصر", "Al Ittihad": "الاتحاد", "Al Ahli": "الأهلي", "Al Shabab": "الشباب", "Al Ettifaq": "الاتفاق", "Al Fateh": "الفتح", "Al Taawoun": "التعاون", "Al Fayha": "الفيحاء", "Al Khaleej": "الخليج", "Al Riyadh": "الرياض", "Al Qadsiah": "القادسية",
  "Al Hazem": "الحزم", "Al Kholood": "الخلود", "Al Faisaly": "الفيصلي", "Al Diriyah": "الدرعية", Abha: "أبها", "Neom SC": "نيوم",
  "Real Madrid": "ريال مدريد", Barcelona: "برشلونة", "Atlético Madrid": "أتلتيكو مدريد", Liverpool: "ليفربول", Arsenal: "أرسنال", Chelsea: "تشيلسي", "Manchester City": "مانشستر سيتي", "Manchester United": "مانشستر يونايتد", "Tottenham Hotspur": "توتنهام", "Newcastle United": "نيوكاسل",
  "Aston Villa": "أستون فيلا", "Bayern Munich": "بايرن ميونخ", "Borussia Dortmund": "بوروسيا دورتموند", "Paris Saint-Germain": "باريس سان جيرمان", Juventus: "يوفنتوس", "AC Milan": "ميلان", Internazionale: "إنتر ميلان", Napoli: "نابولي", "AS Roma": "روما",
};
export const teamName = (name, lang) => (lang === "ar" && AR[name]) || name;
export const matchName = (m, lang) => `${teamName(m.home.name, lang)} – ${teamName(m.away.name, lang)}`;
