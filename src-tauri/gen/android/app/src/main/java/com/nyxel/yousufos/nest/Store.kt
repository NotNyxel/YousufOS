package com.nyxel.yousufos.nest

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The family's settings: the same file the web version keeps, on top of the first settings. */
class Store(private val ctx: Context) {
  private val base = JSONObject(ctx.assets.open("data.json").use { it.readBytes().decodeToString() })
  private val file = File(ctx.dataDir(), "config.json")
  var all = JSONObject(); private set
  /** Goes up with every change. */
  var version = 0; private set
  lateinit var words: Words; private set
  /** Told what changed: ("prayer.method", value). */
  var changed: (String, Any?) -> Unit = { _, _ -> }

  // A TV's chip is slower than a computer's.
  init { base.getJSONObject("defaults").put("effects", "performance"); read() }
  fun read() {
    version++
    val own = try { JSONObject(file.readText()) } catch (_: Exception) { JSONObject() }
    all = merge(JSONObject(base.getJSONObject("defaults").toString()), own)
    words = Words(ctx, str("language").ifEmpty { "en" }, base.getJSONArray("languages"))
  }
  /** The web version changed something. */
  fun put(own: JSONObject) { version++; val l = str("language"); all = merge(JSONObject(base.getJSONObject("defaults").toString()), own); if (str("language") != l) words = Words(ctx, str("language").ifEmpty { "en" }, base.getJSONArray("languages")) }
  private fun merge(a: JSONObject, b: JSONObject): JSONObject {
    for (k in b.keys()) { val v = b.get(k); val o = a.opt(k); a.put(k, if (v is JSONObject && o is JSONObject) merge(o, v) else v) }
    return a
  }
  fun data(name: String) = base.getJSONObject(name)
  fun list(name: String): JSONArray = base.getJSONArray(name)

  fun get(path: String): Any? { var o: Any? = all; for (k in path.split('.')) o = (o as? JSONObject)?.opt(k); return if (o == JSONObject.NULL) null else o }
  fun str(path: String) = get(path) as? String ?: ""
  fun num(path: String, or: Double = 0.0) = (get(path) as? Number)?.toDouble() ?: or
  fun int(path: String, or: Int = 0) = (get(path) as? Number)?.toInt() ?: or
  fun on(path: String, or: Boolean = false) = get(path) as? Boolean ?: or
  fun arr(path: String) = get(path) as? JSONArray ?: JSONArray()
  fun obj(path: String) = get(path) as? JSONObject ?: JSONObject()
  fun set(path: String, v: Any?) {
    version++
    val k = path.split('.')
    var o = all
    for (x in k.dropLast(1)) o = o.optJSONObject(x) ?: JSONObject().also { q -> o.put(x, q) }
    o.put(k.last(), v ?: JSONObject.NULL)
    if (path == "language") words = Words(ctx, str("language"), base.getJSONArray("languages"))
    changed(path, v)
  }
}
fun Context.dataDir(): File = if (android.os.Build.VERSION.SDK_INT >= 24) dataDir else filesDir.parentFile!!
fun JSONArray.objects() = List(length()) { optJSONObject(it) }.filterNotNull()
fun JSONArray.strings() = List(length()) { optString(it) }

/** The words of the chosen language: the English text is the key. */
class Words(ctx: Context, code: String, langs: JSONArray) {
  private val info = langs.objects().let { l -> l.firstOrNull { it.getString("code") == code } ?: l[0] }
  val lang: String = info.getString("code"); val rtl = info.getString("dir") == "rtl"
  val locale: Locale = Locale.forLanguageTag(info.getString("locale"))
  private val dict = try { JSONObject(ctx.assets.open("words/$lang.json").use { it.readBytes().decodeToString() }) } catch (_: Exception) { JSONObject() }
  operator fun invoke(s: String, vararg v: Pair<String, Any?>): String { var o = dict.optString(s).ifEmpty { s }; for ((k, x) in v) o = o.replace("{$k}", x.toString()); return o }

  private val made = HashMap<String, SimpleDateFormat>(); private val ALONE = Regex("c{3,5}")
  /** A date the way this language writes it: "EEEEMMMMd". Always with 0-9. */
  fun date(d: Date, parts: String): String = made.getOrPut(parts) { SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, parts).replace(ALONE) { it.value.replace('c', 'E') }, locale) }.format(d).map { if (it in '\u0660'..'\u0669') '0' + (it - '\u0660') else if (it in '\u06f0'..'\u06f9') '0' + (it - '\u06f0') else it }.joinToString("")
  fun time(d: Date, h24: Boolean) = date(d, if (h24) "HHmm" else "hmma").replace('\u202f', ' ')
}
