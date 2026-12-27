package com.nyxel.yousufos.nest

import android.content.Context
import com.nyxel.yousufos.Media
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** Texts from the internet, the last ones kept on the disk: a list opens at once, and works without a connection too. */
object Net {
  private fun kept(c: Context, url: String) = File(File(c.cacheDir, "lists").apply { mkdirs() }, MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })
  /** Not older than [hours], or fetched; an old one when that fails. Null: nothing at all. */
  fun text(c: Context, url: String, hours: Int): String? {
    val f = kept(c, url)
    if (f.exists() && System.currentTimeMillis() - f.lastModified() < hours * 3600_000L) return f.readText()
    return try { get(url).also { val t = File(f.path + ".new"); t.writeText(it); t.renameTo(f) } } catch (_: Exception) { if (f.exists()) f.readText() else null }
  }
  fun get(url: String, wait: Int = 20000): String {
    var u = URL(url)
    for (i in 0..5) {
      val c = u.openConnection() as HttpURLConnection
      c.connectTimeout = 10000; c.readTimeout = wait; c.instanceFollowRedirects = true; c.setRequestProperty("User-Agent", Media.UA)
      // (From http to https it doesn't go by itself.)
      if (c.responseCode in 300..399) { u = URL(u, c.getHeaderField("Location") ?: throw java.io.IOException("redirect")); c.disconnect(); continue }
      if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
      return c.inputStream.use { it.readBytes().decodeToString() }
    }
    throw java.io.IOException("redirects")
  }
}

/** A channel on the internet. */
class Stream(val name: String, val url: String, val logo: String = "", val group: String = "", val ua: String = "", val ref: String = "", val light: Boolean = false, val country: String = "", val id: String = "", val geo: Boolean = false, val seldom: Boolean = false, val org: Boolean = false) {
  /** As the native screens want it. */
  val row: JSONObject by lazy { JSONObject().put("number", "").put("name", name).put("radio", false).put("url", url).apply { if (ua.isNotEmpty()) put("ua", ua); if (ref.isNotEmpty()) put("ref", ref); if (group.isNotEmpty()) put("group", group); if (logo.isNotEmpty()) { put("logo", logo); put("light", light) } } }
  companion object { fun of(o: JSONObject) = Stream(o.optString("name"), o.optString("url"), o.optString("logo"), o.optString("group"), o.optString("ua"), o.optString("ref"), o.optBoolean("light"), o.optString("country")) }
}

/**
 * The internet's channels: every free one iptv-org lists (about 12,000) and the
 * Free-TV project's checked list, by kind, country or language, from the parts of
 * the world chosen in Settings -> Live TV; and playlists of one's own.
 */
object Catalog {
  class Group(val id: String, val label: String, val list: List<Stream>)
  private const val ORG = "https://iptv-org.github.io/iptv"
  private const val FREE = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
  private const val MOST = 600
  private val ATTR = Regex("([\\w-]+)=\"([^\"]*)\"")
  private val EXTRA = Regex("\\s*\\(\\d+p\\)|\\s*\\[[^\\]]*\\]|\\s*[ⓈⓎⒼ]\\s*", RegexOption.IGNORE_CASE)
  private val PAGE = Regex("youtube\\.com|youtu\\.be|twitch\\.tv|dailymotion\\.com/video", RegexOption.IGNORE_CASE)

  fun parse(text: String, org: Boolean = false): List<Stream> {
    val out = ArrayList<Stream>(); var title: String? = null; var at: Map<String, String> = emptyMap(); var ua = ""; var ref = ""
    for (raw in text.lineSequence()) {
      val l = raw.trim()
      if (l.isEmpty()) continue
      if (l.startsWith("#EXTINF")) { at = ATTR.findAll(l).associate { it.groupValues[1] to it.groupValues[2] }; title = l.substring(l.lastIndexOf(',') + 1).trim(); ua = ""; ref = "" }
      else if (l.startsWith("#EXTVLCOPT:")) { val k = l.substring(11).substringBefore('='); val v = l.substringAfter('=', ""); if (k == "http-user-agent") ua = v; if (k == "http-referrer") ref = v }
      else if (!l.startsWith("#") && title != null) {
        val t = title; val id = (at["tvg-id"] ?: "").substringBefore('@')
        if ((l.startsWith("http://") || l.startsWith("https://")) && !PAGE.containsMatchIn(l)) out.add(Stream(
          EXTRA.replace(t, " ").replace(Regex("\\s+"), " ").trim().ifEmpty { t }, l, at["tvg-logo"] ?: "", (at["group-title"] ?: "").substringBefore(';').trim(), ua, ref, false,
          (at["tvg-country"]?.ifEmpty { null } ?: id.substringAfterLast('.', "").takeIf { it.length in 2..3 && it.all { c -> c.isLetter() } } ?: "").lowercase(), id, t.contains("geo-blocked", true) || 'Ⓖ' in t, t.contains("not 24/7", true), org))
        title = null
      }
    }
    return out
  }

  private var held: Triple<String, List<Stream>, List<Stream>>? = null // one way of grouping at a time: they're large
  private val names by lazy {
    HashMap<String, String>().apply {
      for (c in Locale.getISOCountries()) put(Locale("en", c).getDisplayCountry(Locale.ENGLISH).lowercase(), c.lowercase())
      putAll(mapOf("united kingdom" to "uk", "korea" to "kr", "south korea" to "kr", "north korea" to "kp", "russia" to "ru", "palestine" to "ps", "turkey" to "tr", "czech republic" to "cz", "vietnam" to "vn", "international" to "int"))
    }
  }
  fun country(code: String, t: Words): String = Locale("", code.uppercase().replace(Regex("^UK$"), "GB")).getDisplayCountry(t.locale).ifEmpty { code }
  fun region(o: Store, code: String) = o.data("regionOf").optString(code.lowercase()).ifEmpty { if (code.isEmpty()) "intl" else "other" }
  private val NOT_ARAB = setOf("ir", "tr", "il", "cy")

  /** by: "type", "country" or "language". Null: neither list could be had. */
  @Synchronized fun load(ctx: Context, o: Store, by: String): List<Group>? {
    val file = when (by) { "country" -> "index.country.m3u"; "language" -> "index.language.m3u"; else -> "index.category.m3u" }
    val (_, org, free) = held?.takeIf { it.first == file } ?: Triple(file, Net.text(ctx, "$ORG/$file", 12)?.let { parse(it, true) } ?: emptyList(), Net.text(ctx, FREE, 12)?.let { parse(it) } ?: emptyList()).also { if (it.second.isNotEmpty() || it.third.isNotEmpty()) held = it }
    if (org.isEmpty() && free.isEmpty()) return null
    val keep = o.arr("iptv.regions").strings().ifEmpty { o.list("someRegions").strings() }.toSet(); val where = HashMap<String, String>()
    fun part(c: String) = where.getOrPut(c) { region(o, c) }
    fun land(c: Stream) = if (by == "country" && c.org) names[c.group.lowercase()] ?: c.country else c.country
    fun arab(c: String) = part(c) in setOf("gulf", "levant", "nafrica") && c !in NOT_ARAB
    // iptv-org's own groups of a channel, for Free-TV's copy of it.
    val byId = HashMap<String, LinkedHashSet<String>>()
    for (c in org) if (c.id.isNotEmpty()) byId.getOrPut(c.id) { LinkedHashSet() }.add(if (c.group == "Undefined") "General" else c.group)
    class Pile(val label: String) { val l = ArrayList<Stream>() }
    val piles = LinkedHashMap<String, Pile>(); val seen = HashSet<String>()
    // Free-TV first: its streams are checked by hand.
    for (c in free.asSequence() + org.asSequence()) {
      val l = land(c)
      if (part(l) !in keep) continue
      val into = if (by == "country") listOf(l.ifEmpty { "int" }) else if (c.org) listOf(if (c.group.isNotEmpty() && c.group != "Undefined") c.group else if (by == "type") "General" else "Other")
        else byId[c.id]?.toList() ?: listOf(if (by == "type") Tv.guess(c.name) else if (arab(c.country)) "Arabic" else "Other")
      for (g0 in into) {
        val g = if (by == "type" && (g0 == "Movies" || g0 == "Series")) "${if (arab(c.country) && !Tv.foreign(c.name)) "Arabic" else "Foreign"} $g0" else g0
        if (g.isEmpty() || !seen.add("$g|${c.url}")) continue
        val p = piles.getOrPut("$by:${g.lowercase()}") { Pile(if (by == "country") (if (g == "int") "International" else country(g, o.words)) else g) }
        if (p.l.size < MOST * 3) p.l.add(c)
      }
    }
    // Always on and open to all first; the same channel twice is kept once.
    var out = piles.map { (k, p) -> val had = HashSet<String>(); Group(k, p.label, p.l.sortedWith(compareBy({ it.geo }, { it.seldom })).filter { had.add("${it.name.lowercase()}|${it.country}") }.take(MOST)) }.filter { it.list.isNotEmpty() }
    if (by == "language") {
      val small = out.filter { it.list.size < 4 && it.label != "Other" }
      if (small.isNotEmpty()) { val other = out.firstOrNull { it.label == "Other" }; out = out.filter { it !in small && it !== other } + Group("language:other", "Other", ((other?.list ?: emptyList()) + small.flatMap { it.list }).take(MOST)) }
    }
    val order = o.list("typeOrder").strings(); val regions = o.list("regions").objects().map { it.getString("id") }; val abc = java.text.Collator.getInstance(o.words.locale)
    fun rank(g: Group) = when (by) { "type" -> order.indexOf(g.label).let { if (it < 0) 900 else it }; "language" -> if (g.label == "Arabic") 0 else if (g.label == "English") 1 else 10; else -> regions.indexOf(part(g.id.substring(8))).let { if (it < 0) 99 else it } }
    return out.sortedWith(Comparator { a, b -> (rank(a) - rank(b)).let { if (it != 0) it else if (by == "language" && a.list.size != b.list.size) b.list.size - a.list.size else abc.compare(a.label, b.label) } })
  }
  fun playlist(ctx: Context, url: String): List<Stream>? = Net.text(ctx, url, 1)?.let { t -> val had = HashSet<String>(); parse(t).filter { had.add(it.url) }.sortedWith(compareBy({ it.geo }, { it.seldom })).take(400) }

  // ------------------------------------------------------------ finding one
  private val MARKS = Regex("[\u0300-\u036f\u064b-\u065f\u0670\u0640]"); private val ALEF = Regex("[أإآٱ]"); private val NOTHING = Regex("[^\\p{L}\\p{N}]+")
  /** Without case, accents and the ways Arabic letters are written: "Al-Jazeera" = "al jazeera", "أبو" = "ابو". */
  fun plain(s: String) = NOTHING.replace(ALEF.replace(MARKS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD), ""), "ا").replace('ة', 'ه').replace('ى', 'ي'), " ").trim()
  private fun edits(a: String, b: String, max: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > max) return max + 1
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
      val cur = IntArray(b.length + 1); cur[0] = i; var best = i
      for (j in 1..b.length) { cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); best = minOf(best, cur[j]) }
      if (best > max) return max + 1
      prev = cur
    }
    return prev[b.length]
  }
  private fun within(q: String, s: String): Boolean { var i = 0; for (c in s) if (i < q.length && c == q[i]) i++; return i == q.length }
  /** How well a name fits what was typed; 0: not at all. */
  fun score(n: String, group: String, typed: String): Int {
    val name = plain(n); val all = "$name ${plain(group)}"; val tight = name.replace(" ", ""); val q = plain(typed); val qt = q.replace(" ", "")
    if (qt.isEmpty()) return 1
    if (name == q || tight == qt) return 100
    if (tight.startsWith(qt)) return 90
    if (qt in tight) return 80
    val words = all.split(' '); val run = all.replace(" ", ""); var sum = 0
    for (k in q.split(' ')) {
      val max = if (k.length >= 6) 2 else if (k.length >= 3) 1 else 0
      sum += if (words.any { it.startsWith(k) }) 10 else if (k in run) 8
        else if (max > 0 && words.any { edits(k, it, max) <= max || (it.length > 3 && edits(k, it.removePrefix("al"), max) <= max) }) 6
        else if (max > 0 && edits(qt, tight.take(qt.length + 1), max) <= max) 5
        else if (k.length >= 2 && within(k, tight)) 2 else return 0
    }
    return sum
  }
  /** The best first. names: all a thing is called, and its group. */
  fun <T> find(l: List<T>, typed: String, most: Int, names: (T) -> Triple<String, String, String>): List<T> = l.map { x -> val (n, alt, g) = names(x); x to maxOf(score(n, g, typed), if (alt.isEmpty()) 0 else score(alt, g, typed)) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(most).map { it.first }
}
