// "Bluff": true things that are hard to believe, with the surprising part left
// out. [[English, Arabic], the truth, three made-up answers for small groups].
const F = [
  [["Scotland's national animal is the ___", "الحيوان الوطني لاسكتلندا هو ___"], ["unicorn", "وحيد القرن الخرافي"], ["red squirrel", "السنجاب الأحمر"], ["sheep", "الخروف"], ["golden eagle", "النسر الذهبي"]],
  [["A wombat's droppings are shaped like ___", "فضلات حيوان الومبت على شكل ___"], ["cubes", "مكعبات"], ["stars", "نجوم"], ["rings", "حلقات"], ["cones", "مخاريط"]],
  [["In 1932 the Australian army went to war against ___, and lost", "في 1932 خاض الجيش الأسترالي حرباً ضد ___ وخسرها"], ["emus", "طيور الإيمو"], ["rabbits", "الأرانب"], ["kangaroos", "الكناغر"], ["crocodiles", "التماسيح"]],
  [["Some of the ashes of the man who invented the Pringles can are buried in ___", "دُفن جزء من رماد مخترع علبة برينغلز داخل ___"], ["a Pringles can", "علبة برينغلز"], ["a potato field", "حقل بطاطس"], ["his factory", "مصنعه"], ["a glass jar", "برطمان زجاجي"]],
  [["The first computer mouse was made of ___", "صُنعت أول فأرة حاسوب من ___"], ["wood", "الخشب"], ["glass", "الزجاج"], ["copper", "النحاس"], ["rubber", "المطاط"]],
  [["Botanically, a banana is a berry, but a ___ isn't", "علمياً الموز من التوتيات، أما ___ فليست منها"], ["strawberry", "الفراولة"], ["tomato", "الطماطم"], ["grape", "العنب"], ["kiwi", "الكيوي"]],
  [["Sea otters sleep holding ___", "تنام ثعالب البحر وهي تمسك ___"], ["each other's paws", "أيدي بعضها"], ["their own tails", "ذيولها"], ["a fish", "سمكة"], ["a shell", "صدفة"]],
  [["On Venus, a day lasts longer than ___", "اليوم على كوكب الزهرة أطول من ___"], ["its year", "سنته"], ["a day on the Moon", "يوم القمر"], ["a century on Earth", "قرن على الأرض"], ["its night", "ليله"]],
  [["In summer, the Eiffel Tower ___", "في الصيف برج إيفل ___"], ["grows taller", "يزداد طولاً"], ["changes colour", "يتغير لونه"], ["hums", "يصدر طنيناً"], ["closes at noon", "يُغلق ظهراً"]],
  [["Butterflies taste with their ___", "تتذوق الفراشات بـ___"], ["feet", "أقدامها"], ["wings", "أجنحتها"], ["eyes", "عيونها"], ["belly", "بطنها"]],
  [["Before rubbers were invented, people rubbed out pencil with ___", "قبل اختراع الممحاة كان الناس يمسحون قلم الرصاص بـ___"], ["bread", "الخبز"], ["cheese", "الجبن"], ["wool", "الصوف"], ["sand", "الرمل"]],
  [["Nintendo began in 1889 by making ___", "بدأت نينتندو عام 1889 بصناعة ___"], ["playing cards", "أوراق اللعب"], ["umbrellas", "المظلات"], ["clocks", "الساعات"], ["rice bowls", "أوعية الأرز"]],
  [["In the 1830s ketchup was sold as ___", "في ثلاثينيات القرن التاسع عشر بيع الكاتشب على أنه ___"], ["medicine", "دواء"], ["paint", "طلاء"], ["shampoo", "شامبو"], ["animal feed", "علف"]],
  [["In Switzerland you may not keep just one ___", "في سويسرا لا يجوز أن تربي ___ واحداً وحيداً"], ["guinea pig", "خنزير غينيا"], ["cat", "قطاً"], ["cow", "ثوراً"], ["swan", "إوزاً"]],
  [["A blue whale's tongue can weigh as much as ___", "قد يزن لسان الحوت الأزرق مثل ___"], ["an elephant", "فيل"], ["a bicycle", "دراجة"], ["ten elephants", "عشرة أفيال"], ["a horse", "حصان"]],
  [["The animal whose fingerprints look most like ours is the ___", "الحيوان الأشبه بنا في بصمات الأصابع هو ___"], ["koala", "الكوالا"], ["raccoon", "الراكون"], ["frog", "الضفدع"], ["squirrel", "السنجاب"]],
  [["Cleopatra lived closer to the Moon landing than to the building of ___", "عاشت كليوباترا في زمن أقرب إلى الهبوط على القمر منه إلى بناء ___"], ["the Great Pyramid", "الهرم الأكبر"], ["the Suez Canal", "قناة السويس"], ["the Colosseum", "الكولوسيوم"], ["Alexandria", "الإسكندرية"]],
  [["Samsung began in 1938 by selling ___", "بدأت سامسونج عام 1938 ببيع ___"], ["dried fish and noodles", "السمك المجفف والمعكرونة"], ["radios", "أجهزة الراديو"], ["silk", "الحرير"], ["bicycles", "الدراجات"]],
  [["Before sports cars, Lamborghini made ___", "قبل السيارات الرياضية كانت لامبورغيني تصنع ___"], ["tractors", "الجرارات"], ["coffee machines", "آلات القهوة"], ["boats", "القوارب"], ["ovens", "الأفران"]],
  [["In Ramadan, people high up in the Burj Khalifa break their fast ___", "في رمضان يفطر سكان الأدوار العليا في برج خليفة ___"], ["a few minutes later", "بعد غيرهم بدقائق"], ["a few minutes earlier", "قبل غيرهم بدقائق"], ["on the ground floor", "في الدور الأرضي"], ["by a special cannon", "على مدفع خاص"]],
  [["In the UAE, a falcon can have its own ___", "في الإمارات يمكن أن يكون للصقر ___ خاص به"], ["passport", "جواز سفر"], ["bank account", "حساب بنكي"], ["phone number", "رقم هاتف"], ["driver", "سائق"]],
  [["In space, astronauts become ___", "في الفضاء يصبح رواد الفضاء ___"], ["taller", "أطول"], ["left-handed", "عُسراً"], ["shorter", "أقصر"], ["colour-blind", "مصابين بعمى الألوان"]],
  [["An owl can't move its ___", "لا تستطيع البومة تحريك ___"], ["eyes", "عينيها"], ["tongue", "لسانها"], ["ears", "أذنيها"], ["toes", "أصابعها"]],
  [["In winter, a reindeer's eyes turn ___", "في الشتاء تتحول عيون الرنة إلى اللون ___"], ["blue", "الأزرق"], ["red", "الأحمر"], ["white", "الأبيض"], ["green", "الأخضر"]],
  [["Studies found that cows have ___", "وجدت دراسات أن للأبقار ___"], ["best friends", "أصدقاء مقربين"], ["accents from birth", "لهجات منذ الولادة"], ["favourite colours", "ألواناً مفضلة"], ["nightmares every night", "كوابيس كل ليلة"]],
  [["Bubble wrap was first meant to be ___", "كان الغرض الأول من غلاف الفقاعات أن يكون ___"], ["wallpaper", "ورق جدران"], ["a mattress", "مرتبة"], ["a raincoat", "معطف مطر"], ["a toy", "لعبة"]],
  [["Under its white fur, a polar bear's skin is ___", "تحت فروه الأبيض جلد الدب القطبي ___"], ["black", "أسود"], ["pink", "وردي"], ["blue", "أزرق"], ["striped", "مخطط"]],
  [["The Scots language has hundreds of words for ___", "في اللغة الاسكتلندية مئات الكلمات التي تصف ___"], ["snow", "الثلج"], ["potatoes", "البطاطس"], ["grandmothers", "الجدات"], ["mud", "الطين"]],
  [["Play-Doh was first sold to ___", "بيع معجون بلاي دو في البداية من أجل ___"], ["clean wallpaper", "تنظيف ورق الجدران"], ["fill teeth", "حشو الأسنان"], ["fix shoes", "إصلاح الأحذية"], ["feed fish", "إطعام السمك"]],
  [["A goat's pupils are ___", "بؤبؤ عين الماعز ___"], ["rectangles", "مستطيل"], ["triangles", "مثلث"], ["hearts", "على شكل قلب"], ["invisible", "غير مرئي"]],
  [["Oxford University is older than ___", "جامعة أكسفورد أقدم من ___"], ["the Aztec Empire", "إمبراطورية الأزتك"], ["the Roman Empire", "الإمبراطورية الرومانية"], ["the wheel", "العجلة"], ["Damascus", "دمشق"]],
  [["An octopus has three ___", "للأخطبوط ثلاثة ___"], ["hearts", "قلوب"], ["brains", "أدمغة فقط"], ["tongues", "ألسنة"], ["mouths", "أفواه"]],
];
const two = (x) => ({ en: x[0], ar: x[1] });
export const FACTS = F.map(([q, truth, ...lies], i) => ({ i, q: two(q), truth: two(truth), lies: lies.map(two) }));

// "Out of the loop": a kind of thing, and the words in it.
const S = {
  "Food|طعام": "kabsa|كبسة,pizza|بيتزا,burger|برغر,sushi|سوشي,shawarma|شاورما,falafel|فلافل,harees|هريس,pasta|معكرونة,samosa|سمبوسة,soup|شوربة,omelette|عجة,biryani|برياني",
  "Animals|حيوانات": "camel|جمل,falcon|صقر,cat|قطة,shark|قرش,elephant|فيل,monkey|قرد,snake|ثعبان,penguin|بطريق,giraffe|زرافة,turtle|سلحفاة,bee|نحلة,parrot|ببغاء",
  "Places|أماكن": "beach|شاطئ,airport|مطار,school|مدرسة,hospital|مستشفى,desert|صحراء,cinema|سينما,supermarket|سوبرماركت,library|مكتبة,zoo|حديقة حيوان,stadium|ملعب,barber shop|صالون حلاقة,farm|مزرعة",
  "Jobs|مهن": "doctor|طبيب,pilot|طيار,teacher|معلم,cook|طباخ,firefighter|رجل إطفاء,police officer|شرطي,farmer|مزارع,photographer|مصور,barber|حلاق,driver|سائق,astronaut|رائد فضاء,judge|قاضٍ",
  "Around the house|في البيت": "fridge|ثلاجة,sofa|كنبة,mirror|مرآة,washing machine|غسالة,remote control|جهاز تحكم,pillow|وسادة,broom|مكنسة,kettle|غلاية,carpet|سجادة,air conditioner|مكيف,clock|ساعة,door|باب",
  "Sports and games|رياضة وألعاب": "football|كرة القدم,swimming|سباحة,chess|شطرنج,horse riding|ركوب الخيل,bowling|بولينج,tennis|تنس,boxing|ملاكمة,basketball|كرة السلة,hide and seek|الغميضة,fishing|صيد السمك,cycling|ركوب الدراجات,karate|كاراتيه",
};
export const SECRETS = Object.entries(S).map(([k, list]) => ({ kind: two(k.split("|")), words: list.split(",").map((w) => two(w.split("|"))) }));
