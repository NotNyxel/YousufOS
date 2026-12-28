package com.nyxel.yousufos.nest

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** The Qur'an: the text that comes with YousufOS, the translations and tafsir fetched to the TV, and where everything is. */
class Book private constructor(j: JSONObject) {
  class Surah(val n: Int, val ar: String, val en: String, val meaning: String, val medinan: Boolean, val count: Int, val start: Int)
  val surahs: List<Surah>; val text: Array<String>; val juz = IntArray(TOTAL); val page = IntArray(TOTAL); val sajda = BooleanArray(TOTAL)
  private val of = IntArray(TOTAL); val pageStart = IntArray(PAGES + 1) { -1 }; val juzStart = IntArray(30) { -1 }; val bismillah: String = j.getJSONObject("meta").getString("bismillah")
  init {
    var at = 0; val s = j.getJSONArray("surahs"); val a = j.getJSONArray("ayahs")
    surahs = List(s.length()) { i -> val q = s.getJSONArray(i); Surah(q.getInt(0), q.getString(1), q.getString(2), q.getString(3), q.getInt(4) != 0, q.getInt(5), at).also { for (k in at until at + it.count) of[k] = i; at += it.count } }
    text = Array(TOTAL) { i -> val q = a.getJSONArray(i); juz[i] = q.getInt(1); page[i] = q.getInt(2); sajda[i] = q.optInt(4) != 0 || q.optBoolean(4); if (pageStart[page[i] - 1] < 0) pageStart[page[i] - 1] = i; if (juzStart[juz[i] - 1] < 0) juzStart[juz[i] - 1] = i; q.getString(0) }
    pageStart[PAGES] = TOTAL
  }
  fun surah(i: Int) = surahs[of[i]]
  fun ayah(i: Int) = i - surah(i).start + 1
  /** "Al-Baqara 2:255". */
  fun name(i: Int, ar: Boolean) = surah(i).let { "${if (ar) it.ar else it.en} ${it.n}:${i - it.start + 1}" }
  companion object {
    const val TOTAL = 6236; const val PAGES = 604; const val OWN = "en.sahih"
    @Volatile var now: Book? = null; private set
    /** Read once; not on the drawing thread. */
    @Synchronized fun load(c: Context): Book = now ?: Book(JSONObject(c.assets.open("quran/quran.json").use { it.readBytes().decodeToString() })).also { now = it }
    fun digits(n: Int) = "$n".map { '\u0660' + (it - '0') }.joinToString("")
    private val texts = ConcurrentHashMap<String, Array<String>>()
    fun dir(c: Context) = File(c.dataDir(), "quran")
    private fun file(c: Context, id: String) = File(File(dir(c), "text"), "$id.json")
    /** A translation or tafsir, one text for each verse; null: it isn't on this TV. */
    fun words(id: String): Array<String>? = texts[id]
    fun read(c: Context, id: String): Array<String>? = texts[id] ?: try { val s = if (id == OWN) c.assets.open("quran/$OWN.json").use { it.readBytes().decodeToString() } else file(c, id).readText(); JSONArray(s).let { l -> Array(l.length()) { l.getString(it) } }.takeIf { it.size == TOTAL }?.also { texts[id] = it } } catch (_: Exception) { null }
    fun fetch(c: Context, id: String): Array<String> {
      val l = JSONObject(Net.get("https://api.alquran.cloud/v1/quran/$id", 60000)).getJSONObject("data").getJSONArray("surahs").objects().flatMap { s -> s.getJSONArray("ayahs").objects().map { it.optString("text").replace("\ufeff", "").trim() } }
      if (l.size != TOTAL) throw java.io.IOException("incomplete text")
      val f = file(c, id); f.parentFile?.mkdirs(); File(f.path + ".part").let { it.writeText(JSONArray(l).toString()); it.renameTo(f) }
      return l.toTypedArray().also { texts[id] = it }
    }
    fun forget(c: Context, id: String) { texts.remove(id); file(c, id).delete() }
    fun kept(c: Context): List<String> = File(dir(c), "text").list()?.filter { it.endsWith(".json") }?.map { it.removeSuffix(".json") } ?: emptyList()
  }
}

/** Who recites; [stream]: how good while there's internet, [save]: smaller files for keeping. */
class Reciter(val id: String, val en: String, val ar: String, val stream: Int, val save: Int, val hours: Int, val translation: Boolean) {
  fun size(): Long = (save * 1000L / 8) * hours * 3600
  companion object {
    var all: List<Reciter> = emptyList(); private set
    fun load(o: Store) { if (all.isEmpty()) all = o.list("reciters").objects().map { Reciter(it.getString("id"), it.getString("en"), it.getString("ar"), it.getInt("stream"), it.getInt("save"), it.optInt("hours", 32), it.optBoolean("translation")) } }
    fun of(id: String) = all.firstOrNull { it.id == id } ?: all[0]
  }
}

/** A recitation, verse after verse, so that the reader can light up the one being recited. It goes on when the Qur'an page is left. */
class Recite(private val ctx: Context) {
  private class Step(val i: Int, val basmala: Boolean, val times: Int)
  var active = false; private set; var playing = false; private set; var loading = false; private set
  var index = -1; private set; var from = 0; private set; var to = 0; private set; var who = ""; private set; var basmala = false; private set
  /** "": all is well; "offline"; "failed". */
  var error = ""; private set
  private var times = 1; private var next: Step? = null; private var p: ExoPlayer? = null
  var changed: () -> Unit = {}

  private fun url(n: Int): Uri { val r = Reciter.of(who); val f = File(Book.dir(ctx), "audio/${r.id}/$n.mp3"); return if (f.exists()) Uri.fromFile(f) else Uri.parse("$CDN/${r.stream}/${r.id}/$n.mp3") }
  private fun item(s: Step) = MediaItem.fromUri(url(if (s.basmala) 1 else s.i + 1))
  /** The basmala is recited before the first verse of a surah (it's verse 1 of Al-Fatihah; At-Tawbah has none). */
  private fun begin(i: Int, times: Int) = Step(i, times == 0 && Book.now!!.let { b -> val s = b.surah(i); s.start == i && s.n != 1 && s.n != 9 }, times)
  private fun after(s: Step): Step? = if (s.basmala) Step(s.i, false, 0) else if (s.times + 1 < times) Step(s.i, false, s.times + 1) else if (s.i < to) begin(s.i + 1, 0) else null
  private fun player() = p ?: ExoPlayer.Builder(ctx).build().also { x ->
    p = x; x.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
    x.addListener(object : Player.Listener {
      override fun onIsPlayingChanged(on: Boolean) { playing = on; if (on) { loading = false; error = "" }; changed() }
      override fun onPlaybackStateChanged(s: Int) { loading = s == Player.STATE_BUFFERING; if (s == Player.STATE_ENDED && active) stop() else changed() }
      override fun onMediaItemTransition(m: MediaItem?, why: Int) { if (why == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) next?.let { on(it) } }
      override fun onPlayerError(e: PlaybackException) { if (!active) return; loading = false; error = if (e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED) "offline" else "failed"; changed() }
    })
  }
  private fun on(s: Step) { index = s.i; basmala = s.basmala; next = after(s)?.also { player().addMediaItem(item(it)) }; changed() }
  private fun at(s: Step) { val x = player(); x.setMediaItem(item(s)); loading = true; error = ""; on(s); x.prepare(); x.play() }
  fun play(from: Int, to: Int = Book.TOTAL - 1, at: Int = from, who: String, times: Int = 1) { active = true; this.from = from; this.to = to; this.who = who; this.times = times; at(begin(at, 0)) }
  fun toggle() { val x = p ?: return; if (!active) return; if (error.isNotEmpty()) at(begin(index, 0)) else if (x.isPlaying) x.pause() else x.play() }
  fun pause() { p?.pause() }
  fun step(d: Int) { if (active) at(begin((index + d).coerceIn(from, to), 0)) }
  fun stop() { active = false; playing = false; loading = false; index = -1; error = ""; basmala = false; next = null; p?.stop(); p?.clearMediaItems(); changed() }
  fun close() { p?.release(); p = null }
  private companion object { const val CDN = "https://cdn.islamic.network/quran/audio" }
}

/** What's kept on the TV for reading and listening without internet, and fetching more of it. */
class Kept(private val ctx: Context) {
  class State(val label: String, var done: Int = 0, var total: Int = 0, var failed: Int = 0, var state: String = "running", @Volatile var stop: Boolean = false)
  @Volatile var texts: List<String> = emptyList(); @Volatile var audio: Map<String, Pair<Int, Long>> = emptyMap()
  val going = ConcurrentHashMap<String, State>(); val busy = ConcurrentHashMap<String, String>()
  /** Every translation and tafsir there is. */
  @Volatile var catalog: List<JSONObject> = SUGGESTED.map { JSONObject(it) }
  var changed: () -> Unit = {}
  private val ui = Handler(Looper.getMainLooper()); private val look = Executors.newSingleThreadExecutor(); private val work = Executors.newCachedThreadPool()
  private fun say() { ui.post { changed() } }
  fun refresh() = look.execute {
    texts = Book.kept(ctx)
    audio = File(Book.dir(ctx), "audio").listFiles()?.filter { it.isDirectory }?.associate { d -> val l = d.listFiles { f -> f.name.endsWith(".mp3") } ?: emptyArray(); d.name to (l.size to l.sumOf { it.length() }) } ?: emptyMap()
    say()
  }
  fun more() = look.execute {
    try { val l = JSONObject(Net.text(ctx, "https://api.alquran.cloud/v1/edition?format=text", 24 * 7) ?: return@execute).getJSONArray("data").objects().filter { it.optString("type") == "translation" || it.optString("type") == "tafsir" }
      if (l.isNotEmpty()) { catalog = l.map { JSONObject().put("id", it.optString("identifier")).put("lang", it.optString("language")).put("name", it.optString("name")).put("en", it.optString("englishName")).put("type", it.optString("type")) }; say() } } catch (_: Exception) {}
  }
  fun text(id: String, then: (String) -> Unit) { busy[id] = "…"; say(); work.execute { val bad = try { Book.fetch(ctx, id); "" } catch (e: Exception) { e.message ?: "$e" }; if (bad.isEmpty()) busy.remove(id) else busy[id] = bad; refresh(); ui.post { then(bad) } } }
  fun forget(id: String) = look.execute { Book.forget(ctx, id); refresh() }
  /** Verses [from]..[to] of a reciter that aren't here yet. */
  fun audio(r: Reciter, from: Int, to: Int, label: String) {
    if (going[r.id]?.state == "running") return
    val s = State(label); going[r.id] = s; say()
    work.execute {
      val d = File(Book.dir(ctx), "audio/${r.id}").apply { mkdirs() }; val l = (from + 1..to + 1).filter { !File(d, "$it.mp3").exists() }; s.total = l.size; say()
      for (n in l) {
        if (s.stop) { s.state = "stopped"; break }
        var ok = false
        for (k in 0..2) try {
          val c = java.net.URL("https://cdn.islamic.network/quran/audio/${r.save}/${r.id}/$n.mp3").openConnection() as java.net.HttpURLConnection; c.connectTimeout = 15000; c.readTimeout = 60000
          if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
          val f = File(d, "$n.mp3.part"); c.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } }; ok = f.renameTo(File(d, "$n.mp3")); if (ok) break
        } catch (_: Exception) { Thread.sleep(1500) }
        if (ok) s.done++ else { s.failed++; if (s.failed >= 20 && s.done == 0) { s.state = "failed"; break } }
        if ((s.done + s.failed) % 10 == 0) say()
      }
      if (s.state == "running") s.state = if (s.failed > 0) "partial" else "done"
      refresh()
    }
  }
  fun drop(id: String) = look.execute { File(Book.dir(ctx), "audio/$id").deleteRecursively(); going.remove(id); refresh() }
  fun close() { going.values.forEach { it.stop = true }; look.shutdown(); work.shutdown() }
  companion object {
    fun mb(b: Long) = if (b >= 1_000_000_000) "%.1f GB".format(java.util.Locale.US, b / 1e9) else "${maxOf(1, Math.round(b / 1e6))} MB"
    private val SUGGESTED = listOf("""{"id":"en.sahih","lang":"en","en":"Sahih International","type":"translation"}""", """{"id":"ar.muyassar","lang":"ar","en":"Tafsir al-Muyassar","name":"التفسير الميسر","type":"tafsir"}""", """{"id":"ar.jalalayn","lang":"ar","en":"Tafsir al-Jalalayn","name":"تفسير الجلالين","type":"tafsir"}""", """{"id":"en.pickthall","lang":"en","en":"Pickthall","type":"translation"}""", """{"id":"ur.jalandhry","lang":"ur","en":"Jalandhry","type":"translation"}""", """{"id":"id.indonesian","lang":"id","en":"Bahasa Indonesia","type":"translation"}""", """{"id":"fr.hamidullah","lang":"fr","en":"Hamidullah","type":"translation"}""", """{"id":"tr.diyanet","lang":"tr","en":"Diyanet İşleri","type":"translation"}""")
  }
}

/** The Qur'an's own page: the surahs, the juz, the bookmarks and what's kept on the TV. */
object QuranPage {
  private val TABS = listOf("surahs" to "Surahs", "juz" to "Juz", "bookmarks" to "Bookmarks", "downloads" to "Downloads")
  private const val CARD = "glass rounded-[1.2rem] text-start focus:ring-[0.2rem] focus:ring-ink"
  var part = "surahs"
  fun build(e: El, a: App) = with(e) {
    val t = a.t; val o = a.o; val ar = t.lang == "ar"; val q = Book.now; val r = Reciter.of(o.str("quran.reciter")); val last = (o.get("quran.last") as? Number)?.toInt()?.takeIf { it in 0 until Book.TOTAL }
    if (q == null) { text("${t("Loading")}…", "p-[9rem] text-[1.3rem] text-ink-dim"); return@with }
    box("flex h-full flex-col ps-[9rem] pe-[4rem] pt-[3.6rem]") {
      box("flex items-end justify-between gap-[2rem]") {
        box { text(t("The Noble Qur'an"), "text-[1rem] font-semibold uppercase tracking-[0.2em] text-accent"); box("flex") { text("القرآن الكريم", "arabic mt-[0.2rem] text-[3rem] font-bold leading-tight") } }
        box("flex gap-[1rem]") {
          val pill = "focus-row glass flex items-center gap-[0.8rem] rounded-full px-[1.6rem] py-[0.9rem] text-[1.1rem] font-semibold"
          if (last != null) button("continue", pill, { a.read(last, false) }) { first = true; icon("i:book-open", "h-[1.3rem] w-[1.3rem] text-accent"); text("${t("Continue reading")} · ${if (ar) "${q.surah(last).ar} ${Book.digits(q.ayah(last))}" else q.name(last, false)}", "whitespace-nowrap") }
          button("listen", pill, { a.read(last ?: 0, true) }) { icon("i:headphones", "h-[1.3rem] w-[1.3rem] text-accent"); text("${t("Listen")} · ${if (ar) r.ar else r.en}", "whitespace-nowrap") }
        }
      }
      box("mt-[1.6rem] flex items-center gap-[0.8rem]") {
        for ((id, l) in TABS) button("tab:$id", "focus-row rounded-full px-[1.4rem] py-[0.6rem] text-[1.1rem] font-semibold ${if (part == id) "bg-accent text-on-accent" else "glass text-ink-dim"}", { to(a, id) }) { among = part == id; onFocus = { to(a, id) }; text(t(l), "whitespace-nowrap") }
        val have = a.kept.audio[r.id]?.first ?: 0
        if (have < Book.TOTAL && part != "downloads") button("offline", "focus-row ms-auto flex items-center gap-[0.6rem] rounded-full px-[1.2rem] py-[0.6rem] text-[1rem] text-ink-dim", { to(a, "downloads"); a.focus("tab:downloads") }) { icon("i:wifi-off", "h-[1.2rem] w-[1.2rem] text-accent"); text(t("Download {name} to listen without internet", "name" to if (ar) r.ar else r.en), "whitespace-nowrap") }
      }
      box("-mx-[1rem] mt-[0.6rem] min-h-0 flex-1 overflow-y-auto pb-[4rem] pe-[1.5rem] ps-[1rem] pt-[0.8rem]") { key = "quran:$part"
        when (part) {
          "surahs" -> box("grid grid-cols-4 gap-[1rem]") { for (s in q.surahs) button("s:${s.n}", "$CARD flex items-center gap-[1rem] px-[1.2rem] py-[1rem] focus:scale-[1.04]", { a.read(s.start, false) }) {
            first = last == null && s.n == 1
            box("flex h-[2.8rem] w-[2.8rem] shrink-0 items-center justify-center rounded-[0.8rem] bg-accent/15") { text("${s.n}", "tabular text-[1.1rem] font-bold text-accent") }
            box("min-w-0 flex-1") { text(if (ar) "سورة ${s.ar}" else s.en, "truncate text-[1.15rem] font-bold"); text(if (ar) "${Book.digits(s.count)} آية" else "${s.meaning} · ${t("{n} verses", "n" to s.count)}", "truncate text-[0.9rem] text-ink-faint") }
            text(s.ar, "mushaf shrink-0 text-[1.5rem] text-ink-dim")
          } }
          "juz" -> box("grid grid-cols-6 gap-[1rem]") { for ((j, i) in q.juzStart.withIndex()) button("j:$j", "$CARD flex flex-col px-[1.2rem] py-[1rem] focus:scale-[1.05]", { a.read(i, false) }) {
            text(t("Juz {n}", "n" to j + 1), "text-[0.85rem] font-semibold uppercase tracking-[0.15em] text-accent"); text(if (ar) q.surah(i).ar else q.surah(i).en, "mt-[0.4rem] truncate text-[1.1rem] font-bold"); text("${q.surah(i).n}:${q.ayah(i)} · ${t("page {n}", "n" to q.page[i])}", "text-[0.9rem] text-ink-faint")
          } }
          "bookmarks" -> { val l = marks(o).sorted()
            if (l.isEmpty()) box("glass flex items-center gap-[1rem] rounded-[1.2rem] p-[1.6rem] text-[1.1rem] text-ink-dim") { icon("i:bookmark", "h-[1.4rem] w-[1.4rem]"); text(t("No bookmarks yet. While reading, press OK on a verse and choose “Bookmark”.")) }
            box("flex flex-col gap-[0.8rem]") { for (i in l) button("b:$i", "$CARD flex items-center gap-[1.4rem] px-[1.4rem] py-[1rem] focus:scale-[1.02]", { a.read(i, false) }) { icon("i:play", "h-[1.2rem] w-[1.2rem] shrink-0 text-accent"); text(q.name(i, ar), "w-[14rem] shrink-0 text-[1.1rem] font-bold"); text(q.text[i], "mushaf min-w-0 flex-1 truncate text-[1.4rem]") } } }
          else -> downloads(a)
        }
      }
    }
  }.let {}
  private fun to(a: App, id: String) { if (part != id) { part = id; if (id == "downloads") { a.kept.refresh(); a.kept.more() }; a.again() } }
  fun marks(o: Store): List<Int> = o.arr("quran.bookmarks").let { l -> List(l.length()) { l.getInt(it) } }

  private fun El.heading(s: String, first: Boolean = false) = text(s, "${if (first) "" else "mt-[1.4rem]"} text-[0.95rem] font-bold uppercase tracking-[0.18em] text-ink-faint")
  private fun El.used(a: App) = text(a.t("In use"), "shrink-0 rounded-full bg-accent/20 px-[0.7rem] py-[0.1rem] text-[0.8rem] font-bold uppercase tracking-wider text-accent")
  private fun El.press(a: App, k: String, label: String, icon: String, main: Boolean = false, twice: Boolean = false, act: () -> Unit) = button(k, "focus-row flex shrink-0 items-center gap-[0.5rem] rounded-full px-[1.1rem] py-[0.6rem] text-[1rem] font-semibold ${if (main) "bg-accent text-on-accent" else if (a.armed == k) "bg-red-500/80 text-white" else "glass"}", { if (twice && a.armed != k) a.arm(k) else { a.armed = ""; act() } }) { icon(icon, "h-[1.1rem] w-[1.1rem]"); text(if (a.armed == k) a.t("Press OK again to confirm") else label, "whitespace-nowrap") }
  private fun El.downloads(a: App) = box("flex flex-col gap-[0.6rem]") {
    val t = a.t; val o = a.o; val ar = t.lang == "ar"; val d = a.kept
    heading(t("Recitations"), true); text(t("Download a reciter to listen without internet. You can also download a single surah from the reader."), "mb-[0.4rem] text-[1rem] text-ink-faint")
    for (r in Reciter.all) {
      val (count, bytes) = d.audio[r.id] ?: (0 to 0L); val p = d.going[r.id]; val running = p?.state == "running"; val full = count >= Book.TOTAL; val chosen = Reciter.of(o.str("quran.reciter")).id == r.id
      box("glass flex items-center gap-[1.2rem] rounded-[1.2rem] px-[1.4rem] py-[0.9rem]") { line = "r:${r.id}"
        box("min-w-0 flex-1") {
          box("flex items-center gap-[0.8rem] text-[1.15rem] font-bold") { text(if (ar) r.ar else r.en); if (chosen) used(a) }
          text((if (running) t("Downloading {label}: {done} of {total} verses", "label" to p!!.label.ifEmpty { t("the whole Qur'an") }, "done" to p.done, "total" to if (p.total > 0) p.total else "…") else if (full) t("Whole Qur'an on this TV · {size}", "size" to Kept.mb(bytes)) else if (count > 0) t("{n} verses on this TV · {size}", "n" to count, "size" to Kept.mb(bytes)) else t("Whole Qur'an about {size}", "size" to Kept.mb(r.size()))) + (if (p?.state == "partial") " · ${t("{n} couldn't be downloaded; try again", "n" to p.failed)}" else if (p?.state == "failed") " · ${t("Download failed")}" else ""), "text-[0.95rem] text-ink-faint")
          if (running && p!!.total > 0) box("mt-[0.5rem] h-[0.35rem] overflow-hidden rounded-full bg-current/15") { box("h-full bg-accent w-[${100f * p.done / p.total}%]") }
        }
        if (!chosen) press(a, "use:${r.id}", t("Use"), "i:check") { o.set("quran.reciter", r.id) }
        if (running) press(a, "get:${r.id}", t("Stop"), "i:x") { p!!.stop = true } else if (!full) press(a, "get:${r.id}", t(if (count > 0) "Download the rest" else "Download all"), "i:download", main = true) { d.audio(r, 0, Book.TOTAL - 1, "") }
        if (count > 0 && !running) press(a, "del:${r.id}", t("Delete"), "i:trash-2", twice = true) { d.drop(r.id) }
      }
    }
    fun lang(c: String) = java.util.Locale(c).getDisplayLanguage(t.locale).ifEmpty { c }
    val abc = java.text.Collator.getInstance(t.locale); fun rank(x: JSONObject) = when (x.optString("lang")) { t.lang -> 0; "en" -> 1; "ar" -> 2; else -> 3 }
    val all = d.catalog.map { it to lang(it.optString("lang")) }.sortedWith(Comparator { x, y -> (rank(x.first) - rank(y.first)).let { if (it != 0) it else abc.compare(x.second, y.second).let { c -> if (c != 0) c else abc.compare(x.first.optString("en"), y.first.optString("en")) } } })
    for ((kind, l) in listOf("tafsir" to "Tafsir", "translation" to "Translations")) { heading(t(l))
      for ((x, name) in all) if (x.optString("type") == kind) { val id = x.getString("id"); val own = id == Book.OWN; val have = own || id in d.texts; val busy = d.busy[id]; val inUse = if (kind == "tafsir") o.str("quran.tafsir") == id else o.on("quran.showTranslation", true) && o.str("quran.translation").ifEmpty { Book.OWN } == id
        box("glass flex items-center gap-[1.2rem] rounded-[1.2rem] px-[1.4rem] py-[0.8rem]") { line = "t:$id"
          box("min-w-0 flex-1") { box("flex items-center gap-[0.8rem] text-[1.1rem] font-bold") { text(if (x.optString("lang") == "ar" && x.optString("name").isNotEmpty()) x.optString("name") else x.optString("en"), "truncate"); if (inUse) used(a) }
            text("$name${if (own) " · ${t("Built in")}" else if (have) " · ${t("On this TV")}" else ""}${if (busy != null && busy != "…") " · $busy" else ""}", "truncate text-[0.95rem] text-ink-faint") }
          if (have && !inUse) press(a, "use:$id", t("Use"), "i:check") { if (kind == "tafsir") o.set("quran.tafsir", id) else { o.set("quran.translation", id); o.set("quran.showTranslation", true) } }
          if (!have) press(a, "get:$id", t(if (busy == "…") "Downloading…" else "Download"), "i:download", main = true) { if (busy != "…") d.text(id) {} }
          if (have && !own) press(a, "del:$id", t("Delete"), "i:trash-2", twice = true) { d.forget(id) }
        } } }
  }

  /** On other pages while a recitation goes on. */
  fun chip(e: El, a: App) = with(e) { val p = a.recite; val q = Book.now; val t = a.t; val ar = t.lang == "ar"
    if (p.active && q != null && p.index >= 0) box("fixed inset-x-0 top-[2.2rem] z-40 flex justify-center") { box("glass-strong flex items-center gap-[0.6rem] rounded-full py-[0.45rem] ps-[1.2rem] pe-[0.5rem] shadow-2xl") { line = "reciting"
      icon("i:book-open-text", "h-[1.3rem] w-[1.3rem] text-accent"); val r = Reciter.of(p.who)
      button("chip:open", "focus-row rounded-full px-[0.6rem] py-[0.3rem] text-start", { a.go("quran", ""); a.read(p.index, false) }) { text(q.name(p.index, ar), "text-[1rem] font-semibold leading-tight"); text("${t(if (p.playing) "Reciting" else "Paused")} · ${if (ar) r.ar else r.en}", "text-[0.8rem] text-ink-faint") }
      button("chip:play", "focus-row rounded-full p-[0.6rem]", { p.toggle() }) { icon(if (p.playing) "i:pause" else "i:play", "h-[1.2rem] w-[1.2rem]") }
      button("chip:stop", "focus-row rounded-full p-[0.6rem]", { p.stop() }) { icon("i:square", "h-[1.1rem] w-[1.1rem]") }
    } }
  }.let {}
}

/** The reader: a surah verse by verse with a translation, or the mushaf page by page. */
class Reader(a: App, private var at: Int, listen: Boolean) : Sheet() {
  private val q = Book.now!!; private val app = a; private var used = 0L; private var said = -1; private var shown: Pair<Int, Int>? = null
  private val o get() = app.o; private val mushaf get() = o.str("quran.view") == "mushaf"; private val big get() = o.num("quran.size", 100.0) / 100; private val who get() = Reciter.of(o.str("quran.reciter"))
  private fun from(i: Int, to: Int = Book.TOTAL - 1, times: Int = 1) = app.recite.play(i, to, i, who.id, times)
  init { if (listen) from(at); need() }
  fun begin() { said = -1; app.focus(if (mushaf) "mushaf" else "v:$at") }
  /** The translation, if it hasn't been read yet. */
  private fun need() { val id = o.str("quran.translation").ifEmpty { Book.OWN }; if (o.on("quran.showTranslation", true) && Book.words(id) == null) app.work { Book.read(app.tv.ctx(), id); { app.again() } } }
  private fun turn(i: Int) { val b = q.surah(at) !== q.surah(i) || q.juz[at] != q.juz[i] || q.page[at] != q.page[i]; at = i; app.later("read", 1200) { o.set("quran.last", at) }; if (b) app.again() }
  /** The recitation has gone on to another verse: along with it, unless the remote was used just now (reading ahead isn't interrupted). */
  fun follow() {
    val i = app.recite.index; if (!app.recite.active || i < 0 || i == said || app.sheets.lastOrNull() !== this) { app.again(); return }
    said = i
    if (System.currentTimeMillis() - used < 6000 && i != at && (if (mushaf) q.page[i] == q.page[at] else q.surah(i) === q.surah(at))) { app.again(); return }
    val was = used; at = i; app.later("read", 1200) { o.set("quran.last", at) }; app.again(); app.focus(if (mushaf) "mushaf" else "v:$i"); used = was
  }
  override fun back(a: App): Boolean = false
  fun touched() { used = System.currentTimeMillis() }

  private fun El.tool(k: String, icon: String, label: String, main: Boolean = false, small: Boolean = false, act: () -> Unit) = button("tool:$k", "focus-row flex shrink-0 items-center gap-[0.55rem] rounded-full text-[1rem] font-semibold ${if (main) "bg-accent px-[1.3rem] py-[0.7rem] text-on-accent" else if (small) "glass p-[0.75rem]" else "glass px-[1.1rem] py-[0.7rem]"}", act) { icon(icon, "h-[1.25rem] w-[1.25rem]"); if (!small) text(label, "max-w-[12rem] truncate") }
  override fun build(e: El, a: App) = with(e) {
    val t = a.t; val ar = t.lang == "ar"; val s = q.surah(at); val p = a.recite; val d = a.kept.going[who.id]?.takeIf { it.state == "running" }
    box("fixed inset-0 z-[70] flex flex-col text-ink") { modal = true; back = Look.mix(Look.canvas, 0xff000000.toInt(), 0.06f)
      box("flex items-center gap-[0.8rem] px-[3.5rem] pb-[1rem] pt-[2rem]") {
        tool("back", if (Look.rtl) "i:arrow-right" else "i:arrow-left", t("Back")) { a.close() }
        box("ms-[0.6rem] min-w-0 flex-1") {
          box("flex items-baseline gap-[1rem]") { text(if (ar) "سورة ${s.ar}" else s.en, "truncate text-[1.7rem] font-bold"); if (!ar) text(s.ar, "mushaf text-[1.6rem]") }
          text("${t("Juz {n}", "n" to q.juz[at])} · ${t("page {n}", "n" to q.page[at])} · ${t(if (s.medinan) "Medinan" else "Meccan")}", "text-[0.95rem] text-ink-faint")
        }
        if (p.active) { tool("prev", "i:skip-back", "", small = true) { p.step(-1) }; tool("play", if (p.playing) "i:pause" else "i:play", t(if (p.playing) "Pause" else "Play"), main = true) { p.toggle() }; tool("next", "i:skip-forward", "", small = true) { p.step(1) }; tool("stop", "i:square", "", small = true) { p.stop(); a.focus("tool:play") } }
        else tool("play", "i:play", t("Play"), main = true) { from(if (mushaf) q.pageStart[q.page[at] - 1] else at) }
        tool("who", "i:headphones", if (ar) who.ar else who.en) { a.ask(Choose(t("Reciter"), Reciter.all.map { Triple(it.id, if (ar) it.ar else it.en, if (it.translation) t("Translation") else "") }, who.id) { id -> o.set("quran.reciter", id); if (p.active) p.play(p.from, p.to, p.index, id) }) }
        tool("words", "i:languages", t("Translation")) { val l = (listOf(Book.OWN) + a.kept.texts.filter { !TAFSIR.matches(it) }).distinct(); a.ask(Choose(t("Translation"), listOf(Triple("", t("Arabic only"), "")) + l.map { Triple(it, if (it == Book.OWN) "English · Sahih International" else it, t(if (it == Book.OWN) "Built in" else "Downloaded")) }, if (o.on("quran.showTranslation", true)) o.str("quran.translation").ifEmpty { Book.OWN } else "") { id -> if (id.isNotEmpty()) o.set("quran.translation", id); o.set("quran.showTranslation", id.isNotEmpty()); need() }) }
        tool("view", if (mushaf) "i:scroll-text" else "i:book-open", t(if (mushaf) "Verses" else "Mushaf")) { o.set("quran.view", if (mushaf) "verses" else "mushaf"); a.again(); begin() }
        tool("minus", "i:minus", "", small = true) { o.set("quran.size", maxOf(70, (big * 100).toInt() - 10)) }; tool("plus", "i:plus", "", small = true) { o.set("quran.size", minOf(180, Math.round(big * 100).toInt() + 10)) }
        tool("get", if (d != null) "i:x" else "i:download", if (d != null) t("{done} of {total}", "done" to d.done, "total" to if (d.total > 0) d.total else "…") else t("Download surah")) { if (d != null) d.stop = true else a.kept.audio(who, s.start, s.start + s.count - 1, if (ar) s.ar else s.en) }
      }
      if (p.error.isNotEmpty()) text(t(if (p.error == "offline") "No internet connection. Download this surah to listen offline." else "This recitation couldn't be played."), "mx-[3.5rem] mb-[0.6rem] rounded-[0.8rem] bg-red-500/20 px-[1.2rem] py-[0.6rem] text-[1rem]")
      if (mushaf) page(a) else verses(a, s)
    }
  }.let {}
  private fun El.verses(a: App, s: Book.Surah) = box("min-h-0 flex-1 overflow-y-auto px-[3.5rem] pb-[6rem]") { key = "surah:${s.n}"
    val t = a.t; val ar = t.lang == "ar"; val p = a.recite; val marks = QuranPage.marks(o).toSet(); val tr = if (o.on("quran.showTranslation", true)) Book.words(o.str("quran.translation").ifEmpty { Book.OWN }) else null
    box("mx-auto w-full max-w-[72rem]") {
      box("mb-[1.4rem] mt-[0.6rem] flex flex-col items-center") { text("سُورَةُ ${s.ar}", "mushaf rounded-[1rem] border border-accent/40 bg-accent/10 px-[3rem] py-[0.5rem] text-accent text-[${2 * big}rem]"); if (s.n != 1 && s.n != 9) text(q.bismillah, "mushaf mt-[0.6rem] text-[${2.1 * big}rem]") }
      for (i in s.start until s.start + s.count) { val now = p.active && p.index == i
        button("v:$i", "mb-[0.9rem] w-full rounded-[1.4rem] px-[1.8rem] py-[1.2rem] text-start focus:ring-[0.2rem] focus:ring-ink ${if (now) "bg-accent/18 ring-[0.15rem] ring-accent/60" else "glass"}", { menu(a, i) }) { first = i == at; onFocus = { touched(); turn(i) }
          box("mb-[0.3rem] flex items-center gap-[0.8rem] text-[0.9rem] font-semibold text-ink-faint") {
            text("${s.n}:${i - s.start + 1}", "tabular rounded-full bg-accent/15 px-[0.7rem] py-[0.1rem] text-accent").ltr = true
            if (q.sajda[i]) text("${t("Prostration")} ۩", "text-accent"); if (i in marks) icon("i:bookmark-check", "h-[1.1rem] w-[1.1rem] text-accent"); if (now) text(t(if (p.basmala) "Basmala" else if (p.playing) "Reciting" else "Paused"), "text-accent")
          }
          val x = q.text[i]; text("$x \u06dd${Book.digits(i - s.start + 1)}", "mushaf leading-[2.05] text-ink text-[${2.3 * big}rem]").mark = x.length + 1..99999
          tr?.get(i)?.let { text(it, "mt-[0.5rem] leading-relaxed text-ink-dim text-[${1.2 * minOf(1.3, big.toDouble())}rem]", auto = !ar) }
        } }
      box("mt-[1.6rem] flex justify-center gap-[1rem]") { val back = if (Look.rtl) "i:chevron-right" else "i:chevron-left"; val on = if (Look.rtl) "i:chevron-left" else "i:chevron-right"
        fun go(n: Int) { val i = q.surahs[n - 1].start; turn(i); a.again(); a.focus("v:$i") }
        if (s.n > 1) button("surah:back", "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", { go(s.n - 1) }) { icon(back, "h-[1.2rem] w-[1.2rem]"); text(q.surahs[s.n - 2].let { if (ar) it.ar else it.en }) }
        if (s.n < 114) button("surah:next", "focus-row flex items-center gap-[0.6rem] rounded-full bg-accent px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold text-on-accent", { go(s.n + 1) }) { text("${t("Next surah")}: ${q.surahs[s.n].let { if (ar) it.ar else it.en }}"); icon(on, "h-[1.2rem] w-[1.2rem]") }
      }
    }
  }
  private fun El.page(a: App) { val n = q.page[at]; val from = q.pageStart[n - 1]; val t = a.t; val p = a.recite; val px = (2.15 * big * Look.rem).toFloat(); val wide = 71 * Look.rem - 2 * Look.px
    val m = Mushaf.of(q, n, px, wide)
    box("flex min-h-0 flex-1 flex-col items-center px-[3.5rem] pb-[1.6rem]") {
      box("min-h-0 w-full max-w-[78rem] flex-1 overflow-y-auto rounded-[1.6rem] border border-accent/25 group-focus:ring-[0.2rem] group-focus:ring-accent/60") { key = "page:$n"; litBy = "mushaf"; back = Look.mix(Look.canvas, 0xfff3e6c8.toInt(), 0.06f)
        button("mushaf", "px-[3.5rem] py-[2rem]", { from(from) }) { first = true; onKey = { way -> touched(); if (way % 2 == 0) { val k = n + if (way == 0) 1 else -1; if (k in 1..Book.PAGES) { turn(q.pageStart[k - 1]); a.again() }; true } else false }
          box("mb-[0.8rem] flex justify-between text-[0.95rem] font-semibold text-ink-faint") { text(t("Juz {n}", "n" to q.juz[from])); text(q.surah(from).ar, "mushaf") }
          box("h-[${m.high / Look.rem}rem]") { paint = { c, w, _ -> m.draw(c, w, if (p.active) p.index else -1) } }
        }
      }
      box("mt-[0.8rem] flex items-center gap-[1.4rem] text-[1rem] text-ink-faint") { ltr = true; box("flex items-center gap-[0.5rem]") { ltr = true; icon("i:arrow-left", "h-[1.1rem] w-[1.1rem]"); text(t("next page")) }; text(Book.digits(n), "rounded-full bg-accent/15 px-[1rem] py-[0.2rem] font-bold text-accent"); box("flex items-center gap-[0.5rem]") { ltr = true; text(t("previous page")); icon("i:arrow-right", "h-[1.1rem] w-[1.1rem]") } }
    }
  }
  private fun menu(a: App, i: Int) { val t = a.t; val ar = t.lang == "ar"
    a.ask(Menu(q.name(i, ar)) { listOf(
      Menu.Item("i:play", t("Play from here")) { a.close(); from(i) }, Menu.Item("i:headphones", t("Play this verse only")) { a.close(); from(i, i) }, Menu.Item("i:repeat", t("Repeat this verse 3 times")) { a.close(); from(i, i, 3) },
      QuranPage.marks(o).let { l -> Menu.Item(if (i in l) "i:bookmark-check" else "i:bookmark", t(if (i in l) "Remove bookmark" else "Bookmark")) { a.close(); o.set("quran.bookmarks", JSONArray(if (i in l) l - i else l + i)) } },
      Menu.Item("i:scroll-text", t("Tafsir")) { a.close(); a.ask(Tafsir(a, i)) }) })
  }
  private companion object { val TAFSIR = Regex("ar\\.(muyassar|jalalayn|qurtubi|miqbas|waseet|baghawi)") }
}

/** What a verse means. */
class Tafsir(a: App, private val i: Int) : Sheet() {
  private val id = a.o.str("quran.tafsir").ifEmpty { "ar.muyassar" }; private var state = "reading"; private var bad = ""
  init { if (Book.words(id) != null) state = "" else a.work { val x = Book.read(a.tv.ctx(), id); { state = if (x == null) "missing" else ""; a.again() } } }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val q = Book.now!!
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/55") { modal = true
      box("glass-strong flex max-h-[80vh] w-[60rem] flex-col rounded-[1.6rem] p-[1.6rem] shadow-2xl") {
        text("${t("Tafsir")} · ${q.name(i, t.lang == "ar")}", "mb-[1rem] px-[0.4rem] text-[1.3rem] font-bold")
        box("min-h-0 flex-1 overflow-y-auto") { key = "tafsir"
          text(q.text[i], "mushaf mb-[1rem] text-[1.8rem] leading-[2]")
          if (state == "missing" || state == "getting") box("flex flex-col gap-[0.8rem]") {
            text(bad.ifEmpty { t("Tafsir al-Muyassar isn't on this TV yet. Download it once (about 4 MB) to read it any time, even offline.") }, "text-[1.1rem] text-ink-dim")
            button("tafsir:get", "focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.85rem] text-start text-[1.15rem] font-semibold", { if (state != "getting") { state = "getting"; a.again(); a.kept.text(id) { x -> bad = x; state = if (x.isEmpty()) "" else "missing"; a.again() } } }) { icon("i:download", "h-[1.3rem] w-[1.3rem] text-accent"); text(t(if (state == "getting") "Downloading…" else "Download Tafsir al-Muyassar")) }
          } else button("tafsir:text", "rounded-[1rem] p-[0.6rem]", {}) { first = true; text(Book.words(id)?.get(i) ?: "…", "text-[1.3rem] leading-[1.9] text-ink-dim", auto = true) }
        }
      }
    }
  }.let {}
}

/** A page of the mushaf: its verses run on, with even edges, and the surahs that begin on it have their headings. */
class Mushaf private constructor(q: Book, n: Int, private val size: Float, private val wide: Float) {
  private class Word(val s: String, val w: Float, val i: Int, val sign: Boolean)
  private class Line(val words: List<Word>, val last: Boolean, val head: String = "", val y: Float, val h: Float)
  private val pen = Pens.get(Look.quran, 400, size, 0f, false); private val lead = size * 2.25f; private val lines = ArrayList<Line>(); private val space = pen.measureText(" ")
  var high = 0f; private set
  init {
    var line = ArrayList<Word>(); var w = 0f
    fun end(last: Boolean) { if (line.isNotEmpty()) { lines.add(Line(line, last, "", high, lead)); high += lead; line = ArrayList(); w = 0f } }
    for (i in q.pageStart[n - 1] until q.pageStart[n]) {
      val s = q.surah(i)
      if (i == s.start) { end(true); val gap = 0.6f * Look.rem; high += gap; lines.add(Line(emptyList(), true, "سُورَةُ ${s.ar}", high, lead)); high += lead; if (s.n != 1 && s.n != 9) { lines.add(Line(listOf(Word(q.bismillah, pen.measureText(q.bismillah), -1, false)), true, "", high, lead)); high += lead }; high += gap }
      for (x in q.text[i].split(' ') + "\u06dd${Book.digits(i - s.start + 1)}") { if (x.isEmpty()) continue; val sign = x[0] == '\u06dd'; val k = Pens.wide(pen, x); if (line.isNotEmpty() && w + space + k > wide) end(false); line.add(Word(x, k, i, sign)); w += (if (line.size > 1) space else 0f) + k }
    }
    end(true)
  }
  fun draw(c: android.graphics.Canvas, width: Float, lit: Int) {
    val f = pen.fontMetrics; val mid = (lead - (f.descent - f.ascent)) / 2 - f.ascent; val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); pen.clearShadowLayer()
    for (l in lines) {
      if (l.head.isNotEmpty()) { val w = pen.measureText(l.head) + 4.8f * Look.rem; val x = (width - w) / 2; val r = 0.8f * Look.rem; fill.style = android.graphics.Paint.Style.FILL; fill.color = Look.fade(Look.accent, 0.1f); c.drawRoundRect(x, l.y, x + w, l.y + l.h, r, r, fill); fill.style = android.graphics.Paint.Style.STROKE; fill.strokeWidth = Look.px; fill.color = Look.fade(Look.accent, 0.4f); c.drawRoundRect(x, l.y, x + w, l.y + l.h, r, r, fill); pen.color = Look.accent; c.drawText(l.head, x + 2.4f * Look.rem, l.y + mid, pen); continue }
      val sum = l.words.sumOf { it.w.toDouble() }.toFloat(); val gap = if (l.last || l.words.size < 2) space else (width - sum) / (l.words.size - 1); var x = if (l.last) (width + sum + gap * (l.words.size - 1)) / 2 else width
      if (lit >= 0) { var a = -1f; var b = 0f; var at = x; for (k in l.words) { if (k.i == lit) { if (a < 0) a = at; b = at - k.w }; at -= k.w + gap }; if (a >= 0) { fill.style = android.graphics.Paint.Style.FILL; fill.color = Look.fade(Look.accent, 0.25f); val r = 0.4f * Look.rem; c.drawRoundRect(b, l.y + mid + f.ascent, a, l.y + mid + f.descent, r, r, fill) } }
      for (k in l.words) { x -= k.w; pen.color = if (k.sign) Look.accent else Look.ink; if (k.sign) Pens.sign(c, k.s, x, l.y + mid, pen) else c.drawText(k.s, x, l.y + mid, pen); x -= gap }
    }
  }
  companion object {
    private var kept: Pair<String, Mushaf>? = null
    fun of(q: Book, n: Int, size: Float, wide: Float): Mushaf { val k = "$n/$size/$wide/${Look.quran}"; return kept?.takeIf { it.first == k }?.second ?: Mushaf(q, n, size, wide).also { kept = k to it } }
  }
}
