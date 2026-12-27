package com.nyxel.yousufos.nest

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Calendar
import java.util.Date

/** "Ask the TV": what a sentence in English or Arabic wants. Only reading happens here; nothing leaves the TV. */
object Sense {
  private fun rx(s: String) = Regex(s)
  /** One spelling for everything: no marks, أ/إ → ا, ة → ه, ى → ي, ١ → 1. ":" stays, for times. */
  fun plain(s: String): String = Normalizer.normalize(s.map { if (it in '\u0660'..'\u0669') '0' + (it - '\u0660') else it }.joinToString("").lowercase(), Normalizer.Form.NFKD).replace(M, "").replace(ALEF, "ا").replace('ة', 'ه').replace('ى', 'ي').replace(QUOTE, "'").replace(DOT, "$1:$2").replace(OTHER, " ").replace(COLON, " ").replace(SPACE, " ").trim()
  private val M = rx("\\p{M}|\\u0640"); private val ALEF = rx("[أإآٱ]"); private val QUOTE = rx("['’`]"); private val DOT = rx("(\\d)[.](\\d\\d)(?!\\d)"); private val OTHER = rx("[^\\p{L}\\p{N}:' ]+"); private val COLON = rx(":(?!\\d)"); private val SPACE = rx("\\s+")
  fun arabic(s: String) = s.any { it in '\u0600'..'\u06ff' }
  private val made = HashMap<String, Regex>()
  private fun re(l: String) = made.getOrPut(l) { Regex("(?:^|(?<= ))(?:$l)(?= |$)") }
  private fun raw(l: String) = made.getOrPut("!$l") { Regex(l) }
  private fun has(n: String, l: String) = re(l).containsMatchIn(n)
  private fun hit(n: String, l: String) = raw(l).find(n)
  private fun MatchResult.g(i: Int) = groups[i]?.value ?: ""

  private val NUM = linkedMapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty five" to 45, "sixty" to 60, "ninety" to 90,
    "واحده" to 1, "الواحده" to 1, "ثنتين" to 2, "الثانيه" to 2, "ثلاث" to 3, "ثلاثه" to 3, "الثالثه" to 3, "اربع" to 4, "اربعه" to 4, "الرابعه" to 4, "خمس" to 5, "خمسه" to 5, "الخامسه" to 5, "ست" to 6, "سته" to 6, "السادسه" to 6, "سبع" to 7, "سبعه" to 7, "السابعه" to 7, "ثمان" to 8, "ثمانيه" to 8, "الثامنه" to 8, "تسع" to 9, "تسعه" to 9, "التاسعه" to 9, "عشر" to 10, "عشره" to 10, "العاشره" to 10, "الحاديه عشره" to 11, "الثانيه عشره" to 12, "خمسه عشر" to 15, "ربع ساعه" to 15, "عشرين" to 20, "ثلاثين" to 30, "اربعين" to 40)
  private val NUMS = NUM.keys.sortedByDescending { it.length }.joinToString("|")
  private fun num(s: String) = s.toIntOrNull() ?: NUM[s] ?: 0
  private val DAYS = listOf("sunday|sundays|الاحد|احد", "monday|mondays|الاثنين|اثنين", "tuesday|tuesdays|الثلاثاء|ثلاثاء", "wednesday|wednesdays|الاربعاء|اربعاء", "thursday|thursdays|الخميس|خميس", "friday|fridays|الجمعه|جمعه", "saturday|saturdays|السبت|سبت")
  val PRAYERS = listOf("fajr" to "fajr|fajer|fajir|suhoor|suhur|imsak|الفجر|فجر|السحور|سحور|الامساك|امساك", "sunrise" to "sunrise|shuruq|shurooq|الشروق|شروق", "dhuhr" to "dhuhr|duhr|zuhr|thuhr|dhuhur|zuhur|الظهر|ظهر", "asr" to "asr|asar|العصر|عصر", "maghrib" to "maghrib|magrib|maghreb|iftar|sunset|المغرب|مغرب|الافطار|افطار|الفطور|فطور", "isha" to "isha|esha|ishaa|العشاء|عشاء|العشا|عشا")
  private fun cut(n: String, m: MatchResult) = "${n.substring(0, m.range.first)} ${n.substring(m.range.last + 1)}".replace(SPACE, " ").trim()

  /** "in 20 minutes", "بعد نص ساعة" → (minutes, the other words). bare: also without "in". */
  fun span(n: String, bare: Boolean = false): Pair<Int, String>? {
    val l = if (bare) "(?:(?:in|for|after|بعد|لمده|خلال) )?" else "(?:in|after|بعد|خلال) "; val h = "(?:hours?|hrs?|ساعه|ساعات)"; val m = "(?:minutes?|mins?|دقيقه|دقايق|دقيقتين)"
    val forms = listOf<Pair<String, (MatchResult) -> Int>>("$l(?:half an hour|half hour|نص ساعه|نصف ساعه)" to { _ -> 30 }, "$l(?:a quarter of an hour|quarter of an hour|ربع ساعه)" to { _ -> 15 }, "$l(?:an hour and a half|one and a half hours|ساعه ونص|ساعه ونصف|ساعه و نص|ساعه و نصف)" to { _ -> 90 }, "$l(?:two hours|ساعتين)" to { _ -> 120 }, "$l(?:دقيقتين)" to { _ -> 2 },
      "$l(\\d+|$NUMS) $h(?: (?:and )?و?(\\d+|$NUMS) $m)?" to { x -> num(x.g(1)) * 60 + if (x.g(2).isNotEmpty()) num(x.g(2)) else 0 }, "$l(\\d+|$NUMS) $m" to { x -> num(x.g(1)) }, "$l(\\d+)(?:h|س)" to { x -> num(x.g(1)) * 60 }, "$l(\\d+)(?:m|د)" to { x -> num(x.g(1)) }, "$l(?:ساعه|hour)" to { _ -> 60 }, "$l(?:دقيقه|minute)" to { _ -> 1 })
    for ((f, get) in forms) { val x = re(f).find(n) ?: continue; val k = get(x); if (k > 0) return k to cut(n, x) }
    return null
  }
  class When(val time: String, val date: String, val days: List<Int>?, val rest: String)
  private fun two(x: Int) = "%02d".format(java.util.Locale.US, x)
  private fun day(c: Calendar) = "${c.get(Calendar.YEAR)}-${two(c.get(Calendar.MONTH) + 1)}-${two(c.get(Calendar.DATE))}"
  /** Once ("20:00" on a date) or every week (days); null without a time. prayers: today's. */
  fun whenIs(n: String, now: Long, prayers: LongArray?): When? {
    span(n)?.let { (m, rest) -> val c = Calendar.getInstance().apply { timeInMillis = now + m * 60000L }; return When("${two(c.get(Calendar.HOUR_OF_DAY))}:${two(c.get(Calendar.MINUTE))}", day(c), null, rest) }
    var rest = n; fun take(l: String): MatchResult? { val m = re(l).find(rest); if (m != null) rest = cut(rest, m); return m }
    val c = Calendar.getInstance().apply { timeInMillis = now }; val today = c.get(Calendar.DAY_OF_WEEK) - 1; var days: ArrayList<Int>? = null
    if (take("every day|everyday|each day|daily|كل يوم|يوميا|كل ليله|every night|every morning|كل صباح") != null) days = arrayListOf(0, 1, 2, 3, 4, 5, 6)
    val night = has(n, "every night|كل ليله"); val morning = has(n, "every morning|كل صباح")
    if (days == null) for (i in 0..6) { val many = DAYS[i].split("|")[1]; if (take("(?:every|each|كل)(?: يوم)? (?:${DAYS[i]})") != null || has(rest, "(?:$many)") && take(many) != null) days = (days ?: ArrayList()).also { it.add(i) } }
    var on: Int? = null
    if (days == null) { if (take("(?:day after tomorrow|بعد بكره|بعد بكرا|بعد غد|بعد باكر|عقب باجر)") != null) on = 2 else if (take("tomorrow|tmrw|بكره|بكرا|غدا|باكر|باجر|باچر") != null) on = 1 else if (take("today|اليوم") != null) on = 0 else for (i in 0..6) if (take("(?:on |this |next |يوم )?(?:${DAYS[i]})") != null) on = ((i - today + 7) % 7).let { if (it == 0) 7 else it } }
    val pm = take("(?:in the |this )?(?:evening|afternoon)|tonight|at night|مساء|المسا|المساء|بالليل|الليله|الليل|بعد الظهر") != null || night; val am = take("(?:in the |this )?morning|الصبح|صباحا|الصباح|بالصباح") != null || morning
    var h = -1; var min = 0; var sure = false
    for ((i, p) in PRAYERS.withIndex()) { val m = re("(?:(at|after|before|around|by|عند|بعد|قبل|وقت|مع) )(?:صلاه |اذان )?(?:${p.second})(?: prayer)?").find(rest) ?: continue; if (prayers == null) continue; val w = m.g(1); val d = Calendar.getInstance().apply { timeInMillis = prayers[i] + (if (w == "after" || w == "بعد") 15 else if (w == "before" || w == "قبل") -15 else 0) * 60000L }; h = d.get(Calendar.HOUR_OF_DAY); min = d.get(Calendar.MINUTE); sure = true; rest = cut(rest, m); break }
    if (h < 0 && take("(?:at )?(?:noon|midday)") != null) { h = 12; sure = true }
    if (h < 0 && take("(?:at )?midnight|منتصف الليل") != null) { h = 0; sure = true; on = on ?: 1 }
    if (h < 0) {
      val m = re("(?:at |by |around |الساعه |الساعة |ساعه |ع |على )?(\\d{1,2}):(\\d\\d) ?(am|pm|a m|p m|ص|م)?").find(rest) ?: re("(?:at |by |around |الساعه |ع الساعه )?(\\d{1,2}) ?(am|pm|ص|م|o'clock)").find(rest) ?: re("(?:at|by|around|الساعه|ع الساعه|علي الساعه) (\\d{1,2}|$NUMS)(?: (ونص|ونصف|و نص|وربع|و ربع|الا ربع|thirty|fifteen))?(?: (am|pm|ص|م))?").find(rest)
      if (m != null) { val l = m.groupValues.drop(2); val half = l.any { "نص" in it || "thirty" in it }; val quarter = l.firstOrNull { "ربع" in it || "fifteen" in it }; val side = l.firstOrNull { it in SIDES }; h = num(m.g(1)); min = if (Regex("\\d\\d").matches(l.getOrElse(0) { "" })) l[0].toInt() else if (half) 30 else if (quarter != null) (if ("الا" in quarter) -15 else 15) else 0
        if (min < 0) { h = if (h - 1 == 0) 12 else h - 1; min = 45 }; if (h > 24 || min > 59) return null; if (h == 24) h = 0
        if (side != null || pm || am) { val p = if (side != null) side in setOf("pm", "p m", "م") else pm && !am; if (p && h < 12) h += 12; if (!p && h == 12) h = 0; sure = true }
        if (h > 12 || h == 0) sure = true; rest = cut(rest, m) }
    }
    if (h < 0 && (pm || am)) { h = if (am) 8 else 20; sure = true }
    if (h < 0) return null
    // "At 8", today: the next 8 there is. Another day: 1 to 6 is the afternoon.
    if (!sure) { val mins = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); val o = on ?: 0; if (days == null && o == 0 && h * 60 + min <= mins && h < 12 && (h + 12) * 60 + min > mins) h += 12 else if ((days != null || o != 0) && h in 1..6) h += 12 }
    val time = "${two(h)}:${two(min)}"; if (days != null) return When(time, "", days, rest)
    val d = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.DATE, on ?: 0) }; if (on == null && d.timeInMillis <= now) d.add(Calendar.DATE, 1); return When(time, day(d), null, rest)
  }
  private val SIDES = setOf("am", "pm", "a m", "p m", "ص", "م")

  private val PAGES = listOf("home" to "home|home screen|home page|main screen|الرييسيه|الصفحه الرييسيه|الشاشه الرييسيه", "livetv" to "live tv|channels|tv channels|the channels|القنوات|البث المباشر|قنوات", "apps" to "apps|the apps|applications|my apps|التطبيقات|تطبيقات|البرامج", "games" to "games|the games|a game|الالعاب|العاب|لعبه", "prayer" to "what are the prayer times|what are the prayer times today|prayer times today|prayer times|prayers|the prayer times|prayer page|اوقات الصلاه|مواقيت الصلاه|الصلاه",
    "quran" to "quran|the quran|qur'an|the qur'an|koran|القران|القران الكريم|قران|المصحف", "news" to "news|the news|headlines|الاخبار|اخبار", "cameras" to "cameras|the cameras|camera|الكاميرات|كاميرات|الكاميرا", "settings" to "settings|the settings|setup|الاعدادات|اعدادات|الضبط")
  private const val OPEN = "(?:please |can you |could you |i want to |i wanna |let's |lets |ممكن |لو سمحت |ابي |ابغي |ابغا |اريد |بدي |عايز )*(?:open|watch|play|put on|put|show me|show|go to|switch to|change to|change the channel to|turn on|start|launch|see|find|افتح|افتحي|شغل|شغلي|شغلنا|شغللي|حط|حطي|حول علي|حولي علي|روح علي|روح|وريني|فرجيني|اعرض|هات|شوف|اشوف|نشوف|اتفرج علي|دور علي|ابحث عن)"
  private fun strip(n: String) = n.replaceFirst(raw("^$OPEN (?:لي |لنا |me |us )?(?:the channel |channel |the app |قناه |القناه |تطبيق |برنامج )?"), "").replaceFirst(raw(" (?:please|channel|now|app|لو سمحت|من فضلك|الحين|الان)$"), "").replaceFirst(raw("^(?:the channel|channel|قناه|القناه|تطبيق) "), "").trim()
  /** The same letters of a word for loose comparing: "Al-Baqara" = "baqarah" = "albaqarah". */
  private fun loose(s: String) = plain(s).replace(raw("['’ :]"), "").replace(raw("^(al|ال)"), "").replace("aa", "a").replace("ee", "i").replace("oo", "u").removeSuffix("h")
  private fun near(a: String, b: String): Boolean { if (kotlin.math.abs(a.length - b.length) > 1) return false; var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++; val x = a.substring(i); val y = b.substring(i); return x.drop(1) == y.drop(1) || x == y.drop(1) || x.drop(1) == y }
  fun surah(name: String, l: List<Book.Surah>): Book.Surah? { val n = plain(name).replace(raw("^(?:surah?|surat|soora|سوره) "), ""); if (n.toIntOrNull() != null) return l.getOrNull(n.toInt() - 1); val k = loose(n); if (k.length < 2) return null; fun keys(s: Book.Surah) = listOf(loose(s.en), loose(s.ar))
    return l.firstOrNull { k in keys(it) } ?: (if (k.length >= 3) l.firstOrNull { s -> keys(s).any { it.startsWith(k) } } else null) ?: if (k.length >= 4) l.firstOrNull { s -> keys(s).any { near(it, k) } } else null }
  /** The words of the original sentence that a simplified piece stands for (keeps capitals and spelling). */
  private fun original(text: String, piece: String): String { val src = text.split(SPACE).filter { it.isNotEmpty() }; val p = src.map { plain(it) }; val want = piece.split(" ").filter { it.isNotEmpty() }; if (want.isEmpty()) return ""
    for (i in src.indices) { var k = 0; var j = i; while (j < src.size && k < want.size) { val w = p[j].split(" ").filter { it.isNotEmpty() }; if (!w.withIndex().all { (q, x) -> x == want.getOrNull(k + q) }) break; k += w.size; j++ }; if (k == want.size) return src.subList(i, j).joinToString(" ").replace(raw("^[\\s\"'“«:،,-]+|[\\s\"'”»،,.!؟?]+$"), "") }; return piece }
  private fun cap(s: String) = if (s.isEmpty()) s else s[0].uppercase() + s.substring(1)
  /** "milk, eggs and bread" / "حليب وبيض وخبز" → a list. Words that begin with و of their own stay whole. */
  private fun things(t: String) = t.split(raw("\\s*[,،\\n]+\\s*|\\s+(?:and|&|\\+)\\s+|\\s+و\\s+|\\s+و(?!رق|رد|جبات|جبه|جبة|سايد|ساده|سادة|يفر|افل|احد|اقي|عاء)(?=[\\u0600-\\u06ff]{2})")).map { it.replace(Regex("^(?:and|some|a|an|the)\\s+", RegexOption.IGNORE_CASE), "").trim() }.filter { it.isNotEmpty() }

  /** What a sentence means: its kind, and what goes with it. */
  class Wish(val kind: String) { var text = ""; var who = ""; var q = ""; var key = ""; var label = ""; var page = ""; var on = false; var wake = false; var verb = false; var tomorrow = false; var minutes: Any? = null; var time = ""; var date = ""; var days: List<Int>? = null; var items: List<String> = emptyList(); var surah = 0; var ayah = 1; fun at(w: When?): Wish { if (w != null) { time = w.time; date = w.date; days = w.days }; return this } }
  class Around(val now: Long, val prayers: LongArray?, val surahs: List<Book.Surah>, val teams: List<Pair<String, String>>, val people: List<String>, val toggles: List<Pair<String, String>>)
  private fun w(kind: String, f: Wish.() -> Unit = {}) = Wish(kind).apply(f)

  fun understand(text: String, x: Around): Wish {
    val raw = text.trim(); val n = plain(raw); if (n.isEmpty()) return w("empty"); if (raw.startsWith("@ch:")) return w("channel") { q = raw.substring(4) }; if (raw.startsWith("@yt:")) return w("youtube") { q = raw.substring(4) }
    var m: MatchResult?
    // ---- reminders
    m = hit(n, "^(?:please |can you |could you |لو سمحت |ممكن )?(?:remind|reminder|set a reminder|set an alarm|wake|ذكر|ذكري|ذكرني|ذكرنا|ذكروني|تذكير|نبهني|نبه|صحيني|فكرني)(?= |$) ?(.*)$")
    if (m != null) {
      val wake = raw("^(?:.* )?(?:wake|صحيني)").containsMatchIn(n.substring(0, n.length - m.g(1).length)); val self = raw("(?:ذكرني|ذكرنا|ذكروني|نبهني|صحيني|فكرني)").containsMatchIn(n); val t = whenIs(m.g(1), x.now, x.prayers); var rest = (t?.rest ?: m.g(1)).trim(); var who = ""
      if (!self) { val f = hit(rest, "^(?:for )?(me|us|everyone|everybody|the family)(?= |$) ?(.*)$"); if (f != null) rest = f.g(2) else { val g = hit(rest, "^(?:for )?((?:my |our )?\\S+)(?: (.*))?$"); if (g != null && !Regex("to|about|that|of|for|ان|انه|بـ").matches(g.g(1))) { who = g.g(1); rest = g.g(2) } } }
      if (wake && hit(rest, "^up(?= |$)") != null) rest = rest.substring(2).trim()
      rest = rest.replaceFirst(raw("^(?:up )?(?:to|about|that|of|for|and|ان|انه|انو|عن|علي|اني|بان)(?= |$) ?"), "").replaceFirst(raw("(?:^| )(?:at|on|in|ب|في)$"), "").trim()
      var what = original(raw, rest); if (self && raw("^ب(?=\\S{3})").containsMatchIn(rest) && arabic(rest)) what = what.removePrefix("ب"); val name = original(raw, who).replace(Regex("^(my|our) ", RegexOption.IGNORE_CASE), "")
      return w("reminder") { this.text = cap(what); this.who = if (what.isEmpty() && wake) "" else cap(name); this.wake = what.isEmpty() && wake }.at(t)
    }
    // ---- the shopping list
    val list = "(?:shopping list|shopping|grocery list|groceries|list|قايمه المشتريات|قايمه التسوق|قايمه الاغراض|قايمه البقاله|المشتريات|لسته المشتريات|لسته الاغراض|لسته التسوق|القايمه|اللسته|الاغراض)"
    if (hit(n, "^(?:what's|what is|whats|show|show me|read|what do we need|what should we buy|what do i need to buy|شو|وش|ايش|ماذا|ما|ايه|شنو|اقرا|وريني)(?: .*)? ?(?:the |our |my )?$list$") != null || hit(n, "^(?:what do we need|what should we buy|what do i need to buy|شو نحتاج|وش نحتاج|ماذا نحتاج)$") != null || hit(n, "^(?:the )?$list$") != null) return w("list")
    m = hit(n, "^(?:please )?(?:add|put|write|ضيف|ضيفي|اضف|اضيف|زيد|حط|حطي|اكتب|سجل) (.+?) (?:to|on|in|onto|علي|الي|في|ل|لـ|ب|ع) ?(?:the |our |my )?$list(?: list)?$") ?: hit(n, "^(?:please )?(?:add|put|write|ضيف|اضف|زيد|حط|اكتب|سجل) (.+?) (?:للمشتريات|لقايمه المشتريات|لقايمه التسوق|للقايمه|لقايمه الاغراض|للاغراض)$") ?: hit(n, "^(?:ضيف|اضف|زيد|حط|اكتب|سجل) (?:للمشتريات|للقايمه|للاغراض|لقايمه المشتريات|لقايمه التسوق) (.+)$") ?: hit(n, "^$list (?:add )?(.+)$") ?: hit(n, "^(?:we need(?: to buy| some)?|we're out of|we are out of|buy|get some|نحتاج|محتاجين|خلص|خلصنا|اشتر|اشتري|اشتروا|لازم نشتري) (.+)$")
    if (m != null) { val l = things(original(raw, m.g(1))); if (l.isNotEmpty()) return w("shopping") { items = l } }
    // ---- a note for everyone
    hit(n, "^(?:please )?(?:leave a note|write a note|add a note|post a note|make a note|note|tell everyone|tell the family|tell them|اكتب ملاحظه|اترك ملاحظه|حط ملاحظه|ملاحظه|قول للجميع|قول للعايله|خبر الجميع|خبر العايله)(?: (?:saying|that|to say|انه|ان|انو|علي اللوحه))? (.+)$")?.let { return w("note") { this.text = cap(original(raw, it.g(1))) } }
    // ---- the sleep timer
    if (has(n, "sleep timer|sleeptimer|موقت النوم|تايمر النوم|موقت الاطفاء") || hit(n, "^(?:turn|switch|shut|power)(?: the)?(?: tv| screen| it)? off(?= in | at | after | when |$)") != null || hit(n, "^(?:turn|switch|shut) (?:off|down)(?: the)? (?:tv|screen|everything)") != null || hit(n, "^(?:go to sleep|sleep)(?= |$)") != null || hit(n, "^(?:اطفي|طفي|اطف|طف|سكر|اغلق|قفل|اقفل|طفيه)(?= |$)(?: .*)?(?:تلفزيون|تلفاز|شاشه|التي في|tv|بعد|الساعه)") != null) {
      if (has(n, "cancel|stop|remove|don't|dont|الغ|الغي|وقف|اوقف|بدون") || "timer off" in n) return w("sleep") { minutes = "off" }; span(n, true)?.let { return w("sleep") { minutes = minOf(600, it.first) } }; if (has(n, "at the end|when it ends|when this ends|after this|لما يخلص|عند النهايه|بعد ما يخلص")) return w("sleep") { minutes = "end" }
      val t = whenIs(n, x.now, x.prayers); if (t != null && t.date.isNotEmpty()) { val (y, mo, d) = t.date.split("-").map { it.toInt() }; val (h, mi) = t.time.split(":").map { it.toInt() }; val left = Math.round((Calendar.getInstance().apply { clear(); set(y, mo - 1, d, h, mi) }.timeInMillis - x.now) / 60000.0).toInt(); if (left in 1..600) return w("sleep") { minutes = left } }
      return w("sleep")
    }
    // ---- questions
    if (has(n, "birthday|birthdays|bday|عيد ميلاد|ميلاد|اعياد الميلاد")) return w("birthday") { q = x.people.firstOrNull { p -> plain(p).split(" ").any { it.length > 1 && Regex("(?:^| )${Regex.escape(it)}(?:'s|s)?(?= |$)").containsMatchIn(n) } } ?: "" }
    val event = if (has(n, "ramadan|ramadhan|رمضان")) "ramadan" else if (has(n, "eid al adha|adha|عيد الاضحي|الاضحي")) "adha" else if (has(n, "eid|eid al fitr|fitr|العيد|عيد الفطر|عيد")) "eid" else if (has(n, "arafah|arafa|arafat|عرفه")) "arafah" else if (has(n, "ashura|عاشوراء")) "ashura" else ""
    val ask = "when|when's|whens|how long|how many|how much|what time|what's|whats|what|is|will|until|till|days|متي|كم|باقي|بقي|متا|وقت|ايمتي|امتي|موعد|اي ساعه|وين"; val short = n.split(" ").size
    if (event.isNotEmpty() && (has(n, ask) || short <= 3) && !has(n, "watch|open|play|tv|channel|شغل|افتح|قناه|تلفزيون")) return w("event") { key = event }
    val next = has(n, "tomorrow|بكره|بكرا|غدا|باجر"); for ((k, l) in PRAYERS) if (has(n, l) && (has(n, ask) || short <= 2)) return w("prayer") { key = k; tomorrow = next }
    if (hit(n, "(?:next|which|what) prayer(?!s| times)") != null || has(n, "الصلاه الجايه|الصلاه القادمه|الصلاه التاليه|الاذان الجاي|الاذان القادم|متي الاذان|متي الصلاه|when is the adhan|next adhan|next azan")) return w("prayer") { key = "next" }
    val toggle = hit(n, "^(?:turn|switch) (?:on|off) |^turn .+ (?:on|off)$|^(?:enable|disable|activate|deactivate|فعل|عطل) ") != null
    if (!toggle && has(n, "weather|temperature|forecast|rain|raining|hot|cold|الطقس|الجو|تمطر|مطر|الحراره|حراره") && has(n, "$ask|weather|forecast|الطقس|الجو|هل|تمطر")) return w("weather") { tomorrow = next }
    if (hit(n, "^(?:what|what's|whats|tell me)(?: is)?(?: the)? (?:time|time is it|clock)(?: is it)?(?: now)?$") != null || hit(n, "^(?:كم الساعه|الساعه كم|كم الوقت|الوقت)(?: الان| الحين)?$") != null) return w("time")
    if (hit(n, "^(?:what|what's|whats)(?: is)?(?: the| today's)? (?:date|day|hijri date|islamic date)") != null || hit(n, "^(?:what day is it|today's date|كم التاريخ|التاريخ|تاريخ اليوم|اليوم كم|شو التاريخ|ايش التاريخ|وش التاريخ|ما تاريخ اليوم|اي يوم اليوم|التاريخ الهجري)") != null) return w("date")
    if (has(n, "match|game|plays|play|playing|kick off|kickoff|مباراه|مباريات|يلعب|تلعب|يلعبون|ماتش") && (has(n, "$ask|next|القادمه|الجايه|بكره") || has(n, "مباراه|ماتش|match"))) { val team = x.teams.firstOrNull { (a, b) -> listOf(a, b).filter { it.isNotEmpty() }.any { y -> Regex("(?:^| )(?:ل|لل)?${Regex.escape(plain(y))}(?= |$)").containsMatchIn(n) || loose(y).length > 3 && n.replace(" ", "").contains(loose(y)) } }; if (team != null || hit(n, "^(?:play|watch|open)") == null) return w("match") { q = team?.first ?: "" } }
    m = hit(n, "^(?:what's|whats|what is|what are they showing|شو|وش|ايش|ماذا|ما|شنو|ايه)(?: playing| showing| (?:يعرض|في|علي|يشتغل|اللي علي|شغال علي))? (?:on |علي |في )?(?:channel |قناه )?(.+?)(?: (?:now|right now|tonight|الان|الحين|هلا))?$")
    if (m != null && hit(m.g(1), "^(?:the )?(?:tv|television|on|now|you|your|this|name|that)$") == null && hit(n, "(?:^| )(?:on|علي|في|يعرض)(?= )") != null) return w("onNow") { q = m!!.g(1) }
    if (hit(n, "^(?:help|what can (?:you|i) (?:do|say|ask)|what do you do|commands|مساعده|ساعدني|ماذا تستطيع|شو تقدر تسوي|وش تقدر تسوي|ايش تقدر تسوي|ماذا اقول|ماذا يمكنك)") != null) return w("help")
    // ---- the volume
    if (hit(n, "^(?:unmute|sound on|رجع الصوت|شغل الصوت|افتح الصوت)") != null) return w("volume") { key = "unmute" }; if (hit(n, "^(?:mute|silence|quiet|be quiet|shut up|sound off|اكتم|اسكت|كتم|كتم الصوت|اقفل الصوت|طفي الصوت|سكر الصوت)(?= |$)") != null) return w("volume") { key = "mute" }
    if (has(n, "louder|volume up|turn it up|turn up|ارفع|علي الصوت|عل الصوت|زيد الصوت|ارفع الصوت|اعلي") && !has(n, "قناه")) return w("volume") { key = "up" }; if (has(n, "quieter|volume down|turn it down|turn down|lower the volume|اخفض|خفض|وطي|نزل الصوت|قصر الصوت|اوطي")) return w("volume") { key = "down" }
    // ---- YouTube
    m = hit(n, "^(?:(?:please )?(?:search|find|look for|look up|play|watch|open|ابحث|دور|شغل|افتح|حط) )?(?:on |in |في |علي )?(?:youtube|يوتيوب|اليوتيوب) (?:for |عن |علي )?(.+)$") ?: hit(n, "^(?:(?:please )?(?:search|search for|find|look for|look up|play|watch|put on|ابحث عن|ابحث|دور علي|دور|شغل|حط|افتح) )?(.+?) (?:on|in|from|في|علي|من) (?:youtube|يوتيوب|اليوتيوب)$")
    if (m != null && hit(m.g(1), "^(?:app|kids|music|تطبيق|كيدز)$") == null) return w("youtube") { q = original(raw, m!!.g(1).replaceFirst(raw("^(?:for|عن|علي) "), "")) }
    // ---- the Qur'an
    if (has(n, "ayat al kursi|ayatul kursi|ayat alkursi|ayat ul kursi|ايه الكرسي|اية الكرسي")) return w("quran") { surah = 2; ayah = 255 }
    hit(n, "(?:^| )(?:surah|surat|sura|soorah|سوره) (.+)$")?.let { surah(it.g(1).replaceFirst(raw(" (?:please|now|لو سمحت)$"), ""), x.surahs)?.let { s -> return w("quran") { surah = s.n } } }
    hit(n, "^(?:read|recite|اقرا|اتلو) (.+)$")?.let { surah(it.g(1), x.surahs)?.let { s -> return w("quran") { surah = s.n } }; if (has(it.g(1), PAGES.first { p -> p.first == "quran" }.second)) return w("page") { page = "quran" } }
    // ---- small things
    if (hit(n, "^(?:report a bug|report a problem|bug|something is broken|something's broken|it's broken|it's not working|بلغ عن مشكله|بلاغ|مشكله|في مشكله|خربان|ما يشتغل)") != null) return w("bug"); if (has(n, "simple mode|easy mode|الوضع البسيط|الوضع السهل")) return w("simple") { on = !has(n, "off|leave|exit|stop|disable|اطفي|طفي|اخرج|الغ|وقف|عطل") }
    if (hit(n, "^(?:(?:show|open|see) )?(?:the |my |our )?badges$") != null || hit(n, "^(?:(?:افتح|وريني) )?(?:الاوسمه|اوسمه)$") != null) return w("fun") { key = "badges" }; if (hit(n, "(?:our|family's|family) year$|^wrapped$|^سنه العايله$|^سنتنا$") != null) return w("fun") { key = "story" }; if (hit(n, "^(?:(?:show|open|see|افتح|وريني) )?(?:the )?(?:family board|لوحه العايله)$") != null) return w("board")
    // ---- switches ("turn off the news ticker")
    val sw = hit(n, "^(?:turn|switch) (on|off) (?:the )?(.+)$")?.let { it.g(1) to it.g(2) } ?: hit(n, "^(enable|disable|activate|deactivate|فعل|عطل|اوقف|وقف|الغ|شغل|اطفي|طفي) (?:the )?(.+)$")?.let { it.g(1) to it.g(2) } ?: hit(n, "^turn (?:the )?(.+) (on|off)$")?.let { it.g(2) to it.g(1) }
    if (sw != null) { val want = sw.second.split(" ").filter { it != "the" && it != "a" }; fun bare(s: String) = s.removePrefix("ال").removeSuffix("s")
    val hit = x.toggles.firstOrNull { (_, l) -> val k = plain(l).split(" ").map { bare(it) }; want.all { bare(it) in k } && want.size >= minOf(2, k.count { it.length > 2 }) }; if (hit != null) return w("setting") { key = hit.first; label = hit.second; on = sw.first !in setOf("off", "disable", "deactivate", "عطل", "اوقف", "وقف", "الغ", "اطفي", "طفي") } }
    // ---- open something: a page, or a name to look up
    (hit(n, "^(?:channel |قناه |القناه |قناه رقم |channel number )?(\\d{1,4})$") ?: hit(n, "^$OPEN (?:channel |قناه |القناه )?(?:number |رقم )?(\\d{1,4})$"))?.let { return w("number") { q = "${it.g(1).toInt()}" } }
    val q = strip(n).ifEmpty { n }; if (hit(n, " channel$|^(?:channel|قناه) ") == null) for ((p, l) in PAGES) if (Regex("^(?:$l)$").containsMatchIn(q)) return w("page") { page = p }
    return w("open") { this.q = q; this.text = original(raw, q); verb = q != n }
  }
}

/** Does what was understood, and says what happened in the language it was asked in. For the search page and for phones. */
class Asker(private val a: App, private val host: Host) {
  private val o get() = a.o; private val words = HashMap<String, Words>()
  private fun lang(code: String) = if (code == a.t.lang) a.t else words.getOrPut(code) { Words(a.tv.ctx(), code, o.list("languages")) }
  private fun voice(text: String, code: String) = lang(if (Sense.arabic(text)) "ar" else if (code == "ar" || code == "en") code else a.t.lang)
  private fun read(text: String): Sense.Wish {
    val sur = Book.now?.surahs ?: if (Regex("sura|soor|سور|سوره|read|recite|اقر|اتل|kursi|كرسي").containsMatchIn(Sense.plain(text))) Book.load(a.tv.ctx()).surahs else emptyList()
    val tog = listOf("en", "ar").flatMap { c -> Panel.schema(a, lang(c)).flatMap { g -> g.getJSONArray("items").objects().filter { it.optString("type") == "toggle" && !NOT.containsMatchIn(it.optString("key")) }.map { it.optString("key") to it.optString("label") } } }
    return Sense.understand(text, Sense.Around(System.currentTimeMillis(), a.times.today, sur, o.arr("matches.teams").objects().map { it.optString("name") to Football.team(it.optString("name"), "ar") }, o.obj("board").optJSONArray("birthdays")?.objects()?.map { it.optString("name") } ?: emptyList(), tog))
  }
  private fun say(s: String, vararg pick: Pair<String, String>, done: Boolean = false) = JSONObject().put("say", s).apply { if (done) put("done", true); if (pick.isNotEmpty()) put("choices", JSONArray(pick.map { JSONObject().put("label", it.first).put("text", it.second) })) }
  private fun at(x: Sense.Wish, t: Words): String { val (h, m) = x.time.split(":").map { it.toInt() }; val c = Calendar.getInstance(); val l = x.days
    if (l != null) { c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, m); return "${if (l.size == 7) t("Every day") else l.joinToString(", ") { d -> t.date(Calendar.getInstance().apply { set(2026, 0, 4 + d) }.time, "EEEE") }} ${t.time(c.time, o.on("clock24"))}" }
    val (y, mo, d) = x.date.split("-").map { it.toInt() }; c.clear(); c.set(y, mo - 1, d, h, m); return a.brain.whenWords(c.timeInMillis, false, t) }
  private fun note(x: Sense.Wish, t: Words) = if (x.text.isNotEmpty()) (if (x.who.isNotEmpty()) "${x.who}: ${x.text}" else x.text) else if (x.wake) t("Good morning! Time to get up.") else if (x.who.isNotEmpty()) t("{name}, it's time!", "name" to x.who) else t("It's time!")
  /** What OK will do, for the button. */
  private fun describe(x: Sense.Wish, t: Words): JSONObject? { fun d(title: String, text: String) = JSONObject().put("title", t(title)).put("text", text)
    return when (x.kind) { "reminder" -> if (x.time.isNotEmpty()) d("Set a reminder", "${note(x, t)} · ${at(x, t)}") else d("When should the TV remind you?", t(ADD)).put("wait", true); "shopping" -> d("Add to the shopping list", x.items.joinToString(if (t.lang == "ar") "، " else ", ")); "note" -> d("Write on the family board", x.text)
      "sleep" -> d(if (x.minutes == "off") "Cancel the sleep timer" else "Turn off the TV", if (x.minutes is Int) t("in {n} minutes", "n" to x.minutes) else if (x.minutes == "end") t("at the end of what's playing") else ""); "setting" -> d(if (x.on) "Turn on" else "Turn off", x.label)
      "quran" -> d("Open the Qur'an", Book.now?.surahs?.getOrNull(x.surah - 1)?.let { "${if (t.lang == "ar") it.ar else it.en}${if (x.ayah > 1) " ${x.ayah}" else ""}" } ?: ""); "onNow" -> d("What's on now", x.q); "simple" -> d("Simple mode", t(if (x.on) "Turn on" else "Turn off")); "volume" -> d("Volume", t(mapOf("up" to "Louder", "down" to "Quieter", "mute" to "Mute", "unmute" to "Sound on")[x.key]!!)); "bug" -> d("Report a bug", ""); else -> null } }
  private fun answer(x: Sense.Wish, t: Words): String { val now = System.currentTimeMillis(); val h24 = o.on("clock24"); fun time(l: Long) = t.time(Date(l), h24)
    val s = a.times
    return when (x.kind) {
      "prayer" -> { val i = if (x.key == "next") s.next else Sense.PRAYERS.indexOfFirst { it.first == x.key }; val late = x.tomorrow || (if (x.key == "next") s.isTomorrow else s.today[i] <= now); val d = if (late) s.tomorrow[i] else s.today[i]; "${t(Times.EN[i])}: ${if (late) "${t("Tomorrow")} " else ""}${time(d)} · ${t("in {time}", "time" to Times.left(d - now, t))}" }
      "event" -> { val e = Hijri.coming(o.int("prayer.hijriOffset")).firstOrNull { if (x.key == "eid") it.e.key == "fitr" || it.e.key == "adha" else it.e.key == x.key }; if (e == null) t("I don't know that one.") else { val n = if (t.lang == "ar") e.e.ar else t(e.e.en); if (e.days == 0) "$n: ${t("Today")}" else "$n: ${t("in {n} days", "n" to e.days)}${if (t.lang == "ar") "،" else ","} ${t.date(e.date, "EEEEdMMMM")} (${t("by calculation; the moon decides")})" } }
      "weather" -> { val d = if (x.tomorrow) Calendar.getInstance().apply { add(Calendar.DATE, 1); set(Calendar.HOUR_OF_DAY, 14) }.time else Date(); val w = Weather.kept(a.tv.ctx().filesDir, o.num("location.lat"), o.num("location.lng"), d); if (w == null) t("There's no forecast yet. The TV gets it when it's online.") else "${if (x.tomorrow) "${t("Tomorrow")}: " else "${w.temp}°, "}${t(Weather.LABELS[w.code] ?: "Cloudy")}. ${t("High {hi}°, low {lo}°", "hi" to w.hi, "lo" to w.lo)}" }
      "time" -> time(now); "date" -> "${t.date(Date(now), "EEEEdMMMMyyyy")} · ${Hijri.of(Calendar.getInstance(), o.int("prayer.hijriOffset")).name(t.lang in setOf("ar", "ur", "fa"))}"
      "birthday" -> { val l = Board.days(o.obj("board").optJSONArray("birthdays")?.objects() ?: emptyList(), now); val b = if (x.q.isEmpty()) l.firstOrNull() else l.firstOrNull { it.name == x.q }; if (b == null) t("No birthdays yet. Add them on a phone: Family.") else "${b.name}: ${if (b.left == 0) t("Today") else if (b.left == 1) t("Tomorrow") else t.date(Date(b.at.timeInMillis), if (b.left < 7) "EEEE" else "dMMMM")}${if (b.left > 1) " · ${t("in {n} days", "n" to b.left)}" else ""}" }
      "match" -> if (o.arr("matches.teams").length() == 0) t("No team is followed yet. Choose some on a phone: Family.") else { val m = a.brain.coming.firstOrNull { x.q.isEmpty() || it.optJSONObject("home")?.optString("name") == x.q || it.optJSONObject("away")?.optString("name") == x.q }; if (m == null) t("No match is planned yet.") else "${Football.name(m, t.lang)}: ${if (m.optLong("at") <= now) t("Playing now") else a.brain.whenWords(m.optLong("at"), m.optBoolean("noTime"), t)}" }
      "list" -> { val l = o.obj("board").optJSONArray("shopping")?.objects()?.filter { !it.optBoolean("done") }?.map { it.optString("text") } ?: emptyList(); if (l.isEmpty()) t("The shopping list is empty.") else "${t("Shopping list: {n}", "n" to l.size)}\n${l.joinToString(if (t.lang == "ar") "، " else ", ")}" }
      else -> t("Ask for a channel, an app, a surah, a prayer time, the weather or a match. Or say “remind me at 8 to…”, “add milk to the list”, “turn off the TV in 30 minutes”.") } }
  /** While typing: the answer to a question, or what OK would do. Null: it's a search. Not on the drawing thread. */
  fun look(text: String): JSONObject? { val x = read(text); val t = voice(text, ""); return if (x.kind in QUESTIONS) say(answer(x, t)) else describe(x, t)?.let { JSONObject().put("do", it) } }
  fun run(text: String, then: (Any?) -> Unit) { a.work { val r = try { run(text, "", "", false) } catch (e: Exception) { say(e.message ?: "$e") }; { then(r) } } }
  private fun appFor(q: String): Pair<AppInfo?, AppInfo?> { val ar = lang("ar"); fun names(p: AppInfo) = (listOf(p.name, ar(p.name)) + (ALSO[p.id] ?: emptyList())).map { Sense.plain(it) }
    val l = a.apps.filter { !it.hidden }; return l.firstOrNull { q in names(it) } to if (q.length >= 3) l.firstOrNull { p -> names(p).any { it.startsWith(q) } } else null }
  private fun watch(c: JSONObject, t: Words): JSONObject { a.sync { a.channel(c) }; return say(t("Opening {name}", "name" to c.optString("name")), done = true) }
  private fun tube(q: String, t: Words): JSONObject { val p = a.apps.firstOrNull { it.id == "youtube" } ?: return say(t("YouTube isn't here.")); a.sync { a.brain.launch(p, "https://www.youtube.com/results?search_query=${Web.code(q)}") }; return say(t("Searching YouTube for “{q}”", "q" to q), done = true) }

  /** who: a phone's id, "" for the TV itself; basic: that phone may not change things. Not on the drawing thread. */
  fun run(text: String, who: String, code: String, basic: Boolean): JSONObject {
    if (text.startsWith("@undo:")) { if (basic) return say(""); val id = text.substring(6); a.sync { o.set("notes.list", JSONArray(o.arr("notes.list").objects().filter { it.optString("id") != id })) }; return say(voice("", code)("Removed."), done = true) }
    val x = read(text); val t = voice(if (text.startsWith("@")) "" else text, code); if (x.kind == "empty") return say(""); if (x.kind in QUESTIONS) return say(answer(x, t), done = true)
    fun act(name: String, args: JSONObject): JSONObject? = a.panel_.act(name, args, who).optString("error").let { if (it.isEmpty()) null else say(t(it)) }
    val no = say(t("This phone can't do that. A phone with full control can allow it: More, People.")); val locked = o.on("lock.on") && o.str("lock.pin").isNotEmpty() && !Kids.on(o) && who.isEmpty()
    when (x.kind) {
      "reminder" -> { if (basic) return no; if (x.time.isEmpty()) return say("${t("When should the TV remind you?")} ${t(ADD)}"); val id = System.currentTimeMillis().toString(36); val n = JSONObject().put("id", id).put("text", note(x, t).take(200)).put("time", x.time).put("sound", true).put("on", true); if (x.days != null) n.put("days", JSONArray(x.days)) else n.put("date", x.date); a.sync { o.set("notes.list", JSONArray(o.arr("notes.list").objects() + n)) }; return say("✓ ${n.optString("text")}\n${at(x, t)}", t("Undo") to "@undo:$id", done = true) }
      "shopping" -> return act("board.item", JSONObject().put("text", x.items.joinToString("\n"))) ?: say("✓ ${t("On the shopping list")}: ${x.items.joinToString(if (t.lang == "ar") "، " else ", ")}", done = true)
      "note" -> return act("board.note", JSONObject().put("text", x.text)) ?: say("✓ ${t("On the family board")}: ${x.text}", done = true)
      "sleep" -> { val m = x.minutes ?: return say(t("When should it turn off?"), *listOf(15, 30, 60, 120).map { t("in {n} minutes", "n" to it) to "sleep timer $it minutes" }.toTypedArray()); a.sync { a.brain.sleepSet(m) }; return say("✓ ${if (m == "off") t("Sleep timer off") else if (m == "end") t("Sleep timer: at the end of what's playing") else t("Sleep timer: {n} min", "n" to m)}", done = true) }
      "setting" -> { if (basic) return no; if (locked) return say(t("The settings are locked on this TV.")); a.sync { o.set(x.key, x.on) }; return say("✓ ${x.label}: ${t(if (x.on) "On" else "Off")}", done = true) }
      "simple" -> { if (basic) return no; if (locked) return say(t("The settings are locked on this TV.")); a.sync { a.brain.simple(x.on) }; return say("✓ ${t("Simple mode")}: ${t(if (x.on) "On" else "Off")}", done = true) }
      "volume" -> { if (x.key == "mute" || x.key == "unmute") a.tv.mute(x.key == "mute") else repeat(2) { a.tv.volume(if (x.key == "down") -1 else 1) }; return say("✓", done = true) }
      "quran" -> { val b = Book.load(a.tv.ctx()); val s = b.surahs[x.surah - 1]; a.sync { a.tv.toFront(); a.go("quran", ""); a.read(s.start + minOf(x.ayah, s.count) - 1, false) }; return say("✓ ${describe(x, t)!!.optString("text")}", done = true) }
      "page" -> { a.sync { if (who.isNotEmpty()) a.tv.toFront(); a.go(x.page, "") }; return say("✓", done = true) }; "board" -> { a.sync { if (who.isNotEmpty()) a.tv.toFront(); host.sheet(Board()) }; return say("✓", done = true) }
      "fun" -> return act("panel.fun", JSONObject().put("what", x.key)) ?: say("✓", done = true); "bug" -> { if (who.isNotEmpty()) return say(t("Tell what's wrong under More, Report a bug. The last 30 seconds go with it.")); a.sync { a.web("report", null) {} }; return say("", done = true) }
      "youtube" -> return tube(x.q, t); "channel" -> return host.live.findUrl(x.q)?.let { watch(it, t) } ?: say(t("Channel not found")); "number" -> return host.live.byNumber(x.q)?.let { watch(it, t) } ?: say(t("There's no channel {n}.", "n" to x.q))
      "onNow" -> { val c = host.live.named(x.q, false).firstOrNull()?.first ?: return say(t("Channel not found")); val id = c.optLong("id"); val p = if (id > 0) a.panel_.programmes(listOf(id))[id] else null; val open = t("Watch {name}", "name" to c.optString("name")) to "@ch:${c.optString("url")}"; return if (p != null && p.now.isNotEmpty()) say("${c.optString("name")}: ${p.now}${if (p.next.isNotEmpty()) "\n${t("Next")}: ${p.next}" else ""}", open, done = true) else say(t("{name} doesn't say what's on.", "name" to c.optString("name")), open) }
      else -> { val (exact, close) = appFor(x.q); fun go(p: AppInfo): JSONObject { a.sync { a.brain.launch(p) }; return say(t("Opening {name}", "name" to p.name), done = true) }; if (exact != null) return go(exact); val hits = host.live.named(x.q, x.verb); val top = hits.firstOrNull()?.second ?: 0; if (close != null && top < 90) return go(close)
        if (hits.isNotEmpty() && (x.verb || top >= 80)) { if (top == 100 || hits.size == 1 || x.verb && top >= 90 && (hits.getOrNull(1)?.second ?: 0) < 90) return watch(hits[0].first, t); return say(t("Which one?"), *hits.take(6).map { (c, _) -> "${c.optString("number").let { if (it.isEmpty()) "" else "$it · " }}${c.optString("name")}" to "@ch:${c.optString("url")}" }.toTypedArray()) }
        return if (a.apps.any { it.id == "youtube" }) say(t("I didn't find “{q}”.", "q" to x.text), t("Search YouTube for “{q}”", "q" to x.text) to "@yt:${x.text}") else say(t("I didn't find “{q}”.", "q" to x.text)) }
    }
  }
  private companion object {
    val QUESTIONS = setOf("prayer", "event", "weather", "time", "date", "birthday", "match", "list", "help"); val NOT = Regex("^(help|updates|admin|notify|kids|lock)\\b"); const val ADD = "Add a time: “at 8”, “in 20 minutes”, “tomorrow”, “after Maghrib”"
    /** How people here write the apps' names. */
    val ALSO = mapOf("youtube" to listOf("يوتيوب", "اليوتيوب", "يوتوب"), "netflix" to listOf("نتفلكس", "نتفليكس", "نيتفلكس", "نيتفليكس"), "shahid" to listOf("شاهد"), "disneyplus" to listOf("ديزني", "ديزني بلس", "disney", "disney plus"), "primevideo" to listOf("برايم", "برايم فيديو", "amazon prime", "prime", "امازون برايم"), "osnplus" to listOf("osn", "او اس ان"), "starzplay" to listOf("ستارزبلاي", "ستارز بلاي", "starz play", "starz"), "tod" to listOf("تود"), "spotify" to listOf("سبوتيفاي"), "anghami" to listOf("انغامي"), "youtubekids" to listOf("يوتيوب كيدز", "يوتيوب اطفال", "يوتيوب للاطفال"), "youtubemusic" to listOf("يوتيوب ميوزك"), "browser" to listOf("المتصفح", "internet", "الانترنت", "the browser"), "jellyfin" to listOf("جيلي فن", "جيليفن", "my films", "افلامي"), "appletv" to listOf("ابل تي في", "apple tv"), "twitch" to listOf("تويتش"))
  }
}
