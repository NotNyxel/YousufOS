package com.nyxel.yousufos.nest

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.nyxel.yousufos.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * YousufOS without a web engine (Falcon Mode, Settings -> Experimental): [Nest]
 * draws, [Shell] says what's on it, and this brings the channels, apps, weather
 * and news. It lies over the web version, which still has the pages that aren't
 * here yet; each one tells the other where to go on (lib/nest.js).
 */
class Host(private val act: MainActivity) : FrameLayout(act) {
  private val o = Store(act); private val app: App; private val nest = Nest(act); private val wall = Wall(act); private val wait = Wait(act)
  private val ui = Handler(Looper.getMainLooper()); private val work = Executors.newSingleThreadExecutor()
  private var dish: List<Tv.Ch> = emptyList()
  private val live = Live(act, o)
  /** Live TV, standing still under the menu. */
  private var still: Browse? = null
  /** It's in front, and has the remote. */
  var shown = false; private set
  /** The web version can be asked for things. */
  private var web = false
  /** What it's asked for once it can. */
  private var later: JSONObject? = null

  init {
    Hijri.load(o.data("hijri"))
    app = App(o)
    nest.page = { Look.set(o, nest.width.toFloat(), nest.height.toFloat(), nest.width / 960f); Shell.build(app) }
    setBackgroundColor(Color.BLACK); addView(wall, -1, -1); addView(nest, -1, -1); addView(wait, LayoutParams(-1, -1))
    visibility = GONE
    app.again = { nest.again() }
    app.later = { k, ms, f -> soon.remove(k)?.let { ui.removeCallbacks(it) }; val r = Runnable { soon.remove(k); f() }; soon[k] = r; ui.postDelayed(r, ms) }
    app.focus = { k -> nest.focus(k) }; app.focusIn = { nest.into(it) }; app.tv = JsApi(act); app.tuner = act.packageManager.hasSystemFeature("android.software.live_tv"); app.version = try { act.packageManager.getPackageInfo(act.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    app.web = { what, args, then -> val id = asked++; if (web) { answers[id] = then; Bridge.emit("nest-do", JSONObject().put("id", id).put("what", what).put("args", args ?: JSONObject.NULL).toString()) } }
    Reciter.load(o); app.recite = Recite(act); app.kept = Kept(act); app.work = { f -> if (!slow.isShutdown) slow.execute { val then = try { f() } catch (_: Exception) { null }; if (then != null) ui.post { then() } } }
    app.read = ::read; app.kept.changed = { if (app.page == "quran" || app.sheets.isNotEmpty()) nest.again() }
    app.recite.changed = { val r = app.sheets.firstNotNullOfOrNull { it as? Reader }; if (r != null) r.follow() else nest.again(); val on = app.recite.active; if (on != reciting) { reciting = on; if (web) Bridge.emit("nest-recite", "$on") } }
    app.hits = live::hits; app.watch = { l, c -> hush(); val d = dish.firstOrNull { it.url == c.optString("url") }; Preview.then { if (d != null) Tv.play(act, o, l.mapNotNull { x -> dish.firstOrNull { it.url == x.optString("url") } }, d, live.allJson(), live.groupsJson(), o.words("Search")) else live.stream(l, c) } }
    app.category = { cat, then -> hush(); playing = cat; live.category(cat, { app.web("simple:$cat", null) { then(if (it is String) it else "") } }, then) }; app.number = { n -> hush(); playing = ""; live.number(n) }
    app.channel = { c -> app.watch(listOf(c), c) }
    app.film = { x -> ask(JSONObject().put("film", x)) }; app.canSpeak = try { app.tv.canSpeak() } catch (_: Exception) { false }
    app.ask = ::sheet; app.close = ::shut; app.say = ::say
    live.changed = { if (Kids.on(o)) { mine(); nest.again() }; if (app.page == "search") app.seek.more(); if (app.page == "livetv" && !live.up) stand() }
    live.closed = ::back
    live.say = ::say
    o.changed = ::changed
    wall.now = { app.photo = it; nest.again() }
    app.go = ::go; app.launch = ::launch; app.play = ::play
    app.open = { url -> if (url.isNotEmpty()) ask(JSONObject().put("read", url)) }
    nest.leaving = ::leaving
    nest.moved = { e -> app.menuAt = if (e.bar) e.key.removePrefix("menu:") else ""; if (e.bar) preview(app.menuAt) else if (o.str("layout") == "discover") look(e.key) }
    nest.scrolled = { if (it == "cinema") { val far = nest.slid(it) > 60 * Look.px; if (far != deep) { deep = far; nest.again() } } }
    app.slid = { nest.slid(it) }
  }

  /** Which menu this layout has: "side", "top" or "none". */
  private val bar get() = Layouts.bar(o)
  private var deep = false
  /** Discover: the top tells about what the highlight rests on, a moment after it stops there. */
  private var lookAt = ""
  private val about = Runnable { if (app.about != lookAt) { app.about = lookAt; nest.again() } }
  private fun look(key: String) { lookAt = key; ui.removeCallbacks(about); ui.postDelayed(about, 110) }
  /** Cinema: the next slide. */
  private val slide = object : Runnable { override fun run() {
    val left = app.slideAt + 14000 - System.currentTimeMillis()
    if (left <= 0) { app.slideAt = System.currentTimeMillis(); if (app.page == "home" && o.str("layout") == "cinema") { app.slide++; nest.again() } }
    ui.postDelayed(this, if (left <= 0) 14000L else left)
  } }

  fun show(page: String, menu: Boolean) {
    // (Another page was asked for: what lay over this one goes; the reader stays with its own.)
    if (app.page != page) app.sheets.retainAll { it is Reader && page == "quran" }
    val same = shown && app.page == page && app.menu == menu
    if (!shown) {
      shown = true; visibility = VISIBLE
      ui.removeCallbacks(away)
      load(); ui.removeCallbacks(minute); minute.run(); ui.removeCallbacks(headline); ui.postDelayed(headline, 5000); app.slideAt = System.currentTimeMillis(); ui.removeCallbacks(slide); ui.postDelayed(slide, 14000)
    }
    wait.hide(); if (page == "cameras") app.cams.start()
    if (same) return
    app.menu = menu && bar != "none"; app.menuAt = if (app.menu) page else ""; page(page); wall.show(o, app.times.night, page); nest.ready()
    if (app.menu) nest.focus("menu:$page", tell = false, glide = false) else inside()
  }
  /** The web version goes on. It stays in sight until that has drawn its page. */
  fun hide(at: Long) {
    if (!shown) return
    shown = false; app.cams.stop()
    ui.removeCallbacks(minute); ui.removeCallbacks(headline); ui.removeCallbacks(slide); ui.removeCallbacks(peek); ui.removeCallbacks(report)
    ui.removeCallbacks(away); ui.postDelayed(away, at)
  }
  /** The web version's page is drawn now. */
  fun uncover() { if (!shown && visibility == VISIBLE) { ui.removeCallbacks(away); ui.postDelayed(away, 40) } }
  private val away = Runnable { visibility = GONE; wait.hide(); wall.stop() }
  fun settings(json: String) {
    val before = o.get("iptv").toString(); val who = o.on("kids.active") to o.arr("kids.apps").toString(); o.put(JSONObject(json))
    // (What was changed here a moment ago may not have got there yet.)
    val now = SystemClock.uptimeMillis(); mineAt.entries.removeAll { now - it.value.second > 1500 }; quiet = true; for ((k, v) in mineAt) o.set(k, v.first); quiet = false
    if (who != o.on("kids.active") to o.arr("kids.apps").toString()) { live.make(); load() }
    if (o.get("iptv").toString() != before) tv()
    if (shown) { wall.show(o, app.times.night, app.page); mine(); nest.again() }
  }
  fun photo(json: String) = wall.photo(json)
  /** What the family board says now. */
  fun family(json: String) { app.family = if (Kids.on(o)) emptyList() else JSONArray(json).objects().map { Family(it.optString("id"), it.optString("kind"), it.optString("title"), it.optString("sub")) }; nest.again() }
  fun ready() { web = true; unsent.forEach { Bridge.emit("nest-set", it) }; unsent.clear(); later?.let { later = null; ask(it) } }
  fun close() { ui.removeCallbacksAndMessages(null); wall.stop(); work.shutdown(); live.close(); slow.shutdown(); app.recite.close(); app.kept.close() }

  // ------------------------------------------------------- settings changed here
  private val slow = Executors.newSingleThreadExecutor(); private var reciting = false
  /** The reader over everything, once the text is there. */
  fun read(i: Int, listen: Boolean) {
    if (Book.now == null) return app.work { Book.load(act); { read(i, listen) } }
    app.menu = false; app.sheets.removeAll { it is Reader }; val r = Reader(app, i.coerceIn(0, Book.TOTAL - 1), listen); sheet(r); r.begin()
  }
  /** Something else makes a sound now. */
  fun hush() = app.recite.pause()
  private val soon = HashMap<String, Runnable>(); private var asked = 0; private val answers = HashMap<Int, (Any?) -> Unit>()
  /** The other version did what it was asked. */
  fun answer(id: Int, json: String) { answers.remove(id)?.invoke(JSONArray("[$json]").opt(0).let { if (it == JSONObject.NULL) null else it }) }
  private val mineAt = HashMap<String, Pair<Any?, Long>>(); private var quiet = false
  private fun changed(path: String, v: Any?) {
    if (quiet) return
    mineAt[path] = v to SystemClock.uptimeMillis()
    val q = JSONObject().put("path", path).put("value", v ?: JSONObject.NULL).toString()
    if (web) Bridge.emit("nest-set", q) else unsent.add(q)
    if (path.startsWith("iptv") || path == "language" || path == "kids.active") { ui.removeCallbacks(again); ui.post(again) } else if (shown) { if (path.startsWith("backgrounds")) wall.show(o, app.times.night, app.page); if (path.startsWith("prayer") || path.startsWith("location")) app.tick(); nest.again() }
  }
  private var kids = o.on("kids.active"); private val unsent = ArrayList<String>()
  private val again = Runnable { mine(); tv(); if (o.on("kids.active") != kids) { kids = !kids; live.make(); load() }; if (shown) nest.again() }

  // -------------------------------------------------------------------- Live TV
  private var order = ""
  /** The dish in order, and the lists; again when a setting about them changed. */
  private fun tv() {
    val now = listOf("satOrder", "noTest", "merge", "skipDead", "dead", "hiddenChannels").joinToString { o.get("iptv.$it").toString() } + o.words.lang
    if (now != order && !work.isShutdown) { order = now; val l = scanned; work.execute { val s = Tv.order(act, l, o); val r = live.rows(s); ui.post { dish = s; app.dish = s.count { !it.radio }; live.dish(l, s, r); mine(); nest.again() } } } else live.make()
    if (app.page == "livetv") live.fetch()
  }
  private var scanned: List<Tv.Ch> = emptyList()
  /** The list under the menu, as it is now. */
  private fun stand() {
    still?.let { removeView(it) }; still = null
    if (app.page != "livetv" || nest.width == 0) return
    nest.ready()
    still = Browse(act, object : Browse.Host {
      override fun preview(list: List<JSONObject>, label: String, index: Int) {}
      override fun cover(key: String) {}
      override fun watch(list: List<JSONObject>, label: String, index: Int) {}
      override fun number(n: String) {}
      override fun close(to: String) {}
    }, live.with(true), JSONArray()).also { it.favs = o.arr("iptv.favorites").objects().map { x -> x.optString("url") }.toHashSet(); it.setBackgroundColor(Look.fade(Look.canvas, if (Look.light) 0.72f else 0.62f)); addView(it, 1, LayoutParams(-1, -1)) }
  }
  /** Into it: the tuner comes, with the same list over it. */
  private fun enter() {
    app.menu = false; app.menuAt = ""; nest.again(); nest.ready()
    // What it stands on: this very page, without the list.
    val p = Picture(); val c = p.beginRecording(width, height); wall.picture(c); c.drawColor(Look.fade(Look.canvas, if (Look.light) 0.72f else 0.62f)); nest.picture(c); p.endRecording()
    Backdrop.set(p)
    hush()
    if (!live.open()) menu()
  }
  private fun back(to: String) {
    if (app.page != "livetv") return
    when (to) {
      "search" -> { stand(); sheet(Typing(o.words("Search channels"), o.words("Any part of the name works, even with a typo"), saveLabel = "Search", arabic = o.words.lang == "ar") { q -> live.search(q) { stand(); enter() } }) }
      "allow" -> { menu(); if (android.os.Build.VERSION.SDK_INT >= 23) act.requestPermissions(arrayOf(Tv.MAY), 7301) }
      "scan" -> { menu(); Bridge.scan(act) }
      "page" -> {}
      else -> { stand(); menu() }
    }
  }
  /** Something the players, the tuner or the TV told. True: dealt with here. */
  fun heard(name: String, json: String): Boolean {
    if ((name == "go-home" || name == "remote-action" && json.trim('"') == "home") && shown && app.sheets.isNotEmpty()) { app.sheets.clear(); nest.again(); nest.ready(); if (app.page == "home") inside() }
    if (name == "tv-permission") { load(); return false }
    if (name == "remote-text" && app.sheets.isNotEmpty()) { app.sheets.last().typed(app, JSONArray("[$json]").optString(0)); return true }
    if (name == "remote-text" && shown && app.page == "search") { app.seek.type(JSONArray("[$json]").optString(0)); return true }
    if (name == "spoken" && shown && app.page == "search") { JSONObject(json).optString("text").let { if (it.isNotEmpty()) app.seek.set(it) }; return true }
    app.hears[name]?.let { it(JSONObject(json)); return true }
    if (name == "tuner-channel" && SimpleHome.on(o)) { val id = JSONObject(json).opt("id"); if (playing.isNotEmpty() && id != null) o.set("simple.last", JSONObject(o.obj("simple.last").toString()).put(playing, "tv:$id")); return true }
    if (name == "app-shown" || name == "app-closed") { if (app.splash != null) unsplash.run(); return false }
    return live.heard(name, json)
  }

  // ------------------------------------------------------------ over the page
  private fun sheet(s: Sheet) { s.from = nest.at; app.sheets.add(s); nest.again(); nest.ready(); nest.start0() }
  private fun shut() { val s = app.sheets.removeLastOrNull() ?: return; nest.again(); nest.ready(); if (nest.get(s.from) != null) nest.focus(s.from, tell = false, glide = false) else if (app.sheets.isEmpty()) { if (app.page == "livetv") menu() else inside() } }
  private val hush = Runnable { app.toast = ""; nest.again() }
  fun say(words: String) { app.toast = words; nest.again(); ui.removeCallbacks(hush); ui.postDelayed(hush, maxOf(6000L, words.length * 90L)) }

  /** The clock, and what comes with it, on the minute. */
  private val minute = object : Runnable { var n = 0; override fun run() {
    val night = app.times.night
    app.tick(); if (app.times.night != night) wall.show(o, app.times.night, app.page)
    if (n++ % 5 == 0) programs()
    if (n % 10 == 0) load()
    nest.again()
    ui.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 20)
  } }

  /** The next one along the bottom of the home screen. */
  private val headline = object : Runnable { override fun run() {
    val all = app.headlines(); app.line++
    if (all.isNotEmpty() && app.page == "home" && o.str("layout").let { it.isEmpty() || it == "classic" }) nest.again()
    ui.postDelayed(this, if (all.isEmpty()) 5000L else minOf(14000L, 5000L + all[app.line % all.size].second.length * 70))
  } }

  // -------------------------------------------------------------- what's on it
  private fun load() { if (!work.isShutdown) work.execute {
    val found = Tv.scanned(act); val scan = Tv.order(act, found, o); val rows = live.rows(scan)
    val apps = Installed.list(act, o)
    val lat = o.num("location.lat"); val lng = o.num("location.lng"); val d = act.filesDir
    val w = Weather.kept(d, lat, lng); val n = News.kept(d); val want = o.on("news.enabled", true)
    ui.post { scanned = found; dish = scan; live.dish(found, scan, rows); if (app.page == "livetv") live.fetch(); app.dish = scan.count { !it.radio }; app.apps = Kids.apps(o, apps.first); app.more = if (Kids.on(o)) emptyList() else apps.second; app.weather = w; app.news = n; app.newsLoading = want && n.isEmpty(); mine(); nest.again(); programs() }
    if (File(d, "weather.json").let { System.currentTimeMillis() - it.lastModified() > 30 * 60000 } && Weather.fetch(d, lat, lng)) Weather.kept(d, lat, lng).let { q -> ui.post { app.weather = q; nest.again() } }
    if (want && News.stale(d)) { val q = News.fetch(d, o.arr("news.feeds").objects()); ui.post { app.news = q; app.newsLoading = false; nest.again() } }
  } }
  /** The channels for the home screen: watched last, then favourites, then a few to start with. */
  private fun mine() {
    val by = dish.associateBy { it.url }; val seen = HashSet<String>(); val out = ArrayList<Channel>()
    fun add(c: JSONObject) { val u = c.optString("url"); if (c.optBoolean("web") || !seen.add(u)) return; val d = by[u]; if (d == null && u.startsWith("tv:")) return; out.add(if (d != null) of(d) else Channel(u, c.optString("name"), "", c.optString("logo").let { if (it.startsWith("http") || it.startsWith("pics/")) it else "" }, 0, raw = c, light = c.optBoolean("light"))) }
    if (Kids.on(o)) { live.kids().forEach { add(it) }; app.channels = out.take(14); return }
    (o.arr("iptv.recent").objects().take(5) + o.arr("iptv.favorites").objects()).forEach { add(it) }
    if (out.size < 6) if (dish.isNotEmpty()) dish.filter { !it.radio }.take(10).forEach { if (seen.add(it.url)) out.add(of(it)) } else o.list("official").objects().forEach { add(it) }
    app.channels = out.take(14)
  }
  private fun of(d: Tv.Ch) = Channel(d.url, d.name, d.number, "", d.id.toInt(), d.radio)
  private fun programs() {
    val ids = app.channels.filter { it.tuner > 0 && !it.radio }.map { it.tuner.toLong() }
    if (ids.isEmpty()) return
    Epg.load(act, ids) { ui.post { app.programs = ids.mapNotNull { id -> Epg.get(id)?.let { id.toInt() to Program(it.now, it.start, it.end, it.next, it.nextAt) } }.toMap(); nest.again() } }
  }
  private fun play(c: Channel) {
    hush()
    val d = dish.firstOrNull { it.url == c.url } ?: return Preview.then { live.stream(app.channels.filter { it.tuner == 0 }.mapNotNull { it.raw }, c.raw ?: return@then) }
    Preview.then { Tv.play(act, o, app.channels.mapNotNull { x -> dish.firstOrNull { it.url == x.url } }, d, live.allJson(), live.groupsJson(), o.words("My channels")) }
  }
  /** Which of Simple mode's buttons is playing: the last channel is remembered for each. */
  private var playing = ""
  private fun launch(p: AppInfo) {
    hush(); app.splash = p; nest.again(); ui.removeCallbacks(unsplash); ui.postDelayed(unsplash, 4000)
    val q = JSONObject().put("app", p.id); if (web) Bridge.emit("nest-go", q.toString()) else later = q
  }
  private val unsplash = Runnable { app.splash = null; nest.again() }
  /** The sleep timer, the matches, how loud it is: what the web version tells. */
  fun state(json: String) {
    val q = JSONObject(json); app.state = q; app.sleep = q.optString("sleep"); val until = q.optLong("sleepUntil")
    ui.removeCallbacks(soonest); app.sheets.removeAll { it is SleepSoon && it.until != until }; if (until > 0) ui.postDelayed(soonest, maxOf(0L, until - 60000 - System.currentTimeMillis())); nest.again()
  }
  private val soonest = Runnable { val u = app.state.optLong("sleepUntil"); if (u > System.currentTimeMillis() && shown && app.sheets.none { it is SleepSoon || it is SleepMenu }) sheet(SleepSoon(u)) }
  fun loud(n: Int) { app.loud = n; nest.again(); ui.removeCallbacks(quieter); ui.postDelayed(quieter, 1600) }
  private val quieter = Runnable { app.loud = -1; nest.again() }

  // --------------------------------------------------------------- moving about
  private fun go(page: String, section: String) {
    ui.removeCallbacks(peek); wait.hide()
    if (page == "exitkids") return Kids.leave(app)
    if (page == "sleep") return sheet(SleepMenu()); if (page == "board") return sheet(Board())
    if (Kids.pages(o)?.contains(page) == false && page != "sleep") return
    if (page !in PAGES) return ask(JSONObject().put("page", page).put("section", section))
    if (page == "livetv") { page(page); return enter() }
    if (page == "settings" && section.isNotEmpty()) app.section = section
    app.menu = false; app.menuAt = ""; page(page); nest.ready(); inside()
  }
  private fun page(p: String) { if (app.page != p) { if (p == "cameras") app.cams.start() else app.cams.stop(); if (p != "search" && app.page == "search") app.seek.close();  if (p == "quran") { if (Book.now == null) app.work { Book.load(act); { nest.again(); if (!app.menu && app.page == "quran" && app.sheets.isEmpty()) inside() } }; app.kept.refresh() };  if (p == "settings") { app.askPanel(); app.web("voices", null) { l -> app.voices = (l as? JSONArray)?.objects()?.map { it.optString("id") to it.optString("label") } ?: emptyList() } } else if (app.page == "settings") { app.find = ""; app.openSettings = false };  app.page = p; nest.top("scroll0"); wall.page(p); stand(); if (p == "livetv") live.fetch(); ui.removeCallbacks(report); ui.postDelayed(report, 700) }; nest.again() }
  /** The highlight onto the page; a page without buttons keeps it in the menu. */
  private fun inside() { if (app.page == "livetv") return enter(); if (nest.width > 0 && !nest.start0() && bar != "none") menu() else if (o.str("layout") == "discover") look(nest.at ?: "") }
  private var next = ""
  private val peek = Runnable { if (next in PAGES && next != app.page) page(next) }
  /** The web version is told which page this is on: a phone asks it, and Home on the remote goes through it. */
  private val report = Runnable { if (web && shown) Bridge.emit("nest-page", JSONObject.quote(app.page)) }
  /** Resting on an entry of the side menu shows its page. */
  private fun preview(id: String) { next = id; ui.removeCallbacks(peek); ui.postDelayed(peek, 120) }
  private fun leaving(e: El, way: Int): Boolean {
    if (!e.bar || way != (if (bar == "top") 3 else if (o.words.rtl) 0 else 2)) return false
    val id = e.key.removePrefix("menu:")
    if (id in PAGES) go(id, "") else if (id != "sleep" && id != "exitkids") ask(JSONObject().put("page", id)) else { app.menu = false; app.menuAt = ""; nest.again(); nest.ready(); inside() }
    return true
  }
  private fun menu() { wait.hide(); app.menu = true; app.menuAt = app.page; nest.again(); nest.ready(); nest.focus("menu:${app.page}", tell = false) }
  /** Something the web version does (a page that isn't here yet, an app, an internet channel). */
  private fun ask(what: JSONObject) { wait.show(); if (web) Bridge.emit("nest-go", what.toString()) else later = what }

  private var down = false; private var long = false
  fun key(e: KeyEvent): Boolean {
    if (!shown) return false
    if (app.splash != null) { if (e.action == KeyEvent.ACTION_DOWN && (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE)) unsplash.run(); return true }
    app.sheets.lastOrNull()?.let { s ->
      (s as? Reader)?.touched()
      // A real keyboard types.
      if (e.keyCode == KeyEvent.KEYCODE_DEL) { if (e.action == KeyEvent.ACTION_DOWN) s.erase(app); return true }
      if (e.keyCode == KeyEvent.KEYCODE_ENTER && s.enter(app)) return true
      val c = if (e.isCtrlPressed || e.isAltPressed) 0 else e.unicodeChar
      if (c >= 32 && e.action == KeyEvent.ACTION_DOWN && e.keyCode != KeyEvent.KEYCODE_ENTER && s.typed(app, c.toChar().toString())) return true
    }
    if (app.page == "search" && app.sheets.isEmpty() && !app.menu) {
      if (e.keyCode == KeyEvent.KEYCODE_DEL && app.seek.text.isNotEmpty()) { if (e.action == KeyEvent.ACTION_DOWN) app.seek.erase(); return true }
      val c = if (e.isCtrlPressed || e.isAltPressed) 0 else e.unicodeChar
      if (c >= 32 && (c != 32 || app.seek.text.isNotEmpty())) { if (e.action == KeyEvent.ACTION_DOWN) app.seek.type(c.toChar().toString()); return true }
    }
    if (app.page == "home" && app.sheets.isEmpty() && SimpleHome.on(o)) { val n = if (e.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) e.keyCode - KeyEvent.KEYCODE_0 else if (e.keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) e.keyCode - KeyEvent.KEYCODE_NUMPAD_0 else -1; if (n >= 0) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) SimpleHome.digit(app, '0' + n); return true } }
    val k = e.keyCode; val press = e.action == KeyEvent.ACTION_DOWN
    val way = when (k) { KeyEvent.KEYCODE_DPAD_LEFT -> 0; KeyEvent.KEYCODE_DPAD_UP -> 1; KeyEvent.KEYCODE_DPAD_RIGHT -> 2; KeyEvent.KEYCODE_DPAD_DOWN -> 3; else -> -1 }
    if (way >= 0) { if (press && !nest.go(way) && app.sheets.isEmpty() && bar != "none" && way == (if (bar == "top") 1 else if (o.words.rtl) 2 else 0) && !app.menu) menu(); return true }
    if (Keys.isOk(k) || k == KeyEvent.KEYCODE_ENTER) {
      if (press) { if (e.repeatCount == 0) { down = true; long = false } else if (down && !long && e.eventTime - e.downTime >= 550) { long = true; nest.held() } }
      else { if (down && !long) nest.ok(); down = false }
      return true
    }
    if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_BUTTON_B) {
      if (press && e.repeatCount == 0) back()
      return true
    }
    if (app.sheets.isNotEmpty()) return k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN && k != KeyEvent.KEYCODE_VOLUME_MUTE
    if (k == KeyEvent.KEYCODE_MENU) { if (press && e.repeatCount == 0 && !app.menu && bar != "none") menu(); return true }
    return false
  }
  /** From a page to its entry in the menu (on the home screen first to its own first button), from there home. */
  private fun back() {
    app.sheets.lastOrNull()?.let { if (!it.back(app)) shut(); return }
    if (app.menu) { if (app.page == "home") { app.menu = false; app.menuAt = ""; nest.again(); nest.ready(); inside() } else go("home", "") }
    else if (app.page == "settings" && SettingsPage.back(app, nest.at) != null) nest.focus(SettingsPage.back(app, nest.at))
    else if (app.page == "home" && nest.away()) inside()
    else if (bar != "none") menu() else if (app.page != "home") go("home", "")
  }

  companion object {
    /** The pages that are here. */
    val PAGES = setOf("home", "prayer", "apps", "news", "livetv", "settings", "quran", "cameras", "search")
    @Volatile var view: Host? = null
    private fun notes(c: Context) = c.getSharedPreferences("nest", 0)
    /** It stopped the app twice in a row while it was in front: it rests until it's switched on again. */
    fun tired(c: Context) = notes(c).getInt("tries", 0) >= 2
    fun rested(c: Context) = notes(c).edit().putInt("tries", 0).apply()
    /** On top of [act], at once if the settings say so: before the web version is even there. */
    fun start(act: MainActivity) {
      val q = try { JSONObject(File(act.dataDir(), "config.json").readText()) } catch (_: Exception) { return }
      val e = q.optJSONObject("experimental"); val wanted = if (e?.opt("falcon") is Boolean) e.getBoolean("falcon") else e?.optBoolean("nest") == true || q.optJSONObject("iptv")?.optBoolean("native") == true
      if (!wanted || tired(act)) return
      // (Continue watching from Jellyfin, a pet or the drawn sky on the home screen: still the web version's.)
      val jf = q.optJSONObject("jellyfin"); val film = jf?.optJSONObject("auth") != null && jf.optBoolean("homeRow", true) && jf.optBoolean("native", true) && q.optString("layout", "classic") in setOf("classic", "cinema", "discover")
      val fun_ = q.optJSONObject("fun"); val more = fun_?.optBoolean("sky") == true || fun_?.optString("pet", "off").let { it != null && it != "off" && it.isNotEmpty() }
      if (q.optJSONObject("setup")?.opt("done") != false && !film && !more) make(act)?.show("home", false)
    }
    fun make(act: MainActivity): Host? {
      view?.let { if (it.act === act) return it }
      val n = notes(act).getInt("tries", 0)
      if (n >= 2) return null
      notes(act).edit().putInt("tries", n + 1).commit()
      return try {
        Host(act).also {
          (act.window.decorView as ViewGroup).addView(it, ViewGroup.LayoutParams(-1, -1)); view = it
          // It got through its first half minute: all is well.
          it.ui.postDelayed({ rested(act.applicationContext) }, 30000)
        }
      } catch (e: Throwable) { android.util.Log.w("YousufOS", "nest", e); null }
    }
    fun drop(act: MainActivity) { val v = view ?: return; if (v.act !== act) return; rested(act.applicationContext); v.close(); (v.parent as? ViewGroup)?.removeView(v); view = null }
  }
}

/** A small turning ring when the web version needs a moment to open something, so that the press is seen to have worked. */
class Wait(ctx: Context) : View(ctx) {
  private var since = 0L; private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }; private val r = RectF(); private val far = Runnable { hide() }
  init { visibility = GONE }
  fun show() { since = SystemClock.uptimeMillis(); visibility = VISIBLE; removeCallbacks(far); postDelayed(far, 8000); invalidate() }
  fun hide() { removeCallbacks(far); visibility = GONE }
  override fun onDraw(c: Canvas) {
    val t = SystemClock.uptimeMillis() - since; val k = ((t - 220) / 160f).coerceIn(0f, 1f) // (Not for what opens at once.)
    if (k > 0) {
      val s = Look.rem; val x = width / 2f; val y = height / 2f
      p.style = Paint.Style.FILL; p.color = Look.fade(Look.canvas, 0.8f * k); c.drawCircle(x, y, 3.4f * s, p)
      p.style = Paint.Style.STROKE; p.strokeWidth = 0.32f * s; r.set(x - 1.6f * s, y - 1.6f * s, x + 1.6f * s, y + 1.6f * s)
      p.color = Look.fade(Look.ink, 0.15f * k); c.drawOval(r, p); p.color = Look.fade(Look.accent, k); c.drawArc(r, t * 0.36f % 360, 90f, false, p)
    }
    postInvalidateOnAnimation()
  }
}

/** The wallpaper behind the pages: one photo at a time, fading into the next; out of focus behind every page but the home screen. */
class Wall(ctx: Context) : View(ctx) {
  private var list = listOf<String>(); private var at = 0; private var every = 60000L
  private var pic: Bitmap? = null; private var old: Bitmap? = null; private var soft: Bitmap? = null; private var since = 0L
  private var home = true; private var deep = 0f; private var from = 0f; private var turn = 0L
  private val p = Paint(Paint.FILTER_BITMAP_FLAG); private val work = Executors.newSingleThreadExecutor()
  private val next = object : Runnable { override fun run() { if (one.isEmpty() && list.size > 1) { at++; load() }; postDelayed(this, every) } }

  fun show(o: Store, night: Boolean, page: String) {
    val c = o.str("backgrounds.collection").ifEmpty { "all" }; val all = o.list("walls").objects(); val pool = (if (c == "all" || c == "custom") all else all.filter { it.optString("category") == c }).ifEmpty { all }
    names = all.associate { it.getString("src") to it.optString("title") }
    val l = pool.filter { it.optBoolean("night") == night }.ifEmpty { pool }.map { it.getString("src") }.shuffled()
    if (l.toSet() != list.toSet()) { list = l; at = 0; load() }
    every = o.num("backgrounds.interval", 60.0).coerceAtLeast(10.0).toLong() * 1000
    removeCallbacks(next); postDelayed(next, every); page(page)
  }
  fun stop() = removeCallbacks(next)
  /** Painted once elsewhere, as it is when nothing moves any more. */
  fun picture(c: Canvas) { turn = 0; if (SystemClock.uptimeMillis() - since > 1200) since = 0; onDraw(c) }
  /** One photo the web version chose (the world's, the family's own); "": those that come with YousufOS. */
  fun photo(json: String) { val q = JSONObject(json); val src = q.optString("url"); if (src == one) return; one = src; name = q.optString("title") to q.optString("credit"); load() }
  private var name = "" to ""
  /** Told which one shows. */
  var now: (Pair<String, String>?) -> Unit = {}
  private var names = mapOf<String, String>()
  private var one = ""; private var last = ""
  fun page(p: String) { val h = p == "home"; if (h == home) return; home = h; from = deep; turn = SystemClock.uptimeMillis(); invalidate() }
  private fun load() {
    val src = one.ifEmpty { list.getOrNull(at % maxOf(1, list.size)) ?: return }
    if (src == last) return
    last = src
    work.execute { try {
      val b = Pics.read(src, 1920, 1080) ?: return@execute
      // Out of focus: made very small, softened, and drawn large again.
      val s = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 96, 54, true), 24, 14, true).let { Bitmap.createScaledBitmap(it, 96, 54, true) }
      val said = if (src == one) name else (names[src] ?: "") to ""
      post { old = pic; pic = b; soft = s; since = SystemClock.uptimeMillis(); invalidate(); now(said) }
    } catch (_: Throwable) {} }
  }
  override fun onDetachedFromWindow() { removeCallbacks(next); super.onDetachedFromWindow() }
  private val r = RectF()
  override fun onDraw(c: Canvas) {
    val t = SystemClock.uptimeMillis()
    r.set(0f, 0f, width.toFloat(), height.toFloat())
    c.drawColor(Look.canvas)
    val k = ((t - since) / 1200f).coerceIn(0f, 1f); val d = ((t - turn) / 220f).coerceIn(0f, 1f); deep = from + ((if (home) 0f else 1f) - from) * d
    if (deep < 1f) {
      if (k < 1f) old?.let { p.alpha = 255; c.drawBitmap(it, null, r, p) } else old = null
      pic?.let { p.alpha = (k * 255).toInt(); c.drawBitmap(it, null, r, p) }
      if (Look.wallDim > 0) c.drawColor(Color.argb((Look.wallDim * 255).toInt(), 0, 0, 0))
      Look.wallTint?.let { p.alpha = 255; p.shader = Nest.shader(it, r.width(), r.height()); c.drawRect(r, p); p.shader = null }
      p.alpha = 255; p.shader = LinearGradient(0f, 0f, 0f, r.height(), intArrayOf(Look.scrimTop, Look.fade(Look.scrimTop, 0f), Look.fade(Look.scrimBottom, 0f), Look.scrimBottom), floatArrayOf(0f, .3f, .45f, 1f), Shader.TileMode.CLAMP); c.drawRect(r, p); p.shader = null
    }
    if (deep > 0f) { p.alpha = (deep * 255).toInt(); soft?.let { c.drawBitmap(it, null, r, p) } ?: run { p.color = Look.canvas; c.drawRect(r, p) }; p.alpha = 255; c.drawColor(Look.fade(Look.canvas, 0.8f * deep)) }
    if (k < 1f || d < 1f) postInvalidateOnAnimation()
  }
}

/** The apps on this TV: those YousufOS knows keep its pictures; the rest bring their own. */
object Installed {
  private val PACKAGES = mapOf("youtube" to "com.google.android.youtube.tv,com.google.android.youtube", "netflix" to "com.netflix.ninja,com.netflix.mediaclient", "primevideo" to "com.amazon.amazonvideo.livingroom,com.amazon.avod.thirdpartyclient", "shahid" to "net.mbc.shahidTV,net.mbc.shahid", "disneyplus" to "com.disney.disneyplus", "appletv" to "com.apple.atve.androidtv.appletv", "twitch" to "tv.twitch.android.app", "crunchyroll" to "com.crunchyroll.crunchyroid", "youtubekids" to "com.google.android.youtube.tvkids,com.google.android.apps.youtube.kids", "youtubemusic" to "com.google.android.youtube.tvmusic,com.google.android.apps.youtube.music", "spotify" to "com.spotify.tv.android,com.spotify.music", "anghami" to "com.anghami", "plex" to "com.plexapp.android", "plexfree" to "com.plexapp.android", "viki" to "com.viki.android", "redbulltv" to "com.nousguide.android.rbtv", "ted" to "com.ted.android.tv,com.ted.android", "googlephotos" to "com.google.android.apps.photos", "homeassistant" to "io.homeassistant.companion.android").mapValues { it.value.split(',') }
  private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9\u0600-\u06ff]+"), "")
  /** What's there, and what could be fetched from Google Play. */
  fun list(ctx: Context, o: Store): Pair<List<AppInfo>, List<AppInfo>> {
    val pm = ctx.packageManager
    @Suppress("DEPRECATION") fun ask(cat: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0).filter { it.activityInfo.packageName != ctx.packageName }
    val tv = ask(Intent.CATEGORY_LEANBACK_LAUNCHER); val all = LinkedHashMap<String, String>()
    for (r in tv + ask(Intent.CATEGORY_LAUNCHER)) all.getOrPut(r.activityInfo.packageName) { r.loadLabel(pm).toString() }
    val onTv = tv.map { it.activityInfo.packageName }.toSet(); val byName = all.entries.associate { norm(it.value) to it.key }
    val used = HashSet<String>(); val apps = ArrayList<AppInfo>(); val more = ArrayList<AppInfo>()
    val own = o.get("apps") as? JSONArray
    for (a in (own ?: o.list("apps")).objects()) {
      val id = a.getString("id"); val known = PACKAGES[id]
      fun info(pkg: String, store: String = "") = AppInfo(id, a.optString("name"), pkg, a.optString("bg").ifEmpty { "#1b1d24" }, if (id.startsWith("android:")) "" else "pics/app-${a.optString("logo").ifEmpty { id }}.png", a.optBoolean("wordmark"), a.optBoolean("pinned"), a.optBoolean("hidden"), a.optString("cat"), a.optString("desc"), store, a.optString("url"))
      if (id == "jellyfin") { apps.add(info("")); continue }
      val hit = a.optString("pkg").takeIf { it in all } ?: known?.firstOrNull { it in all } ?: byName[norm(a.optString("name"))]
      if (hit != null && used.add(hit)) apps.add(info(hit)) else if (hit == null && (known != null || a.optBoolean("drm"))) more.add(info("", known?.first() ?: ""))
    }
    for ((pkg, label) in all.entries.sortedWith(compareBy({ it.key !in onTv }, { it.value }))) if (pkg !in used) apps.add(AppInfo("android:$pkg", label, pkg, "#1b1d24", "", false, false, false, "android"))
    return apps to more
  }
}

/** Headlines: read every ten minutes, the last ones kept for when there's no internet. */
object News {
  private fun file(d: File) = File(d, "news.json")
  fun stale(d: File) = System.currentTimeMillis() - file(d).lastModified() > 10 * 60000
  fun kept(d: File): Map<String, List<NewsPage.Item>> = try { val j = JSONObject(file(d).readText()); j.keys().asSequence().associateWith { k -> j.getJSONArray(k).objects().map { NewsPage.Item(it.getString("t"), it.getString("l"), it.getLong("d")) } } } catch (_: Exception) { emptyMap() }
  fun fetch(d: File, feeds: List<JSONObject>): Map<String, List<NewsPage.Item>> {
    val old = kept(d); val out = LinkedHashMap<String, List<NewsPage.Item>>()
    for (f in feeds) { val n = f.optString("name"); out[n] = try { read(java.net.URL(f.optString("url")).openConnection().apply { connectTimeout = 10000; readTimeout = 15000; setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) YousufOS") }.getInputStream().use { it.readBytes() }, f.optString("url").contains("news.google.")) } catch (_: Exception) { emptyList() }.ifEmpty { old[n] ?: emptyList() } }
    if (out.values.any { it.isNotEmpty() }) file(d).writeText(JSONObject().apply { for ((k, l) in out) put(k, JSONArray(l.map { JSONObject().put("t", it.title).put("l", it.link).put("d", it.at) })) }.toString())
    return out
  }
  fun read(xml: ByteArray, google: Boolean): List<NewsPage.Item> {
    val x = android.util.Xml.newPullParser(); x.setInput(xml.inputStream(), null)
    val out = ArrayList<NewsPage.Item>(); var t = ""; var l = ""; var d = 0L; var inside = false
    var e = x.eventType
    while (e != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && out.size < 20) {
      if (e == org.xmlpull.v1.XmlPullParser.START_TAG) when (x.name) {
        "item", "entry" -> { inside = true; t = ""; l = ""; d = System.currentTimeMillis() }
        "title" -> if (inside && t.isEmpty()) t = x.nextText().trim()
        "link" -> if (inside && l.isEmpty()) l = x.getAttributeValue(null, "href") ?: x.nextText().trim()
        "pubDate", "published", "updated" -> if (inside) d = date(x.nextText().trim())
      } else if (e == org.xmlpull.v1.XmlPullParser.END_TAG && (x.name == "item" || x.name == "entry")) { inside = false; if (google) t = t.replace(Regex("\\s+-\\s+[^-]+$"), ""); if (t.isNotEmpty()) out.add(NewsPage.Item(t, l, d)) }
      e = x.next()
    }
    return out
  }
  private fun date(s: String): Long { for (f in listOf("EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'")) try { return java.text.SimpleDateFormat(f, java.util.Locale.US).apply { if (f.endsWith("'Z'")) timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(s)!!.time } catch (_: Exception) {}; return System.currentTimeMillis() }
}
