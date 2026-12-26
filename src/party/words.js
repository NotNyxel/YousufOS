// Things to draw: [English, Arabic, other words that count too].
export const WORDS = `camel|جمل|ناقة,بعير
falcon|صقر|شاهين,eagle,نسر
palm tree|نخلة|palm,date palm
mosque|مسجد|جامع
coffee pot|دلة|dallah,قهوة,coffee
tent|خيمة|
dates|تمر|رطب,date
boat|قارب|سفينة,ship,dhow,مركب
desert|صحراء|رمال,sand
moon|قمر|هلال,crescent
sun|شمس|
star|نجمة|نجم
car|سيارة|
bicycle|دراجة|bike,سيكل
aeroplane|طائرة|plane,airplane,طيارة
train|قطار|
bus|حافلة|باص
rocket|صاروخ|
house|بيت|منزل,home
door|باب|
window|نافذة|شباك,دريشة
chair|كرسي|
bed|سرير|
table|طاولة|
lamp|مصباح|light,لمبة
clock|ساعة|watch
key|مفتاح|
telephone|هاتف|phone,تلفون,جوال,mobile
television|تلفاز|tv,تلفزيون
remote|ريموت|remote control,جهاز تحكم
book|كتاب|
pencil|قلم|pen,قلم رصاص
scissors|مقص|
umbrella|مظلة|شمسية
glasses|نظارة|نظارات,sunglasses
hat|قبعة|كاب
shoe|حذاء|shoes,جوتي,نعال
shirt|قميص|t-shirt
ring|خاتم|
crown|تاج|
bag|حقيبة|شنطة
gift|هدية|present
balloon|بالون|بالونة
birthday cake|كعكة عيد ميلاد|cake,كعكة,كيك,كيكة
ice cream|آيس كريم|بوظة
pizza|بيتزا|
burger|برجر|hamburger,همبرجر
egg|بيضة|بيض
apple|تفاحة|تفاح
banana|موزة|موز
watermelon|بطيخ|جح,رقي,بطيخة
grapes|عنب|
carrot|جزرة|جزر
corn|ذرة|
strawberry|فراولة|
bread|خبز|
tea|شاي|cup of tea
fish|سمكة|سمك
shark|قرش|سمكة قرش
whale|حوت|
octopus|أخطبوط|
turtle|سلحفاة|tortoise
crab|سلطعون|سرطان,قبقب
snake|ثعبان|حية,أفعى
spider|عنكبوت|
butterfly|فراشة|
bee|نحلة|نحل
ant|نملة|نمل
cat|قطة|قط,قطوة
dog|كلب|
horse|حصان|خيل
cow|بقرة|
sheep|خروف|غنم
goat|ماعز|عنزة,تيس
lion|أسد|
elephant|فيل|
giraffe|زرافة|
monkey|قرد|
rabbit|أرنب|
mouse|فأر|rat
bird|طائر|طير,عصفور
owl|بومة|
penguin|بطريق|
chicken|دجاجة|دجاج,hen
duck|بطة|
crocodile|تمساح|alligator
dinosaur|ديناصور|
flower|زهرة|وردة,rose
tree|شجرة|
cactus|صبار|
mountain|جبل|
volcano|بركان|
island|جزيرة|
rainbow|قوس قزح|
rain|مطر|
snowman|رجل الثلج|
lightning|برق|
fire|نار|
cloud|سحابة|غيمة,غيم
bridge|جسر|
castle|قلعة|حصن,fort
tower|برج|برج خليفة,burj khalifa
ladder|سلم|درج
football|كرة قدم|ball,كرة,soccer
goal|مرمى|هدف
basketball|كرة سلة|
swimming|سباحة|swim
fishing|صيد السمك|صيد
camera|كاميرا|
guitar|جيتار|عود,oud
drum|طبل|طبلة
robot|روبوت|رجل آلي
ghost|شبح|
king|ملك|
baby|طفل|رضيع
doctor|طبيب|دكتور
astronaut|رائد فضاء|
eye|عين|
hand|يد|
heart|قلب|
tooth|سن|teeth,أسنان,ضرس
hammer|مطرقة|
candle|شمعة|
kite|طائرة ورقية|
swing|أرجوحة|مرجيحة
teapot|إبريق شاي|إبريق,kettle,غلاية
lantern|فانوس|`
  .split("\n")
  .map((l) => l.split("|"))
  .map(([en, ar, more]) => ({ en, ar, all: [en, ar, ...(more ? more.split(",") : [])] }));

/** The same word however it's typed: no capitals, marks, "the" or ال. */
export const plain = (s) =>
  String(s || "")
    .toLowerCase()
    .normalize("NFKD")
    .replace(/\p{M}|\u0640/gu, "")
    .replace(/[أإآٱ]/g, "ا")
    .replace(/ى/g, "ي")
    .replace(/ة/g, "ه")
    .replace(/[^\p{L}\p{N} ]/gu, "")
    .trim()
    .split(/\s+/)
    .map((w) => (w.length > 4 ? w.replace(/^ال/, "") : w))
    .filter((w, i, a) => a.length === 1 || !["a", "an", "the"].includes(w))
    .join("");

function distance(a, b) {
  let row = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const next = [i];
    for (let j = 1; j <= b.length; j++) next[j] = Math.min(row[j] + 1, next[j - 1] + 1, row[j - 1] + (a[i - 1] !== b[j - 1]));
    row = next;
  }
  return row[b.length];
}
/** "yes", "close" or "no". A small slip in a long word is still right. */
export function judge(word, guess) {
  const g = plain(guess);
  if (!g) return "no";
  const d = Math.min(...word.all.map((w) => {
    const p = plain(w);
    if (p === g || p === `${g}s` || g === `${p}s`) return 0;
    const n = distance(p, g);
    return p.length >= 6 && n === 1 ? 0 : n / (p.length >= 4 ? 1 : 2) + (p.length < 3 ? 9 : 0);
  }));
  return d === 0 ? "yes" : d <= 1 ? "close" : "no";
}
