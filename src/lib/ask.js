// "Ask the TV": what a sentence in English or Arabic wants. Only reading
// happens here (no network, nothing leaves the TV); ask-run.js does it.

const DIGITS = "٠١٢٣٤٥٦٧٨٩";
/** One spelling for everything: no marks, أ/إ → ا, ة → ه, ى → ي, ١ → 1. ":" stays, for times. */
export const plain = (s) =>
  String(s || "")
    .replace(/[٠-٩]/g, (d) => DIGITS.indexOf(d))
    .toLowerCase()
    .normalize("NFKD")
    .replace(/\p{M}|\u0640/gu, "")
    .replace(/[أإآٱ]/g, "ا")
    .replace(/ة/g, "ه")
    .replace(/ى/g, "ي")
    .replace(/['’`]/g, "'")
    .replace(/(\d)[.](\d\d)(?!\d)/g, "$1:$2")
    .replace(/[^\p{L}\p{N}:' ]+/gu, " ")
    .replace(/:(?!\d)/g, " ")
    .replace(/\s+/g, " ")
    .trim();
export const isArabic = (s) => /[\u0600-\u06ff]/.test(s);
// \b doesn't know Arabic letters: words are found between spaces.
const W = (list) => `(?:^|(?<= ))(?:${list})(?= |$)`;
const re = (list) => new RegExp(W(list), "u");
const has = (n, list) => re(list).test(n);

// ------------------------------------------------------------------ time
const NUM = { a: 1, an: 1, one: 1, two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, ten: 10, eleven: 11, twelve: 12, fifteen: 15, twenty: 20, thirty: 30, forty: 40, "forty five": 45, sixty: 60, ninety: 90,
  واحده: 1, الواحده: 1, ثنتين: 2, الثانيه: 2, ثلاث: 3, ثلاثه: 3, الثالثه: 3, اربع: 4, اربعه: 4, الرابعه: 4, خمس: 5, خمسه: 5, الخامسه: 5, ست: 6, سته: 6, السادسه: 6, سبع: 7, سبعه: 7, السابعه: 7, ثمان: 8, ثمانيه: 8, الثامنه: 8, تسع: 9, تسعه: 9, التاسعه: 9, عشر: 10, عشره: 10, العاشره: 10, "الحاديه عشره": 11, "الثانيه عشره": 12, "خمسه عشر": 15, "ربع ساعه": 15, عشرين: 20, ثلاثين: 30, اربعين: 40 };
const NUMS = Object.keys(NUM).sort((a, b) => b.length - a.length).join("|");
const num = (s) => (/^\d+$/.test(s) ? +s : NUM[s]);
const DAYS = [["sunday|sundays|الاحد|احد"], ["monday|mondays|الاثنين|اثنين"], ["tuesday|tuesdays|الثلاثاء|ثلاثاء"], ["wednesday|wednesdays|الاربعاء|اربعاء"], ["thursday|thursdays|الخميس|خميس"], ["friday|fridays|الجمعه|جمعه"], ["saturday|saturdays|السبت|سبت"]].map(([x]) => x);
export const PRAYER_WORDS = { fajr: "fajr|fajer|fajir|suhoor|suhur|imsak|الفجر|فجر|السحور|سحور|الامساك|امساك", sunrise: "sunrise|shuruq|shurooq|الشروق|شروق", dhuhr: "dhuhr|duhr|zuhr|thuhr|dhuhur|zuhur|الظهر|ظهر", asr: "asr|asar|العصر|عصر", maghrib: "maghrib|magrib|maghreb|iftar|sunset|المغرب|مغرب|الافطار|افطار|الفطور|فطور", isha: "isha|esha|ishaa|العشاء|عشاء|العشا|عشا" };
const pad = (x) => String(x).padStart(2, "0");
const day = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const clock = (d) => `${pad(d.getHours())}:${pad(d.getMinutes())}`;

/** "in 20 minutes", "بعد نص ساعة" → {minutes, rest}. bare: also without "in". */
export function span(n, bare = false) {
  const lead = bare ? "(?:(?:in|for|after|بعد|لمده|خلال) )?" : "(?:in|after|بعد|خلال) ";
  const H = "(?:hours?|hrs?|ساعه|ساعات)";
  const M = "(?:minutes?|mins?|دقيقه|دقايق|دقايق|دقيقتين)";
  const forms = [
    [`${lead}(?:half an hour|half hour|نص ساعه|نصف ساعه)`, () => 30],
    [`${lead}(?:a quarter of an hour|quarter of an hour|ربع ساعه)`, () => 15],
    [`${lead}(?:an hour and a half|one and a half hours|ساعه ونص|ساعه ونصف|ساعه و نص|ساعه و نصف)`, () => 90],
    [`${lead}(?:two hours|ساعتين)`, () => 120],
    [`${lead}(?:دقيقتين)`, () => 2],
    [`${lead}(\\d+|${NUMS}) ${H}(?: (?:and )?و?(\\d+|${NUMS}) ${M})?`, (m) => num(m[1]) * 60 + (m[2] ? num(m[2]) : 0)],
    [`${lead}(\\d+|${NUMS}) ${M}`, (m) => num(m[1])],
    [`${lead}(\\d+)(?:h|س)`, (m) => +m[1] * 60],
    [`${lead}(\\d+)(?:m|د)`, (m) => +m[1]],
    [`${lead}(?:ساعه|hour)`, () => 60],
    [`${lead}(?:دقيقه|minute)`, () => 1],
  ];
  for (const [f, get] of forms) {
    const m = n.match(re(f));
    if (m) {
      const minutes = get(m);
      if (minutes > 0) return { minutes, rest: cut(n, m) };
    }
  }
  return null;
}
const cut = (n, m) => `${n.slice(0, m.index)} ${n.slice(m.index + m[0].length)}`.replace(/\s+/g, " ").trim();

/**
 * When something should happen: {time: "20:00", date: "2026-12-26"} once, or
 * {time, days: [5]} every week; null without a time. rest: the other words.
 * prayers: today's times, for "after Maghrib".
 */
export function when(n, now, prayers) {
  const s = span(n);
  if (s) {
    const d = new Date(now.getTime() + s.minutes * 60000);
    return { time: clock(d), date: day(d), rest: s.rest };
  }
  let rest = n;
  const take = (list) => {
    const m = rest.match(re(list));
    if (m) rest = cut(rest, m);
    return m;
  };
  // The day(s)
  let days = null;
  if (take("every day|everyday|each day|daily|كل يوم|يوميا|كل ليله|every night|every morning|كل صباح")) days = [0, 1, 2, 3, 4, 5, 6];
  const night = has(n, "every night|كل ليله");
  const morning = has(n, "every morning|كل صباح");
  if (!days) for (let i = 0; i < 7; i++) if (take(`(?:every|each|كل)(?: يوم)? (?:${DAYS[i]})`) || (has(rest, `(?:${DAYS[i].split("|")[1]})`) && take(DAYS[i].split("|")[1]))) days = [...(days || []), i];
  let on = null;
  if (!days) {
    if (take("(?:day after tomorrow|بعد بكره|بعد بكرا|بعد غد|بعد باكر|عقب باجر)")) on = 2;
    else if (take("tomorrow|tmrw|بكره|بكرا|غدا|باكر|باجر|باچر")) on = 1;
    else if (take("today|اليوم")) on = 0;
    else for (let i = 0; i < 7; i++) if (take(`(?:on |this |next |يوم )?(?:${DAYS[i]})`)) on = (i - now.getDay() + 7) % 7 || 7;
  }
  // The part of the day
  const pm = !!take("(?:in the |this )?(?:evening|afternoon)|tonight|at night|مساء|المسا|المساء|بالليل|الليله|الليل|بعد الظهر") || night;
  const am = !!take("(?:in the |this )?morning|الصبح|صباحا|الصباح|بالصباح") || morning;
  // The time
  let h = null;
  let min = 0;
  let sure = false;
  let m;
  for (const [key, list] of Object.entries(PRAYER_WORDS)) {
    m = rest.match(re(`(?:(at|after|before|around|by|عند|بعد|قبل|وقت|مع) )(?:صلاه |اذان )?(?:${list})(?: prayer)?`));
    if (m && prayers?.[key]) {
      const d = new Date(prayers[key].getTime() + (/after|بعد/.test(m[1]) ? 15 : /before|قبل/.test(m[1]) ? -15 : 0) * 60000);
      [h, min, sure] = [d.getHours(), d.getMinutes(), true];
      rest = cut(rest, m);
      break;
    }
  }
  if (h === null && take("(?:at )?(?:noon|midday)")) [h, sure] = [12, true];
  if (h === null && take("(?:at )?midnight|منتصف الليل")) [h, sure, on] = [0, true, on ?? 1];
  if (h === null) {
    m = rest.match(re(`(?:at |by |around |الساعه |الساعة |ساعه |ع |على )?(\\d{1,2}):(\\d\\d) ?(am|pm|a m|p m|ص|م)?`)) || rest.match(re(`(?:at |by |around |الساعه |ع الساعه )?(\\d{1,2}) ?(am|pm|ص|م|o'clock)`)) || rest.match(re(`(?:at|by|around|الساعه|ع الساعه|علي الساعه) (\\d{1,2}|${NUMS})(?: (ونص|ونصف|و نص|وربع|و ربع|الا ربع|thirty|fifteen))?(?: (am|pm|ص|م))?`));
    if (m) {
      const half = m.find((x, i) => i > 1 && /نص|thirty/.test(x || ""));
      const quarter = m.find((x, i) => i > 1 && /ربع|fifteen/.test(x || ""));
      const side = m.find((x, i) => i > 1 && /^(am|pm|a m|p m|ص|م)$/.test(x || ""));
      h = num(m[1]);
      min = /^\d\d$/.test(m[2] || "") ? +m[2] : half ? 30 : quarter ? (/الا/.test(quarter) ? -15 : 15) : 0;
      if (min < 0) [h, min] = [h - 1 || 12, 45];
      if (h > 24 || min > 59) return null;
      if (h === 24) h = 0;
      if (side || pm || am) {
        const p = side ? /^(pm|p m|م)$/.test(side) : pm && !am;
        if (p && h < 12) h += 12;
        if (!p && h === 12) h = 0;
        sure = true;
      }
      if (h > 12 || h === 0) sure = true;
      rest = cut(rest, m);
    }
  }
  if (h === null && (pm || am)) [h, sure] = [am ? 8 : 20, true];
  if (h === null) return null;
  // "At 8", today: the next 8 there is. Another day: 1 to 6 is the afternoon.
  if (!sure) {
    const mins = now.getHours() * 60 + now.getMinutes();
    if (!days && !on && h * 60 + min <= mins && h < 12 && (h + 12) * 60 + min > mins) h += 12;
    else if ((days || on) && h >= 1 && h <= 6) h += 12;
  }
  const time = `${pad(h)}:${pad(min)}`;
  if (days) return { time, days, rest };
  const d = new Date(now);
  d.setHours(h, min, 0, 0);
  d.setDate(d.getDate() + (on || 0));
  if (on === null && d <= now) d.setDate(d.getDate() + 1);
  return { time, date: day(d), rest };
}

// --------------------------------------------------------------- the rest
const PAGE_WORDS = {
  home: "home|home screen|home page|main screen|الرييسيه|الصفحه الرييسيه|الشاشه الرييسيه",
  livetv: "live tv|channels|tv channels|the channels|القنوات|البث المباشر|قنوات",
  apps: "apps|the apps|applications|my apps|التطبيقات|تطبيقات|البرامج",
  games: "games|the games|a game|الالعاب|العاب|لعبه",
  prayer: "what are the prayer times|what are the prayer times today|prayer times today|prayer times|prayers|the prayer times|prayer page|اوقات الصلاه|مواقيت الصلاه|الصلاه",
  quran: "quran|the quran|qur'an|the qur'an|koran|القران|القران الكريم|قران|المصحف",
  news: "news|the news|headlines|الاخبار|اخبار",
  cameras: "cameras|the cameras|camera|الكاميرات|كاميرات|الكاميرا",
  settings: "settings|the settings|setup|الاعدادات|اعدادات|الضبط",
};
const OPEN = "(?:please |can you |could you |i want to |i wanna |let's |lets |ممكن |لو سمحت |ابي |ابغي |ابغا |اريد |بدي |عايز )*(?:open|watch|play|put on|put|show me|show|go to|switch to|change to|change the channel to|turn on|start|launch|see|find|افتح|افتحي|شغل|شغلي|شغلنا|شغللي|حط|حطي|حول علي|حولي علي|روح علي|روح|وريني|فرجيني|اعرض|هات|شوف|اشوف|نشوف|اتفرج علي|دور علي|ابحث عن)";
const strip = (n) => n.replace(new RegExp(`^${OPEN} (?:لي |لنا |me |us )?(?:the channel |channel |the app |قناه |القناه |تطبيق |برنامج )?`, "u"), "").replace(/ (?:please|channel|now|app|لو سمحت|من فضلك|الحين|الان)$/u, "").replace(/^(?:the channel|channel|قناه|القناه|تطبيق) /u, "").trim();
const ME = "me|us|everyone|everybody|the family";

/** The same letters of a word for loose comparing: "Al-Baqara" = "baqarah" = "albaqarah". */
const loose = (s) => plain(s).replace(/['’ :]/g, "").replace(/^(al|ال)/, "").replace(/aa/g, "a").replace(/ee/g, "i").replace(/oo/g, "u").replace(/h$/, "");
export function surahOf(name, surahs = []) {
  const n = plain(name).replace(/^(?:surah?|surat|soora|سوره) /, "");
  if (/^\d+$/.test(n)) return surahs[+n - 1] || null;
  const k = loose(n);
  if (k.length < 2) return null;
  const keys = (s) => [loose(s.en), loose(s.ar.replace(/^سورة /, "").replace(/^سُورَةُ /, ""))];
  return surahs.find((s) => keys(s).includes(k)) || (k.length >= 3 && surahs.find((s) => keys(s).some((x) => x.startsWith(k)))) || (k.length >= 4 && surahs.find((s) => keys(s).some((x) => near(x, k)))) || null;
}
function near(a, b) {
  if (Math.abs(a.length - b.length) > 1) return false;
  let i = 0;
  while (i < a.length && a[i] === b[i]) i++;
  const [x, y] = [a.slice(i), b.slice(i)];
  return x.slice(1) === y.slice(1) || x === y.slice(1) || x.slice(1) === y;
}

/** The words of the original sentence that a simplified piece stands for (keeps capitals and spelling). */
function original(text, piece) {
  const src = text.split(/\s+/);
  const p = src.map(plain);
  const want = piece.split(" ").filter(Boolean);
  if (!want.length) return "";
  for (let i = 0; i < src.length; i++) {
    let k = 0;
    let j = i;
    while (j < src.length && k < want.length) {
      const w = p[j].split(" ").filter(Boolean);
      if (!w.every((x, q) => x === want[k + q])) break;
      k += w.length;
      j++;
    }
    if (k === want.length) return src.slice(i, j).join(" ").replace(/^[\s"'“«:،,-]+|[\s"'”»،,.!؟?]+$/g, "");
  }
  return piece;
}
const Cap = (s) => (s ? s[0].toUpperCase() + s.slice(1) : s);

/** "milk, eggs and bread" / "حليب وبيض وخبز" → a list. Words that begin with و of their own stay whole. */
const things = (text) => text.split(/\s*[,،\n]+\s*|\s+(?:and|&|\+)\s+|\s+و\s+|\s+و(?!رق|رد|جبات|جبه|جبة|سايد|ساده|سادة|يفر|افل|احد|اقي|عاء)(?=[\u0600-\u06ff]{2})/u).map((x) => x.replace(/^(?:and|some|a|an|the)\s+/i, "").trim()).filter(Boolean);

/**
 * What's wanted: {kind, …}. ctx: {now, prayers, surahs, teams: [names],
 * people: [names with birthdays], toggles: [{key, label}]}. "open" is the
 * fallback for a name (a channel, an app); "empty" for nothing.
 */
export function understand(text, ctx = {}) {
  const raw = String(text || "").trim();
  const now = ctx.now || new Date();
  const n = plain(raw);
  if (!n) return { kind: "empty" };
  let m;
  if (raw.startsWith("@ch:")) return { kind: "channel", id: raw.slice(4) };
  if (raw.startsWith("@yt:")) return { kind: "youtube", q: raw.slice(4) };

  // ---- reminders
  m = n.match(/^(?:please |can you |could you |لو سمحت |ممكن )?(?:remind|reminder|set a reminder|set an alarm|wake|ذكر|ذكري|ذكرني|ذكرنا|ذكروني|تذكير|نبهني|نبه|صحيني|فكرني)(?= |$) ?(.*)$/u);
  if (m) {
    const wake = /^(?:.* )?(?:wake|صحيني)/u.test(n.slice(0, n.length - m[1].length));
    const self = /(?:ذكرني|ذكرنا|ذكروني|نبهني|صحيني|فكرني)/u.test(n);
    const w = when(m[1], now, ctx.prayers);
    let rest = (w ? w.rest : m[1]).trim();
    let who = "";
    if (!self) {
      const f = rest.match(new RegExp(`^(?:for )?(${ME})(?= |$) ?(.*)$`, "u"));
      if (f) rest = f[2];
      else {
        // "grandma to …", "mum about …", "جدتي تاخذ الدواء": the first word is who.
        const g = rest.match(/^(?:for )?((?:my |our )?\S+)(?: (.*))?$/u);
        if (g && !/^(to|about|that|of|for|ان|انه|بـ)$/u.test(g[1])) [who, rest] = [g[1], g[2] || ""];
      }
    }
    if (/^up(?= |$)/.test(rest) && wake) rest = rest.slice(2).trim();
    rest = rest.replace(/^(?:up )?(?:to|about|that|of|for|and|ان|انه|انو|عن|علي|اني|بان)(?= |$) ?/u, "").replace(/(?:^| )(?:at|on|in|ب|في)$/u, "").trim();
    let what = original(raw, rest);
    if (self && /^ب(?=\S{3})/u.test(rest) && isArabic(rest)) what = what.replace(/^ب/, "");
    const name = original(raw, who).replace(/^(my|our) /i, "");
    if (!what && wake) return { kind: "reminder", text: "", wake: true, ...pick(w) };
    return { kind: "reminder", text: Cap(what), who: Cap(name), ...pick(w) };
  }

  // ---- the shopping list
  const LIST = "(?:shopping list|shopping|grocery list|groceries|list|قايمه المشتريات|قايمه التسوق|قايمه الاغراض|قايمه البقاله|المشتريات|لسته المشتريات|لسته الاغراض|لسته التسوق|القايمه|اللسته|الاغراض)";
  if (new RegExp(`^(?:what's|what is|whats|show|show me|read|what do we need|what should we buy|what do i need to buy|شو|وش|ايش|ماذا|ما|ايه|شنو|اقرا|وريني)(?: .*)? ?(?:the |our |my )?${LIST}$`, "u").test(n) || /^(?:what do we need|what should we buy|what do i need to buy|شو نحتاج|وش نحتاج|ماذا نحتاج)$/u.test(n) || new RegExp(`^(?:the )?${LIST}$`, "u").test(n)) return { kind: "list" };
  m = n.match(new RegExp(`^(?:please )?(?:add|put|write|ضيف|ضيفي|اضف|اضيف|زيد|حط|حطي|اكتب|سجل) (.+?) (?:to|on|in|onto|علي|الي|في|ل|لـ|ب|ع) ?(?:the |our |my )?${LIST}(?: list)?$`, "u")) || n.match(/^(?:please )?(?:add|put|write|ضيف|اضف|زيد|حط|اكتب|سجل) (.+?) (?:للمشتريات|لقايمه المشتريات|لقايمه التسوق|للقايمه|لقايمه الاغراض|للاغراض)$/u) || n.match(/^(?:ضيف|اضف|زيد|حط|اكتب|سجل) (?:للمشتريات|للقايمه|للاغراض|لقايمه المشتريات|لقايمه التسوق) (.+)$/u) || n.match(new RegExp(`^${LIST} (?:add )?(.+)$`, "u")) || n.match(/^(?:we need(?: to buy| some)?|we're out of|we are out of|buy|get some|نحتاج|محتاجين|خلص|خلصنا|اشتر|اشتري|اشتروا|لازم نشتري) (.+)$/u);
  if (m) {
    const items = things(original(raw, m[1]));
    if (items.length) return { kind: "shopping", items };
  }

  // ---- a note for everyone
  m = n.match(/^(?:please )?(?:leave a note|write a note|add a note|post a note|make a note|note|tell everyone|tell the family|tell them|اكتب ملاحظه|اترك ملاحظه|حط ملاحظه|ملاحظه|قول للجميع|قول للعايله|خبر الجميع|خبر العايله)(?: (?:saying|that|to say|انه|ان|انو|علي اللوحه))? (.+)$/u);
  if (m) return { kind: "note", text: Cap(original(raw, m[1])) };

  // ---- the sleep timer
  if (has(n, "sleep timer|sleeptimer|موقت النوم|موقت النوم|تايمر النوم|موقت الاطفاء") || /^(?:turn|switch|shut|power)(?: the)?(?: tv| screen| it)? off(?= in | at | after | when |$)/.test(n) || /^(?:turn|switch|shut) (?:off|down)(?: the)? (?:tv|screen|everything)/.test(n) || /^(?:go to sleep|sleep)(?= |$)/.test(n) || /^(?:اطفي|طفي|اطف|طف|سكر|اغلق|قفل|اقفل|اطفي|طفيه)(?= |$)(?: .*)?(?:تلفزيون|تلفاز|شاشه|التي في|tv|بعد|الساعه)/u.test(n)) {
    if (has(n, "cancel|stop|remove|don't|dont|الغ|الغي|وقف|اوقف|بدون") || /timer off/.test(n)) return { kind: "sleep", minutes: "off" };
    const s = span(n, true);
    if (s) return { kind: "sleep", minutes: Math.min(600, s.minutes) };
    if (has(n, "at the end|when it ends|when this ends|after this|لما يخلص|عند النهايه|بعد ما يخلص")) return { kind: "sleep", minutes: "end" };
    const w = when(n, now, ctx.prayers);
    if (w?.date) {
      const [y, mo, d] = w.date.split("-").map(Number);
      const [h, mi] = w.time.split(":").map(Number);
      const left = Math.round((new Date(y, mo - 1, d, h, mi) - now) / 60000);
      if (left > 0 && left <= 600) return { kind: "sleep", minutes: left };
    }
    return { kind: "sleep", minutes: null };
  }

  // ---- questions
  if (has(n, "birthday|birthdays|bday|عيد ميلاد|ميلاد|اعياد الميلاد")) {
    const name = (ctx.people || []).find((p) => plain(p).split(" ").some((w) => w.length > 1 && new RegExp(`(?:^| )${w}(?:'s|s)?(?= |$)`, "u").test(n)));
    return { kind: "birthday", name: name || "" };
  }
  const event = has(n, "ramadan|ramadhan|رمضان") ? "ramadan" : has(n, "eid al adha|adha|عيد الاضحي|الاضحي") ? "adha" : has(n, "eid|eid al fitr|fitr|العيد|عيد الفطر|عيد") ? "eid" : has(n, "arafah|arafa|arafat|عرفه") ? "arafah" : has(n, "ashura|عاشوراء") ? "ashura" : "";
  const ASK = "when|when's|whens|how long|how many|how much|what time|what's|whats|what|is|will|until|till|days|متي|كم|باقي|بقي|متا|وقت|ايمتي|امتي|موعد|اي ساعه|وين";
  if (event && (has(n, ASK) || n.split(" ").length <= 3) && !has(n, "watch|open|play|tv|channel|شغل|افتح|قناه|تلفزيون")) return { kind: "event", event };
  for (const [key, list] of Object.entries(PRAYER_WORDS))
    if (has(n, list) && (has(n, ASK) || n.split(" ").length <= 2)) return { kind: "prayer", key, tomorrow: has(n, "tomorrow|بكره|بكرا|غدا|باجر") };
  if (/(?:next|which|what) prayer(?!s| times)/.test(n) || has(n, "الصلاه الجايه|الصلاه القادمه|الصلاه التاليه|الاذان الجاي|الاذان القادم|متي الاذان|متي الصلاه|when is the adhan|next adhan|next azan")) return { kind: "prayer", key: "next" };
  const toggle = /^(?:turn|switch) (?:on|off) |^turn .+ (?:on|off)$|^(?:enable|disable|activate|deactivate|فعل|عطل) /u.test(n);
  if (!toggle && has(n, "weather|temperature|forecast|rain|raining|hot|cold|الطقس|الجو|تمطر|مطر|الحراره|حراره") && (has(n, `${ASK}|weather|forecast|الطقس|الجو|هل|تمطر`))) return { kind: "weather", tomorrow: has(n, "tomorrow|بكره|بكرا|غدا|باجر") };
  if (/^(?:what|what's|whats|tell me)(?: is)?(?: the)? (?:time|time is it|clock)(?: is it)?(?: now)?$/.test(n) || /^(?:كم الساعه|الساعه كم|كم الوقت|الوقت)(?: الان| الحين)?$/u.test(n)) return { kind: "time" };
  if (/^(?:what|what's|whats)(?: is)?(?: the| today's)? (?:date|day|hijri date|islamic date)/.test(n) || /^(?:what day is it|today's date|كم التاريخ|التاريخ|تاريخ اليوم|اليوم كم|شو التاريخ|ايش التاريخ|وش التاريخ|ما تاريخ اليوم|اي يوم اليوم|التاريخ الهجري)/u.test(n)) return { kind: "date" };
  if (has(n, "match|game|plays|play|playing|kick off|kickoff|مباراه|مباريات|يلعب|تلعب|يلعبون|ماتش") && (has(n, `${ASK}|next|القادمه|الجايه|بكره`) || has(n, "مباراه|ماتش|match"))) {
    const team = (ctx.teams || []).find((x) => [x.name, x.ar].filter(Boolean).some((y) => new RegExp(`(?:^| )(?:ل|لل)?${plain(y)}(?= |$)`, "u").test(n) || (loose(y).length > 3 && n.replace(/ /g, "").includes(loose(y)))));
    if (team || !/^(?:play|watch|open)/.test(n)) return { kind: "match", team: team?.name || "" };
  }
  m = n.match(/^(?:what's|whats|what is|what are they showing|شو|وش|ايش|ماذا|ما|شنو|ايه)(?: playing| showing| (?:يعرض|في|علي|يشتغل|اللي علي|شغال علي))? (?:on |علي |في )?(?:channel |قناه )?(.+?)(?: (?:now|right now|tonight|الان|الحين|هلا))?$/u);
  if (m && !/^(?:the )?(?:tv|television|on|now|you|your|this|name|that)$/.test(m[1]) && /(?:^| )(?:on|علي|في|يعرض)(?= )/u.test(n)) return { kind: "onNow", q: m[1] };
  if (/^(?:help|what can (?:you|i) (?:do|say|ask)|what do you do|commands|مساعده|ساعدني|ماذا تستطيع|شو تقدر تسوي|وش تقدر تسوي|ايش تقدر تسوي|ماذا اقول|ماذا يمكنك)/u.test(n)) return { kind: "help" };

  // ---- the volume
  if (/^(?:unmute|sound on|رجع الصوت|شغل الصوت|افتح الصوت)/u.test(n)) return { kind: "volume", to: "unmute" };
  if (/^(?:mute|silence|quiet|be quiet|shut up|sound off|اكتم|اسكت|كتم|كتم الصوت|اقفل الصوت|طفي الصوت|سكر الصوت)(?= |$)/u.test(n)) return { kind: "volume", to: "mute" };
  if (has(n, "louder|volume up|turn it up|turn up|ارفع|علي الصوت|عل الصوت|زيد الصوت|ارفع الصوت|اعلي") && !has(n, "قناه")) return { kind: "volume", to: "up" };
  if (has(n, "quieter|volume down|turn it down|turn down|lower the volume|اخفض|خفض|وطي|نزل الصوت|قصر الصوت|اوطي")) return { kind: "volume", to: "down" };

  // ---- YouTube
  m = n.match(/^(?:(?:please )?(?:search|find|look for|look up|play|watch|open|ابحث|دور|شغل|افتح|حط) )?(?:on |in |في |علي )?(?:youtube|يوتيوب|اليوتيوب) (?:for |عن |علي )?(.+)$/u) || n.match(/^(?:(?:please )?(?:search|search for|find|look for|look up|play|watch|put on|ابحث عن|ابحث|دور علي|دور|شغل|حط|افتح) )?(.+?) (?:on|in|from|في|علي|من) (?:youtube|يوتيوب|اليوتيوب)$/u);
  if (m && !/^(?:app|kids|music|تطبيق|كيدز)$/u.test(m[1])) return { kind: "youtube", q: original(raw, m[1].replace(/^(?:for|عن|علي) /u, "")) };

  // ---- the Qur'an
  if (has(n, "ayat al kursi|ayatul kursi|ayat alkursi|ayat ul kursi|ايه الكرسي|اية الكرسي")) return { kind: "quran", surah: 2, ayah: 255 };
  m = n.match(/(?:^| )(?:surah|surat|sura|soorah|سوره) (.+)$/u);
  if (m) {
    const s = surahOf(m[1].replace(/ (?:please|now|لو سمحت)$/u, ""), ctx.surahs);
    if (s) return { kind: "quran", surah: s.n, ayah: 1 };
  }
  m = n.match(/^(?:read|recite|اقرا|اتلو) (.+)$/u);
  if (m) {
    const s = surahOf(m[1], ctx.surahs);
    if (s) return { kind: "quran", surah: s.n, ayah: 1 };
    if (re(PAGE_WORDS.quran).test(m[1])) return { kind: "page", page: "quran" };
  }

  // ---- small things
  if (/^(?:report a bug|report a problem|bug|something is broken|something's broken|it's broken|it's not working|بلغ عن مشكله|بلاغ|مشكله|في مشكله|خربان|ما يشتغل)/u.test(n)) return { kind: "bug" };
  if (has(n, "simple mode|easy mode|الوضع البسيط|الوضع السهل")) return { kind: "simple", on: !has(n, "off|leave|exit|stop|disable|اطفي|طفي|اخرج|الغ|وقف|عطل") };
  if (/^(?:(?:show|open|see) )?(?:the |my |our )?badges$/.test(n) || /^(?:(?:افتح|وريني) )?(?:الاوسمه|اوسمه)$/u.test(n)) return { kind: "fun", what: "badges" };
  if (/(?:our|family's|family) year$|^wrapped$|^سنه العايله$|^سنتنا$/u.test(n)) return { kind: "fun", what: "story" };
  if (/^(?:(?:show|open|see|افتح|وريني) )?(?:the )?(?:family board|لوحه العايله)$/u.test(n)) return { kind: "board" };

  // ---- switches ("turn off the news ticker")
  m = n.match(/^(?:turn|switch) (on|off) (?:the )?(.+)$/) || n.match(/^(enable|disable|activate|deactivate|فعل|عطل|اوقف|وقف|الغ|شغل|اطفي|طفي) (?:the )?(.+)$/u) || (n.match(/^turn (?:the )?(.+) (on|off)$/) || []).reduce((a, x, i) => (i === 1 ? [a[0], null, x] : i === 2 ? [a[0], x, a[2]] : [x]), null);
  if (m) {
    const want = m[2].split(" ").filter((w) => !["the", "a"].includes(w));
    const bare = (w) => w.replace(/^ال/, "").replace(/s$/, "");
    const hit = (ctx.toggles || []).find((x) => {
      const l = plain(x.label).split(" ").map(bare);
      return want.every((w) => l.includes(bare(w))) && want.length >= Math.min(2, l.filter((w) => w.length > 2).length);
    });
    if (hit) return { kind: "setting", key: hit.key, label: hit.label, on: !/^(?:off|disable|deactivate|عطل|اوقف|وقف|الغ|اطفي|طفي)$/u.test(m[1]) };
  }

  // ---- open something: a page, or a name for ask-run to look up
  if ((m = n.match(/^(?:channel |قناه |القناه |قناه رقم |channel number )?(\d{1,4})$/u) || n.match(new RegExp(`^${OPEN} (?:channel |قناه |القناه )?(?:number |رقم )?(\\d{1,4})$`, "u")))) return { kind: "number", n: String(+m[1]) };
  const q = strip(n) || n;
  const channel = / channel$|^(?:channel|قناه) /.test(n);
  if (!channel) for (const [page, list] of Object.entries(PAGE_WORDS)) if (new RegExp(`^(?:${list})$`, "u").test(q)) return { kind: "page", page };
  return { kind: "open", q, name: original(raw, q), verb: q !== n };
}
const pick = (w) => (w ? { time: w.time, ...(w.days ? { days: w.days } : { date: w.date }) } : { time: null });
