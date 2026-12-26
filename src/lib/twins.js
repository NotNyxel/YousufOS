// The same channel on the internet, for a dish channel: broadcasters write
// their names many ways, and the sorted dish list has them in Arabic.
import { sameKey } from "./tv-tidy";

// The best known ones: Arabic name on the dish -> name in the internet lists.
const ARABIC = {
  "مكة المكرمة": "Al Quran Al Kareem TV", "المدينة المنورة": "Al Sunnah Al Nabawiyah TV", "الشارقة قرآن": "Sharjah Quran TV", "الجزيرة": "Al Jazeera", "الجزيرة مباشر": "Al Jazeera Mubasher",
  "الجزيرة الوثائقية": "Al Jazeera Documentary", "العربية": "Al Arabiya", "الحدث": "Al Hadath", "سكاى نيوز": "Sky News Arabia", "سكاي نيوز": "Sky News Arabia", "سكاي نيوز عربية": "Sky News Arabia", "الشرق": "Asharq News",
  "الشرق الوثائقية": "Asharq Documentary", "الشرق دسكفرى": "Asharq Discovery", "دبى": "Dubai TV", "دبي": "Dubai TV", "سما دبى": "Sama Dubai", "سما دبي": "Sama Dubai", "دبى زمان": "Dubai Zaman", "دبي زمان": "Dubai Zaman", "نور دبى": "Noor Dubai", "نور دبي": "Noor Dubai",
  "أبوظبى": "Abu Dhabi TV", "أبو ظبى": "Abu Dhabi TV", "أبوظبي": "Abu Dhabi TV", "أبو ظبي": "Abu Dhabi TV", "الإمارات": "Al Emarat TV", "الامارات": "Al Emarat TV", "الشارقة": "Sharjah TV", "عجمان": "Ajman TV", "الفجيرة": "Fujairah TV", "بينونة": "Baynounah TV", "ماجد": "Majid",
  "إم بى سى 1": "MBC 1", "إم بى سى 2": "MBC 2", "إم بى سى 3": "MBC 3", "إم بى سى 4": "MBC 4", "إم بى سى 5": "MBC 5", "إم بى سى دراما": "MBC Drama", "إم بى سى مصر": "MBC Masr", "إم بى سى أكشن": "MBC Action", "إم بى سى بوليوود": "MBC Bollywood",
  "سبيستون": "Spacetoon", "السعودية": "Al Saudiya", "الكويت": "Kuwait TV 1", "قطر": "Qatar TV", "البحرين": "Bahrain TV", "عمان": "Oman TV", "الرسالة": "Al Resalah", "روتانا سينما": "Rotana Cinema", "روتانا خليجية": "Rotana Khalijia",
};

/** Spelling that differs between lists: "Al Jazeera Channel", "aljazeera", "AlJazeera TV". */
export function looseKey(name) {
  const k = sameKey(name);
  if (!k || /[\u0600-\u06ff]/.test(k)) return k;
  const short = k.replace(/(tv|channel|sat|satellite)+$/, "").replace(/^al(?=.{4})/, "").replace(/ee/g, "i").replace(/(.)\1+/g, "$1");
  return short.replace(/\d/g, "").length >= 3 ? short : k;
}

/** The internet channel that's the same as this dish one, or undefined. */
export function twinOf(ch, net) {
  const names = [ch.raw, ch.alt, ch.name, ARABIC[ch.name], ARABIC[ch.alt]].filter(Boolean);
  for (const key of [sameKey, looseKey]) {
    const keys = new Set(names.map(key).filter(Boolean));
    const hit = net.find((c) => !c.tuner && !c.web && keys.has(key(c.name)));
    if (hit) return hit;
  }
}
