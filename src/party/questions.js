// The quiz. [kind, [English, Arabic], right answer, three wrong ones]; an answer
// is one string when it's the same in both languages. Only facts that don't
// change from one year to the next.
export const QUIZ = [
  // Islam
  ["islam", ["How many surahs are in the Qur'an?", "كم عدد سور القرآن الكريم؟"], "114", "99", "120", "30"],
  ["islam", ["Which is the longest surah?", "ما أطول سورة في القرآن؟"], ["Al-Baqarah", "البقرة"], ["Aal Imran", "آل عمران"], ["Yasin", "يس"], ["Al-Kahf", "الكهف"]],
  ["islam", ["Which is the shortest surah?", "ما أقصر سورة في القرآن؟"], ["Al-Kawthar", "الكوثر"], ["Al-Ikhlas", "الإخلاص"], ["An-Nas", "الناس"], ["Al-Asr", "العصر"]],
  ["islam", ["How many verses are in Al-Fatihah?", "كم عدد آيات سورة الفاتحة؟"], "7", "5", "6", "10"],
  ["islam", ["Which surah doesn't begin with Bismillah?", "أي سورة لا تبدأ بالبسملة؟"], ["At-Tawbah", "التوبة"], ["An-Naml", "النمل"], ["Al-Anfal", "الأنفال"], ["Yunus", "يونس"]],
  ["islam", ["In which surah does Bismillah appear twice?", "في أي سورة ذُكرت البسملة مرتين؟"], ["An-Naml", "النمل"], ["At-Tawbah", "التوبة"], ["Maryam", "مريم"], ["Al-Mulk", "الملك"]],
  ["islam", ["How many juz are in the Qur'an?", "كم جزءاً في القرآن الكريم؟"], "30", "60", "114", "20"],
  ["islam", ["How many obligatory rak'ahs are in Fajr?", "كم ركعة في فرض صلاة الفجر؟"], "2", "3", "4", "1"],
  ["islam", ["How many obligatory rak'ahs are in Maghrib?", "كم ركعة في فرض صلاة المغرب؟"], "3", "2", "4", "5"],
  ["islam", ["How many pillars does Islam have?", "كم عدد أركان الإسلام؟"], "5", "4", "6", "7"],
  ["islam", ["Which prophet was swallowed by a great fish?", "أي نبي ابتلعه الحوت؟"], ["Yunus", "يونس"], ["Nuh", "نوح"], ["Musa", "موسى"], ["Ayyub", "أيوب"]],
  ["islam", ["Which prophet built the Ark?", "أي نبي بنى السفينة؟"], ["Nuh", "نوح"], ["Ibrahim", "إبراهيم"], ["Hud", "هود"], ["Idris", "إدريس"]],
  ["islam", ["Which prophet understood the speech of birds and ants?", "أي نبي فهم كلام الطير والنمل؟"], ["Sulayman", "سليمان"], ["Yusuf", "يوسف"], ["Isa", "عيسى"], ["Salih", "صالح"]],
  ["islam", ["Which city did the Prophet ﷺ migrate to from Makkah?", "إلى أي مدينة هاجر النبي ﷺ من مكة؟"], ["Madinah", "المدينة المنورة"], ["Ta'if", "الطائف"], ["Jerusalem", "القدس"], ["Damascus", "دمشق"]],
  ["islam", ["Who was the first caliph?", "من أول الخلفاء الراشدين؟"], ["Abu Bakr", "أبو بكر"], ["Umar", "عمر"], ["Uthman", "عثمان"], ["Ali", "علي"]],
  ["islam", ["Which night is better than a thousand months?", "أي ليلة خير من ألف شهر؟"], ["Laylat al-Qadr", "ليلة القدر"], ["The night of Eid", "ليلة العيد"], ["The first night of Ramadan", "أول ليلة من رمضان"], ["The night of Friday", "ليلة الجمعة"]],
  ["islam", ["How many times do pilgrims go round the Kaaba in tawaf?", "كم شوطاً في الطواف حول الكعبة؟"], "7", "3", "5", "10"],
  ["islam", ["Sa'i is between Safa and which hill?", "السعي يكون بين الصفا و...؟"], ["Marwa", "المروة"], ["Arafah", "عرفة"], ["Uhud", "أُحد"], ["Mina", "منى"]],
  ["islam", ["Eid al-Adha is on the 10th of which month?", "عيد الأضحى في العاشر من أي شهر؟"], ["Dhul-Hijjah", "ذو الحجة"], ["Shawwal", "شوال"], ["Muharram", "محرم"], ["Rajab", "رجب"]],
  ["islam", ["Which month comes right after Ramadan?", "أي شهر يأتي بعد رمضان مباشرة؟"], ["Shawwal", "شوال"], ["Sha'ban", "شعبان"], ["Dhul-Qa'dah", "ذو القعدة"], ["Safar", "صفر"]],
  ["islam", ["Which month starts the Hijri year?", "بأي شهر تبدأ السنة الهجرية؟"], ["Muharram", "محرم"], ["Ramadan", "رمضان"], ["Rabi al-Awwal", "ربيع الأول"], ["Rajab", "رجب"]],
  // The Emirates
  ["uae", ["In which year was the UAE founded?", "في أي سنة تأسست دولة الإمارات؟"], "1971", "1965", "1975", "1981"],
  ["uae", ["Which was the last emirate to join the UAE?", "ما آخر إمارة انضمت إلى الاتحاد؟"], ["Ras Al Khaimah", "رأس الخيمة"], ["Fujairah", "الفجيرة"], ["Ajman", "عجمان"], ["Umm Al Quwain", "أم القيوين"]],
  ["uae", ["Who was the first president of the UAE?", "من أول رئيس لدولة الإمارات؟"], ["Sheikh Zayed", "الشيخ زايد"], ["Sheikh Rashid", "الشيخ راشد"], ["Sheikh Khalifa", "الشيخ خليفة"], ["Sheikh Sultan", "الشيخ سلطان"]],
  ["uae", ["Which is the smallest emirate?", "ما أصغر إمارة مساحةً؟"], ["Ajman", "عجمان"], ["Umm Al Quwain", "أم القيوين"], ["Fujairah", "الفجيرة"], ["Sharjah", "الشارقة"]],
  ["uae", ["Which is the largest emirate?", "ما أكبر إمارة مساحةً؟"], ["Abu Dhabi", "أبوظبي"], ["Dubai", "دبي"], ["Sharjah", "الشارقة"], ["Ras Al Khaimah", "رأس الخيمة"]],
  ["uae", ["Which emirate's whole coast is on the Gulf of Oman?", "أي إمارة يقع ساحلها كله على خليج عُمان؟"], ["Fujairah", "الفجيرة"], ["Ajman", "عجمان"], ["Dubai", "دبي"], ["Abu Dhabi", "أبوظبي"]],
  ["uae", ["How tall is the Burj Khalifa?", "كم يبلغ ارتفاع برج خليفة؟"], ["828 metres", "828 متراً"], ["632 metres", "632 متراً"], ["1,001 metres", "1001 متر"], ["710 metres", "710 أمتار"]],
  ["uae", ["Jebel Jais is in which emirate?", "في أي إمارة يقع جبل جيس؟"], ["Ras Al Khaimah", "رأس الخيمة"], ["Fujairah", "الفجيرة"], ["Abu Dhabi", "أبوظبي"], ["Sharjah", "الشارقة"]],
  ["uae", ["Which emirate was UNESCO's World Book Capital in 2019?", "أي إمارة كانت العاصمة العالمية للكتاب عام 2019؟"], ["Sharjah", "الشارقة"], ["Dubai", "دبي"], ["Abu Dhabi", "أبوظبي"], ["Ajman", "عجمان"]],
  ["uae", ["What is the UAE's Mars probe called?", "ما اسم المسبار الإماراتي إلى المريخ؟"], ["Hope", "مسبار الأمل"], ["Falcon", "الصقر"], ["Zayed", "زايد"], ["Union", "الاتحاد"]],
  ["uae", ["Who was the first Emirati in space?", "من أول رائد فضاء إماراتي؟"], ["Hazza Al Mansouri", "هزاع المنصوري"], ["Sultan Al Neyadi", "سلطان النيادي"], ["Nora Al Matrooshi", "نورا المطروشي"], ["Mohammed Al Mulla", "محمد الملا"]],
  ["uae", ["What is the UAE's national tree?", "ما الشجرة الوطنية لدولة الإمارات؟"], ["Ghaf", "الغاف"], ["Date palm", "النخلة"], ["Sidr", "السدر"], ["Olive", "الزيتون"]],
  ["uae", ["What is the UAE's national bird?", "ما الطائر الوطني لدولة الإمارات؟"], ["Falcon", "الصقر"], ["Flamingo", "الفلامنجو"], ["Hoopoe", "الهدهد"], ["Eagle owl", "البومة النسارية"]],
  ["uae", ["Which city hosted Expo 2020?", "أي مدينة استضافت إكسبو 2020؟"], ["Dubai", "دبي"], ["Abu Dhabi", "أبوظبي"], ["Doha", "الدوحة"], ["Riyadh", "الرياض"]],
  ["uae", ["What did Gulf divers once search the sea bed for?", "عمّ كان الغواصون يبحثون في قاع الخليج قديماً؟"], ["Pearls", "اللؤلؤ"], ["Gold", "الذهب"], ["Oil", "النفط"], ["Coral", "المرجان"]],
  ["uae", ["Which city is known for its oasis and Jebel Hafeet?", "أي مدينة تشتهر بواحتها وجبل حفيت؟"], ["Al Ain", "العين"], ["Hatta", "حتا"], ["Khor Fakkan", "خورفكان"], ["Dibba", "دبا"]],
  ["uae", ["Khor Fakkan belongs to which emirate?", "تتبع مدينة خورفكان أي إمارة؟"], ["Sharjah", "الشارقة"], ["Fujairah", "الفجيرة"], ["Ras Al Khaimah", "رأس الخيمة"], ["Dubai", "دبي"]],
  ["uae", ["How many colours are on the UAE flag?", "كم لوناً في علم الإمارات؟"], "4", "3", "5", "2"],
  ["uae", ["When is the UAE's Flag Day?", "متى يوم العَلَم في الإمارات؟"], ["3 November", "3 نوفمبر"], ["2 December", "2 ديسمبر"], ["30 November", "30 نوفمبر"], ["1 January", "1 يناير"]],
  // The world
  ["world", ["Which is the largest ocean?", "ما أكبر محيط في العالم؟"], ["Pacific", "المحيط الهادئ"], ["Atlantic", "المحيط الأطلسي"], ["Indian", "المحيط الهندي"], ["Arctic", "المحيط المتجمد الشمالي"]],
  ["world", ["Which is the largest country by area?", "ما أكبر دولة مساحةً؟"], ["Russia", "روسيا"], ["Canada", "كندا"], ["China", "الصين"], ["Brazil", "البرازيل"]],
  ["world", ["Which is the smallest country?", "ما أصغر دولة في العالم؟"], ["Vatican City", "الفاتيكان"], ["Monaco", "موناكو"], ["Bahrain", "البحرين"], ["Malta", "مالطا"]],
  ["world", ["What is the capital of Turkey?", "ما عاصمة تركيا؟"], ["Ankara", "أنقرة"], ["Istanbul", "إسطنبول"], ["Izmir", "إزمير"], ["Bursa", "بورصة"]],
  ["world", ["What is the capital of Australia?", "ما عاصمة أستراليا؟"], ["Canberra", "كانبرا"], ["Sydney", "سيدني"], ["Melbourne", "ملبورن"], ["Perth", "بيرث"]],
  ["world", ["What is the capital of Morocco?", "ما عاصمة المغرب؟"], ["Rabat", "الرباط"], ["Casablanca", "الدار البيضاء"], ["Marrakesh", "مراكش"], ["Fez", "فاس"]],
  ["world", ["What is the capital of Oman?", "ما عاصمة سلطنة عُمان؟"], ["Muscat", "مسقط"], ["Salalah", "صلالة"], ["Sohar", "صحار"], ["Nizwa", "نزوى"]],
  ["world", ["What is the capital of Canada?", "ما عاصمة كندا؟"], ["Ottawa", "أوتاوا"], ["Toronto", "تورونتو"], ["Montreal", "مونتريال"], ["Vancouver", "فانكوفر"]],
  ["world", ["Which country is shaped like a boot?", "أي دولة تشبه الحذاء على الخريطة؟"], ["Italy", "إيطاليا"], ["Spain", "إسبانيا"], ["Greece", "اليونان"], ["Portugal", "البرتغال"]],
  ["world", ["Which is the largest hot desert?", "ما أكبر صحراء حارة في العالم؟"], ["The Sahara", "الصحراء الكبرى"], ["The Empty Quarter", "الربع الخالي"], ["The Gobi", "صحراء غوبي"], ["The Kalahari", "صحراء كالاهاري"]],
  ["world", ["Petra is in which country?", "في أي دولة تقع مدينة البتراء؟"], ["Jordan", "الأردن"], ["Egypt", "مصر"], ["Syria", "سوريا"], ["Lebanon", "لبنان"]],
  ["world", ["The traveller Ibn Battuta was born in which country of today?", "في أي دولة من دول اليوم وُلد الرحالة ابن بطوطة؟"], ["Morocco", "المغرب"], ["Iraq", "العراق"], ["Egypt", "مصر"], ["Yemen", "اليمن"]],
  ["world", ["Whose book gave algebra its name?", "كتاب مَن أعطى علم الجبر اسمه؟"], ["Al-Khwarizmi", "الخوارزمي"], ["Ibn Sina", "ابن سينا"], ["Ibn al-Haytham", "ابن الهيثم"], ["Al-Biruni", "البيروني"]],
  ["world", ["Who wrote The Canon of Medicine?", "من ألّف كتاب «القانون في الطب»؟"], ["Ibn Sina", "ابن سينا"], ["Al-Razi", "الرازي"], ["Al-Zahrawi", "الزهراوي"], ["Al-Khwarizmi", "الخوارزمي"]],
  ["world", ["Which is the highest mountain above sea level?", "ما أعلى جبل فوق سطح البحر؟"], ["Everest", "إفرست"], ["K2", "كي 2"], ["Kilimanjaro", "كليمنجارو"], ["Mont Blanc", "مون بلان"]],
  // Nature and science
  ["science", ["Which is the largest planet in the solar system?", "ما أكبر كوكب في المجموعة الشمسية؟"], ["Jupiter", "المشتري"], ["Saturn", "زحل"], ["Neptune", "نبتون"], ["Earth", "الأرض"]],
  ["science", ["Which planet is closest to the sun?", "ما أقرب كوكب إلى الشمس؟"], ["Mercury", "عطارد"], ["Venus", "الزهرة"], ["Mars", "المريخ"], ["Earth", "الأرض"]],
  ["science", ["Which planet is called the Red Planet?", "أي كوكب يسمى الكوكب الأحمر؟"], ["Mars", "المريخ"], ["Venus", "الزهرة"], ["Jupiter", "المشتري"], ["Mercury", "عطارد"]],
  ["science", ["How many bones does an adult have?", "كم عظمة في جسم الإنسان البالغ؟"], "206", "150", "306", "180"],
  ["science", ["How many hearts does an octopus have?", "كم قلباً للأخطبوط؟"], "3", "1", "2", "8"],
  ["science", ["How many legs does a spider have?", "كم رجلاً للعنكبوت؟"], "8", "6", "10", "4"],
  ["science", ["Which is the fastest animal on land?", "ما أسرع حيوان على اليابسة؟"], ["Cheetah", "الفهد الصياد"], ["Lion", "الأسد"], ["Horse", "الحصان"], ["Gazelle", "الغزال"]],
  ["science", ["Which is the largest animal ever known?", "ما أكبر حيوان معروف على الإطلاق؟"], ["Blue whale", "الحوت الأزرق"], ["Elephant", "الفيل"], ["Giraffe", "الزرافة"], ["Whale shark", "قرش الحوت"]],
  ["science", ["Which bird can't fly?", "أي طائر لا يطير؟"], ["Penguin", "البطريق"], ["Flamingo", "الفلامنجو"], ["Swan", "البجعة"], ["Pelican", "البجع"]],
  ["science", ["How many humps does an Arabian camel have?", "كم سناماً للجمل العربي؟"], "1", "2", "3", "0"],
  ["science", ["Which natural material is the hardest?", "ما أصلب مادة طبيعية من هذه؟"], ["Diamond", "الألماس"], ["Iron", "الحديد"], ["Gold", "الذهب"], ["Marble", "الرخام"]],
  ["science", ["Which gas do plants take in to make food?", "أي غاز تأخذه النباتات لتصنع غذاءها؟"], ["Carbon dioxide", "ثاني أكسيد الكربون"], ["Oxygen", "الأكسجين"], ["Helium", "الهيليوم"], ["Hydrogen", "الهيدروجين"]],
  ["science", ["How many minutes are in a day?", "كم دقيقة في اليوم؟"], "1440", "1200", "2400", "3600"],
  ["science", ["Which arrives first in a storm?", "ما الذي يصل أولاً في العاصفة؟"], ["Lightning's light", "ضوء البرق"], ["Thunder's sound", "صوت الرعد"], ["Both together", "الاثنان معاً"], ["The rain", "المطر"]],
  ["science", ["Blue and yellow paint make which colour?", "ما اللون الناتج من خلط الأزرق والأصفر؟"], ["Green", "الأخضر"], ["Orange", "البرتقالي"], ["Purple", "البنفسجي"], ["Brown", "البني"]],
  ["science", ["What is the smallest prime number?", "ما أصغر عدد أولي؟"], "2", "1", "3", "0"],
  ["science", ["At sea level, water boils at how many degrees?", "عند كم درجة يغلي الماء عند سطح البحر؟"], "100 °C", "90 °C", "120 °C", "80 °C"],
  ["science", ["What do bees make?", "ماذا يصنع النحل؟"], ["Honey", "العسل"], ["Silk", "الحرير"], ["Milk", "الحليب"], ["Cotton", "القطن"]],
  // Football
  ["football", ["How many players does a football team have on the pitch?", "كم لاعباً لفريق كرة القدم في الملعب؟"], "11", "10", "12", "9"],
  ["football", ["Which country hosted the 2022 World Cup?", "أي دولة استضافت كأس العالم 2022؟"], ["Qatar", "قطر"], ["Russia", "روسيا"], ["Brazil", "البرازيل"], ["South Africa", "جنوب أفريقيا"]],
  ["football", ["Who won the 2022 World Cup?", "من فاز بكأس العالم 2022؟"], ["Argentina", "الأرجنتين"], ["France", "فرنسا"], ["Croatia", "كرواتيا"], ["Brazil", "البرازيل"]],
  ["football", ["Which team did Saudi Arabia beat 2–1 at the 2022 World Cup?", "أي منتخب هزمته السعودية 2–1 في كأس العالم 2022؟"], ["Argentina", "الأرجنتين"], ["Mexico", "المكسيك"], ["Poland", "بولندا"], ["Germany", "ألمانيا"]],
  ["football", ["Which Arab team reached the 2022 World Cup semi-finals?", "أي منتخب عربي وصل إلى نصف نهائي كأس العالم 2022؟"], ["Morocco", "المغرب"], ["Saudi Arabia", "السعودية"], ["Tunisia", "تونس"], ["Qatar", "قطر"]],
  ["football", ["The UAE played at the 1990 World Cup. In which country?", "شاركت الإمارات في كأس العالم 1990. أين أقيمت؟"], ["Italy", "إيطاليا"], ["Mexico", "المكسيك"], ["Spain", "إسبانيا"], ["France", "فرنسا"]],
  ["football", ["Which Emirati club won the Asian Champions League in 2003 and 2024?", "أي نادٍ إماراتي فاز بدوري أبطال آسيا عامي 2003 و2024؟"], ["Al Ain", "العين"], ["Al Wahda", "الوحدة"], ["Al Jazira", "الجزيرة"], ["Al Wasl", "الوصل"]],
  ["football", ["Al Hilal play in which city?", "في أي مدينة يلعب نادي الهلال السعودي؟"], ["Riyadh", "الرياض"], ["Jeddah", "جدة"], ["Dammam", "الدمام"], ["Makkah", "مكة"]],
  ["football", ["How far is the penalty spot from the goal?", "كم تبعد نقطة الجزاء عن المرمى؟"], ["11 metres", "11 متراً"], ["9 metres", "9 أمتار"], ["16 metres", "16 متراً"], ["7 metres", "7 أمتار"]],
  ["football", ["How long is a normal match without added time?", "كم دقيقة مدة المباراة دون وقت إضافي؟"], "90", "80", "100", "60"],
  ["football", ["What do you call three goals by one player in a match?", "ماذا نسمي ثلاثة أهداف للاعب واحد في مباراة؟"], ["Hat-trick", "هاتريك"], ["Brace", "ثنائية"], ["Own goal", "هدف في مرماه"], ["Offside", "تسلل"]],
  ["football", ["Anfield is the home of which club?", "ملعب أنفيلد هو ملعب أي نادٍ؟"], ["Liverpool", "ليفربول"], ["Arsenal", "أرسنال"], ["Chelsea", "تشيلسي"], ["Manchester City", "مانشستر سيتي"]],
];
export const KINDS = { islam: ["Islam", "إسلاميات", "🕌"], uae: ["The Emirates", "الإمارات", "🇦🇪"], world: ["The world", "العالم", "🌍"], science: ["Nature and science", "الطبيعة والعلوم", "🔭"], football: ["Football", "كرة القدم", "⚽"] };

export function shuffle(list) {
  const a = [...list];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}
const both = (x) => (Array.isArray(x) ? { en: x[0], ar: x[1] } : { en: x, ar: x });

/** n questions of mixed kinds, those not asked lately first. asked: numbers of the last ones. */
export function pickQuestions(n, asked = []) {
  const kinds = shuffle(Object.keys(KINDS)).map((k) => shuffle(QUIZ.map((q, i) => ({ q, i })).filter(({ q }) => q[0] === k)).sort((a, b) => asked.includes(a.i) - asked.includes(b.i)));
  const out = [];
  for (let r = 0; out.length < n; r++) for (const k of kinds) if (k[r] && out.length < n) out.push(k[r]);
  return shuffle(out).map(({ q: [kind, text, ...answers], i }) => {
    const mixed = shuffle(answers.map((a, k) => ({ ...both(a), right: k === 0 })));
    return { i, kind, q: both(text), options: mixed.map(({ en, ar }) => ({ en, ar })), right: mixed.findIndex((a) => a.right) };
  });
}
