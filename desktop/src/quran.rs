//! The Qur'an: its text, its page, the reader, and what's kept here for reading and listening without internet.
use crate::{
    el::{Act, Back, Tree},
    look::{mix, Look},
    rows::{Item, Sheet},
    shell::App,
    sound::{Do, Reciter, Want},
    store::{text, Store},
    Ui,
};
use serde_json::{json, Value};
use std::{
    collections::HashMap,
    path::{Path, PathBuf},
    rc::Rc,
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc, Mutex, OnceLock,
    },
    time::{Duration, SystemTime},
};

pub const TOTAL: usize = 6236;
pub const PAGES: usize = 604;
/// The translation that comes with YousufOS.
const OWN: &str = "en.sahih";
const API: &str = "https://api.alquran.cloud/v1";

// ---------------------------------------------------------------- the text
pub struct Surah {
    pub n: usize,
    pub ar: String,
    pub en: String,
    pub meaning: String,
    pub medinan: bool,
    pub count: usize,
    /// Its first verse, counted from the beginning of the Qur'an.
    pub start: usize,
}
pub struct Verse {
    pub text: String,
    pub juz: usize,
    pub page: usize,
    pub sajda: bool,
    of: usize,
}
pub struct Book {
    pub surahs: Vec<Surah>,
    pub verses: Vec<Verse>,
    pub pages: Vec<usize>,
    pub juz: Vec<usize>,
    pub bismillah: String,
}
static BOOK: OnceLock<Option<Book>> = OnceLock::new();
impl Book {
    /// Read once.
    pub fn get(res: &Path) -> Option<&'static Book> {
        BOOK.get_or_init(|| Book::read(&serde_json::from_slice(&std::fs::read(res.join("native/quran/quran.json")).ok()?).ok()?)).as_ref()
    }
    fn read(j: &Value) -> Option<Book> {
        let mut b = Book { surahs: vec![], verses: vec![], pages: vec![usize::MAX; PAGES], juz: vec![usize::MAX; 30], bismillah: text(&j["meta"], "bismillah") };
        let n = |v: &Value| v.as_u64().unwrap_or((v.as_bool() == Some(true)) as u64) as usize;
        let s = |v: &Value| v.as_str().unwrap_or("").to_string();
        let mut of = vec![];
        for q in j["surahs"].as_array()? {
            let count = n(&q[5]);
            b.surahs.push(Surah { n: n(&q[0]), ar: s(&q[1]), en: s(&q[2]), meaning: s(&q[3]), medinan: n(&q[4]) != 0, count, start: of.len() });
            of.extend(std::iter::repeat_n(b.surahs.len() - 1, count));
        }
        for (i, a) in j["ayahs"].as_array()?.iter().enumerate() {
            let v = Verse { text: s(&a[0]), juz: n(&a[1]), page: n(&a[2]), sajda: n(&a[4]) != 0, of: *of.get(i)? };
            for (l, k) in [(&mut b.pages, v.page), (&mut b.juz, v.juz)] {
                let first = l.get_mut(k.checked_sub(1)?)?;
                *first = (*first).min(i);
            }
            b.verses.push(v);
        }
        (b.verses.len() == TOTAL && of.len() == TOTAL && !b.pages.contains(&usize::MAX) && !b.juz.contains(&usize::MAX)).then_some(b)
    }
    pub fn surah(&self, i: usize) -> &Surah {
        &self.surahs[self.verses[i].of]
    }
    /// Its number in the surah.
    pub fn ayah(&self, i: usize) -> usize {
        i - self.surah(i).start + 1
    }
    /// "Al-Baqara 2:255".
    pub fn name(&self, i: usize, ar: bool) -> String {
        let s = self.surah(i);
        format!("{} {}:{}", if ar { &s.ar } else { &s.en }, s.n, i - s.start + 1)
    }
    /// The verses on a page (1–604).
    pub fn on(&self, page: usize) -> std::ops::Range<usize> {
        self.pages[page - 1]..self.pages.get(page).copied().unwrap_or(TOTAL)
    }
}
/// The basmala is recited before this verse.
fn begins(i: usize) -> bool {
    BOOK.get().and_then(|b| b.as_ref()).is_some_and(|b| {
        let s = b.surah(i);
        s.start == i && s.n != 1 && s.n != 9
    })
}
pub fn digits(n: usize) -> String {
    n.to_string().bytes().map(|b| char::from_u32(0x660 + (b - b'0') as u32).unwrap()).collect()
}
/// The sign at the end of a verse, with its number.
pub fn sign(n: usize) -> String {
    format!("\u{6dd}{}", digits(n))
}

type Texts = Arc<Vec<String>>;
static TEXTS: Mutex<Option<HashMap<String, Texts>>> = Mutex::new(None);
/// Where the other version keeps it, too: what's downloaded is there in both.
pub fn dir(o: &Store) -> PathBuf {
    crate::arg("--keep").map_or_else(|| o.dir.clone(), PathBuf::from).join("quran")
}
/// A translation or tafsir, one text for each verse; None: it isn't here.
fn words(o: &Store, id: &str) -> Option<Texts> {
    if let Some(t) = TEXTS.lock().unwrap().get_or_insert_default().get(id) {
        return Some(t.clone());
    }
    let f = if id == OWN { o.res.join("native/quran/en.sahih.json") } else { dir(o).join("text").join(format!("{id}.json")) };
    let l: Vec<String> = serde_json::from_slice(&std::fs::read(f).ok()?).ok()?;
    let l = Arc::new(l);
    (l.len() == TOTAL).then(|| {
        TEXTS.lock().unwrap().get_or_insert_default().insert(id.into(), l.clone());
        l
    })
}

// ------------------------------------------------- what's kept on the computer
#[derive(Clone)]
pub struct Going {
    label: String,
    done: usize,
    total: usize,
    failed: usize,
    state: &'static str,
    stop: Arc<AtomicBool>,
}
#[derive(Default, Clone)]
struct Have {
    texts: Vec<String>,
    /// Of each reciter: how many verses, how many bytes.
    audio: HashMap<String, (usize, u64)>,
    going: HashMap<String, Going>,
    /// Texts on their way (""), or why one didn't come.
    busy: HashMap<String, String>,
    catalog: Vec<Value>,
}
#[derive(Clone)]
pub struct Kept {
    dir: PathBuf,
    all: Arc<Mutex<Have>>,
    wake: Arc<dyn Fn() + Send + Sync>,
}
fn mb(b: u64) -> String {
    if b >= 1_000_000_000 { format!("{:.1} GB", b as f64 / 1e9) } else { format!("{} MB", ((b as f64 / 1e6).round() as u64).max(1)) }
}
/// Names of texts and reciters come from the internet and become names of files.
fn plain(id: &str) -> bool {
    !id.is_empty() && id.len() <= 64 && id.chars().all(|c| c.is_ascii_alphanumeric() || ".-_".contains(c))
}
fn part(f: &Path, b: &[u8]) -> std::io::Result<()> {
    if let Some(d) = f.parent() {
        std::fs::create_dir_all(d)?;
    }
    let mut p = f.as_os_str().to_owned();
    p.push(".part");
    std::fs::write(&p, b)?;
    std::fs::rename(&p, f)
}
impl Kept {
    pub fn new(dir: PathBuf, wake: Arc<dyn Fn() + Send + Sync>) -> Kept {
        let catalog = [
            (OWN, "en", "Sahih International", "", "translation"),
            ("ar.muyassar", "ar", "Tafsir al-Muyassar", "التفسير الميسر", "tafsir"),
            ("ar.jalalayn", "ar", "Tafsir al-Jalalayn", "تفسير الجلالين", "tafsir"),
            ("en.pickthall", "en", "Pickthall", "", "translation"),
            ("ur.jalandhry", "ur", "Jalandhry", "", "translation"),
            ("id.indonesian", "id", "Bahasa Indonesia", "", "translation"),
            ("fr.hamidullah", "fr", "Hamidullah", "", "translation"),
            ("tr.diyanet", "tr", "Diyanet İşleri", "", "translation"),
        ]
        .map(|(id, lang, en, name, kind)| json!({ "id": id, "lang": lang, "en": en, "name": name, "type": kind }))
        .to_vec();
        Kept { dir, all: Arc::new(Mutex::new(Have { catalog, ..Default::default() })), wake }
    }
    fn have(&self) -> Have {
        self.all.lock().unwrap().clone()
    }
    fn with(&self, f: impl FnOnce(&mut Have)) {
        f(&mut self.all.lock().unwrap());
        (self.wake)()
    }
    fn look(&self) {
        let names = |d: &Path| std::fs::read_dir(d).into_iter().flatten().flatten().collect::<Vec<_>>();
        let texts = names(&self.dir.join("text")).iter().filter_map(|e| e.file_name().to_str()?.strip_suffix(".json").map(String::from)).collect();
        let audio = names(&self.dir.join("audio"))
            .iter()
            .map(|d| {
                let l: Vec<u64> = names(&d.path()).iter().filter(|e| e.file_name().to_string_lossy().ends_with(".mp3")).filter_map(|e| Some(e.metadata().ok()?.len())).collect();
                (d.file_name().to_string_lossy().into_owned(), (l.len(), l.iter().sum()))
            })
            .collect();
        self.with(|h| (h.texts, h.audio) = (texts, audio))
    }
    fn away(&self, f: impl FnOnce(Kept) + Send + 'static) {
        let me = self.clone();
        std::thread::spawn(move || f(me));
    }
    pub fn refresh(&self) {
        self.away(|k| k.look())
    }
    /// Every translation and tafsir there is (asked once a week).
    fn more(&self) {
        self.away(|k| {
            let f = k.dir.join("catalog.json");
            let fresh = std::fs::metadata(&f).and_then(|m| m.modified()).is_ok_and(|t| SystemTime::now().duration_since(t).is_ok_and(|d| d < Duration::from_secs(7 * 86400)));
            let read = || std::fs::read(&f).ok();
            let b = if fresh { read() } else { None }.or_else(|| crate::pics::get(&format!("{API}/edition?format=text")).inspect(|b| drop(part(&f, b)))).or_else(read);
            let Some(d) = b.and_then(|b| serde_json::from_slice::<Value>(&b).ok()) else { return };
            let l: Vec<Value> = d["data"]
                .as_array()
                .into_iter()
                .flatten()
                .filter(|e| (e["type"] == "translation" || e["type"] == "tafsir") && plain(&text(e, "identifier")))
                .map(|e| json!({ "id": e["identifier"], "lang": e["language"], "name": e["name"], "en": e["englishName"], "type": e["type"] }))
                .collect();
            if !l.is_empty() {
                k.with(|h| h.catalog = l)
            }
        })
    }
    fn text(&self, id: &str) {
        let id = id.to_string();
        if !plain(&id) || self.all.lock().unwrap().busy.get(&id).is_some_and(|x| x.is_empty()) {
            return;
        }
        self.with(|h| drop(h.busy.insert(id.clone(), String::new())));
        self.away(move |k| {
            let get = || -> Result<(), String> {
                let r = ureq::AgentBuilder::new().timeout(Duration::from_secs(90)).build().get(&format!("{API}/quran/{id}")).call().map_err(|e| e.to_string())?;
                let d: Value = serde_json::from_reader(std::io::BufReader::new(r.into_reader())).map_err(|e| e.to_string())?;
                let l: Vec<String> = d["data"]["surahs"].as_array().into_iter().flatten().flat_map(|s| s["ayahs"].as_array().into_iter().flatten()).map(|a| text(a, "text").replace('\u{feff}', "").trim().into()).collect();
                if l.len() != TOTAL {
                    return Err("incomplete text".into());
                }
                part(&k.dir.join("text").join(format!("{id}.json")), json!(l).to_string().as_bytes()).map_err(|e| e.to_string())
            };
            let bad = get().err();
            k.with(|h| match bad {
                None => drop(h.busy.remove(&id)),
                Some(e) => drop(h.busy.insert(id.clone(), e)),
            });
            k.look()
        })
    }
    fn forget(&self, id: &str) {
        if plain(id) {
            TEXTS.lock().unwrap().get_or_insert_default().remove(id);
            let _ = std::fs::remove_file(self.dir.join("text").join(format!("{id}.json")));
            self.refresh()
        }
    }
    /// The verses of a reciter that aren't here yet, one small file each.
    fn audio(&self, r: Reciter, verses: std::ops::Range<usize>, label: String) {
        if !plain(&r.id) || self.all.lock().unwrap().going.get(&r.id).is_some_and(|g| g.state == "running") {
            return;
        }
        let stop = Arc::new(AtomicBool::new(false));
        self.with(|h| drop(h.going.insert(r.id.clone(), Going { label, done: 0, total: 0, failed: 0, state: "running", stop: stop.clone() })));
        self.away(move |k| {
            let d = r.dir(&k.dir);
            let l: Vec<usize> = verses.map(|i| i + 1).filter(|n| !d.join(format!("{n}.mp3")).exists()).collect();
            let set = |f: &dyn Fn(&mut Going)| k.with(|h| if let Some(g) = h.going.get_mut(&r.id) { f(g) });
            set(&|g| g.total = l.len());
            let (mut done, mut failed, mut state) = (0, 0, "");
            for n in l {
                if stop.load(Ordering::Relaxed) {
                    state = "stopped";
                    break;
                }
                let one = || crate::pics::get(&r.small(n)).filter(|b| b.len() > 500).is_some_and(|b| part(&d.join(format!("{n}.mp3")), &b).is_ok());
                let ok = (0..3).any(|i| {
                    if i > 0 {
                        std::thread::sleep(Duration::from_millis(1500))
                    }
                    one()
                });
                if ok {
                    done += 1
                } else {
                    failed += 1;
                    if failed >= 20 && done == 0 {
                        state = "failed";
                        break;
                    }
                }
                if (done + failed) % 10 == 0 {
                    set(&|g| (g.done, g.failed) = (done, failed))
                }
            }
            let state = if !state.is_empty() { state } else if failed > 0 { "partial" } else { "done" };
            set(&|g| (g.done, g.failed, g.state) = (done, failed, state));
            k.look()
        })
    }
    fn drop_audio(&self, r: Reciter) {
        if plain(&r.id) {
            self.away(move |k| {
                let _ = std::fs::remove_dir_all(r.dir(&k.dir));
                k.with(|h| drop(h.going.remove(&r.id)));
                k.look()
            })
        }
    }
}

// ----------------------------------------------------------------- choices
fn who(o: &Store) -> &Value {
    reciter(o, &o.str("quran.reciter"))
}
fn reciter<'a>(o: &'a Store, id: &str) -> &'a Value {
    let l = o.list("reciters");
    l.iter().find(|r| r["id"] == id).unwrap_or(&l[0])
}
fn named(r: &Value, ar: bool) -> String {
    text(r, if ar { "ar" } else { "en" })
}
fn or_own(s: String) -> String {
    if s.is_empty() { OWN.into() } else { s }
}
/// The translation under the verses; "": none.
fn under(o: &Store) -> String {
    if o.on("quran.showTranslation", true) { or_own(o.str("quran.translation")) } else { String::new() }
}
fn marks(o: &Store) -> Vec<usize> {
    o.arr("quran.bookmarks").iter().filter_map(|x| x.as_u64()).map(|x| x as usize).filter(|i| *i < TOTAL).collect()
}
fn last(o: &Store) -> Option<usize> {
    o.get("quran.last").as_u64().map(|i| i as usize).filter(|i| *i < TOTAL)
}
fn big(o: &Store) -> f64 {
    o.num("quran.size", 100.0) / 100.0
}
fn mushaf(o: &Store) -> bool {
    o.str("quran.view") == "mushaf"
}

/// The thread that recites, once it's needed.
pub fn begin(o: &Store, tell: impl Fn(crate::sound::State) + Send + 'static) -> std::sync::mpsc::Sender<Do> {
    crate::sound::begin(dir(o), begins, tell)
}

// ---------------------------------------------------------------- its page
const TABS: [(&str, &str); 4] = [("surahs", "Surahs"), ("juz", "Juz"), ("bookmarks", "Bookmarks"), ("downloads", "Downloads")];
const CARD: &str = "glass rounded-[1.2rem] text-start focus:ring-[0.2rem] focus:ring-ink";
pub fn is_tab(id: &str) -> bool {
    TABS.iter().any(|t| t.0 == id)
}
pub fn build(e: &mut Tree, a: &App) {
    let o = &a.o;
    let ar = o.words.lang == "ar";
    let Some(q) = Book::get(&o.res) else {
        e.text(&o.words.with("Couldn't load the Qur'an: {error}", &[("error", "quran.json")]), "p-[9rem] text-[1.3rem] text-ink-dim");
        return;
    };
    let (r, last) = (who(o), last(o));
    let have = a.kept.have();
    e.boxed("flex h-full flex-col ps-[9rem] pe-[4rem] pt-[3.6rem]", |e| {
        e.boxed("flex items-end justify-between gap-[2rem]", |e| {
            e.boxed("", |e| {
                e.text(&a.t("The Noble Qur'an"), "text-[1rem] font-semibold uppercase tracking-[0.2em] text-accent");
                e.boxed("flex", |e| {
                    e.text("القرآن الكريم", "arabic mt-[0.2rem] text-[3rem] font-bold leading-tight");
                });
            });
            e.boxed("flex gap-[1rem]", |e| {
                const PILL: &str = "focus-row glass flex items-center gap-[0.8rem] rounded-full px-[1.6rem] py-[0.9rem] text-[1.1rem] font-semibold";
                if let Some(i) = last {
                    e.button("continue", PILL, Act::run(move |u| u.read(i, false)), |e| {
                        e.me().first = true;
                        e.icon("i:book-open", "h-[1.3rem] w-[1.3rem] text-accent");
                        let at = if ar { format!("{} {}", q.surah(i).ar, digits(q.ayah(i))) } else { q.name(i, false) };
                        e.text(&format!("{} · {at}", a.t("Continue reading")), "whitespace-nowrap");
                    })
                }
                e.button("listen", PILL, Act::run(move |u| u.read(last.unwrap_or(0), true)), |e| {
                    e.icon("i:headphones", "h-[1.3rem] w-[1.3rem] text-accent");
                    e.text(&format!("{} · {}", a.t("Listen"), named(r, ar)), "whitespace-nowrap");
                })
            });
        });
        e.boxed("mt-[1.6rem] flex items-center gap-[0.8rem]", |e| {
            for (id, l) in TABS {
                e.button(&format!("tab:{id}"), &format!("focus-row rounded-full px-[1.4rem] py-[0.6rem] text-[1.1rem] font-semibold {}", if a.part == id { "bg-accent text-on-accent" } else { "glass text-ink-dim" }), Act::run(move |u| u.part(id)), |e| {
                    e.me().among = Some(a.part == id);
                    e.text(&a.t(l), "whitespace-nowrap");
                })
            }
            if have.audio.get(&text(r, "id")).map_or(0, |x| x.0) < TOTAL && a.part != "downloads" {
                let to = Act::run(|u| {
                    u.part("downloads");
                    u.highlight("tab:downloads")
                });
                e.button("offline", "focus-row ms-auto flex items-center gap-[0.6rem] rounded-full px-[1.2rem] py-[0.6rem] text-[1rem] text-ink-dim", to, |e| {
                    e.icon("i:wifi-off", "h-[1.2rem] w-[1.2rem] text-accent");
                    e.text(&o.words.with("Download {name} to listen without internet", &[("name", &named(r, ar))]), "whitespace-nowrap");
                })
            }
        });
        e.boxed("-mx-[1rem] mt-[0.6rem] min-h-0 flex-1 overflow-y-auto pb-[4rem] pe-[1.5rem] ps-[1rem] pt-[0.8rem]", |e| {
            e.me().key = format!("quran:{}", a.part);
            match a.part.as_str() {
                "juz" => e.boxed("grid grid-cols-6 gap-[1rem]", |e| {
                    for (j, &i) in q.juz.iter().enumerate() {
                        let s = q.surah(i);
                        e.button(&format!("j:{j}"), &format!("{CARD} flex flex-col px-[1.2rem] py-[1rem] focus:scale-[1.05]"), Act::run(move |u| u.read(i, false)), |e| {
                            e.text(&o.words.with("Juz {n}", &[("n", &(j + 1).to_string())]), "text-[0.85rem] font-semibold uppercase tracking-[0.15em] text-accent");
                            e.text(if ar { &s.ar } else { &s.en }, "mt-[0.4rem] truncate text-[1.1rem] font-bold");
                            e.text(&format!("{}:{} · {}", s.n, q.ayah(i), o.words.with("page {n}", &[("n", &q.verses[i].page.to_string())])), "text-[0.9rem] text-ink-faint");
                        })
                    }
                }),
                "bookmarks" => bookmarks(e, a, q),
                "downloads" => downloads(e, a, &have),
                _ => e.boxed("grid grid-cols-4 gap-[1rem]", |e| {
                    for s in &q.surahs {
                        let i = s.start;
                        e.button(&format!("s:{}", s.n), &format!("{CARD} flex items-center gap-[1rem] px-[1.2rem] py-[1rem] focus:scale-[1.04]"), Act::run(move |u| u.read(i, false)), |e| {
                            e.me().first = last.is_none() && s.n == 1;
                            e.boxed("flex h-[2.8rem] w-[2.8rem] shrink-0 items-center justify-center rounded-[0.8rem] bg-accent/15", |e| {
                                e.text(&s.n.to_string(), "tabular text-[1.1rem] font-bold text-accent");
                            });
                            e.boxed("min-w-0 flex-1", |e| {
                                e.text(&if ar { format!("سورة {}", s.ar) } else { s.en.clone() }, "truncate text-[1.15rem] font-bold");
                                e.text(&if ar { format!("{} آية", digits(s.count)) } else { format!("{} · {}", s.meaning, o.words.with("{n} verses", &[("n", &s.count.to_string())])) }, "truncate text-[0.9rem] text-ink-faint");
                            });
                            e.text(&s.ar, "mushaf shrink-0 text-[1.5rem] text-ink-dim");
                        })
                    }
                }),
            }
        });
    });
}
fn bookmarks(e: &mut Tree, a: &App, q: &Book) {
    let mut l = marks(&a.o);
    l.sort();
    if l.is_empty() {
        e.boxed("glass flex items-center gap-[1rem] rounded-[1.2rem] p-[1.6rem] text-[1.1rem] text-ink-dim", |e| {
            e.icon("i:bookmark", "h-[1.4rem] w-[1.4rem]");
            e.text(&a.t("No bookmarks yet. While reading, press OK on a verse and choose “Bookmark”."), "");
        })
    }
    e.boxed("flex flex-col gap-[0.8rem]", |e| {
        for i in l {
            e.button(&format!("b:{i}"), &format!("{CARD} flex items-center gap-[1.4rem] px-[1.4rem] py-[1rem] focus:scale-[1.02]"), Act::run(move |u| u.read(i, false)), |e| {
                e.icon("i:play", "h-[1.2rem] w-[1.2rem] shrink-0 text-accent");
                e.text(&q.name(i, a.o.words.lang == "ar"), "w-[14rem] shrink-0 text-[1.1rem] font-bold");
                e.text(&q.verses[i].text, "mushaf min-w-0 flex-1 truncate text-[1.4rem]");
            })
        }
    })
}

/// A small button beside something kept; twice: it asks once more.
fn press(e: &mut Tree, a: &App, key: String, label: &str, icon: &'static str, main: bool, twice: bool, act: impl Fn(&mut Ui) + 'static) {
    let armed = a.armed.as_ref().is_some_and(|x| x.0 == key);
    let k = key.clone();
    let run = Act::run(move |u| {
        let on = u.app.armed.as_ref().is_some_and(|x| x.0 == k);
        u.app.armed = (twice && !on).then(|| (k.clone(), u.clock + 3500.0));
        u.dirty = true;
        if !twice || on {
            act(u)
        }
    });
    e.button(&key, &format!("focus-row flex shrink-0 items-center gap-[0.5rem] rounded-full px-[1.1rem] py-[0.6rem] text-[1rem] font-semibold {}", if main { "bg-accent text-on-accent" } else if armed { "bg-red-500/80 text-white" } else { "glass" }), run, |e| {
        e.icon(icon, "h-[1.1rem] w-[1.1rem]");
        e.text(&a.t(if armed { "Press OK again to confirm" } else { label }), "whitespace-nowrap");
    })
}
fn used(e: &mut Tree, a: &App) {
    e.text(&a.t("In use"), "shrink-0 rounded-full bg-accent/20 px-[0.7rem] py-[0.1rem] text-[0.8rem] font-bold uppercase tracking-wider text-accent");
}
fn downloads(e: &mut Tree, a: &App, have: &Have) {
    let o = &a.o;
    let ar = o.words.lang == "ar";
    let head = |e: &mut Tree, s: &str, first: bool| {
        e.text(&a.t(s), &format!("{} text-[0.95rem] font-bold uppercase tracking-[0.18em] text-ink-faint", if first { "" } else { "mt-[1.4rem]" }));
    };
    e.boxed("flex flex-col gap-[0.6rem]", |e| {
        head(e, "Recitations", true);
        e.text(&a.t("Download a reciter to listen without internet. You can also download a single surah from the reader."), "mb-[0.4rem] text-[1rem] text-ink-faint");
        let mine = text(who(o), "id");
        for r in o.list("reciters") {
            let id = text(r, "id");
            let (count, bytes) = have.audio.get(&id).copied().unwrap_or_default();
            let g = have.going.get(&id);
            let run = g.filter(|g| g.state == "running");
            let (full, chosen, of) = (count >= TOTAL, id == mine, Reciter::of(r));
            e.boxed("glass flex items-center gap-[1.2rem] rounded-[1.2rem] px-[1.4rem] py-[0.9rem]", |e| {
                e.me().line = format!("r:{id}");
                e.boxed("min-w-0 flex-1", |e| {
                    e.boxed("flex items-center gap-[0.8rem] text-[1.15rem] font-bold", |e| {
                        e.text(&named(r, ar), "");
                        if chosen {
                            used(e, a)
                        }
                    });
                    let mut s = if let Some(g) = run {
                        let all = if g.total > 0 { g.total.to_string() } else { "…".into() };
                        o.words.with("Downloading {label}: {done} of {total} verses", &[("label", &if g.label.is_empty() { a.t("the whole Qur'an") } else { g.label.clone() }), ("done", &g.done.to_string()), ("total", &all)])
                    } else if full {
                        o.words.with("Whole Qur'an on this TV · {size}", &[("size", &mb(bytes))])
                    } else if count > 0 {
                        o.words.with("{n} verses on this TV · {size}", &[("n", &count.to_string()), ("size", &mb(bytes))])
                    } else {
                        // (Most take about 32 hours for all of it.)
                        o.words.with("Whole Qur'an about {size}", &[("size", &mb((of.save * 125 * r["hours"].as_i64().unwrap_or(32) * 3600) as u64))])
                    };
                    match g.map_or("", |g| g.state) {
                        "partial" => s += &format!(" · {}", o.words.with("{n} couldn't be downloaded; try again", &[("n", &g.unwrap().failed.to_string())])),
                        "failed" => s += &format!(" · {}", a.t("Download failed")),
                        _ => {}
                    }
                    e.text(&s, "text-[0.95rem] text-ink-faint");
                    if let Some(g) = run.filter(|g| g.total > 0) {
                        e.boxed("mt-[0.5rem] h-[0.35rem] overflow-hidden rounded-full bg-current/15", |e| e.boxed(&format!("h-full bg-accent w-[{}%]", 100 * g.done / g.total), |_| {}))
                    }
                });
                if !chosen {
                    let id = id.clone();
                    press(e, a, format!("use:{id}"), "Use", "i:check", false, false, move |u| u.keep("quran.reciter", json!(id)));
                }
                if let Some(g) = run {
                    let stop = g.stop.clone();
                    press(e, a, format!("get:{id}"), "Stop", "i:x", false, false, move |_| stop.store(true, Ordering::Relaxed));
                } else if !full {
                    let of = of.clone();
                    press(e, a, format!("get:{id}"), if count > 0 { "Download the rest" } else { "Download all" }, "i:download", true, false, move |u| u.app.kept.audio(of.clone(), 0..TOTAL, String::new()));
                }
                if count > 0 && run.is_none() {
                    press(e, a, format!("del:{id}"), "Delete", "i:trash-2", false, true, move |u| u.app.kept.drop_audio(of.clone()));
                }
            });
        }
        let tongues = &o.base["tongues"][&o.words.lang];
        let rank = |x: &Value| match x["lang"].as_str().unwrap_or("") {
            l if l == o.words.lang => 0,
            "en" => 1,
            "ar" => 2,
            _ => 3,
        };
        let mut all: Vec<(&Value, String)> = have.catalog.iter().map(|x| (x, tongues[x["lang"].as_str().unwrap_or("")].as_str().map_or_else(|| text(x, "lang"), String::from))).collect();
        all.sort_by_cached_key(|(x, l)| (rank(x), l.to_lowercase(), text(x, "en").to_lowercase()));
        for (kind, title) in [("tafsir", "Tafsir"), ("translation", "Translations")] {
            head(e, title, false);
            for (x, lang) in all.iter().filter(|x| x.0["type"] == kind) {
                let id = text(x, "id");
                let own = id == OWN;
                let (here, busy) = (own || have.texts.contains(&id), have.busy.get(&id));
                let in_use = if kind == "tafsir" { o.str("quran.tafsir") == id } else { under(o) == id };
                e.boxed("glass flex items-center gap-[1.2rem] rounded-[1.2rem] px-[1.4rem] py-[0.8rem]", |e| {
                    e.me().line = format!("t:{id}");
                    e.boxed("min-w-0 flex-1", |e| {
                        e.boxed("flex items-center gap-[0.8rem] text-[1.1rem] font-bold", |e| {
                            let n = text(x, "name");
                            e.text(&if x["lang"] == "ar" && !n.is_empty() { n } else { text(x, "en") }, "truncate");
                            if in_use {
                                used(e, a)
                            }
                        });
                        let mut s = lang.clone();
                        for (on, w) in [(own, a.t("Built in")), (here && !own, a.t("On this TV")), (busy.is_some_and(|b| !b.is_empty()), busy.cloned().unwrap_or_default())] {
                            if on {
                                s += &format!(" · {w}")
                            }
                        }
                        e.text(&s, "truncate text-[0.95rem] text-ink-faint");
                    });
                    if here && !in_use {
                        let id = id.clone();
                        press(e, a, format!("use:{id}"), "Use", "i:check", false, false, move |u| choose(u, kind, &id));
                    }
                    if !here {
                        let id = id.clone();
                        press(e, a, format!("get:{id}"), if busy.is_some_and(|b| b.is_empty()) { "Downloading…" } else { "Download" }, "i:download", true, false, move |u| u.app.kept.text(&id));
                    }
                    if here && !own {
                        let id = id.clone();
                        press(e, a, format!("del:{id}"), "Delete", "i:trash-2", false, true, move |u| u.app.kept.forget(&id));
                    }
                });
            }
        }
    })
}
fn choose(u: &mut Ui, kind: &str, id: &str) {
    if kind == "tafsir" {
        return u.keep("quran.tafsir", json!(id));
    }
    if !id.is_empty() {
        u.keep("quran.translation", json!(id))
    }
    u.keep("quran.showTranslation", (!id.is_empty()).into())
}

/// On other pages while a recitation goes on.
pub fn chip(e: &mut Tree, a: &App) {
    let s = &a.recite;
    let Some(q) = Book::get(&a.o.res).filter(|_| s.active) else { return };
    let ar = a.o.words.lang == "ar";
    e.boxed("fixed inset-x-0 top-[2.2rem] z-40 flex justify-center", |e| e.boxed("glass-strong flex items-center gap-[0.6rem] rounded-full py-[0.45rem] ps-[1.2rem] pe-[0.5rem] shadow-2xl", |e| {
        e.me().line = "reciting".into();
        e.icon("i:book-open-text", "h-[1.3rem] w-[1.3rem] text-accent");
        let i = s.index;
        e.button("chip:open", "focus-row rounded-full px-[0.6rem] py-[0.3rem] text-start", Act::run(move |u| {
            u.go("quran", "");
            u.read(i, false)
        }), |e| {
            e.text(&q.name(i, ar), "text-[1rem] font-semibold leading-tight");
            e.text(&format!("{} · {}", a.t(if s.playing { "Reciting" } else { "Paused" }), named(reciter(&a.o, &s.who), ar)), "text-[0.8rem] text-ink-faint");
        });
        for (k, icon) in [("play", if s.playing { "i:pause" } else { "i:play" }), ("stop", "i:square")] {
            e.button(&format!("chip:{k}"), "focus-row rounded-full p-[0.6rem]", Act::run(move |u| u.recite(if k == "play" { Do::Toggle } else { Do::Stop })), |e| {
                e.icon(icon, "h-[1.2rem] w-[1.2rem]");
            })
        }
    }))
}

// -------------------------------------------------------------- the reader
/// A surah verse by verse with a translation, or the mushaf page by page.
pub struct Reader {
    pub at: usize,
    /// When a key was pressed last, and which verse of the recitation it went to by itself.
    pub used: f64,
    pub said: Option<usize>,
}
impl Ui {
    /// A setting of the Qur'an: nothing else looks different for it.
    pub fn keep(&mut self, path: &str, v: Value) {
        self.save(path, v);
        self.dirty = true;
    }
    pub fn recite(&mut self, d: Do) {
        if let Some(t) = &self.reciter {
            let _ = t.send(d);
        }
    }
    fn part(&mut self, id: &str) {
        if self.app.part != id {
            (self.app.part, self.dirty) = (id.into(), true);
            if id == "downloads" {
                self.app.kept.refresh();
                self.app.kept.more();
            }
        }
    }
    /// Opens the reader at a verse.
    pub fn read(&mut self, i: usize, listen: bool) {
        if Book::get(&self.app.o.res).is_none() {
            return;
        }
        let at = i.min(TOTAL - 1);
        self.app.kept.refresh();
        self.open(Sheet::Read(Reader { at, used: f64::MIN, said: None }));
        if listen {
            self.listen(at, TOTAL - 1, 1)
        }
    }
    fn listen(&mut self, from: usize, to: usize, times: usize) {
        let who = Reciter::of(who(&self.app.o));
        self.recite(Do::Play(Want { from, to, at: from, who, times, round: false }))
    }
    /// The other version wants something recited (or it to stop).
    pub fn far(&mut self, v: &Value) {
        let n = |k: &str, or: usize| v[k].as_u64().map_or(or, |x| x as usize).min(TOTAL - 1);
        match v["do"].as_str().unwrap_or("") {
            "play" => {
                let from = n("from", 0);
                let w = Want { from, to: n("to", from), at: n("at", from), who: Reciter::of(reciter(&self.app.o, &text(v, "reciter"))), times: n("repeat", 1).max(1), round: v["loopRange"] == true };
                let _ = Book::get(&self.app.o.res);
                self.recite(Do::Play(w))
            }
            "toggle" => self.recite(Do::Toggle),
            "pause" => self.recite(Do::Pause),
            "stop" => self.recite(Do::Stop),
            "step" => self.recite(Do::By(v["by"].as_i64().unwrap_or(1))),
            _ => {}
        }
    }
    fn reader(&mut self) -> Option<&mut Reader> {
        match self.app.sheets.last_mut() {
            Some(crate::rows::Over { sheet: Sheet::Read(r), .. }) => Some(r),
            _ => None,
        }
    }
    /// Reading goes on at this verse.
    fn turn(&mut self, i: usize) {
        let (clock, res) = (self.clock, self.app.o.res.clone());
        let (Some(q), Some(r)) = (Book::get(&res), self.reader()) else { return };
        let was = std::mem::replace(&mut r.at, i);
        let line = |i: usize| (q.verses[i].of, q.verses[i].juz, q.verses[i].page);
        if line(was) != line(i) {
            self.dirty = true
        }
        if was != i {
            self.read_at = Some((i, clock + 1200.0))
        }
    }
    /// The highlight has moved, on the Qur'an page or in the reader.
    pub fn quran_moved(&mut self) {
        if let Some(i) = self.nest.at.strip_prefix("v:").and_then(|x| x.parse().ok()) {
            let clock = self.clock;
            if let Some(r) = self.reader() {
                r.used = clock;
                self.turn(i)
            }
        } else if self.app.page == "quran" && self.app.sheets.is_empty() {
            if let Some(id) = self.nest.at.strip_prefix("tab:").filter(|x| is_tab(x)).map(String::from) {
                self.part(&id)
            }
        }
    }
    /// The recitation is at another verse, plays or stands still: the reader goes along with it, unless a key was pressed just now (reading ahead isn't interrupted).
    pub fn recited(&mut self, s: crate::sound::State) {
        crate::say(json!({ "nest-recite": s.json() }));
        let on = s.active.then_some(s.index);
        self.app.recite = s;
        self.dirty = true;
        let (clock, res, leaf) = (self.clock, self.app.o.res.clone(), mushaf(&self.app.o));
        let (Some(q), Some(i), Some(r)) = (Book::get(&res), on, self.reader()) else { return };
        if r.said == on {
            return;
        }
        r.said = on;
        let near = if leaf { q.verses[i].page == q.verses[r.at].page } else { q.verses[i].of == q.verses[r.at].of };
        if clock - r.used < 6000.0 && i != r.at && near {
            return;
        }
        self.turn(i);
        self.dirty = true;
        self.highlight(&if leaf { "mushaf".into() } else { format!("v:{i}") });
    }
    /// Where reading stopped is kept a moment later.
    pub fn quran_late(&mut self) -> Option<f64> {
        if let Some((i, _)) = self.read_at.filter(|x| x.1 <= self.clock) {
            self.read_at = None;
            self.save("quran.last", json!(i));
        }
        self.read_at.map(|x| x.1)
    }
}

fn tool(e: &mut Tree, k: &str, icon: &str, label: &str, how: u8, act: impl Fn(&mut Ui) + 'static) {
    let c = ["glass px-[1.1rem] py-[0.7rem]", "bg-accent px-[1.3rem] py-[0.7rem] text-on-accent", "glass p-[0.75rem]"][how as usize];
    e.button(&format!("tool:{k}"), &format!("focus-row flex shrink-0 items-center gap-[0.55rem] rounded-full text-[1rem] font-semibold {c}"), Act::run(act), |e| {
        e.icon(icon, "h-[1.25rem] w-[1.25rem]");
        if how != 2 {
            e.text(label, "max-w-[12rem] truncate");
        }
    })
}
impl Reader {
    pub fn build(&self, e: &mut Tree, a: &App, l: &Look) {
        let Some(q) = Book::get(&a.o.res) else { return };
        let (o, at) = (&a.o, self.at);
        let ar = o.words.lang == "ar";
        let (s, v, p) = (q.surah(at), &q.verses[at], &a.recite);
        let leaf = mushaf(o);
        e.boxed("fixed inset-0 z-[70] flex flex-col text-ink", |e| {
            e.me().modal = true;
            e.me().back = Some(Back::Color(mix(l.canvas, 0xff000000, 0.06)));
            e.boxed("flex items-center gap-[0.8rem] px-[3.5rem] pb-[1rem] pt-[2rem]", |e| {
                tool(e, "back", if l.rtl { "i:arrow-right" } else { "i:arrow-left" }, &a.t("Back"), 0, |u| u.shut());
                e.boxed("ms-[0.6rem] min-w-0 flex-1", |e| {
                    e.boxed("flex items-baseline gap-[1rem]", |e| {
                        e.text(&if ar { format!("سورة {}", s.ar) } else { s.en.clone() }, "truncate text-[1.7rem] font-bold");
                        if !ar {
                            e.text(&s.ar, "mushaf text-[1.6rem]");
                        }
                    });
                    e.text(&format!("{} · {} · {}", o.words.with("Juz {n}", &[("n", &v.juz.to_string())]), o.words.with("page {n}", &[("n", &v.page.to_string())]), a.t(if s.medinan { "Medinan" } else { "Meccan" })), "text-[0.95rem] text-ink-faint");
                });
                if p.active {
                    tool(e, "prev", "i:skip-back", "", 2, |u| u.recite(Do::By(-1)));
                    tool(e, "play", if p.playing { "i:pause" } else { "i:play" }, &a.t(if p.playing { "Pause" } else { "Play" }), 1, |u| u.recite(Do::Toggle));
                    tool(e, "next", "i:skip-forward", "", 2, |u| u.recite(Do::By(1)));
                    tool(e, "stop", "i:square", "", 2, |u| {
                        u.highlight("tool:play");
                        u.recite(Do::Stop)
                    });
                } else {
                    let i = if leaf { q.on(v.page).start } else { at };
                    tool(e, "play", "i:play", &a.t("Play"), 1, move |u| u.listen(i, TOTAL - 1, 1));
                }
                tool(e, "who", "i:headphones", &named(who(o), ar), 0, |u| {
                    let t = u.app.t("Reciter");
                    u.open(Sheet::Menu { title: t, items: Rc::new(|a| {
                        let now = text(who(&a.o), "id");
                        a.o.list("reciters").iter().map(|r| {
                            let id = text(r, "id");
                            let (on, hint) = (id == now, if r["translation"] == true { a.t("Translation") } else { String::new() });
                            Item::new("", named(r, a.o.words.lang == "ar"), move |u| {
                                u.shut();
                                u.keep("quran.reciter", json!(id));
                                if u.app.recite.active {
                                    let s = u.app.recite.clone();
                                    let w = Want { from: s.from, to: s.to, at: s.index, who: Reciter::of(reciter(&u.app.o, &id)), times: s.times, round: false };
                                    u.recite(Do::Play(w))
                                }
                            }).hint(hint).on(on)
                        }).collect()
                    }) })
                });
                tool(e, "words", "i:languages", &a.t("Translation"), 0, |u| {
                    let t = u.app.t("Translation");
                    u.open(Sheet::Menu { title: t, items: Rc::new(|a| {
                        let now = under(&a.o);
                        let mut l = vec![String::new(), OWN.into()];
                        l.extend(a.kept.have().texts.into_iter().filter(|x| x != OWN && !["muyassar", "jalalayn", "qurtubi", "miqbas", "waseet", "baghawi"].iter().any(|t| *x == format!("ar.{t}"))));
                        l.into_iter().map(|id| {
                            let (label, hint) = match id.as_str() {
                                "" => (a.t("Arabic only"), String::new()),
                                OWN => ("English · Sahih International".into(), a.t("Built in")),
                                x => (x.into(), a.t("Downloaded")),
                            };
                            let on = id == now;
                            Item::new("", label, move |u| {
                                u.shut();
                                choose(u, "", &id)
                            }).hint(hint).on(on)
                        }).collect()
                    }) })
                });
                tool(e, "view", if leaf { "i:scroll-text" } else { "i:book-open" }, &a.t(if leaf { "Verses" } else { "Mushaf" }), 0, move |u| {
                    u.keep("quran.view", json!(if leaf { "verses" } else { "mushaf" }));
                    if let Some(r) = u.reader() {
                        r.said = None;
                        let k = if leaf { format!("v:{}", r.at) } else { "mushaf".into() };
                        u.highlight(&k)
                    }
                });
                let size = (big(o) * 100.0).round() as i64;
                tool(e, "minus", "i:minus", "", 2, move |u| u.keep("quran.size", json!((size - 10).max(70))));
                tool(e, "plus", "i:plus", "", 2, move |u| u.keep("quran.size", json!((size + 10).min(180))));
                let r = Reciter::of(who(o));
                let g = a.kept.have().going.get(&r.id).filter(|g| g.state == "running").cloned();
                let label = match &g {
                    Some(g) => o.words.with("{done} of {total}", &[("done", &g.done.to_string()), ("total", &if g.total > 0 { g.total.to_string() } else { "…".into() })]),
                    None => a.t("Download surah"),
                };
                let (all, name) = (s.start..s.start + s.count, if ar { s.ar.clone() } else { s.en.clone() });
                tool(e, "get", if g.is_some() { "i:x" } else { "i:download" }, &label, 0, move |u| match &g {
                    Some(g) => g.stop.store(true, Ordering::Relaxed),
                    None => u.app.kept.audio(r.clone(), all.clone(), name.clone()),
                });
            });
            if !p.error.is_empty() {
                e.text(&a.t(if p.error == "offline" { "No internet connection. Download this surah to listen offline." } else { "This recitation couldn't be played." }), "mx-[3.5rem] mb-[0.6rem] rounded-[0.8rem] bg-red-500/20 px-[1.2rem] py-[0.6rem] text-[1rem]");
            }
            if leaf { self.leaf(e, a, l, q) } else { self.verses(e, a, l, q, s) }
        })
    }
    fn verses(&self, e: &mut Tree, a: &App, l: &Look, q: &Book, s: &Surah) {
        let o = &a.o;
        let (ar, k, p, marks) = (o.words.lang == "ar", big(o), &a.recite, marks(o));
        let tr = Some(under(o)).filter(|x| !x.is_empty()).and_then(|x| words(o, &x));
        e.boxed("min-h-0 flex-1 overflow-y-auto px-[3.5rem] pb-[6rem]", |e| {
            e.me().key = format!("surah:{}", s.n);
            e.boxed("mx-auto w-full max-w-[72rem]", |e| {
                e.boxed("mb-[1.4rem] mt-[0.6rem] flex flex-col items-center", |e| {
                    e.text(&format!("سُورَةُ {}", s.ar), &format!("mushaf rounded-[1rem] border border-accent/40 bg-accent/10 px-[3rem] py-[0.5rem] text-accent text-[{}rem]", 2.0 * k));
                    if s.n != 1 && s.n != 9 {
                        e.text(&q.bismillah, &format!("mushaf mt-[0.6rem] text-[{}rem]", 2.1 * k));
                    }
                });
                for i in s.start..s.start + s.count {
                    let (now, n, v) = (p.active && p.index == i, i - s.start + 1, &q.verses[i]);
                    e.button(&format!("v:{i}"), &format!("mb-[0.9rem] w-full rounded-[1.4rem] px-[1.8rem] py-[1.2rem] text-start focus:ring-[0.2rem] focus:ring-ink {}", if now { "bg-accent/18 ring-[0.15rem] ring-accent/60" } else { "glass" }), Act::run(move |u| menu(u, i)), |e| {
                        e.me().first = i == self.at;
                        e.boxed("mb-[0.3rem] flex items-center gap-[0.8rem] text-[0.9rem] font-semibold text-ink-faint", |e| {
                            e.text(&format!("{}:{n}", s.n), "tabular rounded-full bg-accent/15 px-[0.7rem] py-[0.1rem] text-accent").ltr = true;
                            if v.sajda {
                                e.text(&format!("{} ۩", a.t("Prostration")), "text-accent");
                            }
                            if marks.contains(&i) {
                                e.icon("i:bookmark-check", "h-[1.1rem] w-[1.1rem] text-accent");
                            }
                            if now {
                                e.text(&a.t(if p.basmala { "Basmala" } else if p.playing { "Reciting" } else { "Paused" }), "text-accent");
                            }
                        });
                        e.text(&format!("{} {}", v.text, sign(n)), &format!("mushaf leading-[2.05] text-ink text-[{}rem]", 2.3 * k)).mark = Some((v.text.len() + 1, 99999));
                        if let Some(t) = &tr {
                            let t = e.text(&t[i], &format!("mt-[0.5rem] leading-relaxed text-ink-dim text-[{}rem]", 1.2 * k.min(1.3)));
                            t.auto = !ar;
                        }
                    })
                }
                e.boxed("mt-[1.6rem] flex justify-center gap-[1rem]", |e| {
                    let (back, on) = if l.rtl { ("i:chevron-right", "i:chevron-left") } else { ("i:chevron-left", "i:chevron-right") };
                    let name = |n: usize| if ar { &q.surahs[n - 1].ar } else { &q.surahs[n - 1].en };
                    let go = |n: usize| {
                        let i = q.surahs[n - 1].start;
                        Act::run(move |u| {
                            u.turn(i);
                            u.dirty = true;
                            u.highlight(&format!("v:{i}"))
                        })
                    };
                    if s.n > 1 {
                        e.button("surah:back", "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", go(s.n - 1), |e| {
                            e.icon(back, "h-[1.2rem] w-[1.2rem]");
                            e.text(name(s.n - 1), "");
                        })
                    }
                    if s.n < 114 {
                        e.button("surah:next", "focus-row flex items-center gap-[0.6rem] rounded-full bg-accent px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold text-on-accent", go(s.n + 1), |e| {
                            e.text(&format!("{}: {}", a.t("Next surah"), name(s.n + 1)), "");
                            e.icon(on, "h-[1.2rem] w-[1.2rem]");
                        })
                    }
                });
            });
        })
    }
    fn leaf(&self, e: &mut Tree, a: &App, l: &Look, q: &Book) {
        let n = q.verses[self.at].page;
        let from = q.on(n).start;
        let (p, k) = (&a.recite, big(&a.o));
        e.boxed("flex min-h-0 flex-1 flex-col items-center px-[3.5rem] pb-[1.6rem]", |e| {
            e.boxed("min-h-0 w-full max-w-[78rem] flex-1 overflow-y-auto rounded-[1.6rem] border border-accent/25 group-focus:ring-[0.2rem] group-focus:ring-accent/60", |e| {
                (e.me().key, e.me().lit_by) = (format!("page:{n}"), "mushaf".into());
                e.me().back = Some(Back::Color(mix(l.canvas, 0xfff3e6c8, 0.06)));
                e.button("mushaf", "px-[3.5rem] py-[2rem]", Act::run(move |u| u.listen(from, TOTAL - 1, 1)), |e| {
                    e.me().first = true;
                    // Left and Right turn pages (the book opens to the left), Up and Down go through a long one.
                    e.me().on_key = Some(Rc::new(move |u, way| {
                        let clock = u.clock;
                        if let Some(r) = u.reader() {
                            r.used = clock
                        }
                        if way % 2 == 1 {
                            return false;
                        }
                        let to = if way == 0 { n + 1 } else { n - 1 };
                        if (1..=PAGES).contains(&to) {
                            if let Some(q) = Book::get(&u.app.o.res) {
                                u.turn(q.on(to).start)
                            }
                        }
                        true
                    }));
                    e.boxed("mb-[0.8rem] flex justify-between text-[0.95rem] font-semibold text-ink-faint", |e| {
                        e.text(&a.o.words.with("Juz {n}", &[("n", &q.verses[from].juz.to_string())]), "");
                        e.text(&q.surah(from).ar, "mushaf");
                    });
                    e.leaf(n, p.active.then_some(p.index), &format!("mushaf w-full leading-[2.25] text-ink text-[{}rem]", 2.15 * k));
                });
            });
            e.boxed("mt-[0.8rem] flex items-center gap-[1.4rem] text-[1rem] text-ink-faint", |e| {
                e.me().ltr = true;
                e.boxed("flex items-center gap-[0.5rem]", |e| {
                    e.icon("i:arrow-left", "h-[1.1rem] w-[1.1rem]");
                    e.text(&a.t("next page"), "");
                });
                e.text(&digits(n), "rounded-full bg-accent/15 px-[1rem] py-[0.2rem] font-bold text-accent");
                e.boxed("flex items-center gap-[0.5rem]", |e| {
                    e.text(&a.t("previous page"), "");
                    e.icon("i:arrow-right", "h-[1.1rem] w-[1.1rem]");
                });
            });
        })
    }
}
/// What can be done with a verse.
fn menu(u: &mut Ui, i: usize) {
    let Some(q) = Book::get(&u.app.o.res) else { return };
    let title = q.name(i, u.app.o.words.lang == "ar");
    u.open(Sheet::Menu {
        title,
        items: Rc::new(move |a| {
            let on = marks(&a.o).contains(&i);
            let play = |label: &str, icon: &'static str, to: usize, times: usize| Item::new(icon, a.t(label), move |u| {
                u.shut();
                u.listen(i, to, times)
            });
            vec![
                play("Play from here", "i:play", TOTAL - 1, 1),
                play("Play this verse only", "i:headphones", i, 1),
                play("Repeat this verse 3 times", "i:repeat", i, 3),
                Item::new(if on { "i:bookmark-check" } else { "i:bookmark" }, a.t(if on { "Remove bookmark" } else { "Bookmark" }), move |u| {
                    u.shut();
                    let mut l = marks(&u.app.o);
                    match l.iter().position(|x| *x == i) {
                        Some(k) => drop(l.remove(k)),
                        None => l.push(i),
                    }
                    u.keep("quran.bookmarks", json!(l))
                }),
                Item::new("i:scroll-text", a.t("Tafsir"), move |u| {
                    u.shut();
                    u.open(Sheet::Tafsir(i))
                }),
            ]
        }),
    })
}
/// What a verse means.
pub fn tafsir(e: &mut Tree, a: &App, i: usize) {
    let Some(q) = Book::get(&a.o.res) else { return };
    let id = Some(a.o.str("quran.tafsir")).filter(|x| !x.is_empty()).unwrap_or("ar.muyassar".into());
    e.boxed("glass-strong flex max-h-[80vh] w-[60rem] flex-col rounded-[1.6rem] p-[1.6rem] shadow-2xl", |e| {
        e.text(&format!("{} · {}", a.t("Tafsir"), q.name(i, a.o.words.lang == "ar")), "mb-[1rem] px-[0.4rem] text-[1.3rem] font-bold");
        e.boxed("min-h-0 flex-1 overflow-y-auto", |e| {
            e.me().key = format!("tafsir:{i}");
            e.text(&q.verses[i].text, "mushaf mb-[1rem] text-[1.8rem] leading-[2]");
            if let Some(t) = words(&a.o, &id) {
                e.button("tafsir:text", "rounded-[1rem] p-[0.6rem]", Act::None, |e| {
                    e.me().first = true;
                    e.text(&t[i], "text-[1.3rem] leading-[1.9] text-ink-dim").auto = true;
                });
                return;
            }
            let busy = a.kept.have().busy.get(&id).cloned();
            let going = busy.as_ref().is_some_and(|b| b.is_empty());
            e.boxed("flex flex-col gap-[0.8rem]", |e| {
                let s = busy.filter(|b| !b.is_empty()).unwrap_or(a.t("Tafsir al-Muyassar isn't on this TV yet. Download it once (about 4 MB) to read it any time, even offline."));
                e.text(&s, "text-[1.1rem] text-ink-dim");
                e.button("tafsir:get", "focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.85rem] text-start text-[1.15rem] font-semibold", Act::run(move |u| u.app.kept.text(&id)), |e| {
                    e.icon("i:download", "h-[1.3rem] w-[1.3rem] text-accent");
                    e.text(&a.t(if going { "Downloading…" } else { "Download Tafsir al-Muyassar" }), "");
                })
            });
        });
    })
}
