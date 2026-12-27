package com.nyxel.yousufos.nest

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Today's weather (Open-Meteo: free, no account); the forecast is kept, so it still shows without internet. */
object Weather {
  class Today(val temp: Int, val code: Int, val day: Boolean, val hi: Int, val lo: Int)
  val LABELS = mapOf(0 to "Clear sky", 1 to "Mostly clear", 2 to "Partly cloudy", 3 to "Cloudy", 45 to "Fog", 48 to "Fog", 51 to "Drizzle", 53 to "Drizzle", 55 to "Drizzle", 61 to "Rain", 63 to "Rain", 65 to "Heavy rain", 71 to "Snow", 73 to "Snow", 75 to "Snow", 80 to "Showers", 81 to "Showers", 82 to "Heavy showers", 95 to "Thunderstorm", 96 to "Thunderstorm", 99 to "Thunderstorm")
  fun icon(w: Today) = when { w.code <= 1 -> if (w.day) "i:sun" else "i:moon"; w.code == 2 -> if (w.day) "i:cloud-sun" else "i:cloud-moon"; w.code == 3 -> "i:cloud"; w.code == 45 || w.code == 48 -> "i:cloud-fog"; w.code in 51..57 -> "i:cloud-drizzle"; w.code in 71..77 -> "i:cloud-snow"; w.code >= 95 -> "i:cloud-lightning"; else -> "i:cloud-rain" }
  private fun file(o: File) = File(o, "weather.json")
  /** From what was kept, for this hour. */
  fun kept(dir: File, lat: Double, lng: Double, at: Date = Date()): Today? = try {
    val c = JSONObject(file(dir).readText())
    if (abs(c.getDouble("lat") - lat) > 0.05 || abs(c.getDouble("lng") - lng) > 0.05) null else {
      val h = c.getJSONObject("hourly"); val d = c.getJSONObject("daily")
      val i = place(h.getJSONArray("time"), SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(at)); val j = place(d.getJSONArray("time"), SimpleDateFormat("yyyy-MM-dd", Locale.US).format(at))
      if (i < 0 || j < 0) null else Today(h.getJSONArray("temperature_2m").getDouble(i).roundToInt(), h.getJSONArray("weather_code").getInt(i), h.getJSONArray("is_day").getInt(i) == 1, d.getJSONArray("temperature_2m_max").getDouble(j).roundToInt(), d.getJSONArray("temperature_2m_min").getDouble(j).roundToInt())
    }
  } catch (_: Exception) { null }
  private fun place(a: JSONArray, s: String): Int { for (i in 0 until a.length()) if (a.getString(i) == s) return i; return -1 }
  /** (Away from the screen's own thread.) */
  fun fetch(dir: File, lat: Double, lng: Double): Boolean = try {
    val c = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=16").openConnection() as HttpURLConnection
    c.connectTimeout = 10000; c.readTimeout = 15000
    val d = JSONObject(c.inputStream.use { it.readBytes().decodeToString() })
    file(dir).writeText(JSONObject().put("lat", lat).put("lng", lng).put("hourly", d.getJSONObject("hourly")).put("daily", d.getJSONObject("daily")).toString())
    true
  } catch (_: Exception) { false }
}
