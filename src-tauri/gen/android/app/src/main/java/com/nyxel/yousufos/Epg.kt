package com.nyxel.yousufos

import android.content.Context
import android.media.tv.TvContract
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** What's on now and next on a satellite channel, as far as the broadcaster sends it. */
object Epg {
  class Info(val now: String, val start: Long, val end: Long, val next: String, val nextAt: Long, val read: Long)

  private val cache = ConcurrentHashMap<Long, Info>()
  private val pool = Executors.newSingleThreadExecutor()
  private const val FRESH = 4 * 60_000L

  /** Known already (null: not read yet, or nothing sent). */
  fun get(id: Long): Info? = cache[id]?.takeIf { it.now.isNotEmpty() || it.next.isNotEmpty() }

  private fun stale(id: Long): Boolean {
    val i = cache[id] ?: return true
    val t = System.currentTimeMillis()
    return t - i.read > FRESH || (i.end in 1 until t)
  }

  /** Reads these channels in the background, then calls done (on that thread). */
  fun load(ctx: Context, ids: List<Long>, done: () -> Unit) {
    val app = ctx.applicationContext
    val want = ids.filter { it > 0 && stale(it) }
    if (want.isEmpty()) {
      done(); return
    }
    pool.execute {
      for (id in want) cache[id] = read(app, id)
      done()
    }
  }

  private fun read(ctx: Context, id: Long): Info {
    val t = System.currentTimeMillis()
    var now = ""; var start = 0L; var end = 0L; var next = ""; var nextAt = 0L
    try {
      ctx.contentResolver.query(
        TvContract.buildProgramsUriForChannel(id, t, t + 6 * 3600_000L),
        arrayOf(TvContract.Programs.COLUMN_TITLE, TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS, TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS),
        null, null, TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS,
      )?.use { c ->
        while (c.moveToNext() && next.isEmpty()) {
          val title = (c.getString(0) ?: "").trim()
          if (title.isEmpty()) continue
          val s = c.getLong(1); val e = c.getLong(2)
          if (s <= t && e > t) {
            now = title; start = s; end = e
          } else if (s > t) {
            next = title; nextAt = s
          }
        }
      }
    } catch (_: Exception) {
      // Not allowed, or this TV keeps no guide.
    }
    return Info(now, start, end, next, nextAt, t)
  }
}
