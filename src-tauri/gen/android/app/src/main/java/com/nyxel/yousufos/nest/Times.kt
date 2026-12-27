package com.nyxel.yousufos.nest

import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import kotlin.math.*

/** Prayer times: the same astronomy as before (Meeus, as in the Adhan library), to the minute. */
object Times {
  private const val R = PI / 180
  private fun unwind(a: Double, m: Double = 360.0) = a - m * floor(a / m)
  private class Sun(jd: Double) {
    val dec: Double; val ra: Double; val sid: Double
    init {
      val t = (jd - 2451545.0) / 36525
      val l0 = unwind(280.4664567 + 36000.76983 * t + 0.0003032 * t * t)
      val lp = unwind(218.3165 + 481267.8813 * t)
      val om = unwind(125.04452 - 1934.136261 * t + 0.0020708 * t * t + t * t * t / 450000)
      val m = unwind(357.52911 + 35999.05029 * t - 0.0001537 * t * t) * R
      val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m) + (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
      val lam = unwind(l0 + c - 0.00569 - 0.00478 * sin((125.04 - 1934.136 * t) * R)) * R
      val th = unwind(280.46061837 + 360.98564736629 * (jd - 2451545) + 0.000387933 * t * t - t * t * t / 38710000)
      val dpsi = -17.2 / 3600 * sin(om * R) - 1.32 / 3600 * sin(2 * l0 * R) - 0.23 / 3600 * sin(2 * lp * R) + 0.21 / 3600 * sin(2 * om * R)
      val deps = 9.2 / 3600 * cos(om * R) + 0.57 / 3600 * cos(2 * l0 * R) + 0.1 / 3600 * cos(2 * lp * R) - 0.09 / 3600 * cos(2 * om * R)
      val e0 = 23.439291 - 0.013004167 * t - 0.0000001639 * t * t + 0.0000005036 * t * t * t
      val e = (e0 + 0.00256 * cos((125.04 - 1934.136 * t) * R)) * R
      dec = asin(sin(e) * sin(lam)) / R
      ra = unwind(atan2(cos(e) * sin(lam), cos(lam)) / R)
      sid = th + dpsi * cos((e0 + deps) * R)
    }
  }
  private class Day(y: Int, m: Int, d: Int, val lat: Double, val lng: Double) {
    val s: Sun; val before: Sun; val after: Sun; val m0: Double; val transit: Double; val rise: Double; val set: Double
    init {
      val yy = if (m > 2) y else y - 1; val mm = if (m > 2) m else m + 12
      val a = yy / 100; val b = 2 - a + a / 4
      val jd = truncate(365.25 * (yy + 4716)) + truncate(30.6001 * (mm + 1)) + d + b - 1524.5
      s = Sun(jd); before = Sun(jd - 1); after = Sun(jd + 1)
      val q = unwind((s.ra - lng - s.sid) / 360, 1.0); val want = unwind((12.0 - lng / 15) / 24, 1.0)
      m0 = if (q - want > 0.5) q - 1 else if (want - q > 0.5) q + 1 else q
      val th = unwind(s.sid + 360.985647 * m0)
      var h = th + lng - unwind(between(s.ra, before.ra, after.ra, m0))
      if (h < -180 || h > 180) h -= 360 * floor(h / 360 + 0.5)
      transit = (m0 + h / -360) * 24
      rise = at(-50.0 / 60, false); set = at(-50.0 / 60, true)
    }
    private fun between(y2: Double, y1: Double, y3: Double, n: Double): Double { val a = unwind(y2 - y1); val b = unwind(y3 - y2); return y2 + n / 2 * (a + b + n * (b - a)) }
    fun at(angle: Double, late: Boolean): Double {
      val h0 = acos((sin(angle * R) - sin(lat * R) * sin(s.dec * R)) / (cos(lat * R) * cos(s.dec * R))) / R
      val m = if (late) m0 + h0 / 360 else m0 - h0 / 360
      val th = unwind(s.sid + 360.985647 * m)
      val a = unwind(between(s.ra, before.ra, after.ra, m))
      val d1 = s.dec - before.dec; val d2 = after.dec - s.dec
      val d = s.dec + m / 2 * (d1 + d2 + m * (d2 - d1))
      val h = th + lng - a
      val alt = asin(sin(lat * R) * sin(d * R) + cos(lat * R) * cos(d * R) * cos(h * R)) / R
      return (m + (alt - angle) / (360 * cos(d * R) * cos(lat * R) * sin(h * R))) * 24
    }
    fun asr(shadow: Double) = at(atan(1.0 / (shadow + tan(abs(lat - s.dec) * R))) / R, true)
  }
  // fajr°, isha°, isha minutes, maghrib°, then minutes for fajr…isha; "up": the next full minute.
  private class How(val f: Double, val i: Double, val wait: Int = 0, val mg: Double = 0.0, val adj: IntArray = IntArray(6), val up: Boolean = false)
  private val METHODS = mapOf(
    "uae" to How(18.2, 18.2, adj = intArrayOf(0, -3, 3, 3, 3, 0)), "ummalqura" to How(18.5, 0.0, 90), "mwl" to How(18.0, 17.0, adj = noon), "egypt" to How(19.5, 17.5, adj = noon), "karachi" to How(18.0, 18.0, adj = noon),
    "isna" to How(15.0, 15.0, adj = noon), "qatar" to How(18.0, 0.0, 90), "kuwait" to How(18.0, 17.5), "singapore" to How(20.0, 18.0, adj = noon, up = true), "turkey" to How(18.0, 17.0, adj = intArrayOf(0, -7, 5, 4, 7, 0)), "tehran" to How(17.7, 14.0, mg = 4.5), "moonsighting" to How(18.0, 18.0, adj = intArrayOf(0, 0, 5, 0, 3, 0)),
  )
  private val noon get() = intArrayOf(0, 0, 1, 0, 0, 0)
  private fun leap(y: Int) = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
  private fun since(doy: Int, y: Int, lat: Double): Int { val n = if (leap(y)) 366 else 365; return if (lat >= 0) (doy + 10).let { if (it >= n) it - n else it } else (doy - if (leap(y)) 173 else 172).let { if (it < 0) it + n else it } }
  private fun season(a: Double, b: Double, c: Double, d: Double, n: Int) = when { n < 91 -> a + (b - a) / 91 * n; n < 137 -> b + (c - b) / 46 * (n - 91); n < 183 -> c + (d - c) / 46 * (n - 137); n < 229 -> d + (c - d) / 46 * (n - 183); n < 275 -> c + (b - c) / 46 * (n - 229); else -> b + (a - b) / 91 * (n - 275) }

  /** fajr, sunrise, dhuhr, asr, maghrib, isha (milliseconds since 1970). [day]: any moment of that day, here. */
  fun of(day: Calendar, lat: Double, lng: Double, method: String, hanafi: Boolean, extra: JSONObject?): LongArray {
    val y = day.get(Calendar.YEAR); val mo = day.get(Calendar.MONTH) + 1; val d = day.get(Calendar.DAY_OF_MONTH)
    val next = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
    val how = METHODS[method] ?: METHODS["uae"]!!
    val utc = GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(y, mo - 1, d) }.timeInMillis
    fun time(h: Double, from: Long = utc): Double { if (h.isNaN()) return Double.NaN; val hh = floor(h); val mm = floor((h - hh) * 60); val ss = floor((h - (hh + mm / 60)) * 3600); return from + (hh * 3600 + mm * 60 + ss) * 1000 }
    val a = Day(y, mo, d, lat, lng); val b = Day(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1, next.get(Calendar.DAY_OF_MONTH), lat, lng)
    val rise = time(a.rise); val set = time(a.set)
    val night = (time(b.rise, utc + 86400000L) - set) / 1000
    val moon = method == "moonsighting"
    val share = if (abs(lat) > 48 && lat > 48) 1.0 / 7 else 0.5
    val n = since(day.get(Calendar.DAY_OF_YEAR), y, lat); val al = abs(lat)
    var fajr = time(a.at(-how.f, false))
    if (moon && lat >= 55) fajr = rise - night / 7 * 1000
    val safeF = if (moon) rise + jsRound(season(75 + 28.65 / 55 * al, 75 + 19.44 / 55 * al, 75 + 32.74 / 55 * al, 75 + 48.1 / 55 * al, n) * -60) * 1000 else rise - share * night * 1000
    if (fajr.isNaN() || safeF > fajr) fajr = safeF
    var isha: Double
    if (how.wait > 0) isha = set + how.wait * 60000 else {
      isha = time(a.at(-how.i, true))
      if (moon && lat >= 55) isha = set + night / 7 * 1000
      val safe = if (moon) set + jsRound(season(75 + 25.6 / 55 * al, 75 + 2.05 / 55 * al, 75 - 9.21 / 55 * al, 75 + 6.14 / 55 * al, n) * 60) * 1000 else set + share * night * 1000
      if (isha.isNaN() || safe < isha) isha = safe
    }
    var mag = set
    if (how.mg > 0) { val x = time(a.at(-how.mg, true)); if (set < x && isha > x) mag = x }
    val all = doubleArrayOf(fajr, rise, time(a.transit), time(a.asr(if (hanafi) 2.0 else 1.0)), mag, isha)
    return LongArray(6) { i -> val t = floor(all[i] + (how.adj[i] + (extra?.optInt(KEYS[i]) ?: 0)) * 60000.0).toLong(); val s = Math.floorMod(t / 1000, 60L); t + (if (how.up) 60 - s else if (s >= 30) 60 - s else -s) * 1000 }
  }
  private fun jsRound(v: Double) = floor(v + 0.5)
  val KEYS = arrayOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha")
  val EN = arrayOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")
  val AR = arrayOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

  /** Everything a screen needs to know about now. */
  class Now(val now: Long, val today: LongArray, val tomorrow: LongArray, before: LongArray) {
    val next: Int; val nextAt: Long; val isTomorrow: Boolean; val current: Int; val progress: Float
    val night = now >= today[4] || now < today[1]
    init {
      val n = (0..5).firstOrNull { it != 1 && today[it] > now }
      next = n ?: 0; isTomorrow = n == null; nextAt = if (n == null) tomorrow[0] else today[n]
      var c = -1; var last = before[5]
      for (i in 0..5) if (today[i] <= now) { c = if (i == 1) -1 else i; last = today[i] }
      current = if (now < today[0]) 5 else c
      progress = if (nextAt > last) ((now - last).toFloat() / (nextAt - last)).coerceIn(0f, 1f) else 0f
    }
  }
  fun now(o: Store, at: Long = System.currentTimeMillis()): Now {
    fun day(n: Int) = of(Calendar.getInstance().apply { timeInMillis = at; add(Calendar.DAY_OF_MONTH, n) }, o.num("location.lat", 25.3463), o.num("location.lng", 55.4209), o.str("prayer.method"), o.str("prayer.madhab") == "hanafi", o.obj("prayer.adjustments"))
    return Now(at, day(0), day(1), day(-1))
  }
  fun left(ms: Long, t: Words): String { val n = max(0, Math.round(ms / 60000.0)); val h = n / 60; val m = n % 60; return if (h == 0L) t("{m} min", "m" to m) else if (m == 0L) t("{h} hr", "h" to h) else t("{h} hr {m} min", "h" to h, "m" to m) }
}

/** The Umm al-Qura calendar, from the table that comes with the app. */
class Hijri(val day: Int, val month: Int, val year: Int) {
  fun name(ar: Boolean) = "$day ${(if (ar) AR else EN)[month - 1]} $year ${if (ar) "هـ" else "AH"}"
  companion object {
    val EN = arrayOf("Muharram", "Safar", "Rabi I", "Rabi II", "Jumada I", "Jumada II", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah")
    val AR = arrayOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
    private var from = 0; private var starts = IntArray(0)
    fun load(o: JSONObject) { from = o.getInt("from"); var d = o.getInt("day"); val m = o.getString("months"); starts = IntArray(m.length + 1); for (i in m.indices) { starts[i] = d; d += 29 + (m[i] - '0') }; starts[m.length] = d }
    fun of(at: Calendar, plus: Int = 0): Hijri {
      val d = Math.floorDiv(GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(at.get(Calendar.YEAR), at.get(Calendar.MONTH), at.get(Calendar.DAY_OF_MONTH)) }.timeInMillis, 86400000L).toInt() + plus
      val i = java.util.Arrays.binarySearch(starts, d).let { if (it < 0) -it - 2 else it }.coerceIn(0, starts.size - 2)
      return Hijri(d - starts[i] + 1, i % 12 + 1, from + i / 12)
    }
    class Event(val key: String, val en: String, val ar: String, val m: Int, val d: Int)
    class Next(val e: Event, val date: Date, val days: Int, val h: Hijri)
    private val EVENTS = listOf(Event("ramadan", "Ramadan begins", "بداية رمضان", 9, 1), Event("fitr", "Eid al-Fitr", "عيد الفطر", 10, 1), Event("arafah", "Day of Arafah", "يوم عرفة", 12, 9), Event("adha", "Eid al-Adha", "عيد الأضحى", 12, 10), Event("newyear", "Islamic New Year", "رأس السنة الهجرية", 1, 1), Event("ashura", "Day of Ashura", "يوم عاشوراء", 1, 10))
    fun coming(plus: Int): List<Next> {
      val out = ArrayList<Next>(); val c = Calendar.getInstance()
      for (i in 0 until 400) { val h = of(c, plus); EVENTS.firstOrNull { e -> e.m == h.month && e.d == h.day && out.none { it.e === e } }?.let { out.add(Next(it, c.time, i, h)) }; if (out.size == EVENTS.size) break; c.add(Calendar.DAY_OF_MONTH, 1) }
      return out
    }
  }
}
