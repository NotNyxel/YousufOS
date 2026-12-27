package com.nyxel.yousufos.nest

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The next matches of the teams the family follows: ESPN's public feed, and TheSportsDB for the UAE's own league. */
object Football {
  private const val ESPN = "https://site.api.espn.com/apis/site/v2/sports/soccer"; private const val TSDB = "https://www.thesportsdb.com/api/v1/json/123"
  private val UAE = listOf(Triple("137832", "Al Ain", "0w2bk51747334688"), Triple("137828", "Shabab Al-Ahli", "k21gkm1617893374"), Triple("137829", "Sharjah", "kccfg11753982654"), Triple("137835", "Al Wasl", "s3o3ew1578859398"), Triple("137836", "Al Wahda", "99xc7w1578858847"), Triple("137830", "Al Jazira", "uknsoq1642708421"), Triple("137831", "Al Nasr", "oy1zwv1753982526"),
    Triple("137838", "Ajman", "zohyna1677576452"), Triple("137839", "Baniyas", "ps3a4d1578859691"), Triple("137842", "Khorfakkan", "kah4n11578860369"), Triple("137837", "Ittihad Kalba", "lwjc661718210928"), Triple("137834", "Al Dhafra", "613mvk1753982733"), Triple("137841", "Hatta", "lyeqae1613546070"), Triple("156157", "United FC Dubai", "ko3xtx1783529180")).map { (id, n, b) -> JSONObject().put("id", "t$id").put("name", n).put("logo", "https://r2.thesportsdb.com/images/media/team/badge/$b.png") }
  val LEAGUES = listOf("uae" to "UAE Pro League", "afc.asian.cup" to "National teams", "ksa.1" to "Saudi Pro League", "eng.1" to "Premier League", "esp.1" to "La Liga", "ita.1" to "Serie A", "ger.1" to "Bundesliga", "fra.1" to "Ligue 1", "uefa.champions" to "Champions League", "afc.champions" to "AFC Champions League", "fifa.world" to "World Cup teams")
  /** Where a competition is usually shown in the UAE, as a hint only (checked December 2026). */
  fun usual(l: String) = if (l.contains("UAE", true)) "Abu Dhabi Sports, Dubai Sports, Sharjah Sports" else if (l.contains("English Premier League", true)) "beIN Sports" else ""
  private var names: JSONObject? = null
  fun load(o: Store) { if (names == null) names = try { o.data("teamNames") } catch (_: Exception) { JSONObject() } }
  fun team(n: String, lang: String) = if (lang == "ar") names?.optString(n)?.ifEmpty { null } ?: n else n
  fun name(m: JSONObject, lang: String) = "${team(m.optJSONObject("home")?.optString("name") ?: "", lang)} – ${team(m.optJSONObject("away")?.optString("name") ?: "", lang)}"
  private fun img(u: String?) = if (u != null && Regex("^https://(a\\.espncdn\\.com|r2\\.thesportsdb\\.com)/").containsMatchIn(u)) u else ""
  private fun at(s: String): Long { for (p in listOf("yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm")) try { return java.text.SimpleDateFormat(p, java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC"); isLenient = false }.parse(s.removeSuffix("Z").substringBefore("+"))!!.time } catch (_: Exception) {}; return 0 }
  /** The teams of one league: {id, name, logo}. */
  fun teams(league: String): List<JSONObject> = if (league == "uae") UAE else if (LEAGUES.none { it.first == league }) emptyList() else JSONObject(Net.get("$ESPN/$league/teams")).getJSONArray("sports").getJSONObject(0).getJSONArray("leagues").getJSONObject(0).getJSONArray("teams").objects().map { val x = it.getJSONObject("team"); JSONObject().put("id", "e${x.optString("id")}").put("name", x.optString("displayName")).put("logo", img(x.optJSONArray("logos")?.optJSONObject(0)?.optString("href"))) }
  private fun matches(team: String): List<JSONObject> {
    val id = team.drop(1); if (id.toLongOrNull() == null) return emptyList(); fun side(n: String?, l: String?) = JSONObject().put("name", n ?: "").put("logo", img(l))
    return (if (team[0] == 't') (JSONObject(Net.get("$TSDB/eventsnext.php?id=$id")).optJSONArray("events")?.objects() ?: emptyList()).map { e -> JSONObject().put("id", "t${e.optString("idEvent")}").put("at", at(e.optString("strTimestamp"))).put("home", side(e.optString("strHomeTeam"), e.optString("strHomeTeamBadge"))).put("away", side(e.optString("strAwayTeam"), e.optString("strAwayTeamBadge"))).put("league", e.optString("strLeague")) }
    else (JSONObject(Net.get("$ESPN/all/teams/$id/schedule?fixture=true")).optJSONArray("events")?.objects() ?: emptyList()).take(8).map { e -> val c = e.optJSONArray("competitions")?.optJSONObject(0)?.optJSONArray("competitors")?.objects() ?: emptyList(); fun s(w: String) = c.firstOrNull { it.optString("homeAway") == w }?.optJSONObject("team").let { side(it?.optString("displayName"), it?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")) }
      JSONObject().put("id", "e${e.optString("id")}").put("at", at(e.optString("date"))).put("home", s("home")).put("away", s("away")).put("league", e.optJSONObject("league")?.optString("name") ?: "").put("noTime", e.opt("timeValid") == false) }).filter { it.optLong("at") > 0 && it.getJSONObject("home").optString("name").isNotEmpty() && it.getJSONObject("away").optString("name").isNotEmpty() }
  }
  fun kept(dir: File): List<JSONObject> = try { JSONArray(File(dir, "matches.json").readText()).objects() } catch (_: Exception) { emptyList() }
  /** Soonest first; a team that can't be asked about keeps what it had. */
  fun gather(dir: File, teams: List<String>): List<JSONObject> { val old = kept(dir); val l = teams.flatMap { t -> try { matches(t).map { it.put("team", t) } } catch (_: Exception) { old.filter { it.optString("team") == t } } }.associateBy { it.optString("id") }.values.sortedBy { it.optLong("at") }.take(40); File(dir, "matches.json").writeText(JSONArray(l).toString()); return l }
}
