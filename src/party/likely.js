// "Who is most likely to …?" Friendly ones, for the whole family.
const L = `fall asleep during a film|ينام أثناء الفيلم
arrive late to their own wedding|يتأخر عن حفل زفافه
eat the last piece without asking|يأكل آخر قطعة دون أن يسأل
forget where the car is parked|ينسى أين أوقف السيارة
laugh at the wrong moment|يضحك في الوقت الخطأ
become famous|يصبح مشهوراً
talk to a cat like a person|يكلم القطة كأنها إنسان
get lost with a map in hand|يضيع والخريطة في يده
spend an hour choosing what to watch|يقضي ساعة في اختيار ما يشاهده
sing in the car the loudest|يغني في السيارة بأعلى صوت
order food for three and finish it|يطلب طعاماً لثلاثة وينهيه وحده
run away from a cockroach|يهرب من صرصور
win a cooking contest|يفوز بمسابقة طبخ
burn the toast|يحرق الخبز المحمص
buy something they'll never use|يشتري شيئاً لن يستعمله أبداً
send a voice note ten minutes long|يرسل رسالة صوتية مدتها عشر دقائق
answer a message three days later|يرد على الرسالة بعد ثلاثة أيام
go to space|يذهب إلى الفضاء
cry at a cartoon|يبكي في فيلم كرتون
wake up first on a holiday|يستيقظ أولاً في يوم الإجازة
sleep until Asr|ينام إلى العصر
forget why they opened the fridge|ينسى لماذا فتح الثلاجة
make friends with a stranger in five minutes|يصادق شخصاً غريباً في خمس دقائق
win an argument they're wrong about|يفوز في نقاش وهو على خطأ
drop their phone today|يسقط هاتفه اليوم
drink tea at midnight|يشرب الشاي في منتصف الليل
pack for a trip at the last minute|يجهز حقيبته في آخر لحظة
bring far too much luggage|يحمل حقائب أكثر من اللازم
become a millionaire|يصبح مليونيراً
give the best presents|يقدم أجمل الهدايا
get scared by their own shadow|يخاف من ظله
tell a joke nobody understands|يقول نكتة لا يفهمها أحد
win a camel race|يفوز في سباق الهجن
adopt ten cats|يربي عشر قطط
survive a week in the desert|يصمد أسبوعاً في الصحراء
say "five minutes" and take an hour|يقول «خمس دقائق» ويتأخر ساعة
hide the good snacks|يخبئ الحلويات اللذيذة
check the door is locked three times|يتأكد ثلاث مرات أن الباب مقفل
know every song by heart|يحفظ كل الأناشيد والأغاني
fall off a chair laughing|يسقط من الكرسي من الضحك
trip over nothing|يتعثر بلا سبب
have ninety tabs open|يترك تسعين صفحة مفتوحة في المتصفح
write a book|يؤلف كتاباً
become a football coach|يصبح مدرب كرة قدم
haggle over one dirham|يفاصل على درهم واحد
photograph the food before eating|يصور الطعام قبل أن يأكله
lose the remote control|يضيع جهاز التحكم
keep a secret forever|يحفظ السر إلى الأبد
spoil a surprise|يفسد المفاجأة
start a business|يبدأ مشروعاً تجارياً
beat everyone in this game|يفوز على الجميع في هذه اللعبة
dance when nobody is looking|يرقص حين لا يراه أحد
eat something very spicy to prove a point|يأكل شيئاً حاراً جداً ليثبت كلامه
talk in their sleep|يتكلم وهو نائم
wear a jacket when it's 35 degrees|يلبس معطفاً ودرجة الحرارة 35
speak five languages|يتكلم خمس لغات
turn the air conditioner down to 16|يضبط المكيف على 16
ask "are we there yet?"|يسأل «هل وصلنا؟»
do everyone's homework|يحل واجبات الجميع
be friends with the whole neighbourhood|يصادق كل الجيران`;
export const LIKELY = L.split("\n").map((l) => l.split("|")).map(([en, ar]) => ({ en, ar }));
