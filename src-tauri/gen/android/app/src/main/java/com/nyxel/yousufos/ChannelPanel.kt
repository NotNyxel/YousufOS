package com.nyxel.yousufos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONObject

/**
 * The menu over a channel (OK): the channels of one category with what's on
 * now, Left / Right for the other categories, and what the coloured buttons
 * do along the bottom. Used by the satellite tuner and the internet player.
 */
@SuppressLint("ViewConstructor")
class ChannelPanel(ctx: Context, private val epg: Boolean) : FrameLayout(ctx) {
  class Item(val key: String, val id: Long, val number: String, val name: String, val json: JSONObject)
  class Group(val label: String, val items: List<Item>)

  var onPick: (Group, Item) -> Unit = { _, _ -> }
  var favourites: MutableSet<String> = HashSet()
  private var groups: List<Group> = emptyList()
  private var group = 0
  private var playing = ""
  private var scale = 1f
  private var okDown = false

  private val gold = 0xFFE8C26A.toInt()
  private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
  private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
    setTextColor(color)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size * scale)
    if (bold) typeface = Typeface.DEFAULT_BOLD
    setSingleLine()
    // Arabic and English names both start next to the number.
    gravity = Gravity.LEFT
    ellipsize = TextUtils.TruncateAt.END
  }

  private lateinit var title: TextView
  private lateinit var left: TextView
  private lateinit var right: TextView
  private lateinit var count: TextView
  private lateinit var list: ListView

  val open: Boolean get() = visibility == View.VISIBLE
  // The highlighted row. Kept here, not in the ListView, whose own selection
  // disappears when Android thinks the screen is being touched.
  private var cursor = 0
  val selected: Item? get() = groups.getOrNull(group)?.items?.getOrNull(cursor)

  private fun moveTo(i: Int) {
    cursor = i
    rows.notifyDataSetChanged()
    list.setSelectionFromTop(i, (list.height * 0.4f).toInt())
  }

  init {
    visibility = View.GONE
  }

  /** Builds the panel. legend: [colour, words] for the bottom row (empty: none). */
  fun build(groups: List<Group>, scale: Float, legend: List<Pair<Int, String>>) {
    this.groups = groups.filter { it.items.isNotEmpty() }
    this.scale = scale
    removeAllViews()
    val box = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      background = GradientDrawable().apply { cornerRadius = dp(22f).toFloat(); setColor(0xF0101418.toInt()); setStroke(dp(1f), 0x26FFFFFF) }
      setPadding(dp(14f), dp(16f), dp(14f), dp(14f))
    }
    val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8f), 0, dp(8f), dp(12f)) }
    left = text(24f, gold, true).apply { text = "◀" }
    right = text(24f, gold, true).apply { text = "▶" }
    title = text(23f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
    count = text(14f, 0x99FFFFFF.toInt()).apply { setPadding(dp(10f), 0, dp(10f), 0) }
    head.addView(left)
    head.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    head.addView(count)
    head.addView(right)
    box.addView(head)
    list = ListView(context).apply {
      divider = null
      isVerticalScrollBarEnabled = false
      selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
      isFocusable = false
    }
    list.adapter = rows
    box.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    if (legend.isNotEmpty()) {
      val foot = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6f), dp(12f), dp(6f), 0) }
      for ((color, words) in legend) {
        val dot = View(context).apply { background = GradientDrawable().apply { cornerRadius = dp(4f).toFloat(); setColor(color) } }
        foot.addView(dot, LinearLayout.LayoutParams(dp(18f), dp(9f)).apply { rightMargin = dp(7f) })
        foot.addView(text(13.5f, 0xD9FFFFFF.toInt()).apply { this.text = words }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
      }
      box.addView(foot)
    }
    addView(box, LayoutParams(dp(if (scale > 1f) 560f else 480f), LayoutParams.MATCH_PARENT, Gravity.START).apply { setMargins(dp(26f), dp(24f), 0, dp(24f)) })
  }

  private val rows = object : BaseAdapter() {
    private val items get() = groups.getOrNull(group)?.items ?: emptyList()
    override fun getCount() = items.size
    override fun getItem(i: Int) = items[i]
    override fun getItemId(i: Int) = i.toLong()
    override fun getView(i: Int, old: View?, parent: ViewGroup): View {
      val row = old as? Row ?: Row()
      row.show(items[i], i == cursor)
      return row
    }
  }

  private inner class Row : LinearLayout(context) {
    val number = text(17f, gold, true).apply { gravity = Gravity.END }
    val name = text(20f, Color.WHITE, true)
    val now = text(14.5f, 0xA6FFFFFF.toInt())
    val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(gold) }
    val heart = text(18f, 0xFFF08080.toInt()).apply { text = "♥" }

    init {
      orientation = HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(10f), dp(6f), dp(12f), dp(6f))
      addView(number, LayoutParams(dp(46f * scale), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(14f) })
      val col = LinearLayout(context).apply { orientation = VERTICAL }
      col.addView(name)
      col.addView(now)
      col.addView(bar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3f)).apply { topMargin = dp(4f) })
      addView(col, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
      addView(heart)
    }

    private val lit = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0xFFF4F1EA.toInt()) }

    fun show(c: Item, on: Boolean) {
      background = if (on) lit else null
      val live = c.key == playing
      number.text = if (live) "▶" else c.number
      name.text = c.name
      name.setTextColor(if (on) Color.BLACK else if (live) gold else Color.WHITE)
      number.setTextColor(if (on) 0xFF7A5C14.toInt() else gold)
      now.setTextColor(if (on) 0xB3000000.toInt() else 0xA6FFFFFF.toInt())
      heart.visibility = if (c.key in favourites) View.VISIBLE else View.GONE
      val e = if (epg) Epg.get(c.id) else null
      now.visibility = if (e == null) View.GONE else View.VISIBLE
      bar.visibility = if (e == null || e.now.isEmpty()) View.GONE else View.VISIBLE
      if (e != null) {
        now.text = if (e.now.isNotEmpty()) e.now else clock(e.nextAt) + "  " + e.next
        if (e.end > e.start) bar.progress = ((System.currentTimeMillis() - e.start) * 1000 / (e.end - e.start)).toInt()
      }
    }
  }

  private fun clock(t: Long) = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(t))

  private fun showGroup(at: Int, key: String?) {
    if (groups.isEmpty()) return
    group = (at + groups.size) % groups.size
    val g = groups[group]
    title.text = g.label
    count.text = "${g.items.size}"
    val more = if (groups.size > 1) View.VISIBLE else View.INVISIBLE
    left.visibility = more
    right.visibility = more
    moveTo(g.items.indexOfFirst { it.key == key }.coerceAtLeast(0))
    loadNow()
  }

  /** The guide for the rows on screen and a few around them. */
  private fun loadNow() {
    if (!epg) return
    val items = groups.getOrNull(group)?.items ?: return
    val at = cursor
    val ids = items.subList((at - 8).coerceAtLeast(0), (at + 14).coerceAtMost(items.size)).map { it.id }
    Epg.load(context, ids) { post { if (open) rows.notifyDataSetChanged() } }
  }

  /** Opens at the channel being watched, in its own category (label) if there. */
  fun show(label: String, key: String) {
    if (groups.isEmpty()) return
    playing = key
    visibility = View.VISIBLE
    val at = groups.indexOfFirst { it.label == label }.takeIf { it >= 0 } ?: groups.indexOfFirst { g -> g.items.any { it.key == key } }.coerceAtLeast(0)
    showGroup(at, key)
    // Placed again once its height is known.
    list.post { if (open) moveTo(cursor) }
  }

  fun hide() {
    visibility = View.GONE
  }

  fun refresh() = rows.notifyDataSetChanged()

  /** A channel was hidden: out of every category. */
  fun remove(key: String) {
    val label = groups.getOrNull(group)?.label
    groups = groups.map { g -> Group(g.label, g.items.filter { it.key != key }) }.filter { it.items.isNotEmpty() }
    if (groups.isEmpty()) return hide()
    group = groups.indexOfFirst { it.label == label }.coerceAtLeast(0)
    moveTo(cursor.coerceIn(0, groups[group].items.size - 1))
    title.text = groups[group].label
    count.text = "${groups[group].items.size}"
  }

  /** Arrows, OK, P+/P- and Back while the panel is open. False: not a panel button. */
  fun key(e: KeyEvent): Boolean {
    val down = e.action == KeyEvent.ACTION_DOWN
    val items = groups.getOrNull(group)?.items ?: return false
    fun move(by: Int) {
      if (!down) return
      // One step past the end goes round, like zapping does.
      val to = cursor + by
      moveTo(if (by == 1 || by == -1) (to + items.size) % items.size else to.coerceIn(0, items.size - 1))
      loadNow()
    }
    when (e.keyCode) {
      KeyEvent.KEYCODE_DPAD_UP -> move(-1)
      KeyEvent.KEYCODE_DPAD_DOWN -> move(1)
      KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> move(-8)
      KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> move(8)
      KeyEvent.KEYCODE_DPAD_LEFT -> if (down && e.repeatCount == 0 && groups.size > 1) showGroup(group - 1, playing)
      KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && e.repeatCount == 0 && groups.size > 1) showGroup(group + 1, playing)
      KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
        // Chosen on release; the press that opened the panel doesn't count.
        if (down) okDown = true
        else if (okDown) {
          okDown = false
          val g = groups[group]
          selected?.let { c -> hide(); onPick(g, c) }
        }
      }
      KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> if (!down) hide()
      else -> return false
    }
    return true
  }
}
