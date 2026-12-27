package com.nyxel.yousufos.nest

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class JellyError(val status: Int, words: String) : java.io.IOException(words)

/** A Jellyfin server (written against 12.4). Its calls wait for the answer: not on the drawing thread. */
class Jelly(server: String, val token: String = "", val user: String = "", private val device: String = "yousufos-tv", private val version: String = "") {
  val base = address(server)
  fun auth() = "MediaBrowser Client=\"YousufOS\", Device=\"YousufOS TV\", DeviceId=\"$device\", Version=\"$version\"" + if (token.isNotEmpty()) ", Token=\"$token\"" else ""
  fun call(method: String, path: String, query: Map<String, Any?> = emptyMap(), body: JSONObject? = null, wait: Int = 15000): Any? {
    val q = query.filterValues { it != null && it != "" }.map { (k, v) -> "$k=${URLEncoder.encode("$v", "UTF-8")}" }.joinToString("&")
    val c = URL("$base$path${if (q.isEmpty()) "" else "?$q"}").openConnection() as HttpURLConnection
    c.requestMethod = method; c.connectTimeout = minOf(wait, 8000); c.readTimeout = wait; c.setRequestProperty("Authorization", auth()); c.setRequestProperty("Accept", "application/json")
    try {
      if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toString().toByteArray()) } }
      val s = c.responseCode; val text = (if (s >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().decodeToString() } ?: ""
      if (s >= 400) throw JellyError(s, text.take(200).ifEmpty { "HTTP $s" })
      return if (text.isEmpty()) null else try { org.json.JSONTokener(text).nextValue() } catch (_: Exception) { text }
    } catch (e: JellyError) { throw e } catch (e: Exception) { throw JellyError(0, e.message ?: "$e") } finally { c.disconnect() }
  }
  fun get(path: String, vararg q: Pair<String, Any?>) = call("GET", path, q.toMap())
  fun post(path: String, body: JSONObject = JSONObject(), vararg q: Pair<String, Any?>) = call("POST", path, q.toMap(), body)
  fun list(x: Any?): List<JSONObject> = ((x as? JSONObject)?.optJSONArray("Items") ?: x as? JSONArray)?.objects() ?: emptyList()
  fun items(vararg q: Pair<String, Any?>) = get("/Items", "userId" to user, "fields" to FIELDS, "enableTotalRecordCount" to true, *q)
  fun search(w: String) = list(items("searchTerm" to w, "recursive" to true, "includeItemTypes" to "Movie,Series,Episode,MusicAlbum", "limit" to 16))
  /** The original file, as it is: the player knows every kind. */
  fun stream(x: JSONObject) = "$base/${if (x.optString("MediaType") == "Audio") "Audio" else "Videos"}/${x.optString("Id")}/stream?static=true&mediaSourceId=${x.optJSONArray("MediaSources")?.optJSONObject(0)?.optString("Id")?.ifEmpty { null } ?: x.optString("Id")}&deviceId=$device"
  fun audio(x: JSONObject) = "$base/Audio/${x.optString("Id")}/universal?container=mp3,aac,m4a,flac,ogg,opus,wav&audioCodec=aac&transcodingContainer=mp3&deviceId=$device&userId=$user"
  /** A picture's address; "" when it has none. */
  fun image(x: JSONObject, type: String = "Primary", height: Int = 0, width: Int = 0, series: Boolean = false): String {
    var id = x.optString("Id"); var tag = ""; val tags = x.optJSONObject("ImageTags")
    if (type == "Backdrop") { val b = x.optJSONArray("BackdropImageTags"); val p = x.optJSONArray("ParentBackdropImageTags"); if ((b?.length() ?: 0) > 0 && !series) tag = b!!.getString(0) else if ((p?.length() ?: 0) > 0) { id = x.optString("ParentBackdropItemId"); tag = p!!.getString(0) } }
    else if (type == "Primary") { if (series && x.optString("SeriesId").isNotEmpty() && x.optString("SeriesPrimaryImageTag").isNotEmpty()) { id = x.optString("SeriesId"); tag = x.optString("SeriesPrimaryImageTag") } else if (!tags?.optString("Primary").isNullOrEmpty()) tag = tags!!.optString("Primary") else if (x.optString("AlbumId").isNotEmpty() && x.optString("AlbumPrimaryImageTag").isNotEmpty()) { id = x.optString("AlbumId"); tag = x.optString("AlbumPrimaryImageTag") } }
    else if (!tags?.optString(type).isNullOrEmpty()) tag = tags!!.optString(type) else if (type == "Thumb" && x.optString("ParentThumbImageTag").isNotEmpty()) { id = x.optString("ParentThumbItemId"); tag = x.optString("ParentThumbImageTag") }
    return if (tag.isEmpty()) "" else "$base/Items/$id/Images/$type?tag=$tag&quality=90${if (height > 0) "&fillHeight=$height" else ""}${if (width > 0) "&fillWidth=$width" else ""}"
  }
  companion object {
    const val FIELDS = "Overview,Genres,PrimaryImageAspectRatio,ProductionYear,OfficialRating,CommunityRating,RunTimeTicks,ChildCount,Taglines"
    /** The server's own address, from whatever was typed or copied from a browser. */
    fun address(raw: String): String {
      var v = raw.trim().replace(Regex("[#?].*$"), "").replace(Regex("/web(/.*)?$", RegexOption.IGNORE_CASE), "").replace(Regex("/index\\.html$", RegexOption.IGNORE_CASE), "").trimEnd('/')
      if (v.isEmpty()) return ""
      if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(v)) v = "http://$v"
      if (!Regex("^https?://[^/]+:\\d+", RegexOption.IGNORE_CASE).containsMatchIn(v)) v = Regex("^(http://[^/]+)", RegexOption.IGNORE_CASE).replace(v, "$1:8096")
      return v
    }
    /** The one that's signed in to. */
    fun of(o: Store, version: String): Jelly? { val s = address(o.str("appUrls.jellyfin").ifEmpty { "http://localhost:8096" }); val k = (if (Kids.on(o)) Kids.account(o) else o.get("jellyfin.auth") as? JSONObject) ?: return null; return if (!o.on("jellyfin.native", true) || k.optString("server") != s) null else Jelly(s, k.optString("token"), k.optString("userId"), "yousufos-tv", version) }
  }
}

object JellyPages {
  /** A film's or a series' poster, its name under it. */
  fun El.poster(a: App, x: JSONObject, names: String, act: () -> Unit) { val j = a.jelly ?: return; val ep = x.optString("Type") == "Episode"; val k = "film:${x.optString("Id")}"
    button(k, "shrink-0 text-start focus:scale-[1.06] $names", act) {
      box("relative aspect-[2/3] w-full overflow-hidden rounded-[0.9rem] bg-black/35 ring-1 ring-white/10 group-focus:ring-[0.2rem] group-focus:ring-white") { litBy = k
        val p = j.image(x, "Primary", 330, series = ep).ifEmpty { j.image(x, "Primary", 330) }
        if (p.isNotEmpty()) picture(p, "absolute inset-0 h-full w-full object-cover") else box("absolute inset-0 flex items-center justify-center p-[0.8rem]") { text(x.optString("Name"), "text-center text-[1rem] font-semibold text-ink-dim", auto = true) } }
      text(if (ep) x.optString("SeriesName") else x.optString("Name"), "mt-[0.5rem] truncate text-[1rem] font-semibold", auto = true)
      text(if (ep) "S${x.opt("ParentIndexNumber") ?: "?"}:E${x.opt("IndexNumber") ?: "?"} · ${x.optString("Name")}" else x.optString("ProductionYear").ifEmpty { a.t(when (x.optString("Type")) { "Series" -> "Shows"; "MusicAlbum" -> "Music"; else -> "Films" }) }, "truncate text-[0.85rem] text-ink-faint")
    }
  }
}
