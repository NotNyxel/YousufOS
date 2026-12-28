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
 * draws, [Shell] says what's on it, [Brain] does what happens by itself, and this
 * holds them together: the channels, apps, weather and news, the remote, and
 * moving about.
 */
class Host(private val act: MainActivity) : FrameLayout(act) {
  private val o = Store(act); private val app: App; private val nest = Nest(act); private val wall = Wall(act); private val wait = Wait(act)
  private val ui = Handler(Looper.getMainLooper()); private val work = Executors.newSingleThreadExecutor()
  private var dish: List<Tv.Ch> = emptyList()
  val live = Live(act, o); private val brain: Brain
  /** Live TV, standing still under the menu. */
  private var still: Browse? = null
  /** It's in front, and has the remote. */
  var shown = false; private set
  init {
    Hijri.load(o.data("hijri"))
    app = App(o)
    nest.page = { Look.most = if (app.page != "games") 1000.0 else if (app.party.full) 100.0 else 112.0; Look.set(o, nest.width.toFloat(), nest.height.toFloat(), nest.width / 960f); Shell.build(app) }
    setBackgroundColor(Color.BLACK); addView(wall, -1, -1); addView(nest, -1, -1); addView(wait, LayoutParams(-1, -1))
    nest.kick = object : android.view.View(act) { override fun onDraw(c: Canvas) {} }.also { it.setWillNotDraw(false); it.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; addView(it, LayoutParams(1, 1, android.view.Gravity.BOTTOM or android.view.Gravity.LEFT)) /* (down where the news goes by: what lies between counts as changed, too) */ }
    nest.strip = { app.page == "home" && app.sheets.isEmpty() }
    app.again = { nest.again() }; app.soon = { nest.soon() }; app.fresh_ = { nest.fresh }; nest.beside = { if (app.menu) app.parts.values.map { it.e } else emptyList() }
    app.later = { k, ms, f -> soon.remove(k)?.let { ui.removeCallbacks(it) }; val r = Runnable { soon.remove(k); f() }; soon[k] = r; ui.postDelayed(r, ms) }
    app.focus = { k -> nest.focus(k) }; app.focusIn = { nest.into(it) }; app.tv = JsApi(act); app.tuner = act.packageManager.hasSystemFeature("android.software.live_tv"); app.version = try { act.packageManager.getPackageInfo(act.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    brain = Brain(this, app, act); app.brain = brain; app.fun_ = Fun_(app); app.cinema = Cinema(app); app.party = Party(app); app.drawn = { nest.drawn }; app.copy = ::copy; app.jam = Jam(app); app.panel_ = Panel(app, this); app.asker = Asker(app, this)
    app.web = { what, args, then -> brain.does(what, args, then) }; hide = { act.runOnUiThread { try { app.tv.clipHide(it) } catch (_: Throwable) {} } }; app.shut = ::shut; app.restart = { nest.ready(); nest.start0() }; app.at = { nest.at }; app.there = { nest.ready(); nest.get(it) != null }; app.held = { nest.held() }; app.top = { nest.top(it) }; app.spin = { nest.spin() }; app.updateHelp = { why, e -> if (app.sheets.none { it is UpdateHelp }) { lose { it is UpdateScreen }; sheet(UpdateHelp(why, e)) } }; app.updates.changed = { nest.again() }
    app.measure = { f -> nest.viewTreeObserver.addOnDrawListener(object : android.view.ViewTreeObserver.OnDrawListener { var once = false; override fun onDraw() { if (once) return; once = true; val l = this; ui.post { f(); try { nest.viewTreeObserver.removeOnDrawListener(l) } catch (_: Exception) {} } } }); nest.again() }
    Reciter.load(o); app.recite = Recite(act); app.kept = Kept(act); app.work = { f -> if (!slow.isShutdown) slow.execute { val then = try { f() } catch (_: Exception) { null }; if (then != null) ui.post { then() } } }
    app.read = ::read; app.kept.changed = { if (app.page == "quran" || app.sheets.isNotEmpty()) nest.again() }
    app.recite.changed = { val r = app.sheets.firstNotNullOfOrNull { it as? Reader }; if (r != null) r.follow() else nest.again() }
    app.hits = live::hits; app.watch = { l, c -> hush(); val d = dish.firstOrNull { it.url == c.optString("url") }; Preview.then { if (d != null) Tv.play(act, o, l.mapNotNull { x -> dish.firstOrNull { it.url == x.optString("url") } }, d, live.allJson(), live.groupsJson(), o.words("Search")) else live.stream(l, c) } }
    app.category = { cat, then -> hush(); playing = cat; live.category(cat, { app.web("simple:$cat", null) { then(if (it is String) it else "") } }, then) }; app.number = { n -> hush(); playing = ""; live.number(n) }
    app.channel = { c -> app.watch(listOf(c), c) }
    app.film = { x -> app.cinema.open(x) }; app.canSpeak = try { app.tv.canSpeak() } catch (_: Exception) { false }
    app.ask = ::over; app.close = { app.sheets.lastOrNull()?.let { shut(it) } }; app.say = ::say
    live.changed = { if (Kids.on(o)) { mine(); nest.again() }; if (app.page == "search") app.seek.more(); stale = true; if (app.page == "livetv" && !live.up && !app.passing) stand(true) }
    live.closed = ::back
    app.recRoom = { live.room() }; app.dishRecords = { try { android.os.Build.VERSION.SDK_INT >= 24 && (act.getSystemService(Context.TV_INPUT_SERVICE) as android.media.tv.TvInputManager).tvInputList.any { it.canRecord() } } catch (_: Exception) { false } }
    live.say = ::say
    live.JsPlay = { r -> hush(); film0 = true; Preview.then { app.tv.play(JSONObject().put("kind", "video").put("entries", JSONArray().put(JSONObject().put("url", android.net.Uri.fromFile(r.file).toString()).put("title", r.name).put("start", 0))).toString()) } }
    Recs.changed = { live.make() }
    Recs.ended = { r -> val bad = r.problem; if (r.bytes > 0 || bad.isNotEmpty()) { val w = if (bad.isEmpty()) o.words("Recorded: {name}", "name" to r.name) else "${r.name}: ${o.words(bad)}"; say(w); if (o.on("notify.enabled") && o.on("notify.recordings", true) && !slow.isShutdown) slow.execute { Ntfy.post(o, "YousufOS", w) } } }
    o.changed = ::changed
    wall.now = { app.photo = it; nest.soon() }
    app.go = ::go; app.launch = { p -> hush(); brain.launch(p) }; app.play = ::play
    app.open = { url -> if (url.isNotEmpty()) { hush(); if (!app.tv.openUrl(url)) say(o.words("The TV has no browser for this page.")) } }
    nest.leaving = ::leaving
    nest.moved = { e -> app.menuAt = if (e.bar) e.key.removePrefix("menu:") else ""; if (e.bar) preview(app.menuAt) else if (o.str("layout") == "discover") look(e.key) }
    nest.scrolled = { if (it == "cinema") { val far = nest.slid(it) > 60 * Look.px; if (far != deep) { deep = far; nest.again() } } }
    app.slid = { nest.slid(it) }
  }

  /** What's on the screen, smaller: the chip does it by itself, nothing waits for it. */
  private fun copy(b: Bitmap, then: (Boolean) -> Unit) {
    if (android.os.Build.VERSION.SDK_INT >= 26) try { android.view.PixelCopy.request(act.window, b, { r -> then(r == android.view.PixelCopy.SUCCESS) }, ui); return } catch (_: Exception) {}
    try { val c = Canvas(b); c.scale(b.width / width.toFloat(), b.height / height.toFloat()); draw(c); then(true) } catch (_: Exception) { then(false) }
  }
  /** Which menu this layout has: "side", "top" or "none". */
  private val bar get() = if (app.page == "jellyfin") "none" else Layouts.bar(o)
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

  /** The start: what's kept is drawn at once, the rest comes. */
  fun begin() {
    shown = true; walls(); load(); minute.run(); app.slideAt = System.currentTimeMillis(); ui.postDelayed(slide, 14000)
    app.page = ""; page("home"); nest.ready(); inside(); brain.start(); ui.postDelayed({ app.panel_.set() }, 3000); ui.postDelayed({ Old.bring(act, app) }, 25000); ui.postDelayed(ahead, 4500); work.execute { Recs.due(act.applicationContext) }
  }
  fun close() { shown = false; if (app.page == "games") app.party.close(); brain.close(); app.panel_.close(); app.cinema.close(); app.jam.stop(); ui.removeCallbacksAndMessages(null); wall.stop(); work.shutdown(); live.close(); slow.shutdown(); app.recite.close(); app.kept.close(); try { o.flush() } catch (_: Exception) {} }
  /** YousufOS is in front again, or no longer. */
  private fun awake(on: Boolean) { if (on == shown) return; shown = on; ui.removeCallbacks(minute); ui.removeCallbacks(slide); if (on) { minute.run(); app.slideAt = System.currentTimeMillis(); ui.postDelayed(slide, 14000); if (app.page == "cameras") app.cams.start() } else { app.cams.stop(); wall.stop() }; if (on) walls() }

  // ------------------------------------------------------- settings changed here
  private val slow = Executors.newSingleThreadExecutor(); 
  /** The reader over everything, once the text is there. */
  fun read(i: Int, listen: Boolean) {
    if (Book.now == null) return app.work { Book.load(act); { read(i, listen) } }
    app.menu = false; app.sheets.removeAll { it is Reader }; val r = Reader(app, i.coerceIn(0, Book.TOTAL - 1), listen); sheet(r); r.begin()
  }
  /** Something else makes a sound now. */
  fun hush() = app.recite.pause()
  private val soon = HashMap<String, Runnable>(); 
  private fun changed(path: String, v: Any?) {
    if (path.startsWith("iptv") || path == "language" || path == "kids.active" || path == "kids.apps" || path.isEmpty()) { ui.removeCallbacks(again); ui.post(again) }
    if (path.startsWith("backgrounds") || path == "fun.sky" || path.startsWith("location") || path.isEmpty()) walls(); if (path.startsWith("prayer") || path.startsWith("location") || path.isEmpty()) { app.tick(); load() }
    if (path.startsWith("news") || path.startsWith("showWeather") || path.startsWith("appUrls") || path.startsWith("customApps") || path.startsWith("apps") || path.startsWith("hiddenApps")) { ui.removeCallbacks(reload); ui.postDelayed(reload, 600) }
    // Falcon Mode was switched off: the web version, from the start.
    if (path.startsWith("experimental") && !wanted(o.all)) { say(o.words("One moment…")); ui.postDelayed({ o.flush(); restart(act) }, 900) }
    stale = true; brain.changed(path); nest.again()
  }
  private val reload = Runnable { load() }
  private var kids = o.on("kids.active")
  private val again = Runnable { mine(); tv(); if (o.on("kids.active") != kids) { kids = !kids; live.make(); load() }; nest.again() }

  // -------------------------------------------------------------------- Live TV
  private var order = ""
  /** The dish in order, and the lists; again when a setting about them changed. */
  private fun tv() {
    val now = listOf("satOrder", "noTest", "merge", "skipDead", "dead", "hiddenChannels").joinToString { o.get("iptv.$it").toString() } + o.words.lang
    if (now != order && !work.isShutdown) { order = now; val l = scanned; work.execute { val s = Tv.order(act, l, o); val r = live.rows(s); ui.post { dish = s; app.dish = s.count { !it.radio }; live.dish(l, s, r); mine(); nest.again() } } } else live.make()
    if (app.page == "livetv") live.fetch()
  }
  private var scanned: List<Tv.Ch> = emptyList(); private var film0 = false; private var held0 = false
  /** The list under the menu, as it is now. */
  private fun stand(anew: Boolean = false) {
    val here = app.page == "livetv"
    if (still != null && !anew) { still?.visibility = if (here) VISIBLE else INVISIBLE; if (here && stale && !app.passing) stand(true); return }
    if (nest.width == 0 || !here && !anew) return
    val was = still; nest.ready(); stale = false
    still = Browse(act, object : Browse.Host {
      override fun preview(list: List<JSONObject>, label: String, index: Int) {}
      override fun cover(key: String) {}
      override fun watch(list: List<JSONObject>, label: String, index: Int) {}
      override fun number(n: String) {}
      override fun close(to: String) {}
    }, live.with(true), JSONArray()).also { it.favs = o.arr("iptv.favorites").objects().map { x -> x.optString("url") }.toHashSet(); it.setBackgroundColor(Look.fade(Look.canvas, if (Look.light) 0.72f else 0.62f)); if (!here) it.visibility = INVISIBLE; addView(it, 1, LayoutParams(-1, -1)) }
    was?.let { removeView(it) }
  }
  /** The list isn't as it was when it was made: anew when someone looks. */
  private var stale = false
  /** Into it: the tuner comes, with the same list over it. */
  private fun enter() {
    app.menu = false; app.menuAt = ""; nest.shell(); nest.ready()
    // What it stands on: this very page, without the list.
    val p = Picture(); val c = p.beginRecording(width, height); wall.picture(c); c.drawColor(Look.fade(Look.canvas, if (Look.light) 0.72f else 0.62f)); nest.picture(c); p.endRecording()
    Backdrop.set(p)
    hush()
    if (!live.open()) menu()
  }
  private fun back(to: String) {
    if (app.page != "livetv") return
    when (to) {
      "search" -> { stand(true); sheet(Typing(o.words("Search channels"), o.words("Any part of the name works, even with a typo"), saveLabel = "Search", arabic = o.words.lang == "ar") { q -> live.search(q) { stand(true); enter() } }) }
      "allow" -> { menu(); if (android.os.Build.VERSION.SDK_INT >= 23) act.requestPermissions(arrayOf(Tv.MAY), 7301) }
      "scan" -> { menu(); Bridge.scan(act) }
      "page" -> {}
      // The Adhan closed it: the channel comes back after that, or else the list.
      "held" -> { stand(true); held0 = true; film0 = true }
      else -> { stand(true); if (!film0) menu() }
    }
  }
  /** Into the list again, as soon as the player is really gone. */
  private fun again0(n: Int, menu: Boolean = false) { if (app.page != "livetv" || app.sheets.isNotEmpty() || app.menu && !menu) return; if (n > 0 && (live.up || !shown || !Bridge.mainResumed || Bridge.player != null || Bridge.tuner != null)) { ui.postDelayed({ again0(n - 1, menu) }, 200); return }; stand(true); enter() }
  /** Something the players, the tuner or the TV told. True: dealt with here. */
  fun heard(name: String, json: String): Boolean {
    // A recording is over: back to where it was chosen.
    if ((name == "media-closed" || name == "player-closed") && film0) { val held = held0; film0 = false; held0 = false; ui.postDelayed({ again0(30, held) }, 250) }
    if (name == "android-resume") awake(true); if (name == "android-pause") awake(false); app.panel_.heard(name, json)
    if (name == "tv-permission") { load(); return true }
    if (name == "remote-text" && app.sheets.isNotEmpty()) { app.sheets.last().typed(app, JSONArray("[$json]").optString(0)); return true }
    if (name == "remote-text" && shown && app.page == "search") { app.seek.type(JSONArray("[$json]").optString(0)); return true }
    if (name == "remote-text" && app.cinema.typing(JSONArray("[$json]").optString(0))) return true
    if (name == "spoken" && shown && app.page == "search") { JSONObject(json).optString("text").let { if (it.isNotEmpty()) app.seek.set(it) }; return true }
    app.hears[name]?.let { it(JSONObject(json)); return true }
    if (name == "tuner-channel" && SimpleHome.on(o)) { val id = JSONObject(json).opt("id"); if (playing.isNotEmpty() && id != null) o.set("simple.last", JSONObject(o.obj("simple.last").toString()).put(playing, "tv:$id")); return true }
    if (name == "app-shown" || name == "app-closed" || name == "android-pause") { if (app.splash != null) unsplash.run() }
    if (!live.heard(name, json)) brain.heard(name, json)
    return true
  }

  // ------------------------------------------------------------ over the page
  /** The highest lies on top and has the remote. */
  fun sheet(s: Sheet) = lay(s, app.sheets.indexOfFirst { it.z > s.z }.let { if (it < 0) app.sheets.size else it })
  /** Asked for by a button of what lies on top (a PIN for the Kids lock, a country in the first setup): over that, whatever it is, but never over the Adhan. */
  private fun over(s: Sheet) = if ((app.sheets.lastOrNull()?.z ?: 0) in 1..7) lay(s, app.sheets.size) else sheet(s)
  private fun lay(s: Sheet, i: Int) { s.from = nest.at; if (s.whole) wait.hide(); app.sheets.add(i, s); s.shown(); nest.again(); nest.ready(); nest.start0() }
  private fun shut(s: Sheet) { val top = app.sheets.lastOrNull() === s; if (!app.sheets.remove(s)) return; s.gone(); nest.again(); nest.ready(); if (top) back0(s.from) }
  /** The highlight where it was. */
  private fun back0(from: String?) { if (nest.get(from) != null) nest.focus(from, tell = false, glide = false) else if (app.sheets.isNotEmpty()) nest.start0() else if (app.page == "livetv") menu() else inside() }
  /** Those go away. */
  fun lose(f: (Sheet) -> Boolean) { val l = app.sheets.filter(f); if (l.isEmpty()) return; app.sheets.removeAll(l.toSet()); l.forEach { it.gone() }; nest.again(); nest.ready(); back0(l[0].from) }
  private val hush = Runnable { app.toast = ""; nest.shell() }
  fun say(words: String) { app.toast = words; nest.shell(); ui.removeCallbacks(hush); ui.postDelayed(hush, maxOf(6000L, words.length * 90L)) }

  /** The clock, and what comes with it, on the minute. */
  private val minute = object : Runnable { var n = 0; override fun run() {
    val night = app.times.night
    app.tick(); if (app.times.night != night || o.on("fun.sky")) walls()
    if (n++ % 5 == 0) programs()
    if (n % 10 == 0) load()
    nest.soon()
    ui.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 20)
  } }

  /** To the home screen, with nothing over it (the Adhan stays). */
  fun home() { lose { it.z < 8 }; if (app.page != "home" || app.menu) go("home", "") else if (nest.away()) inside() }
  /** Last watched, or any other channel as the settings keep it. */
  fun kept(c: JSONObject) { if (c.optString("url").isNotEmpty()) app.channel(c) }
  fun net(cat: String, then: (Any?) -> Unit) = live.net(cat) { then(it) }
  /** Goes through every channel once to find those that don't play. */
  fun checkAll(): Boolean { val l = scanned.filter { !it.radio && !(o.on("iptv.noTest", true) && Tv.isTest(it.raw)) }; if (l.isEmpty()) return false; hush(); Preview.then { Tv.play(act, o, l, l[0], live.allJson(), "[]", o.words("Satellite"), check = true) }; return true }
  fun restore(own: JSONObject) { o.replace(own); say(o.words("Settings restored from the backup")) }
  private var day0 = -1
  /** A new day: other photos; the lists again. */
  fun nightly() { val d = app.cal.get(java.util.Calendar.DAY_OF_YEAR); if (d == day0) return; if (day0 >= 0) { walls(); live.fetch() }; day0 = d }
  /** Which photos the wallpaper goes through, as Settings -> Wallpapers wants them. */
  fun walls() { if (!shown) return; if (o.on("fun.sky")) return wall.sky(app); val night = app.times.night; val page = app.page; work.execute { val l = try { Walls.list(act, o, night) } catch (_: Throwable) { Walls.own0(o, night) }; ui.post { if (shown) wall.show(o, l, app.page) } } }

  // -------------------------------------------------------------- what's on it
  private fun load() { if (!work.isShutdown) work.execute {
    val found = Tv.scanned(act); val scan = Tv.order(act, found, o); val rows = live.rows(scan)
    val apps = Installed.list(act, o)
    val lat = o.num("location.lat"); val lng = o.num("location.lng"); val d = act.filesDir
    val w = Weather.kept(d, lat, lng); val n = News.kept(d); val want = o.on("news.enabled", true)
    ui.post { scanned = found; dish = scan; live.dish(found, scan, rows); if (app.page == "livetv") live.fetch(); app.dish = scan.count { !it.radio }; app.apps = Kids.apps(o, apps.first); app.more = if (Kids.on(o)) emptyList() else apps.second; app.weather = w; app.news = n; app.newsLoading = want && n.isEmpty(); mine(); if (fresh0) nest.again() else nest.soon(); if (fresh0 && app.apps.isNotEmpty()) { fresh0 = false; if (app.page == "home" && app.sheets.isEmpty() && !app.menu) nest.start0() }; programs() }
    if (File(d, "weather.json").let { System.currentTimeMillis() - it.lastModified() > 30 * 60000 } && Weather.fetch(d, lat, lng)) Weather.kept(d, lat, lng).let { q -> ui.post { app.weather = q; nest.soon() } }
    if (want && News.stale(d)) { val q = News.fetch(d, o.arr("news.feeds").objects()); ui.post { app.news = q; app.newsLoading = false; nest.soon() } }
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
    Epg.load(act, ids) { ui.post { app.programs = ids.mapNotNull { id -> Epg.get(id)?.let { id.toInt() to Program(it.now, it.start, it.end, it.next, it.nextAt) } }.toMap(); nest.soon() } }
  }
  private fun play(c: Channel) {
    hush()
    val d = dish.firstOrNull { it.url == c.url } ?: return Preview.then { live.stream(app.channels.filter { it.tuner == 0 }.mapNotNull { it.raw }, c.raw ?: return@then) }
    Preview.then { Tv.play(act, o, app.channels.mapNotNull { x -> dish.firstOrNull { it.url == x.url } }, d, live.allJson(), live.groupsJson(), o.words("My channels")) }
  }
  /** Which of Simple mode's buttons is playing: the last channel is remembered for each. */
  private var playing = ""
  private val unsplash = Runnable { app.splash = null; nest.again() }
  /** The sleep timer, the matches, how loud it is. */
  fun state(json: String) {
    val q = JSONObject(json); app.state = q; app.sleep = q.optString("sleep"); val until = q.optLong("sleepUntil")
    ui.removeCallbacks(soonest); lose { it is SleepSoon && it.until != until }; if (until > 0) ui.postDelayed(soonest, maxOf(0L, until - 60000 - System.currentTimeMillis())); nest.again()
  }
  private val soonest = Runnable { val u = app.state.optLong("sleepUntil"); if (u > System.currentTimeMillis() && Bridge.mainResumed && app.sheets.none { it is SleepSoon || it is SleepMenu }) sheet(SleepSoon(u)) }
  fun loud(n: Int) { app.loud = n; nest.shell(); ui.removeCallbacks(quieter); ui.postDelayed(quieter, 1600) }
  private val quieter = Runnable { app.loud = -1; nest.shell() }

  // --------------------------------------------------------------- moving about
  private fun go(page: String, section: String) {
    ui.removeCallbacks(peek); nest.touched(); wait.hide()
    if (page == "exitkids") return Kids.leave(app)
    if (page == "sleep") return sheet(SleepMenu()); if (page == "board") return sheet(Board())
    if (Kids.pages(o)?.contains(page) == false && page != "sleep") return
    if (page !in PAGES) return
    app.reports.step("Page: $page")
    if (page == "livetv") { page(page); return enter() }
    if (page == "settings" && section.isNotEmpty()) app.section = section
    app.menu = false; app.menuAt = ""; page(page); nest.ready(); inside()
  }
  /** The page [p]; [stay]: it's meant, the menu isn't only passing over it. */
  private fun page(p: String, stay: Boolean = true) {
    if (app.page != p) { leave(); app.page = p; nest.top("scroll0"); wall.page(p); stand() }
    ui.removeCallbacks(settle); app.passing = !stay; nest.shell()
    if (stay) settle.run() else ui.postDelayed(settle, 320)
  }
  /** The page that has what it needs running (cameras, the phones' door, …). */
  private var settled = ""
  private fun leave() {
    when (settled) { "cameras" -> app.cams.stop(); "search" -> app.seek.close(); "jellyfin" -> app.cinema.leave(); "games" -> app.party.close(); "settings" -> { app.find = ""; app.openSettings = false } }
    settled = ""
  }
  /** The menu has stopped here (or it was chosen): what the page needs starts, and what changed since it was worked out shows. */
  private val settle = Runnable {
    app.passing = false; val p = app.page
    if (settled != p) { settled = p; when (p) {
      "cameras" -> app.cams.start(); "games" -> app.party.open(); "jellyfin" -> app.cinema.enter()
      "livetv" -> { if (stale) stand(true); live.fetch() }
      "quran" -> { if (Book.now == null) app.work { Book.load(act); { nest.again(); if (!app.menu && app.page == "quran" && app.sheets.isEmpty()) inside() } }; app.kept.refresh() }
      "settings" -> { app.fresh = app.updates.phase == "available"; app.askPanel(); app.web("voices", null) { l -> app.voices = (l as? JSONArray)?.objects()?.map { it.optString("id") to it.optString("label") } ?: emptyList() } }
    } }
    nest.shell()
  }
  /** The highlight onto the page; a page without buttons keeps it in the menu. */
  private fun inside() { if (app.page == "livetv") return enter(); if (nest.width > 0 && !nest.start0() && bar != "none") menu() else if (o.str("layout") == "discover") look(nest.at ?: "") }
  private var next = ""
  private val peek = Runnable { if (next in PAGES && next != app.page) page(next, false) }
  /** Its page with every entry of the menu the highlight comes to: at once where it's ready, else right after the highlight is there. */
  private fun preview(id: String) {
    next = id; ui.removeCallbacks(peek)
    if (id !in PAGES || id == app.page) { nest.shell(); return }
    if (id == "livetv" && still != null || app.parts[id]?.look == Look.turn) page(id, false) else { nest.shell(); ui.postDelayed(peek, 24) }
  }
  /** Pages nobody looks at are worked out while nothing else happens, one at a time, so that they're there when the menu comes to them. */
  private val ahead = object : Runnable { override fun run() {
    var wait = 700L
    if (shown && Bridge.mainResumed && app.sheets.isEmpty() && app.splash == null && nest.width > 0 && nest.rests(1200) && bar != "none") {
      val old = System.currentTimeMillis() / 60000
      val id = ORDER.firstOrNull { it != app.page && (Kids.pages(o)?.contains(it) != false) && (it != "games" || o.num("uiScale", 100.0) <= 112) && !(app.page == "games" && o.num("uiScale", 100.0) > 112) && (if (it == "livetv") still == null || stale else app.parts[it]?.look != Look.turn || made[it] != old) }
      if (id == "quran" && Book.now == null) { if (!book) { book = true; app.work { Book.load(act); { made.remove("quran"); app.parts.remove("quran") } } }; made[id] = old }
      else if (id != null) { made[id] = old; if (id == "livetv") { if (still == null || stale) stand(true) } else { val (r, e) = Shell.ahead(app, id); nest.ahead(r, e) }; wait = 350 } else wait = 3000
    }
    ui.postDelayed(this, wait)
  } }
  private var book = false; private val made = HashMap<String, Long>(); private val ORDER = listOf("home", "livetv", "apps", "prayer", "games", "quran", "search", "news", "cameras", "settings")
  private fun leaving(e: El, way: Int): Boolean {
    if (!e.bar || way != (if (bar == "top") 3 else if (o.words.rtl) 0 else 2)) return false
    val id = e.key.removePrefix("menu:")
    if (id in PAGES) go(id, "") else { app.menu = false; app.menuAt = ""; nest.shell(); nest.ready(); inside() }
    return true
  }
  private fun menu() { wait.hide(); app.menu = true; app.menuAt = app.page; nest.shell(); nest.ready(); nest.focus("menu:${app.page}", tell = false) }
  private var down = false; private var long = false; private var eaten = -1; private val LOUD = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)
  /** Nobody has pressed anything yet: the highlight goes to the first app once those are there. */
  private var fresh0 = true
  fun key(e: KeyEvent): Boolean {
    fresh0 = false; brain.touched(); nest.touched()
    val fresh = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0; val dark = app.sheets.lastOrNull()?.any == true
    if (dark) { if (e.keyCode in LOUD) return false; if (fresh) { shut(app.sheets.last()); eaten = e.keyCode }; return true }
    if (eaten == e.keyCode) { if (e.action == KeyEvent.ACTION_UP) eaten = -1; return true }
    if (app.splash != null) { if (e.action == KeyEvent.ACTION_DOWN && (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE)) unsplash.run(); return true }
    app.sheets.lastOrNull()?.let { s ->
      (s as? Reader)?.touched()
      if (s.whole || s.keys) { if (e.keyCode in LOUD) return false; if (e.action == KeyEvent.ACTION_DOWN && (e.repeatCount == 0 || e.keyCode in 19..22) && s.key(app, e.keyCode)) return true }
      // A real keyboard types.
      if (e.keyCode == KeyEvent.KEYCODE_DEL) { if (e.action == KeyEvent.ACTION_DOWN) s.erase(app); return true }
      if (e.keyCode == KeyEvent.KEYCODE_ENTER && s.enter(app)) return true
      val c = if (e.isCtrlPressed || e.isAltPressed) 0 else e.unicodeChar
      if (c >= 32 && e.action == KeyEvent.ACTION_DOWN && e.keyCode != KeyEvent.KEYCODE_ENTER && s.typed(app, c.toChar().toString())) return true
    }
    if (app.page == "jellyfin" && app.sheets.isEmpty()) { if (e.keyCode == KeyEvent.KEYCODE_DEL && app.cinema.erase()) return true; val c = if (e.isCtrlPressed || e.isAltPressed) 0 else e.unicodeChar; if (c >= 32 && e.action == KeyEvent.ACTION_DOWN && e.keyCode != KeyEvent.KEYCODE_ENTER && app.cinema.typing(c.toChar().toString())) return true }
    if (app.page == "search" && app.sheets.isEmpty() && !app.menu) {
      if (e.keyCode == KeyEvent.KEYCODE_DEL && app.seek.text.isNotEmpty()) { if (e.action == KeyEvent.ACTION_DOWN) app.seek.erase(); return true }
      val c = if (e.isCtrlPressed || e.isAltPressed) 0 else e.unicodeChar
      if (c >= 32 && (c != 32 || app.seek.text.isNotEmpty())) { if (e.action == KeyEvent.ACTION_DOWN) app.seek.type(c.toChar().toString()); return true }
    }
    if (app.page == "home" && app.sheets.isEmpty() && SimpleHome.on(o)) { val n = if (e.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) e.keyCode - KeyEvent.KEYCODE_0 else if (e.keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) e.keyCode - KeyEvent.KEYCODE_NUMPAD_0 else -1; if (n >= 0) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) SimpleHome.digit(app, '0' + n); return true } }
    val k = e.keyCode; val press = e.action == KeyEvent.ACTION_DOWN
    if (app.page == "home" && app.sheets.isEmpty() && !SimpleHome.on(o) && fresh && (k in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 || k in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9)) { app.fun_.digit('0' + if (k >= KeyEvent.KEYCODE_NUMPAD_0) k - KeyEvent.KEYCODE_NUMPAD_0 else k - KeyEvent.KEYCODE_0); return true }
    if ((app.page == "jellyfin" || app.page == "games") && !app.menu && press && Pages.key(app, k)) return true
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
    app.sheets.lastOrNull()?.let { if (!it.back(app)) shut(it); return }
    if (app.menu) { if (app.page == "home") { app.menu = false; app.menuAt = ""; nest.shell(); nest.ready(); inside() } else go("home", "") }
    else if (Pages.back(app)) return
    else if (app.page == "settings" && SettingsPage.back(app, nest.at) != null) nest.focus(SettingsPage.back(app, nest.at))
    else if (app.page == "home" && nest.away()) inside()
    else if (bar != "none") menu() else if (app.page != "home") go("home", "")
  }

  companion object {
    val PAGES = setOf("home", "prayer", "apps", "news", "livetv", "settings", "quran", "cameras", "search", "games", "jellyfin")
    @Volatile var view: Host? = null
    private fun notes(c: Context) = c.getSharedPreferences("nest", 0)
    /** It stopped the app twice in a row while it was in front: it rests until it's switched on again. */
    fun tired(c: Context) = notes(c).getInt("tries", 0) >= 2
    fun rested(c: Context) = notes(c).edit().putInt("tries", 0).apply()
    /** Falcon Mode is switched on. (4.1.0 had a switch of its own for these.) */
    fun wanted(q: JSONObject): Boolean { val e = q.optJSONObject("experimental"); return if (e?.opt("falcon") is Boolean) e.getBoolean("falcon") else e?.optBoolean("nest") == true || q.optJSONObject("iptv")?.optBoolean("native") == true }
    /** Before anything else: is this one in charge? The Rust side looks for this file, and then makes no web view (lib.rs). */
    fun decide(act: MainActivity): Boolean {
      val on = try { wanted(JSONObject(File(act.dataDir(), "config.json").readText())) } catch (_: Exception) { false } && !tired(act)
      val f = File(act.dataDir(), "falcon.on"); try { if (on) f.writeText("1") else f.delete() } catch (_: Exception) {}
      return on
    }
    /** Closes YousufOS and opens it again. */
    fun restart(act: android.app.Activity) { act.startActivity(Intent.makeRestartActivityTask(android.content.ComponentName(act, MainActivity::class.java))); Runtime.getRuntime().exit(0) }
    fun make(act: MainActivity): Host? {
      view?.let { if (it.act === act) return it }
      notes(act).edit().putInt("tries", notes(act).getInt("tries", 0) + 1).commit()
      return try {
        Host(act).also {
          act.setContentView(it, ViewGroup.LayoutParams(-1, -1)); view = it; it.begin()
          // It got through its first half minute: all is well.
          it.ui.postDelayed({ rested(act.applicationContext) }, 30000)
        }
      } catch (e: Throwable) { android.util.Log.e("YousufOS", "falcon", e); null }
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
  private var list = listOf<Walls.Photo>(); private var at = 0; private var every = 60000L
  private var pic: Bitmap? = null; private var old: Bitmap? = null; private var soft: Bitmap? = null; private var since = 0L
  private var home = true; private var deep = 0f; private var from = 0f; private var turn = 0L
  private val p = Paint(Paint.FILTER_BITMAP_FLAG); private val work = Executors.newSingleThreadExecutor()
  private val next = object : Runnable { override fun run() { if (list.size > 1) { at++; load() }; postDelayed(this, every) } }

  fun show(o: Store, l0: List<Walls.Photo>, page: String) {
    drawn = null; val l = l0.shuffled()
    if (l0.map { it.src }.toSet() != list.map { it.src }.toSet()) { list = l; at = 0; last = ""; load() }
    every = o.num("backgrounds.interval", 60.0).coerceAtLeast(10.0).toLong() * 1000
    removeCallbacks(next); postDelayed(next, every); page(page)
  }
  /** The drawn sky instead of a photo; again every minute. */
  private var drawn: App? = null
  fun sky(a: App) { removeCallbacks(next); val first = drawn == null; drawn = a; list = emptyList(); last = "sky"; page(a.page); work.execute { try { val b = Sky.paint(a, 1920, 1080); val s = blurred(b); b.prepareToDraw(); s.prepareToDraw(); post { if (drawn != null) { old = if (first) pic else null; pic = b; soft = s; since = if (first) SystemClock.uptimeMillis() else 0; invalidate(); now(null) } } } catch (_: Throwable) {} } }
  private fun blurred(b: Bitmap) = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 96, 54, true), 24, 14, true).let { Bitmap.createScaledBitmap(it, 96, 54, true) }
  fun stop() = removeCallbacks(next)
  /** Painted once elsewhere, as it is when nothing moves any more. */
  fun picture(c: Canvas) { turn = 0; if (SystemClock.uptimeMillis() - since > 1200) since = 0; onDraw(c) }
  /** Told which one shows. */
  var now: (Pair<String, String>?) -> Unit = {}
  private var last = ""
  fun page(p: String) { val h = p == "home"; if (h == home) return; home = h; from = deep; turn = SystemClock.uptimeMillis(); invalidate() }
  private fun load() {
    val q = list.getOrNull(at % maxOf(1, list.size)) ?: return; if (q.src == last) return
    last = q.src
    work.execute { try {
      // (A photo from the internet that doesn't come: the next one, or at least one of our own.)
      val b = Pics.read(q.src, 1920, 1080) ?: return@execute post { if (last == q.src && pic == null && ++missed < 6) { at++; load() } }.let {}
      val s = blurred(b); b.prepareToDraw(); s.prepareToDraw()
      post { missed = 0; old = pic; pic = b; soft = s; since = SystemClock.uptimeMillis(); invalidate(); now(q.title to q.credit) }
    } catch (_: Throwable) {} }
  }
  private var missed = 0
  override fun onDetachedFromWindow() { removeCallbacks(next); super.onDetachedFromWindow() }
  private val r = RectF()
  override fun onDraw(c: Canvas) {
    val t = SystemClock.uptimeMillis()
    r.set(0f, 0f, width.toFloat(), height.toFloat())
    if (pic == null || since > 0 && t - since < 1200) c.drawColor(Look.canvas)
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

/** Where the wallpapers come from: YousufOS's own of the UAE, a country, the world (Wikimedia Commons), or one's own folder. */
object Walls {
  class Photo(val src: String, val title: String, val credit: String, val night: Boolean, val city: String = "")
  private var world: JSONObject? = null
  /** One's own folder of pictures. */
  fun own(o: Store): List<String> { val home = android.os.Environment.getExternalStorageDirectory(); val d = o.str("backgrounds.customDir").ifEmpty { "~/Pictures/YousufOS" }; val f = File(if (d.startsWith("~")) home.path + d.substring(1) else d); return f.listFiles()?.filter { it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "avif") }?.map { it.path }?.sorted() ?: emptyList() }
  private fun ours(o: Store) = o.list("walls").objects().map { it.optString("category") to Photo(it.optString("src"), it.optString("title"), "", it.optBoolean("night")) }
  fun own0(o: Store, night: Boolean, custom: Boolean = false): List<Photo> {
    val c = o.str("backgrounds.collection").ifEmpty { "all" }; val mine = if (custom || c == "all") own(o).map { Photo(it, File(it).nameWithoutExtension, "", false) } else emptyList(); val all = ours(o)
    val pool = (if (custom) mine else if (c == "all" || c == "custom") all.map { it.second } + mine else all.filter { it.first == c }.map { it.second }).ifEmpty { all.map { it.second } }; return pool.filter { it.night == night }.ifEmpty { pool }
  }
  private fun url(u: String): String { val f = u.substringAfterLast('/'); val n = try { java.net.URLDecoder.decode(f.replace("+", "%2B"), "UTF-8").toByteArray().size } catch (_: Exception) { f.length }; return "https://thumb.wikimedia.org/wikipedia/commons/thumb/$u/1920px-${if (n > 160) "thumbnail.${f.substringAfterLast('.').lowercase()}" else f}" }
  /** The same order all day, a new one every day. */
  private fun <T> mixed(l: List<T>, seed: Long): List<T> { val out = ArrayList(l); var s = seed; for (i in out.size - 1 downTo 1) { s = (s * 9301 + 49297) % 233280; val j = (s / 233280.0 * (i + 1)).toInt(); val x = out[i]; out[i] = out[j]; out[j] = x }; return out }
  private fun of(w: JSONObject, country: String, city: String, night: Boolean, day: Long): List<Photo> {
    val l = w.optJSONArray(country)?.objects()?.map { Photo(url(it.optString("u")), it.optString("t"), "${it.optString("a")} · ${it.optString("l")}", it.optInt("n") == 1, it.optString("c")) } ?: return emptyList(); val here = if (city.isEmpty()) emptyList() else l.filter { it.city.equals(city, true) || it.title.contains(city, true) }
    var pool = if (here.size >= 3) here else here + mixed(l - here.toSet(), day); val dark = pool.filter { it.night }; if (night && dark.size >= 3) pool = dark else if (!night && pool.size - dark.size >= 3) pool = pool.filter { !it.night }; return if (here.size >= 3) mixed(pool, day) else pool
  }
  fun list(c: Context, o: Store, night: Boolean): List<Photo> {
    val from = o.str("backgrounds.source").ifEmpty { if (o.str("backgrounds.collection") == "custom") "custom" else if (o.on("backgrounds.local")) "local" else "builtin" }; val plain = own0(o, night, from == "custom"); if (from !in setOf("local", "world", "country", "countries")) return plain
    val w = world ?: JSONObject(c.assets.open("world.json").use { it.readBytes().decodeToString() }).also { world = it }; val day = System.currentTimeMillis() / 86400000; val land = if (from == "country") o.str("backgrounds.country").ifEmpty { o.str("location.country") } else o.str("location.country")
    val l = if (from == "local" || from == "country") of(w, land, if (from == "local") o.str("location.city") else "", night, day) + if (land == "AE") plain else emptyList() else { val codes = mixed((if (from == "countries") o.arr("backgrounds.countries").strings() else emptyList()).ifEmpty { w.keys().asSequence().toList() }.filter { (w.optJSONArray(it)?.length() ?: 0) > 0 }, day + 7); val each = maxOf(2, (80 + codes.size - 1) / maxOf(1, codes.size)); val a = codes.map { of(w, it, "", night, day).take(each) }; (0 until each).flatMap { i -> a.mapNotNull { it.getOrNull(i) } }.take(80) }
    return l.ifEmpty { plain }
  }
}

/** What the pages with a life of their own do with the remote. */
object Pages {
  fun key(a: App, k: Int): Boolean = if (a.page == "jellyfin") a.cinema.key(k) else false
  fun back(a: App): Boolean = if (a.page == "jellyfin") a.cinema.back() else false
}
