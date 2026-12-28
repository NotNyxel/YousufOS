package com.nyxel.yousufos.nest

import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.nyxel.yousufos.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** A list that's worked out when it's first looked at: most categories never are. */
class Later<T>(f: () -> List<T>) : AbstractList<T>() { private val l by lazy(f); override val size get() = l.size; override fun get(index: Int) = l[index] }

/**
 * Live TV: the categories and their channels (the dish, the broadcasters' own
 * streams, the internet's lists, playlists, one's own categories), what the
 * list (Browse) shows of them, and what's done to a channel there. The menu shows
 * the very same list, standing still; going in opens it with the tuner behind it.
 */
class Live(private val act: MainActivity, private val o: Store) {
  class Src(val id: String, val label: String, val icon: String, val rows: List<JSONObject>?, val n: Int, val note: String = "", val action: String = "")
  private class Hit(val row: JSONObject, val alt: String, val group: String)

  private val ui = Handler(Looper.getMainLooper()); private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "live").apply { priority = Thread.MIN_PRIORITY } }
  /** The dish's channels, in order. */
  private var dish: List<Tv.Ch> = emptyList(); private var scanned: List<Tv.Ch> = emptyList()
  private var every: List<JSONObject> = emptyList()
  var list: List<Src> = emptyList(); private set
  private var groups: List<Tv.Group> = emptyList(); private var mine: List<Pair<JSONObject, List<JSONObject>>> = emptyList()
  /** The internet's lists: how they're grouped, and what came of it (null: nothing could be had). */
  private var net: Triple<String, List<Catalog.Group>?, List<Catalog.Group>?> = Triple("", null, null)
  private val playlists = HashMap<String, List<Stream>?>()
  @Volatile private var logos: Map<String, Stream> = emptyMap()
  private var query = ""; private var found: List<JSONObject> = emptyList()
  /** Something about it changed. */
  var changed: () -> Unit = {}
  /** It closed: to the menu, to typing a search, … */
  var closed: (String) -> Unit = {}
  var say: (String) -> Unit = {}
  /** This has it open. */
  var up = false; private set
  private var proxy = ""

  fun close() { work.shutdown(); quick.shutdown() }
  private val t get() = o.words
  private val show get() = if (state == "none") "net" else o.str("iptv.show").ifEmpty { "both" }
  /** "none": no tuner; "permission": not allowed to read its list; "empty": nothing scanned; "ok". */
  private var state = "none"
  private val by get() = o.str("iptv.groupBy").ifEmpty { "type" }

  /** The dish's channels as rows, with logos from the internet's lists. Takes a moment: not on the drawing thread. */
  fun rows(l: List<Tv.Ch>) = l.map { row(it) }
  private fun row(c: Tv.Ch): JSONObject = c.json().put("url", c.url).apply { logos[plainer(c.name)]?.let { put("logo", it.logo).put("light", it.light) } ?: logos[plainer(c.alt)]?.takeIf { c.alt.isNotEmpty() }?.let { put("logo", it.logo).put("light", it.light) } }
  private val QUALITY = Regex("\\b(hd|fhd|uhd|sd|4k|tv)\\b")
  private fun plainer(n: String) = QUALITY.replace(Catalog.plain(n), "").replace(" ", "")
  private val hidden get() = o.arr("iptv.hiddenChannels").objects().map { it.optString("key") }.toSet()
  private fun tidy(l: List<Stream>): List<JSONObject> { val h = hidden; val tests = o.on("iptv.noTest", true); return l.filter { it.url !in h && !(tests && Tv.isTest(it.name)) }.map { it.row } }
  /** A channel as the settings keep it, as a row. */
  private fun kept(c: JSONObject): JSONObject? { val u = c.optString("url"); if (c.optBoolean("web") || u.isEmpty()) return null; byUrl[u]?.let { return it }; return if (u.startsWith("tv:")) null else official.firstOrNull { it.url == u }?.row ?: Stream.of(c).row }
  private val official by lazy { o.list("official").objects().map { Stream.of(it) } }
  private var byUrl: Map<String, JSONObject> = emptyMap(); private var byRow: Map<String, Tv.Ch> = emptyMap()

  /** The dish was read, or how it's to be ordered changed. */
  fun dish(all: List<Tv.Ch>, sorted: List<Tv.Ch>, rows: List<JSONObject>) {
    scanned = all; dish = sorted; every = rows
    state = if (!act.packageManager.hasSystemFeature("android.software.live_tv")) "none" else if (!Tv.allowed(act)) "permission" else if (all.isEmpty()) "empty" else "ok"
    make()
  }
  /** The internet's lists, unless they're here. The first time that's thousands of lines: in the background. */
  fun fetch() {
    if (work.isShutdown) return
    val want = "$by|${o.arr("iptv.regions")}|${t.lang}"
    val lists = o.arr("iptv.playlists").objects().map { it.optString("url") }.filter { it.isNotEmpty() && playlists[it] == null }
    val types = o.arr("iptv.custom").let { it.length() > 0 || Kids.on(o) } && by != "type"
    if (show == "sat" && state == "ok" || net.first == want && net.second != null && lists.isEmpty()) return
    work.execute {
      val g = if (net.first == want && net.second != null) net.second else try { Catalog.load(act, o, by) } catch (_: Throwable) { null }
      val k = if (types) try { Catalog.load(act, o, "type") } catch (_: Throwable) { null } else g
      val more = lists.map { it to try { Catalog.playlist(act, it) } catch (_: Throwable) { null } }
      val pics = HashMap<String, Stream>(); g?.forEach { x -> x.list.forEach { c -> if (c.logo.isNotEmpty()) pics.getOrPut(plainer(c.name)) { c } } }
      val p = o.obj("iptv.proxy"); val url = p.optString("url").trim().let { if (it.isEmpty() || "://" in it) it else "http://$it${if (Regex(":\\d+$").containsMatchIn(it)) "" else ":8888"}" }
      val through = url.isNotEmpty() && when (p.optString("when", "off")) { "always" -> true; "auto" -> (p.optJSONArray("countries")?.strings()?.ifEmpty { null } ?: listOf("AE")).contains(try { JSONObject(Net.text(act, "https://ipwho.is/?fields=country_code,success", 1) ?: "{}").optString("country_code") } catch (_: Exception) { "" }); else -> false }
      logos = pics; val l = dish; val r = rows(l)
      ui.post { net = Triple(want, g, k); if (l === dish) every = r; for ((u, x) in more) playlists[u] = x; proxy = if (through) url else ""; make() }
    }
  }

  /** Everything the list shows, from what's here. */
  fun make() {
    byUrl = if (show == "net") emptyMap() else every.associateBy { it.optString("url") }; byRow = dish.associateBy { it.url }
    groups = if (show == "net") emptyList() else Tv.groups(dish, o)
    val out0 = ArrayList<Src>()
    fun add(id: String, label: String, icon: String, n: Int, note: String, action: String = "", rows: () -> List<JSONObject>) = out0.add(Src(id, label, icon, Later(rows), n, note, action))
    if (Kids.on(o)) {
      add("kids", t("Kids"), "", 0, t("No channels found.")) { net.third?.firstOrNull { it.label == "Kids" }?.let { tidy(it.list) } ?: emptyList() }
      add("kidsquran", t("Qur'an & Sunnah"), "", 0, t("No channels found.")) { official.filter { it.group == "Islamic" }.map { it.row } }
      byUrl = emptyMap(); mine = emptyList(); list = out0; changed(); tell(); return
    }
    val hold = t("Hold OK"); val ok = "OK"; val none = t("No channels found.")
    if (query.isNotEmpty()) add("query", "“$query”", "", found.size, t("No channels match “{q}”.", "q" to query)) { found }
    val f = o.arr("iptv.favorites").objects(); val r = o.arr("iptv.recent").objects()
    add("fav", t("Favourites"), "fav", f.size, t("No favourites yet. {key} on a channel adds it (or choose “Add to favourites” while watching).", "key" to hold)) { f.mapNotNull { kept(it) } }
    add("recent", t("Recent"), "recent", r.size, t("The channels you watch show up here.")) { r.mapNotNull { kept(it) } }
    val recs = if (recsGo) Recs.list(act) else emptyList()
    if (recs.isNotEmpty()) add("rec", t("Recordings"), "recent", recs.sumOf { it.id.hashCode() + (if (Recs.running(it.id)) 7 else 0) }, none) { recs.map { rec(it) } }
    mine = o.arr("iptv.custom").objects().map { c -> c to Later { own(c) } }
    for ((c, l) in mine) add("my:${c.optString("id")}", c.optString("name"), "mine", c.toString().hashCode() + (net.third?.size ?: 0), none) { l }
    if (show != "sat") add("official", t("Official channels"), "official", 0, none) { tidy(official) }
    if (show != "net") when (state) {
      "permission" -> add("sat:all", t("Satellite"), "", 0, "${t("Allow YousufOS to read the TV's channel list to show the satellite channels here.")}\n$ok: ${t("Allow")}", "allow") { emptyList() }
      "empty" -> add("sat:all", t("Satellite"), "", 0, "${t("No satellite channels yet. Connect the dish cable to the TV's SAT socket, then scan for channels (choose Satellite, then Nilesat or Arabsat).")}\n$ok: ${t("Scan for channels")}", "scan") { emptyList() }
      else -> for (g in groups) add(g.id, t(g.label), "", g.list.size, none) { g.list.mapNotNull { byUrl[it.url] } }
    }
    if (show != "sat") {
      for (g in net.second ?: emptyList()) add(g.id, t(g.label), "", g.list.size, none) { tidy(g.list) }
      for (p in o.arr("iptv.playlists").objects()) {
        val u = p.optString("url"); if (u.isEmpty()) continue
        val l = playlists[u]; val name = p.optString("label").ifEmpty { p.optString("name") }
        if (l == null && u !in playlists) out0.add(Src(u, name, "", null, -1)) else add(u, name, "", l?.size ?: 0, if (l == null) t("Couldn't load channels. Check the internet connection.") else none) { tidy(l ?: emptyList()) }
      }
    }
    val gone = o.arr("iptv.hidden").strings().toSet()
    list = out0.filter { s -> !(s.id != "sat:all" && s.id.substringBefore(':') in KINDS && s.id.substringAfter(':') in gone) }
    changed(); tell()
  }
  /** One of your own categories: channels chosen one by one first, then all of its kinds and countries. */
  private fun own(my: JSONObject): List<JSONObject> {
    fun code(c: String) = c.lowercase().let { if (it == "gb") "uk" else it }
    val kinds = my.optJSONArray("types")?.strings() ?: emptyList(); val lands = my.optJSONArray("countries")?.strings()?.map { code(it) } ?: emptyList()
    val label = o.list("satCategories").let { a -> (0 until a.length()).associate { a.getJSONArray(it).getString(0) to a.getJSONArray(it).getString(1) } }
    val byKey = dish.associateBy { it.key }; val had = HashSet<String>(); val out = ArrayList<JSONObject>()
    fun add(r: JSONObject?) { if (r != null && had.add(r.optString("url"))) out.add(r) }
    for (x in my.optJSONArray("channels")?.objects() ?: emptyList()) { val c = x.optJSONObject("ch"); add(byKey[x.optString("key")]?.let { byUrl[it.url] } ?: if (c != null && !c.has("tuner")) Stream.of(c).row else null) }
    if (kinds.isNotEmpty() || lands.isNotEmpty()) {
      if (show != "net") for (c in dish) if (!c.radio && (lands.isEmpty() || code(c.cc) in lands) && (kinds.isEmpty() || c.cats.any { label[it] in kinds })) add(byUrl[c.url])
      if (show != "sat") for (g in net.third ?: emptyList()) if (kinds.isEmpty() || g.label in kinds) tidy(g.list.filter { lands.isEmpty() || code(it.country) in lands }).forEach { add(it) }
    }
    return out
  }

  // ------------------------------------------------------------- the list
  /** The category it's on. */
  val at: String get() = if (query.isNotEmpty()) "query" else if (Kids.on(o)) kidsAt else (if (o.on("iptv.v13")) o.str("iptv.source") else "").let { s -> if (list.any { it.id == s }) s else list.firstOrNull { it.id == "official" }?.id ?: "recent" }
  private fun json(s: Src) = JSONObject().put("id", s.id).put("label", s.label).put("icon", s.icon).put("note", s.note).put("action", s.action).apply { if (s.rows != null) put("rows", s.rows) }
  private fun sources() = JSONArray(list.map { json(it) })
  private var kidsAt = "kids"
  /** The Kids profile's own channels, for its home screen. */
  fun kids(): List<JSONObject> = if (Kids.on(o)) list.flatMap { it.rows?.take(8) ?: emptyList() } else emptyList()
  /** What Browse opens with. */
  fun with(still: Boolean): JSONObject {
    val hex = { c: Int -> "#%06x".format(c and 0xffffff) }; val menu = o.str("iptv.holdOk") == "menu"; val top = Layouts.bar(o) != "side"; val r = Look.rem; val wide = Look.wide
    val y = r * when (Layouts.bar(o)) { "top" -> 7.6f; "none" -> 3.5f; else -> 3.5f }; val x = r * if (top) 5f else 9f; val info = wide - r * 32f; val lx = x + r * 20.9f
    fun spot(a: Float, b: Float, c: Float) = JSONArray(listOf(a, b, c))
    return JSONObject().put("still", still).put("u", r.toDouble()).put("dir", if (t.rtl) "rtl" else "ltr").put("lang", t.lang).put("locale", t.locale.toLanguageTag())
      .put("at", JSONObject().put("title", spot(x, y, r * 18.5f)).put("cats", spot(x, y + 4 * r, r * 18.5f)).put("list", spot(lx, y + 4 * r, info - r * 4.8f - lx)).put("info", spot(info, y + 0.4f * r, r * 28.6f)))
      .put("colors", JSONObject().put("canvas", hex(Look.canvas)).put("ink", hex(Look.ink)).put("accent", hex(Look.accent))).put("ourFont", Look.ui == "ui").put("clock24", o.on("clock24")).put("preview", o.str("iptv.preview").ifEmpty { "picture" }).put("hold", if (menu) "menu" else "fav").put("proxy", proxy)
      .put("sources", sources()).put("source", at).put("favs", JSONArray(o.arr("iptv.favorites").objects().map { it.optString("url") }))
      .put("cats", JSONArray(mine.map { (c, l) -> JSONObject().put("id", c.optString("id")).put("name", c.optString("name")).put("urls", JSONArray(l.map { it.optString("url") })) }))
      .apply { if (recsGo) put("records", JSONArray(TIMES.map { (m, l) -> JSONArray(listOf(m, t(l))) })) }
      .put("labels", Tv.words(t).put("record", if (recsGo) t("Record") else "").put("skip", o.on("iptv.skipDead", true)))
      .put("words", JSONObject().put("title", t("Live TV")).put("search", t("Search")).put("loading", t("Loading channels…")).put("radio", t("Radio")).put("internet", t("Internet")).put("onNow", t("On now")).put("next", t("Next")).put("ok", "OK: ${t("Watch")}").put("holdOk", "${t("Hold OK")}: ${t(if (menu) "Options" else "Favourite")}${if (menu || !recsGo) "" else " · ${t("Yellow")}: ${t("Options")}"}")
        .put("watch", t("Watch")).put("addfav", t("Add to favourites")).put("unfav", t("Remove from favourites")).put("hide", t("Hide this channel")).put("record", t("Record")).put("recStop", t("Stop recording")).put("delete", t("Delete")).put("cancel", t("Cancel")).put("sure", t("Delete “{name}”?")).put("recRoom", room()).put("hideAgain", t("Press again to hide {name}")).put("hidden", t("“{name}” is hidden. Bring it back in Settings → Live TV.")))
  }
  /** The categories of the menu over a channel. */
  fun groupsJson(): String {
    val favs = o.arr("iptv.favorites").objects().map { it.optString("url") }.toSet()
    return JSONArray((listOf(t("Favourites") to dish.filter { it.url in favs }.map { it.id }) + mine.map { (c, l) -> c.optString("name") to l.filter { it.has("input") }.map { it.optLong("id") } } + groups.map { g -> t(g.label) to g.list.map { it.id } }).filter { it.second.isNotEmpty() }.map { (l, ids) -> JSONObject().put("label", l).put("ids", JSONArray(ids)) }).toString()
  }
  /** The TV's own channels, for typing a number. */
  fun allJson() = if (Kids.on(o)) "[]" else JSONArray(every).toString()

  /** The real thing, over the still one: the same picture, with the tuner behind it. */
  fun open(): Boolean {
    if (!Bridge.mainResumed || Bridge.tuner != null || Bridge.player != null || Bridge.comingBack || up) return false
    up = true; Watch.where = "livetv"
    TunerActivity.all = allJson(); TunerActivity.groups = groupsJson(); TunerActivity.browseAll = JSONArray(every); TunerActivity.browseWith = with(false)
    said = sign()
    Preview.then {
      act.startActivity(Intent(act, TunerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
      @Suppress("DEPRECATION") act.overridePendingTransition(0, 0)
    }
    return true
  }
  /** An internet channel on the whole screen; Up and Down go through the others. */
  fun stream(from: List<JSONObject>, c: JSONObject) { val l = from.mapNotNull { kept(it) }.filter { !it.has("input") }; val u = c.optString("url"); Bridge.player?.finishQuietly(); Tv.stream(act, o, l, l.indexOfFirst { it.optString("url") == u }.coerceAtLeast(0), proxy); watched(of(u) ?: Stream.of(c).row) }
  private var said = ""
  private fun sign() = list.joinToString { "${it.id}${it.n}${it.label}" } + every.count { it.has("logo") }
  /** More came while it's open. */
  private fun tell() {
    val v = Bridge.tuner ?: return
    if (!up) return
    val s = sign(); if (s == said) return
    said = s; TunerActivity.all = allJson()
    v.browseSources(sources(), JSONArray(every))
  }

  /** Looks for [typed] in everything there is, then calls [then]. */
  fun search(typed: String, then: () -> Unit) {
    val here = list.firstOrNull { it.id == at }?.rows ?: emptyList()
    query = typed.trim()
    if (query.isEmpty()) { found = emptyList(); make(); return then() }
    val d = dish.toList(); val rows = byUrl; val nets = streams().toList(); val sat = show == "sat"; val q = query
    work.execute {
      val had = HashSet<String>(); val all = ArrayList<Hit>()
      for (r in here) if (had.add(r.optString("url"))) all.add(Hit(r, byRow[r.optString("url")]?.alt ?: "", r.optString("group")))
      for (c in d) if (had.add(c.url)) rows[c.url]?.let { all.add(Hit(it, c.alt, "")) }
      if (!sat) for (r in tidy(nets.filter { had.add(it.url) })) all.add(Hit(r, "", r.optString("group")))
      val l = Catalog.find(all, q, 120) { Triple(it.row.optString("name"), it.alt, it.group) }.map { it.row }
      ui.post { if (query == q) { found = l; make(); then() } }
    }
  }

  /** Channels for the search page: the dish's and the broadcasters' at once, the internet's lists when they've come. */
  private val quick = Executors.newSingleThreadExecutor()
  fun hits(q: String, most: Int, then: (List<JSONObject>) -> Unit) {
    if (net.second == null) fetch()
    val d = dish.toList(); val rows = byUrl; val nets = streams().toList()
    if (!quick.isShutdown) quick.execute {
      val had = HashSet<String>(); val all = ArrayList<Hit>()
      for (c in d) if (had.add(c.url)) rows[c.url]?.let { all.add(Hit(it, c.alt, "")) }
      for (r in tidy(nets.filter { had.add(it.url) })) all.add(Hit(r, "", r.optString("group")))
      val l = Catalog.find(all, q, most) { Triple(it.row.optString("name"), it.alt, it.group) }.map { it.row }
      ui.post { then(l) }
    }
  }

  /** Simple mode's buttons: its first channel, or the one watched there last; Up and Down stay inside. Told what's wrong ("": nothing). */
  fun category(cat: String, else_: () -> Unit, then: (String) -> Unit) {
    val by = o.list("satCategories").let { a -> (0 until a.length()).associate { a.getJSONArray(it).getString(0) to a.getJSONArray(it).getString(1) } }
    val sat = if (show == "net") emptyList() else dish; val tv = sat.filter { !it.radio }; val my = if (cat.startsWith("my:")) mine.firstOrNull { it.first.optString("id") == cat.substring(3) } else null
    val rows = when { cat == "fav" -> o.arr("iptv.favorites").objects().mapNotNull { kept(it) }; my != null -> my.second; else -> null }
    val here = rows?.map { it.optString("url") }?.toHashSet()?.let { u -> sat.filter { it.url in u } } ?: if (cat == "all") tv else tv.filter { cat in it.cats }
    if (here.isNotEmpty()) {
      val last = if (o.str("simple.start") == "last") (o.obj("simple.last")).optString(cat) else ""
      Preview.then { Tv.play(act, o, here, here.firstOrNull { it.url == last } ?: here[0], allJson(), if (cat == "all") groupsJson() else "[]", if (cat == "all") t("Satellite") else my?.first?.optString("name") ?: t(by[cat] ?: SimpleHome.label0(cat)), true, cat == "all") }
      return then("")
    }
    if (rows != null) { if (rows.isEmpty()) return then(t(if (cat == "fav") "No favourite channels yet." else "No channels here. Check the dish cable, or ask someone to scan for channels.")); Preview.then { stream(rows, rows[0]) }; return then("") }
    else_()
  }
  /** A number typed on the remote, like on a receiver. */
  fun number(n: String): Boolean { val c = dish.firstOrNull { it.number == n } ?: return false; Preview.then { Tv.play(act, o, dish, c, allJson(), groupsJson(), t("Satellite"), true, true) }; return true }

  // ------------------------------------------------------------- for the phones and for asking (from other threads)
  fun every(): List<JSONObject> { val by = byRow; return if (show == "net") emptyList() else every.map { r -> val c = by[r.optString("url")]; if (c == null || c.alt.isEmpty()) r else JSONObject(r.toString()).put("alt", c.alt) } }
  fun first(): List<JSONObject> = ((o.arr("iptv.favorites").objects() + o.arr("iptv.recent").objects()).filter { !it.optString("url").startsWith("tv:") && !it.optBoolean("web") } + tidy(official)).distinctBy { it.optString("url") }
  fun findUrl(u: String): JSONObject? = of(u)?.let { keep(it) }
  fun byNumber(n: String): JSONObject? = if (show == "net") null else dish.firstOrNull { it.number == n }?.let { row(it) }
  /** Channels by name, and how well they fit: the dish and favourites at once, the big lists only when those have nothing. */
  fun named(q: String, wide: Boolean): List<Pair<JSONObject, Int>> {
    val least = maxOf(10, 9 * Catalog.plain(q).split(" ").size); fun good(l: List<JSONObject>) = l.map { it to maxOf(Catalog.score(it.optString("name"), it.optString("group"), q), it.optString("alt").let { x -> if (x.isEmpty()) 0 else Catalog.score(x, "", q) }) }.filter { it.second >= least }.sortedByDescending { it.second }
    var l = good(every() + first()); if (l.isEmpty() && wide) { if (net.second == null) { ui.post { fetch() }; var n = 0; while (net.second == null && n++ < 70) Thread.sleep(100) }; l = good(tidy(streams().toList())) }
    val seen = HashSet<String>(); return l.filter { (c, _) -> seen.add(loose(c.optString("name"))) }
  }
  /** All channels of the internet with these words in their names, typos and all. */
  fun look(q: String, most: Int): List<JSONObject> { if (net.second == null) ui.post { fetch() }; return Catalog.find((first() + tidy(streams().toList())).distinctBy { it.optString("url") }, q, most) { Triple(it.optString("name"), "", it.optString("group")) } }
  /** Spelling that differs between lists: "Al Jazeera Channel", "aljazeera", "AlJazeera TV". */
  private fun loose(n: String): String { val k = Tv.same(n); if (k.isEmpty()) return n; if (k.any { it in '\u0600'..'\u06ff' }) return k; val s = k.replace(Regex("(tv|channel|sat|satellite)+$"), "").replace(Regex("^al(?=.{4})"), "").replace("ee", "i").replace(Regex("(.)\\1+"), "$1"); return if (s.count { !it.isDigit() } >= 3) s else k }
  /** The internet channel that's the same as this one from the dish. */
  fun twin(c: JSONObject): JSONObject? { val d = byRow[c.optString("url")] ?: scanned.firstOrNull { it.url == c.optString("url") } ?: return null; if (net.second == null) { ui.post { fetch() }; var n = 0; while (net.second == null && n++ < 100) Thread.sleep(100) }; val all = tidy(streams().toList()); val names = listOf(d.raw, d.alt, d.name).filter { it.isNotEmpty() }
    for (f in listOf<(String) -> String>(Tv::same, ::loose)) { val k = names.map(f).filter { it.isNotEmpty() }.toSet(); all.firstOrNull { f(it.optString("name")) in k }?.let { return it } }; return null }
  /** Simple mode's buttons without a dish: the internet's channels of that kind. Told what's wrong ("": nothing). */
  fun net(cat: String, then: (String) -> Unit) {
    val by = o.list("satCategories").let { a -> (0 until a.length()).associate { a.getJSONArray(it).getString(0) to a.getJSONArray(it).getString(1) } }; val t0 = t
    work.execute { val g = try { Catalog.load(act, o, "type") } catch (_: Throwable) { null }; val l = if (g == null) null else tidy(if (cat == "all") g.flatMap { it.list } else g.firstOrNull { it.label == by[cat] }?.list ?: emptyList())
      ui.post { if (l == null) then(t0("Couldn't load the channels. Check the internet connection.")) else if (l.isEmpty()) then(t0("No channels here. Check the dish cable, or ask someone to scan for channels.")) else { val last = if (o.str("simple.start") == "last") o.obj("simple.last").optString(cat) else ""; val c = l.firstOrNull { it.optString("url") == last } ?: l[0]; Preview.then { Bridge.player?.finishQuietly(); Tv.stream(act, o, l, l.indexOf(c), proxy); watched(c) }; then("") } } }
  }

  // ------------------------------------------------------------- what's done to a channel
  /** Recording needs somewhere to keep it; children don't fill the TV. */
  private val recsGo get() = !Kids.on(o)
  private val high get() = o.str("iptv.recordQuality").toIntOrNull() ?: 720
  fun room(): String { val h = Recs.hours(act, high); return if (h < 1) t("There's only room for about {n} minutes.", "n" to (h * 60).toInt()) else t("There's room for about {n} hours.", "n" to h.toInt()) }
  fun size(b: Long) = if (b >= 1e9) "%.1f GB".format(java.util.Locale.US, b / 1e9) else "${b / 1000000} MB"
  /** "Sun 14:30 · 62 min · 1.4 GB" */
  fun about(r: Recs.Rec): String { val d = java.util.Date(r.started); val day = java.text.SimpleDateFormat("EEE d MMM", t.locale).format(d); return "${if (Recs.running(r.id)) t("Recording now") else "$day ${t.time(d, o.on("clock24"))}"} · ${t("{n} min", "n" to maxOf(1, r.seconds / 60))} · ${size(r.bytes)}" + if (r.problem.isEmpty()) "" else "\n${t(r.problem)}" }
  private fun rec(r: Recs.Rec) = JSONObject().put("name", (if (Recs.running(r.id)) "● " else "") + r.name).put("url", "rec:${r.id}").put("logo", r.logo).put("light", r.light).put("group", about(r)).put("rec", r.id).put("on", Recs.running(r.id))
  /** Records an internet channel, now or at a time. What's in the way, or "". */
  fun record(u: String, minutes: Int, at: Long = 0): String { val c = of(u) ?: return "Channel not found"; if (c.has("input") || u.startsWith("tv:")) return "Only internet channels can be recorded."
    if (at > 0) { Recs.later(act.applicationContext, keep(c), at, minutes, high, proxy); return "" }; return Recs.start(act.applicationContext, c, minutes, high, proxy) }
  private fun begun(u: String, minutes: Int) { val n = of(u)?.optString("name") ?: ""; val bad = record(u, minutes); tellAll(if (bad.isEmpty()) t("Recording {name}. You'll find it in Live TV, under Recordings.", "name" to n) else t(bad)) }
  private fun tellAll(m: String) { Bridge.tuner?.message(m) ?: Bridge.player?.say(m) ?: say(m) }
  fun play(id: String): Boolean { val r = Recs.list(act).firstOrNull { it.id == id } ?: return false; JsPlay(r); return true }
  /** Shows a recording on the whole screen. */
  var JsPlay: (Recs.Rec) -> Unit = {}
  private var works = 0L // when a channel last played
  private fun keep(r: JSONObject): JSONObject {
    val c = byRow[r.optString("url")] ?: scanned.firstOrNull { it.url == r.optString("url") }
    return JSONObject().put("name", r.optString("name")).put("url", r.optString("url")).put("logo", r.optString("logo")).apply {
      for (k in listOf("ua", "ref", "group")) if (r.optString(k).isNotEmpty()) put(k, r.optString(k)); if (r.optBoolean("light")) put("light", true)
      if (c != null) put("number", c.number).put("tuner", JSONObject().put("id", c.id).put("input", c.input)).put("radio", c.radio).put("sid", c.sid).put("ts", c.ts).put("on", c.on)
    }
  }
  /** All that's known on the internet. */
  private fun streams(): Sequence<Stream> = official.asSequence() + (net.second ?: emptyList()).asSequence().flatMap { it.list.asSequence() } + playlists.values.asSequence().filterNotNull().flatMap { it.asSequence() } + (o.arr("iptv.favorites").objects() + o.arr("iptv.recent").objects()).asSequence().filter { !it.optString("url").startsWith("tv:") }.map { Stream.of(it) }
  private fun of(url: String): JSONObject? = byUrl[url] ?: found.firstOrNull { it.optString("url") == url } ?: streams().firstOrNull { it.url == url }?.row ?: scanned.firstOrNull { it.url == url }?.let { row(it) }
  private fun key(r: JSONObject) = byRow[r.optString("url")]?.key ?: scanned.firstOrNull { it.url == r.optString("url") }?.key ?: r.optString("url")
  private fun fav(r: JSONObject) {
    val u = r.optString("url"); val l = o.arr("iptv.favorites").objects(); val had = l.any { it.optString("url") == u }
    o.set("iptv.favorites", JSONArray(l.filter { it.optString("url") != u } + if (had) emptyList() else listOf(keep(r))))
    Bridge.tuner?.message(t(if (had) "{name} removed from favourites" else "{name} added to favourites", "name" to r.optString("name")))
  }
  fun hide(r: JSONObject) { val k = key(r); o.set("iptv.hiddenChannels", JSONArray(o.arr("iptv.hiddenChannels").objects().filter { it.optString("key") != k } + JSONObject().put("key", k).put("name", r.optString("name")))) }
  /** Watched: first in "Recent". */
  fun watched(r: JSONObject) {
    if (Kids.on(o)) return
    val u = r.optString("url"); if (o.str("iptv.lastWatched.url") == u && o.arr("iptv.recent").optJSONObject(0)?.optString("url") == u) return
    val k = keep(r); o.set("iptv.lastWatched", JSONObject().put("url", u).put("name", r.optString("name")).apply { r.optString("ua").let { if (it.isNotEmpty()) put("ua", it) } })
    o.set("iptv.recent", JSONArray((listOf(k) + o.arr("iptv.recent").objects().filter { it.optString("url") != u }).take(8)))
  }
  /** What the tuner and the player tell. False: nothing for this. */
  fun heard(name: String, json: String): Boolean {
    when (name) {
      "browse-source" -> { if (!up) return false; val id = JSONObject(json).optString("id"); if (id != "query") { query = ""; found = emptyList(); if (Kids.on(o)) { kidsAt = id; return true }; o.set("iptv.source", id); o.set("iptv.v13", true) } }
      "browse-hide" -> { if (!up) return false; of(JSONObject(json).optString("url"))?.let { hide(it) } }
      "browse-category" -> {
        if (!up) return false
        val q = JSONObject(json); val r = of(q.optString("url")) ?: return true; val k = key(r); val on = q.optBoolean("on"); var cat = ""
        o.set("iptv.custom", JSONArray(o.arr("iptv.custom").objects().map { c -> if (c.optString("id") != q.optString("cat")) c else { cat = c.optString("name"); JSONObject(c.toString()).put("channels", JSONArray((c.optJSONArray("channels")?.objects() ?: emptyList()).filter { it.optString("key") != k } + if (on) listOf(JSONObject().put("key", k).put("ch", keep(r))) else emptyList())) } }))
        Bridge.tuner?.message(t(if (on) "{name} is in “{cat}” now" else "{name} was taken out of “{cat}”", "name" to r.optString("name"), "cat" to cat))
      }
      "browse-record" -> { val q = JSONObject(json); begun(q.optString("url"), q.optInt("minutes", 120)) }
      // The record button: two hours, or an end to it.
      "record-key" -> { val u = JSONObject(json).optString("url"); val r = Recs.now().firstOrNull { it.info.optString("url") == u }; if (!recsGo) return true; if (r != null) { Recs.stop(r.id); tellAll(t("Stopped recording {name}", "name" to r.name)) } else begun(u, 120) }
      "browse-rec" -> play(JSONObject(json).optString("id"))
      "browse-rec-stop" -> Recs.stop(JSONObject(json).optString("id"))
      "browse-rec-delete" -> Recs.delete(act, JSONObject(json).optString("id"))
      "browse-closed" -> { if (!up) return false; up = false; closed(JSONObject(json).optString("to")) }
      "tuner-fav" -> of("tv:${JSONObject(json).optLong("id")}")?.let { fav(it) }
      "player-fav" -> (of(JSONObject(json).optString("url")) ?: return false).let { fav(it) }
      "tuner-hide" -> of("tv:${JSONObject(json).optLong("id")}")?.let { hide(it) }
      "player-channel" -> watched(of(JSONObject(json).optString("url").ifEmpty { return false }) ?: return false)
      "tuner-status" -> {
        val q = JSONObject(json); val ok = q.optBoolean("ok"); if (ok) works = System.currentTimeMillis() else if (!o.on("iptv.skipDead", true)) return true
        val r = of("tv:${q.optLong("id")}") ?: return true; val k = key(r); val dead = o.obj("iptv.dead"); val old = dead.optJSONObject(k)
        if (ok) { if (old != null) o.set("iptv.dead", JSONObject(dead.toString()).apply { remove(k) }); if (!q.optBoolean("preview")) watched(r) }
        // (Rain or a loose cable takes every channel out: only counted while others work.)
        else if (q.optString("why") == "encrypted" || System.currentTimeMillis() - works < 600000) o.set("iptv.dead", JSONObject(dead.toString()).put(k, JSONObject().put("n", minOf(9, (old?.optInt("n") ?: 0) + 1)).put("why", q.optString("why")).put("name", r.optString("name"))))
      }
      else -> return false
    }
    return true
  }
  companion object { private val TIMES = listOf(30 to "30 minutes", 60 to "1 hour", 120 to "2 hours", 180 to "3 hours", 360 to "Until I stop it (6 hours at most)"); private val KINDS = setOf("sat", "type", "country", "language") }
}
