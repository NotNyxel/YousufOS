package com.nyxel.yousufos

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import kotlin.math.abs

/** The fonts (assets/fonts), by the names the settings know. */
object Faces {
  private val made = HashMap<String, Typeface>()
  /** What each is made of: the first file that has a letter draws it. "+" in front: thickness can be anything. */
  private val files = mapOf(
    "ui" to listOf("+manrope", "+kufi", "+manrope-ext"), "kufi" to listOf("+kufi", "+manrope"), "amiri" to listOf("amiri"), "mushaf" to listOf("mushaf", "amiri"),
    "inter" to listOf("+inter", "+kufi", "+inter-ext"), "outfit" to listOf("+outfit", "+kufi", "+manrope-ext"), "cairo" to listOf("+cairo", "+cairo-ar"), "readex" to listOf("+readex", "+readex-ar"),
    "tajawal" to listOf("tajawal", "tajawal-ar"), "plex" to listOf("plex", "plex-ar"), "scheherazade" to listOf("scheherazade"), "naskh" to listOf("+naskh"),
  )
  /** Drawn ones that come in a few thicknesses instead. */
  private val steps = mapOf("tajawal" to intArrayOf(400, 500, 700), "plex" to intArrayOf(300, 400, 600, 700), "scheherazade" to intArrayOf(400, 700))

  @Synchronized fun get(ctx: Context, family: String, weight: Int): Typeface {
    // A document from a phone names fonts that aren't here: Android's own then, as in the page.
    if (family == "sans" || family == "serif") return made.getOrPut("$family${weight >= 600}") { Typeface.create(if (family == "sans") Typeface.SANS_SERIF else Typeface.SERIF, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL) }
    val list = files[family] ?: files["ui"]!!
    val step = steps[family]
    val w = if (step != null) step.minByOrNull { abs(it - weight) }!! else if (list[0][0] == '+') weight.coerceIn(200, 900) else 400
    return made.getOrPut("$family$w") {
      try {
        if (Build.VERSION.SDK_INT < 29) throw IllegalStateException()
        val f = { name: String ->
          val v = name[0] == '+'
          val b = android.graphics.fonts.Font.Builder(ctx.assets, "fonts/${name.removePrefix("+")}${if (step != null) "-$w" else ""}.ttf").setWeight(400)
          if (v) b.setFontVariationSettings("'wght' $w")
          android.graphics.fonts.FontFamily.Builder(b.build()).build()
        }
        val b = Typeface.CustomFallbackBuilder(f(list[0]))
        for (x in list.drop(1)) b.addCustomFallback(f(x))
        b.setSystemFallback(if (list[0][0] == '+') "sans-serif" else "serif").build()
      } catch (_: Exception) {
        if (family != "ui") get(ctx, "ui", weight) else if (w >= 650) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
      }
    }
  }
}

