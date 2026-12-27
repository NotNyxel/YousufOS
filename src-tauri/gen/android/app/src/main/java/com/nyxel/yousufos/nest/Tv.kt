package com.nyxel.yousufos.nest

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract.Channels as C
import android.os.Build
import com.nyxel.yousufos.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** The dish: the channels the TV scanned, put in order, without the test ones and copies; and playing them. */
object Tv {
  class Ch(val id: Long, val input: String, var number: String, val raw: String, val radio: Boolean, val sid: Int, val ts: Int, val on: Int) {
    var name = raw; var alt = ""; var cats = listOf<String>(); var cc = ""; var rank = 0; var copies = listOf<String>()
    val url get() = "tv:$id"
    val key get() = if (sid != 0) "s$sid.$ts.$on" else url
    fun json() = JSONObject().put("id", id).put("input", input).put("number", number).put("name", name).put("radio", radio)
  }
  class Group(val id: String, val label: String, val list: List<Ch>)
  private class Known(val i: Int, val name: String, val cats: List<String>, val cc: String)
  private var known: Pair<HashMap<String, Known>, HashMap<String, Known?>>? = null
  private fun book(ctx: Context) = known ?: run {
    val a = JSONArray(ctx.assets.open("satellite.json").use { it.readBytes().decodeToString() }); val exact = HashMap<String, Known>(); val loose = HashMap<String, Known?>()
    for (i in 0 until a.length()) { val q = a.getJSONArray(i); val e = Known(i, q.getString(3), q.getJSONArray(4).strings(), q.optString(5)); exact["${q.getInt(0)}.${q.getInt(1)}.${q.getInt(2)}"] = e; val k = "${q.getInt(0)}.${q.getInt(1)}"; loose[k] = if (loose.containsKey(k)) null else e }
    (exact to loose).also { known = it }
  }

  const val MAY = "android.permission.READ_TV_LISTINGS"
  fun allowed(c: Context) = Build.VERSION.SDK_INT < 23 || c.checkSelfPermission(MAY) == PackageManager.PERMISSION_GRANTED
  /** As the TV scanned them. */
  fun scanned(ctx: Context): List<Ch> {
    if (!ctx.packageManager.hasSystemFeature("android.software.live_tv") || !allowed(ctx)) return emptyList()
    return try {
      val tuners = (ctx.getSystemService(Context.TV_INPUT_SERVICE) as android.media.tv.TvInputManager).tvInputList.filter { it.type == android.media.tv.TvInputInfo.TYPE_TUNER }.map { it.id }.toSet()
      val out = ArrayList<Ch>()
      ctx.contentResolver.query(C.CONTENT_URI, arrayOf(C._ID, C.COLUMN_INPUT_ID, C.COLUMN_DISPLAY_NUMBER, C.COLUMN_DISPLAY_NAME, C.COLUMN_SERVICE_TYPE, C.COLUMN_SERVICE_ID, C.COLUMN_TRANSPORT_STREAM_ID, C.COLUMN_ORIGINAL_NETWORK_ID), null, null, null)?.use { c ->
        while (c.moveToNext()) {
          val input = c.getString(1) ?: continue; val name = (c.getString(3) ?: "").trim()
          if (tuners.isNotEmpty() && input !in tuners && !input.startsWith("com.mediatek.tvinput/.tuner")) continue
          if (name.isEmpty() || c.getString(4) == C.SERVICE_TYPE_OTHER) continue
          out.add(Ch(c.getLong(0), input, c.getString(2) ?: "", name, c.getString(4) == C.SERVICE_TYPE_AUDIO, c.getInt(5), c.getInt(6), c.getInt(7)))
        }
      }
      fun num(n: String) = n.split('.', '-').let { (it[0].toIntOrNull() ?: 1000000) * 1000L + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
      out.sortedBy { num(it.number) }
    } catch (_: Exception) { emptyList() }
  }

  private val TEST = Regex("(^|[^a-z])t[._]?e[._]?s[._]?t(s|e|es|er|ing|card|channel|ch|tv|hd|sd)?[\\d_]*([^a-z]|$)")
  private val LIKE = Regex("\\b(demo|barker|colou?r ?bars?)\\b")
  private val TESTAR = Regex("(^|[\\s\\d_-])(ال)?(تجريبي|تجريبية|تجربة|تجربه|اختبار|إختبار|تست|تيست)([\\s\\d_-]|$)")
  fun isTest(n0: String): Boolean { val n = Normalizer.normalize(n0, Normalizer.Form.NFKC).lowercase(); return TEST.containsMatchIn(n) || LIKE.containsMatchIn(n) || TESTAR.containsMatchIn(n) }
  private val SAYS_LITTLE = Regex("^(ch|channel|service|program|programme|prog|noname|unknown|tv|radio|test|data|قناة)\\d*$")
  /** Names that mean the same channel: "MBC 1 HD" = "mbc1". Empty when it says too little. */
  fun same(n: String): String {
    val k = Normalizer.normalize(n, Normalizer.Form.NFKC).lowercase().replace("+", " plus ").replace(Regex("[(\\[](hd|fhd|uhd|sd|4k)[)\\]]"), " ").replace(Regex("(^|[^a-z])(hd|fhd|uhd|sd|4k|hevc|h ?265)(?=[^a-z]|$)"), "$1 ").replace(Regex("[^\\p{L}\\p{N}]+"), "")
    return if (k.replace(Regex("\\p{N}"), "").length < 3 || SAYS_LITTLE.matches(k)) "" else k
  }
  private val KINDS = listOf(
    "Religious" to "قرآن|القران|سنة|إسلام|اسلام", "News" to "أخبار|اخبار|نيوز", "Kids" to "أطفال|اطفال|كرتون", "Sports" to "رياض|سبورت", "Movies" to "أفلام|افلام|سينما", "Series" to "دراما|مسلسلات|حكايات",
    "Religious" to "quran|qur'an|sunnah|islam|iqraa|azhari|majd|huda|resalah|noor|karma|aghapy|ctv coptic|miracle", "News" to "news|akhbar|ekhbari|jazeera|arabiya|hadath|asharq|cnbc|bloomberg|france 24|dw|trt|bbc|cnn|sky", "Kids" to "kid|cartoon|spacetoon|baraem|jeem|majid|toyor|cbeebies|nick|disney junior|3 ?s",
    "Sports" to "sport|ksa sports|ad sports|dubai racing|alkass|bein|ssc|yas", "Music" to "music|clip|mazzika|melody|wanasah|mtv|rotana (clip|music|khalijia)|aghani", "Movies" to "movie|cinema|film|aflam|action|max|bollywood|zee aflam|rotana cinema|rotana classic", "Series" to "drama|series|musalsal|hekayat|masrawy", "Documentary" to "docu|wild|nat geo|history|discovery|wanasa", "Cooking" to "cook|food|fatafeat|samira",
  ).map { it.first to Regex(it.second) }
  private val FOREIGN = Regex("mbc ?2\\b|mbc ?(max|action|bollywood|persia|\\+)|bollywood|\\bzee|\\bfox\\b|\\bstar\\b|hollywood|dubai one|one tv|rotana\\+|top movies|netflix|b4u|turk|korea|ifilm", RegexOption.IGNORE_CASE)
  fun kind(n: String): String { val k = KINDS.firstOrNull { it.second.containsMatchIn(n.lowercase()) }?.first ?: "General"; return if (k == "Movies" || k == "Series") "${if (FOREIGN.containsMatchIn(n)) "Foreign" else "Arabic"} $k" else k }

  private fun dead(key: String, d: JSONObject): Boolean { val o = d.optJSONObject(key) ?: return false; return o.optInt("n") >= if (o.optString("why") == "encrypted") 2 else 3 }
  private val HD = Regex("\\b(hd|fhd|uhd|4k)\\b", RegexOption.IGNORE_CASE)
  /** Sorted, numbered, one of each, as Settings → Live TV wants them. */
  fun order(ctx: Context, all: List<Ch>, o: Store): List<Ch> {
    val (exact, loose) = book(ctx); val label = o.list("satCategories").let { a -> (0 until a.length()).associate { a.getJSONArray(it).getString(1) to a.getJSONArray(it).getString(0) } }
    val ar = Regex("[\u0600-\u06ff]"); val sorted = o.str("iptv.satOrder") != "tv"; val gone = o.obj("iptv.dead"); val noTest = o.on("iptv.noTest", true)
    var out = all.filter { !(noTest && isTest(it.raw)) }
    for (c in out) {
      val e = exact["${c.sid}.${c.ts}.${c.on}"] ?: if (c.on > 0) null else loose["${c.sid}.${c.ts}"]
      val arabic = e != null && ar.containsMatchIn(e.name)
      c.name = if (arabic && o.words.lang == "ar") e!!.name else c.raw; c.alt = if (arabic) (if (o.words.lang == "ar") c.raw else e!!.name) else ""
      c.cats = if (c.radio) listOf("radio") else e?.cats ?: listOf(label[kind(c.raw)] ?: "other"); c.cc = e?.cc ?: ""; c.rank = e?.i ?: if (c.raw.lowercase().startsWith("test ") || c.raw.lowercase() == "test") 1000000 else 100000
    }
    if (sorted) out = out.sortedWith(compareBy<Ch>({ it.radio }, { it.rank }))
    if (o.on("iptv.merge", true)) {
      val groups = HashMap<String, ArrayList<ArrayList<Ch>>>(); val lists = ArrayList<ArrayList<Ch>>()
      for (c in out) {
        val k = same(c.raw); val id = "$k|${c.radio}"
        val g = if (k.isEmpty()) null else groups[id]?.firstOrNull { it[0].cc.isEmpty() || c.cc.isEmpty() || it[0].cc == c.cc }
        if (g != null) { g.add(c); continue }
        val l = arrayListOf(c); lists.add(l); if (k.isNotEmpty()) groups.getOrPut(id) { ArrayList() }.add(l)
      }
      out = lists.map { l -> if (l.size == 1) l[0] else l.sortedWith(compareBy<Ch>({ dead(it.key, gone) }, { !HD.containsMatchIn(it.raw) }))[0].also { b -> b.name = l[0].name; b.alt = l[0].alt; b.cats = l[0].cats; b.cc = l[0].cc; b.copies = l.map { it.key } } }
    }
    if (sorted) out.forEachIndexed { i, c -> c.number = "${i + 1}" }
    val hidden = o.arr("iptv.hiddenChannels").objects().map { it.optString("key") }.toSet(); val skip = o.on("iptv.skipDead", true)
    return out.filter { c -> c.key !in hidden && c.copies.none { it in hidden } && !(skip && dead(c.key, gone)) }
  }
  fun groups(l: List<Ch>, o: Store): List<Group> {
    val tv = l.filter { !it.radio }; val out = arrayListOf(Group("sat:all", "Satellite", tv)); val a = o.list("satCategories")
    for (i in 0 until a.length()) { val q = a.getJSONArray(i); val g = tv.filter { q.getString(0) in it.cats }; if (g.isNotEmpty()) out.add(Group("sat:${q.getString(1).lowercase()}", q.getString(1), g)) }
    l.filter { it.radio }.let { if (it.isNotEmpty()) out.add(Group("sat:radio", "Radio", it)) }
    return out
  }

  private fun fit(t: Words, o: JSONObject) = o.put("fit_fill", t("Fills the screen")).put("fit_stretch", t("Wider, nothing cut off")).put("fit_zoom", t("Zoomed in")).put("fit_plain", t("As it's sent")).put("fit_hint", t("Hold OK: picture size"))
  private fun words(t: Words) = fit(t, JSONObject().put("allLabel", t("Satellite")).put("lang", t.lang).put("search", t("Search")).put("none", t("No channels found.")).put("fav", t("Favourite")).put("subs", t("Subtitles")).put("sound", t("Sound")).put("hide", t("Hide")).put("hide_again", t("Press blue again to hide")).put("hidden", t("Hidden:")).put("checking", t("Checking the channels")).put("next", t("Next")).put("tuning", t("Tuning…"))
    .put("no_signal", t("No signal. Check the dish cable, or scan again in the TV's settings.")).put("no_cable", t("The dish cable isn't connected to the TV.")).put("encrypted", t("This channel is encrypted (it needs an active card).")).put("unavailable", t("This channel isn't available right now.")).put("net_unavailable", t("This channel isn't working right now. Try another.")).put("no_number", t("There's no channel {n}")).put("blocked", t("Blocked by the TV's parental controls.")).put("failed", t("Couldn't open the TV's tuner.")))
  private fun menu(g: List<Group>, t: Words) = JSONArray(g.map { JSONObject().put("label", t(it.label)).put("ids", JSONArray(it.list.map { c -> c.id })) })

  /** Plays one of [from] with the TV's tuner; Up and Down go through them. */
  fun play(act: Activity, o: Store, from: List<Ch>, c: Ch, every: List<Ch>, label: String) {
    val t = o.words
    TunerActivity.all = JSONArray(every.map { it.json() }).toString(); TunerActivity.groups = menu(groups(every, o), t).toString()
    val favs = o.arr("iptv.favorites").objects().map { it.optString("url") }.filter { it.startsWith("tv:") }.map { it.substring(3).toLong() }
    act.startActivity(Intent(act, TunerActivity::class.java).putExtra(TunerActivity.EXTRA_LIST, JSONArray(from.map { it.json() }).toString()).putExtra(TunerActivity.EXTRA_INDEX, from.indexOf(c).coerceAtLeast(0))
      .putExtra(TunerActivity.EXTRA_LABELS, words(t).put("big", false).put("full", false).put("skip", o.on("iptv.skipDead", true)).put("check", false).put("list", label).put("favs", JSONArray(favs)).toString()))
  }
  /** An internet channel in the player. */
  fun stream(act: Activity, o: Store, list: List<JSONObject>, at: Int) {
    val t = o.words
    val words = fit(t, JSONObject().put("list", t("My channels")).put("fav", t("Favourite")).put("subs", t("Subtitles")).put("sound", t("Sound")).put("search", t("Search")).put("none", t("No channels found.")).put("lang", t.lang))
    val req = JSONObject().put("kind", "live").put("entries", JSONArray(list)).put("index", at).put("pid", (System.currentTimeMillis() % 1_000_000_000).toInt()).put("favs", JSONArray(o.arr("iptv.favorites").objects().map { it.optString("url") })).put("words", words)
    act.startActivity(Intent(act, PlayerActivity::class.java).putExtra("req", req.toString()))
  }
  /** Live TV, the native list (Browse): the dish, your channels and the broadcasters' own streams. */
  fun browse(act: Activity, o: Store, every: List<Ch>) {
    val t = o.words; val hex = { c: Int -> "#%06x".format(c and 0xffffff) }
    val g = groups(every, o); val favs = o.arr("iptv.favorites").objects(); val recent = o.arr("iptv.recent").objects(); val official = o.list("official").objects()
    fun net(c: JSONObject) = JSONObject().put("number", "").put("name", c.optString("name")).put("radio", false).put("url", c.optString("url")).apply { c.optString("ua").let { if (it.isNotEmpty()) put("ua", it) }; c.optString("logo").let { if (it.startsWith("http")) put("logo", it) } }
    val all = JSONArray(every.map { it.json().put("url", it.url) }); val seen = every.map { it.url }.toHashSet()
    for (c in favs + recent + official) if (seen.add(c.optString("url")) && !c.optString("url").startsWith("tv:")) all.put(net(c))
    val s = JSONArray()
    fun src(id: String, label: String, icon: String, ids: List<Long>?) = s.put(JSONObject().put("id", id).put("label", t(label)).put("icon", icon).apply { if (ids != null) put("ids", JSONArray(ids)) })
    src("fav", "My channels", "fav", null); src("recent", "Watched lately", "recent", null)
    for (x in g) src(x.id, x.label, "", x.list.map { it.id })
    src("official", "Official channels", "official", null)
    val say = JSONObject().put("title", t("Live TV")).put("search", t("Search")).put("loading", t("Loading channels…")).put("radio", t("Radio")).put("internet", t("Internet")).put("onNow", t("On now")).put("next", t("Next")).put("ok", "OK: ${t("Watch")}").put("holdOk", "${t("Hold OK")}: ${t("Favourite")}").put("watch", t("Watch")).put("addfav", t("Add to favourites")).put("unfav", t("Remove from favourites")).put("hide", t("Hide this channel")).put("hideAgain", t("Press again to hide {name}")).put("hidden", t("“{name}” is hidden. Bring it back in Settings → Live TV."))
    TunerActivity.all = all.toString(); TunerActivity.groups = menu(g, t).toString(); TunerActivity.browseAll = all
    TunerActivity.browseWith = JSONObject().put("u", Look.rem).put("dir", if (t.rtl) "rtl" else "ltr").put("lang", t.lang).put("locale", t.locale.toLanguageTag()).put("colors", JSONObject().put("canvas", hex(Look.canvas)).put("ink", hex(Look.ink)).put("accent", hex(Look.accent))).put("ourFont", Look.ui == "ui").put("clock24", o.on("clock24")).put("preview", o.str("iptv.preview").ifEmpty { "picture" }).put("hold", o.str("iptv.holdOk").ifEmpty { "fav" })
      .put("sources", s).put("source", if (favs.isNotEmpty()) "fav" else if (every.isNotEmpty()) "sat:all" else "official").put("favs", JSONArray(favs.map { it.optString("url") })).put("cats", JSONArray()).put("labels", words(t).put("skip", o.on("iptv.skipDead", true))).put("words", say)
    act.startActivity(Intent(act, TunerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
  }
}
