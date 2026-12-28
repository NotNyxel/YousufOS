//! The pages: what's on them. (The same names as the web version's and the TV's, so they look the same.)
use crate::{
    el::{Act, Back, Tree},
    homes,
    rows::Over,
    search::{self, Seek},
    quran,
    settings,
    look::{css, fade, gradient, Grad, Look, Shape},
    news,
    store::{text, Store},
    times::{self, Calendar, Now},
    weather::{self, Today},
};
use chrono::{DateTime, Local, NaiveDate, TimeZone, Timelike};
use serde_json::Value;
use std::collections::BTreeMap;

/// What every page can ask.
pub struct App {
    pub o: Store,
    pub calendar: Calendar,
    pub page: String,
    /// The side menu is open while the highlight is in it.
    pub menu: bool,
    pub weather: Option<Today>,
    pub news: BTreeMap<String, Vec<news::Item>>,
    pub news_loading: bool,
    pub now: DateTime<Local>,
    pub times: Now,
    pub sleep: String,
    /// The wallpaper that shows: its name and who took it.
    pub photo: (String, String),
    /// Which app the large card shows, 
    pub one: usize,
    /// Cinema: the slide at the top, and whether the page is scrolled; Discover: what the highlight rests on.
    pub slide: i64,
    pub deep: bool,
    pub about: String,
    /// The entry of the menu with the highlight.
    pub menu_at: String,
    /// What the family board says now, the feast it is, and Ramadan.
    pub family: Vec<Value>,
    pub eid: String,
    pub ramadan: Option<homes::Ramadan>,
    /// Settings: the part that shows, what's looked for in it, whether its PIN was given; the line that asks once more, and until when.
    pub section: String,
    pub find: String,
    pub unlocked: bool,
    pub armed: Option<(String, f64)>,
    /// What's open over the page; a word along the bottom, until then.
    pub sheets: Vec<Over>,
    pub toast: Option<(String, f64)>,
    /// What the other version knows: the phone panel's address, voices, the version …
    pub info: Value,
    pub seek: Seek,
    /// The Qur'an: which part of its page shows, what's being recited, what's kept here.
    pub part: String,
    pub recite: crate::sound::State,
    pub kept: quran::Kept,
    pub tv: crate::tv::Tv,
    pub cams: crate::cams::Cams,
}

pub fn act(page: &str) -> Act {
    Act::Go(page.into(), String::new())
}
pub fn when(ms: i64) -> DateTime<Local> {
    Local.timestamp_millis_opt(ms).single().unwrap_or_else(Local::now)
}

impl App {
    pub fn t(&self, s: &str) -> String {
        self.o.words.say(s)
    }
    /// Days since 1970, for what's new every day.
    pub fn day(&self) -> usize {
        self.now.date_naive().signed_duration_since(NaiveDate::default()).num_days() as usize
    }
    pub fn told(&self, k: &str) -> &Value {
        &self.info[k]
    }
    /// The settings ask for their PIN first.
    pub fn locked(&self) -> bool {
        self.o.on("lock.on", false) && !self.o.str("lock.pin").is_empty() && !self.unlocked
    }
    pub fn time(&self, d: &DateTime<Local>) -> String {
        self.o.words.time(d, self.o.on("clock24", false))
    }
    pub fn tick(&mut self, at: DateTime<Local>) {
        self.now = at;
        self.times = times::now(&self.o, at);
        self.eid = homes::eid(self);
        self.ramadan = homes::Ramadan::now(self);
    }
    /// The apps, as Settings has them.
    pub fn apps(&self) -> Vec<&Value> {
        let own = self.o.arr("apps");
        if own.is_empty() { self.o.list("apps") } else { own }.iter().collect()
    }
    /// The channels for the home screen: watched last, then favourites, then a few to start with.
    pub fn channels(&self) -> Vec<&Value> {
        let mut out: Vec<&Value> = vec![];
        let mut seen = std::collections::HashSet::new();
        let (recent, favs) = (self.o.arr("iptv.recent"), self.o.arr("iptv.favorites"));
        for c in recent.iter().take(5).chain(favs) {
            let u = c["url"].as_str().unwrap_or("");
            if c["web"] != true && !u.starts_with("tv:") && seen.insert(u) {
                out.push(c)
            }
        }
        if out.len() < 6 {
            out.extend(self.o.list("official").iter().filter(|c| seen.insert(c["url"].as_str().unwrap_or(""))));
        }
        out.truncate(14);
        out
    }
    /// The newest of each source in turn: (source, headline).
    pub fn headlines(&self) -> Vec<(&str, &str)> {
        let feeds: Vec<String> = self.o.arr("news.feeds").iter().map(|f| text(f, "name")).collect();
        (0..6).flat_map(|i| feeds.iter().filter_map(move |f| self.news.get_key_value(f).and_then(|(k, l)| l.get(i).map(|x| (k.as_str(), x.title.as_str())))).collect::<Vec<_>>()).collect()
    }
    /// The same, whole.
    pub fn stories(&self) -> Vec<(&str, &news::Item)> {
        let feeds: Vec<String> = self.o.arr("news.feeds").iter().map(|f| text(f, "name")).collect();
        (0..6).flat_map(|i| feeds.iter().filter_map(move |f| self.news.get_key_value(f).and_then(|(k, l)| l.get(i).map(|x| (k.as_str(), x)))).collect::<Vec<_>>()).collect()
    }
    fn place(&self) -> String {
        self.o.str("location.label").split(", ").map(|x| self.t(x)).collect::<Vec<_>>().join(if self.o.words.rtl { "، " } else { ", " })
    }
}

const MAIN: [(&str, &str, &str); 9] = [
    ("search", "Ask & search", "i:search"),
    ("home", "Home", "i:house"),
    ("livetv", "Live TV", "i:tv"),
    ("apps", "Apps", "i:layout-grid"),
    ("games", "Games", "i:gamepad-2"),
    ("prayer", "Prayer", "i:mosque"),
    ("quran", "Qur'an", "i:book-open-text"),
    ("cameras", "Cameras", "i:cctv"),
    ("news", "News", "i:newspaper"),
];

pub fn build(a: &App, l: &Look) -> Tree {
    let mut e = Tree::default();
    let layout = a.o.str("layout");
    let bar = homes::bar(&layout);
    e.bar = bar;
    // A channel on the whole screen: nothing of the page is behind it.
    let watching = a.tv.play.is_some();
    if !watching {
    e.boxed(if bar == "top" { "absolute inset-0 pt-[6.4rem]" } else { "absolute inset-0" }, |e| e.boxed("h-full", |e| {
        e.me().key = format!("fade:{}", a.page);
        match a.page.as_str() {
            "prayer" => prayer(e, a),
            "apps" => apps(e, a, l),
            "news" => news(e, a),
            "search" => search::build(e, a, l),
            "quran" => quran::build(e, a),
            "cameras" => crate::cams::build(e, a),
            "livetv" => crate::tv::build(e, a),
            "settings" if a.locked() => settings::locked(e, a),
            "settings" => settings::build(e, a, l),
            _ => match layout.as_str() {
                "guide" => guide(e, a, l),
                "cinema" => homes::cinema(e, a, l),
                "discover" => homes::discover(e, a, l),
                "mosaic" => homes::mosaic(e, a, l),
                "calm" => homes::calm(e, a, l),
                _ => classic(e, a, l),
            },
        }
    }));
    e.bar = "side";
    match bar {
        "side" => side(&mut e, a, l),
        "top" => homes::top_nav(&mut e, a),
        _ => {}
    }
    if a.page != "quran" {
        quran::chip(&mut e, a);
    }
    } else {
        e.bar = "side";
        crate::tv::over(&mut e, a);
    }
    for s in &a.sheets {
        s.build(&mut e, a, l);
    }
    if let Some((s, _)) = &a.toast {
        e.boxed("fixed inset-x-0 bottom-[5rem] z-[90] flex justify-center", |e| {
            e.text(s, "glass-strong max-w-[70rem] rounded-full px-[1.8rem] py-[0.9rem] text-[1.1rem] shadow-2xl");
        });
    }
    e
}

fn fades(e: &mut Tree, key: &str, on: bool) {
    let m = e.me();
    m.key = format!("fade:{key}");
    m.gone = if on { 1.0 } else { 0.001 };
}
fn side(e: &mut Tree, a: &App, l: &Look) {
    let open = a.menu;
    e.boxed("fixed start-0 top-0 z-30 flex h-full w-[19.5rem] flex-col px-[1.05rem] py-[2.2rem]", |e| {
        if !l.light {
            e.boxed("absolute inset-y-0 start-0 -z-20 w-[9rem]", |e| e.me().back = Some(Back::Grad(Grad::two(if l.rtl { 270.0 } else { 90.0 }, 0x59000000, 0))));
        }
        e.boxed("fixed inset-0 -z-10 bg-black/45", |e| fades(e, "dim", open));
        e.boxed("absolute inset-y-[0.9rem] start-[0.9rem] end-[0.35rem] -z-10 rounded-[1.8rem] border border-line shadow-2xl", |e| {
            fades(e, "panel", open);
            e.me().back = Some(Back::Color(fade(l.canvas, 0.93)));
        });
        e.boxed("relative flex h-[3rem] items-center gap-[0.9rem] ps-[1.05rem] text-accent", |e| {
            e.icon("i:logo", "h-[2.4rem] w-[2.4rem] shrink-0");
            e.boxed("", |e| {
                fades(e, "brand", open);
                e.boxed("flex w-fit text-[1.4rem] font-bold leading-tight tracking-tight text-ink", |e| {
                    e.me().ltr = true;
                    e.text("Yousuf", "");
                    e.text("OS", "font-light text-ink-dim");
                });
                e.text(&a.time(&a.now), "tabular whitespace-nowrap text-[0.95rem] text-ink-faint");
            });
        });
        e.boxed("relative my-auto flex flex-col gap-[0.45rem]", |e| {
            for (id, label, icon) in MAIN {
                item(e, id, &a.t(label), icon, a.page == id, open);
            }
        });
        e.boxed("relative flex flex-col gap-[0.6rem]", |e| {
            e.boxed("mx-[0.9rem] h-px bg-line", |e| fades(e, "line", open));
            let label = if a.sleep.is_empty() { a.t("Sleep timer") } else { format!("{} · {}", a.t("Sleep timer"), a.sleep) };
            item(e, "sleep", &label, "i:moon-star", !a.sleep.is_empty(), open);
            item(e, "settings", &a.t("Settings"), "i:settings", a.page == "settings", open);
            if a.o.num("uiScale", 100.0) <= 115.0 {
                e.boxed("ps-[1.1rem] pt-[0.4rem]", |e| {
                    fades(e, "next", open);
                    e.text(&a.t("Next prayer"), "whitespace-nowrap text-[0.85rem] font-semibold uppercase tracking-[0.14em] text-ink-faint");
                    e.boxed("flex gap-[0.3rem] text-[1.1rem] font-semibold text-ink", |e| {
                        e.text(&a.t(times::EN[a.times.next]), "");
                        e.text(&format!("· {}", until(a, a.times.next_at)), "text-accent");
                    });
                });
            }
        });
    });
}
fn until(a: &App, at: i64) -> String {
    a.o.words.with("in {time}", &[("time", &times::left(at - a.now.timestamp_millis(), &a.o.words))])
}
fn item(e: &mut Tree, id: &str, label: &str, icon: &str, active: bool, open: bool) {
    let names = format!(
        "focus-row relative flex h-[3.5rem] {} items-center gap-[1.1rem] overflow-hidden rounded-full ps-[1.35rem] pe-[1.4rem] text-start {}",
        if open { "w-full" } else { "w-[4.3rem]" },
        if active { "bg-accent/20 text-accent" } else { "text-ink-dim" }
    );
    e.button(&format!("menu:{id}"), &names, act(id), |e| {
        (e.me().bar, e.me().first) = (true, active);
        e.icon(icon, "h-[1.6rem] w-[1.6rem] shrink-0").share = 1.9;
        let t = e.text(label, "whitespace-nowrap text-[1.2rem] font-semibold");
        t.key = format!("fade:l{id}");
        t.gone = if open { 1.0 } else { 0.001 };
    });
}

pub fn paint_of(bg: &str, l: &Look) -> Option<Back> {
    Some(if bg.contains("gradient") { Back::Grad(gradient(bg, l)?) } else { Back::Color(css(bg, l).unwrap_or(0xff1b1d24)) })
}
pub fn face(e: &mut Tree, a: &App, p: &Value) {
    let id = text(p, "id");
    let logo = p["icon"].as_str().map(String::from).unwrap_or_else(|| format!("pics/app-{}.png", p["logo"].as_str().unwrap_or(&id)));
    let wide = p["wordmark"] == true || p["icon"].is_string();
    // (An app of one's own has no picture of ours: its name.)
    if p["icon"].is_null() && !a.o.list("apps").iter().any(|q| q["id"] == p["id"]) {
        e.text(&text(p, "name"), "px-[1rem] text-center text-[1.9rem] font-extrabold tracking-tight text-white");
    } else {
        e.picture(&logo, if id == "shahid" { "h-[38%]" } else if wide { "max-h-[42%] max-w-[66%]" } else { "h-[56%] drop-shadow-[0_0.4rem_1rem_rgb(0_0_0/0.35)]" });
    }
}
/// An app, its name under it while it has the highlight.
pub fn tile(e: &mut Tree, a: &App, l: &Look, p: &Value, names: &str, start: bool) {
    let id = text(p, "id");
    let key = format!("app:{id}");
    e.boxed(names, |e| {
        e.button(&key, "relative flex aspect-video w-full items-center justify-center overflow-hidden rounded-[1.1rem] shadow-[0_0.75rem_2rem_rgb(0_0_0/0.35)] ring-1 ring-white/10 focus:z-10 focus:scale-[1.09] focus:shadow-[0_1.5rem_3.5rem_rgb(0_0_0/0.55)] focus:ring-[0.22rem] focus:ring-white", Act::App(id), |e| {
            (e.me().first, e.me().back) = (start, paint_of(p["bg"].as_str().unwrap_or("#1b1d24"), l));
            face(e, a, p);
            e.boxed("absolute inset-0 bg-gradient-to-b from-white/10 to-transparent opacity-60", |_| {});
        });
        e.boxed("mt-[0.9rem] text-center text-[1.05rem] font-semibold text-ink", |e| {
            e.me().shows_for = key.clone();
            e.text(&text(p, "name"), "text-center");
            if let Some(d) = p["desc"].as_str().filter(|d| !d.is_empty()) {
                e.text(&a.t(d), "mt-[0.15rem] line-clamp-2 text-center text-[0.85rem] font-medium text-ink-faint");
            }
        });
    });
}
pub fn wash(e: &mut Tree, l: &Look) {
    let c = |a: f32| fade(l.canvas, a);
    e.boxed("fixed inset-0 -z-10", |e| {
        e.me().back = Some(Back::Grad(Grad { angle: if l.rtl { 270.0 } else { 90.0 }, colors: vec![c(0.84), c(0.6), c(0.45)], at: vec![0.0, 0.34, 1.0], shape: Shape::Line }));
        e.boxed("absolute inset-0", |e| e.me().back = Some(Back::Grad(Grad { angle: 180.0, colors: vec![c(0.88), c(0.55), c(0.0)], at: vec![0.0, 0.16, 0.32], shape: Shape::Line })));
    });
}
pub fn weather(e: &mut Tree, a: &App, w: &Today) {
    e.boxed("flex items-center justify-center gap-[0.7rem] text-[1.15rem] text-ink-dim", |e| {
        e.icon(weather::icon(w), "h-[1.5rem] w-[1.5rem] text-accent").share = 1.8;
        e.text(&format!("{}°", w.temp), "tabular font-semibold text-ink");
        e.text(&a.t(weather::label(w.code)), "");
        e.text(&format!("↑{}° ↓{}°", w.hi, w.lo), "tabular text-ink-faint").ltr = true;
    });
}
/// The next prayer, with how far along the time to it is.
fn next(e: &mut Tree, a: &App, names: &str) {
    let n = &a.times;
    let left = n.next_at - a.now.timestamp_millis();
    e.button("prayer", &format!("glass relative overflow-hidden rounded-[1.75rem] p-[1.5rem] text-start shadow-2xl focus:scale-[1.04] focus:ring-[0.2rem] focus:ring-ink {names}"), act("prayer"), |e| {
        e.boxed("flex items-center justify-between", |e| {
            e.boxed("flex items-center gap-[0.55rem] text-[0.95rem] font-semibold uppercase tracking-[0.14em] text-accent", |e| {
                e.icon("i:mosque", "h-[1.35rem] w-[1.35rem]").share = 2.0;
                e.text(&a.t("Next prayer"), "");
            });
            e.text(times::AR[n.next], "arabic text-[1.15rem] text-ink-dim");
        });
        e.boxed("mt-[0.7rem] flex items-baseline justify-between", |e| {
            e.text(&a.t(times::EN[n.next]), "text-[2.6rem] font-bold leading-none tracking-tight text-ink");
            e.text(&a.time(&when(n.next_at)), "tabular text-[1.6rem] font-semibold text-ink");
        });
        e.boxed("mt-[1.1rem] h-[0.3rem] overflow-hidden rounded-full bg-ink/15", |e| e.boxed(&format!("h-full rounded-full bg-accent w-[{}%]", n.progress * 100.0), |_| {}));
        let mut s = a.o.words.with("{time} remaining", &[("time", &times::left(left, &a.o.words))]);
        if n.is_tomorrow {
            s += &format!(" · {}", a.t("tomorrow"))
        }
        e.text(&s, &format!("mt-[0.6rem] text-[1.05rem] font-medium {}", if left < 900000 { "text-accent" } else { "text-ink-dim" }));
    });
}

/// A big clock, the next prayer, and the apps or a verse of the Qur'an.
fn classic(e: &mut Tree, a: &App, l: &Look) {
    let o = &a.o;
    let old = o.str("homeLayout");
    let (show_apps, show_quran, hadiths) = (o.on("showApps", old != "quran"), o.on("showQuran", old != "row"), o.on("showHadith", true));
    e.boxed("flex h-full flex-col", |e| {
        e.boxed("relative flex min-h-0 flex-1 flex-col", |e| {
            if l.light {
                wash(e, l)
            }
            e.boxed("flex items-start justify-between ps-[9rem] pe-[3.5rem] pt-[2.6rem]", |e| {
                e.boxed("pt-[0.6rem]", |e| {
                    if !a.eid.is_empty() {
                        e.boxed("mb-[1rem] flex w-fit items-center gap-[0.8rem] rounded-full bg-accent px-[1.3rem] py-[0.5rem] text-on-accent shadow-xl", |e| {
                            e.text("عيد مبارك", "arabic text-[1.3rem] font-bold");
                            e.text(&a.t(&format!("{} Mubarak", a.eid)), "text-[1rem] font-semibold");
                        });
                    }
                    if !a.photo.0.is_empty() {
                        e.text(&a.t("Now showing"), "text-[0.85rem] font-semibold uppercase tracking-[0.22em] text-ink-faint");
                        e.text(&a.photo.0, "mt-[0.2rem] max-w-[34rem] truncate text-[1.15rem] font-medium text-ink-dim");
                        if !a.photo.1.is_empty() {
                            e.text(&o.words.with("Photo: {credit}", &[("credit", &a.photo.1)]), "mt-[0.15rem] max-w-[34rem] truncate text-[0.8rem] text-ink-faint");
                        }
                    }
                    homes::family(e, a, "mt-[1.4rem]", "w-[24rem]", 3);
                });
                e.boxed("relative", |e| {
                    next(e, a, "w-[23rem]");
                    if a.ramadan.is_some() {
                        e.boxed("absolute end-0 top-full z-10", |e| homes::ramadan(e, a, "mt-[1rem] w-[23rem]"));
                    }
                });
            });
            e.boxed("flex min-h-0 flex-1 flex-col items-center justify-center ps-[6.5rem] gap-[0.9rem] pb-[2rem]", |e| {
                clock(e, a, l);
                if let Some(w) = a.weather.as_ref().filter(|_| o.on("showWeather", true)) {
                    weather(e, a, w)
                }
            });
            match (show_apps, show_quran) {
                (false, false) => e.boxed("flex justify-end pb-[4.2rem] ps-[9rem] pe-[3.5rem]", |e| {
                    if hadiths {
                        hadith(e, a)
                    }
                }),
                (false, true) => e.boxed("flex items-stretch gap-[1.6rem] pb-[4.2rem] ps-[9rem] pe-[3.5rem]", |e| {
                    ayah(e, a, true, "flex-1");
                    if hadiths {
                        hadith(e, a)
                    }
                }),
                (true, true) => e.boxed("flex items-end gap-[1.6rem] pb-[1.6rem] ps-[8.5rem] pe-[3.5rem]", |e| {
                    e.boxed("mb-[0.2rem] shrink-0", |e| one(e, a, l));
                    ayah(e, a, false, "mb-[2.6rem] flex-1");
                    if hadiths {
                        e.boxed("mb-[2.6rem] shrink-0", |e| hadith(e, a))
                    }
                }),
                (true, false) => e.boxed("flex items-end justify-between gap-[2rem] pb-[1.6rem] ps-[9rem] pe-[3.5rem]", |e| {
                    e.boxed("", |e| {
                        e.text(&a.t("Your apps"), "mb-[1rem] text-[1.1rem] font-semibold text-ink-dim");
                        e.boxed("flex gap-[1.5rem]", |e| {
                            for (i, p) in a.apps().into_iter().filter(|p| p["pinned"] == true).take(6).enumerate() {
                                tile(e, a, l, p, "w-[16.5rem] shrink-0", i == 0)
                            }
                        });
                    });
                    if hadiths {
                        e.boxed("mb-[2.6rem]", |e| hadith(e, a))
                    }
                }),
            }
        });
        if o.on("news.enabled", true) {
            headline(e, a, l)
        }
    });
}
fn clock(e: &mut Tree, a: &App, l: &Look) {
    let h24 = a.o.on("clock24", false);
    e.boxed("relative flex flex-col items-center text-center", |e| {
        e.boxed("absolute -inset-x-[14rem] -inset-y-[6rem] -z-10", |e| e.me().back = Some(Back::Grad(Grad { shape: Shape::Oval, ..Grad::two(0.0, l.glow, l.glow & 0xffffff) })));
        e.boxed("flex items-start", |e| {
            let (pm, h) = a.now.hour12();
            let s = if h24 { format!("{:02}:{:02}", a.now.hour(), a.now.minute()) } else { format!("{h}:{:02}", a.now.minute()) };
            let t = e.text(&s, "tabular leading-[0.9] tracking-[-0.04em] text-ink text-[11.5rem]");
            (t.glow, t.wish) = (true, a.o.int("clockWeight", 200) as i32);
            if !h24 {
                e.text(&a.t(if pm { "PM" } else { "AM" }), "ms-[0.8rem] font-medium tracking-wide text-ink-dim mt-[1.6rem] text-[2rem]").glow = true;
            }
        });
        e.text(&a.o.words.date(&a.now, "EEEEdMMMMyyyy"), "mt-[1.4rem] font-medium text-ink text-[1.85rem]").glow = true;
        e.text(&hijri(a), "mt-[0.55rem] font-semibold text-accent text-[1.5rem]").glow = true;
        e.boxed("mt-[0.6rem] flex items-center gap-[0.4rem] text-ink-dim text-[1.15rem]", |e| {
            e.icon("i:map-pin", "h-[1.265rem] w-[1.265rem]").share = 2.0;
            e.text(&a.place(), "").glow = true;
        });
    });
}
pub fn hijri(a: &App) -> String {
    a.calendar.of(a.now.date_naive(), a.o.int("prayer.hijriOffset", 0)).name(a.o.words.arabic())
}
fn hadith(e: &mut Tree, a: &App) {
    let l = a.o.list("hadith");
    let h = &l[a.day() % l.len()];
    let how = a.o.str("hadithCardText");
    let ar = how != "en";
    e.boxed("glass rounded-[1.5rem] shadow-2xl w-[27rem] px-[1.6rem] py-[1.25rem]", |e| {
        e.boxed("flex items-center justify-between text-[0.85rem] font-semibold uppercase tracking-[0.16em] text-accent", |e| {
            e.text(&a.t("Today's Hadith"), "");
            if a.o.words.lang != "ar" {
                e.text("حديث اليوم", "arabic text-[0.95rem] tracking-normal");
            }
        });
        if ar {
            e.text(&text(h, "ar"), "quran mt-[0.6rem] leading-[1.7] text-ink text-[1.7rem]");
        }
        if how != "ar" {
            e.text(&text(h, "en"), &format!("leading-snug {}", if ar { "mt-[0.4rem] text-ink-dim line-clamp-2 text-[1rem]" } else { "mt-[0.6rem] text-ink line-clamp-4 text-[1.3rem]" })).ltr = true;
        }
        e.text(&format!("— {}", text(h, "ref")), "mt-[0.45rem] text-ink-faint text-[0.85rem]").ltr = true;
    });
}
/// The verse of the day.
pub fn ayah_of(a: &App) -> &Value {
    let l = a.o.list("ayat");
    &l[a.day() * 7 % l.len()]
}
fn ayah(e: &mut Tree, a: &App, wide: bool, names: &str) {
    let q = ayah_of(a);
    let how = a.o.str("quranCardText");
    let (ar, arabic, n) = (how != "en", a.o.words.lang == "ar", q["ayah"].as_i64().unwrap_or(1));
    e.boxed(&format!("glass flex min-w-0 flex-col rounded-[1.5rem] px-[1.8rem] py-[1.3rem] shadow-2xl {names}"), |e| {
        e.boxed("flex items-center justify-between text-[0.85rem] font-semibold uppercase tracking-[0.16em] text-accent", |e| {
            let place = if arabic { text(q, "ref") } else { format!("{} {}", text(q, "surah"), text(q, "ref")) };
            e.text(&format!("{} · {place}", a.t("Ayah of the day")), "");
            e.text(&if arabic { text(q, "surahAr") } else { format!("آية اليوم · {}", text(q, "surahAr")) }, "arabic text-[0.95rem] tracking-normal");
        });
        if ar {
            let s = text(q, "ar");
            let num: String = n.to_string().bytes().map(|b| char::from_u32(0x660 + (b - b'0') as u32).unwrap()).collect();
            e.text(&format!("{s} \u{6dd}{num}"), &format!("mushaf mt-[0.5rem] leading-[1.75] text-ink {}", if wide { "text-[2.3rem]" } else { "text-[1.85rem]" })).mark = Some((s.len() + 1, 9999));
        }
        if how != "ar" {
            let s = text(q, "en");
            let size = match (wide, ar) {
                (true, true) => "text-[1.2rem]",
                (true, false) => "text-[1.7rem]",
                (false, true) => "line-clamp-2 text-[1rem]",
                (false, false) => "line-clamp-4 text-[1.4rem]",
            };
            let t = e.text(&format!("{s} ({n})"), &format!("leading-snug {} {size}", if ar { "mt-[0.3rem] text-ink-dim" } else { "mt-[0.6rem] text-ink" }));
            (t.ltr, t.mark) = (true, Some((s.len() + 1, 9999)));
        }
        if ar {
            e.boxed("mt-[0.6rem] border-t border-line pt-[0.55rem]", |e| {
                let s = "التفسير الميسر: ";
                let t = e.text(&(s.to_string() + &text(q, "tafsir")), &format!("arabic leading-[1.7] text-ink-dim {}", if wide { "line-clamp-3 text-[1.1rem]" } else { "line-clamp-2 text-[0.98rem]" }));
                (t.mark, t.bold) = (Some((0, s.len())), true);
            });
        }
    });
}
/// One large app at a time; left and right go through them.
fn one(e: &mut Tree, a: &App, l: &Look) {
    let all = a.apps();
    let i = a.one.min(all.len() - 1);
    let p = all[i];
    e.boxed("flex flex-col items-center", |e| {
        e.me().ltr = true;
        let arrow = |e: &mut Tree, name: &str, off: bool| {
            e.boxed(&format!("glass flex h-[3.6rem] w-[3.6rem] shrink-0 items-center justify-center rounded-full text-ink {}", if off { "opacity-25" } else { "opacity-90" }), |e| e.icon(name, "h-[1.8rem] w-[1.8rem]").share = 2.2)
        };
        e.boxed("flex items-center gap-[1rem]", |e| {
            arrow(e, "i:chevron-left", i == 0);
            e.button("one", "relative flex aspect-video w-[23rem] items-center justify-center overflow-hidden rounded-[1.3rem] shadow-[0_1rem_2.5rem_rgb(0_0_0/0.4)] ring-1 ring-white/10 focus:scale-[1.05] focus:shadow-[0_1.5rem_3.5rem_rgb(0_0_0/0.55)] focus:ring-[0.24rem] focus:ring-white", Act::App(text(p, "id")), |e| {
                let m = e.me();
                (m.first, m.turns, m.back) = (true, true, paint_of(p["bg"].as_str().unwrap_or("#1b1d24"), l));
                face(e, a, p);
                e.boxed("absolute inset-0 bg-gradient-to-b from-white/10 to-transparent opacity-60", |_| {});
            });
            arrow(e, "i:chevron-right", i + 1 == all.len());
        });
        e.boxed("mt-[0.9rem] flex items-center gap-[0.8rem]", |e| {
            e.text(&text(p, "name"), "text-[1.1rem] font-semibold text-ink");
            if all.len() <= 10 {
                e.boxed("flex gap-[0.35rem]", |e| (0..all.len()).for_each(|k| e.boxed(&format!("h-[0.45rem] rounded-full {}", if k == i { "w-[1.3rem] bg-accent" } else { "w-[0.45rem] bg-ink/30" }), |_| {})));
            } else {
                e.text(&format!("{} / {}", i + 1, all.len()), "tabular text-[1rem] text-ink-faint");
            }
        });
    });
}
/// The news along the bottom, going by.
fn headline(e: &mut Tree, a: &App, l: &Look) {
    let all = a.headlines();
    e.boxed("glass-strong relative flex h-[3.6rem] items-center overflow-hidden border-x-0 border-b-0", |e| {
        e.boxed("relative z-10 flex h-full shrink-0 items-center gap-[0.7rem] bg-accent ps-[2rem] pe-[1.4rem] text-on-accent", |e| {
            e.boxed("h-[0.55rem] w-[0.55rem] rounded-full bg-on-accent", |_| {});
            e.text("عاجل", "arabic text-[1.15rem] font-bold");
            e.text(&a.t("News"), "text-[0.9rem] font-bold uppercase tracking-[0.18em] opacity-80");
        });
        e.boxed("relative h-full flex-1 overflow-hidden", |e| {
            let none = if a.news_loading { "جارٍ تحميل الأخبار…" } else { "الأخبار غير متاحة حالياً — تحقق من الاتصال بالإنترنت" };
            let all = if all.is_empty() { vec![("YousufOS", none)] } else { all };
            // All of them, going by; twice, so that it has no end.
            e.me().ltr = true;
            e.me().late = true;
            e.boxed("absolute inset-y-0 left-0 flex w-max items-center", |e| {
                e.me().slide = (all.iter().map(|x| x.1.chars().count()).sum::<usize>() as f32 * 0.16).max(60.0);
                for _ in 0..2 {
                    e.boxed("arabic flex shrink-0 items-center", |e| {
                        for (from, title) in &all {
                            e.text(from, "whitespace-nowrap text-[1.15rem] font-semibold text-accent");
                            e.text("|", "mx-[0.8rem] text-ink-faint");
                            e.text(title, "whitespace-nowrap text-[1.2rem] font-medium text-ink");
                            e.boxed("mx-[2.2rem] h-[0.45rem] w-[0.45rem] rotate-45 bg-accent/70 shrink-0", |_| {});
                        }
                    });
                }
            });
            for (side, angle) in [("left-0", 90.0), ("right-0", 270.0)] {
                e.boxed(&format!("absolute inset-y-0 {side} w-[4rem]"), |e| e.me().back = Some(Back::Grad(Grad::two(angle, l.strong, l.strong & 0xffffff))));
            }
        });
    });
}

/// Television first: the channel watched last, your own channels, the time and a few apps.
fn guide(e: &mut Tree, a: &App, l: &Look) {
    const CARD: &str = "glass-strong ring-out relative flex min-w-0 flex-col rounded-[1.4rem] p-[1.3rem] text-start text-ink focus:z-10 focus:scale-[1.04]";
    let o = &a.o;
    let list = a.channels();
    let has = |c: &Value, k: &str| o.arr(k).iter().any(|x| x["url"] == c["url"]);
    e.boxed("flex h-full gap-[2.4rem] pb-[2.6rem] ps-[9rem] pe-[3.5rem] pt-[2.6rem]", |e| {
        if l.light {
            wash(e, l)
        }
        e.boxed("flex min-w-0 flex-1 flex-col gap-[1.4rem]", |e| {
            let c = list.first().copied();
            e.button("ch0", "glass-strong ring-out relative flex min-h-0 flex-[1.15] items-stretch gap-[2rem] rounded-[1.8rem] p-[2.4rem] text-start text-ink focus:z-10 focus:scale-[1.015]", if c.is_some() { Act::Watch(0) } else { act("livetv") }, |e| {
                e.me().first = true;
                e.boxed("flex min-w-0 flex-1 flex-col", |e| {
                    e.text(&a.t(if c.is_some_and(|c| has(c, "iptv.recent")) { "Keep watching" } else { "Live TV" }), "text-[1.25rem] font-bold text-accent");
                    e.boxed("mt-auto flex items-center gap-[1.2rem]", |e| {
                        e.text(&c.map_or(a.t("Live TV"), |c| text(c, "name")), "min-w-0 truncate text-[3.6rem] font-extrabold leading-[1.2]");
                    });
                    e.text(&a.t(if c.is_some() { "Watch" } else { "All channels" }), "mt-[0.9rem] text-[1.5rem] text-ink-dim");
                });
                e.boxed("flex w-[13rem] shrink-0 flex-col items-center justify-center gap-[1.6rem]", |e| {
                    if let Some(p) = c.and_then(logo) {
                        e.picture(p, "max-h-[6rem] max-w-[12rem]");
                    }
                    e.boxed("flex h-[6.4rem] w-[6.4rem] items-center justify-center rounded-full bg-accent text-on-accent", |e| {
                        e.icon("i:play", "h-[2.8rem] w-[2.8rem] fill-current");
                    });
                });
            });
            e.boxed("grid min-h-0 flex-[1.6] grid-cols-3 grid-rows-3 gap-[1.2rem]", |e| {
                for (i, c) in list.iter().enumerate().skip(1).take(8) {
                    e.button(&format!("ch{i}"), CARD, Act::Watch(i), |e| {
                        e.boxed("flex w-full items-center gap-[0.8rem]", |e| {
                            if let Some(p) = logo(c) {
                                e.picture(p, "max-h-[2.4rem] max-w-[4.6rem] shrink-0");
                            }
                            e.text(&text(c, "name"), "min-w-0 flex-1 truncate text-[1.45rem] font-bold");
                            if has(c, "iptv.favorites") {
                                e.icon("i:heart", "h-[1.2rem] w-[1.2rem] shrink-0 fill-red-400 text-red-400");
                            }
                        });
                    });
                }
                e.button("all", &format!("{CARD} justify-between"), act("livetv"), |e| {
                    if o.num("uiScale", 100.0) <= 115.0 {
                        e.icon("i:layout-grid", "h-[2rem] w-[2rem] shrink-0 text-accent");
                    }
                    e.text(&a.t("All channels"), "text-[1.45rem] font-bold");
                });
            });
        });
        e.boxed("flex w-[25rem] shrink-0 flex-col gap-[1.6rem]", |e| {
            e.boxed("text-end", |e| {
                homes::mubarak(e, a, "mb-[0.6rem] px-[1.1rem] py-[0.35rem]");
                let t = e.text(&a.time(&a.now), "tabular text-[5.6rem] leading-none tracking-[-0.03em]");
                (t.glow, t.wish) = (true, o.int("clockWeight", 200) as i32);
                e.text(&o.words.date(&a.now, "EEEEMMMMd"), "mt-[0.8rem] text-[1.3rem] font-semibold").glow = true;
                e.text(&hijri(a), "mb-[0.5rem] text-[1.15rem] font-semibold text-accent").glow = true;
                if let Some(w) = a.weather.as_ref().filter(|_| o.on("showWeather", true)) {
                    e.boxed("flex justify-end", |e| weather(e, a, w));
                }
            });
            next(e, a, "w-full");
            homes::ramadan(e, a, "w-full");
            homes::family(e, a, "", "w-full", if a.ramadan.is_some() { 1 } else { 2 });
            e.boxed("mt-auto grid grid-cols-2 gap-[1.1rem]", |e| {
                let mut all: Vec<&Value> = a.apps().into_iter().filter(|p| p["hidden"] != true).collect();
                all.sort_by_key(|p| p["pinned"] != true);
                for p in all.into_iter().take(if a.ramadan.is_some() { 4 } else { 6 } - if a.family.is_empty() { 0 } else { 2 }) {
                    let id = text(p, "id");
                    e.button(&format!("app:{id}"), "ring-out relative flex aspect-video items-center justify-center overflow-hidden rounded-[1rem] focus:z-10 focus:scale-[1.05]", Act::App(id), |e| {
                        e.me().back = paint_of(p["bg"].as_str().unwrap_or("#1b1d24"), l);
                        face(e, a, p);
                    });
                }
            });
        });
    });
}
pub fn logo(c: &Value) -> Option<&str> {
    c["logo"].as_str().filter(|x| x.starts_with("http") || x.starts_with("pics/"))
}

fn prayer(e: &mut Tree, a: &App) {
    const ICONS: [&str; 6] = ["i:moon-star", "i:sunrise", "i:sun", "i:cloud-sun", "i:sunset", "i:moon"];
    let (o, n) = (&a.o, &a.times);
    let plus = o.int("prayer.hijriOffset", 0);
    let h = a.calendar.of(a.now.date_naive(), plus);
    let ar = o.words.arabic();
    let method = match o.str("prayer.method").as_str() {
        "ummalqura" => "Umm Al-Qura",
        "mwl" => "Muslim World League",
        "egypt" => "Egyptian Authority",
        "karachi" => "Karachi",
        "isna" => "ISNA (North America)",
        "qatar" => "Qatar",
        "kuwait" => "Kuwait",
        "singapore" => "Singapore / Malaysia / Indonesia",
        "turkey" => "Turkey (Diyanet)",
        "tehran" => "Tehran",
        "moonsighting" => "Moonsighting Committee",
        _ => "UAE (Awqaf)",
    };
    e.boxed("h-full overflow-y-auto pb-[4rem] ps-[9rem] pe-[4rem] pt-[4rem]", |e| {
        e.boxed("flex items-end justify-between", |e| {
            e.boxed("", |e| {
                e.text(&a.t("Prayer times"), "text-[1rem] font-semibold uppercase tracking-[0.2em] text-accent");
                e.text(&h.name(ar), "mt-[0.4rem] text-[2.8rem] font-bold tracking-tight");
                e.boxed("mt-[0.3rem] flex items-center gap-[1.4rem] text-[1.2rem] text-ink-dim", |e| {
                    e.text(&o.words.date(&a.now, "EEEEdMMMMyyyy"), "");
                    e.text(&h.name(true), "arabic");
                });
            });
            e.boxed("flex gap-[1rem]", |e| {
                for (id, icon, label) in [("location", "i:map-pin", a.place()), ("prayer", "i:calculator", a.t(method))] {
                    e.button(&format!("set:{id}"), "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", Act::Go("settings".into(), id.into()), |e| {
                        e.icon(icon, "h-[1.2rem] w-[1.2rem]");
                        e.text(&label, "");
                    });
                }
            });
        });
        e.boxed("mt-[2.5rem] grid grid-cols-6 gap-[1.2rem]", |e| {
            for i in 0..6 {
                let now = Some(i) == n.current;
                let next = i == n.next && !n.is_tomorrow;
                let passed = n.today[i] < a.now.timestamp_millis() && !now;
                let names = format!(
                    "relative flex flex-col rounded-[1.6rem] p-[1.6rem] focus:scale-[1.05] focus:ring-[0.2rem] focus:ring-ink {} {}",
                    if now { "bg-accent text-on-accent shadow-[0_1.5rem_3rem_rgb(0_0_0/0.4)]" } else { "glass" },
                    if passed { "opacity-60" } else { "" }
                );
                let soft = if now { "opacity-75" } else { "text-ink-dim" };
                e.button(&format!("p{i}"), &names, Act::None, |e| {
                    e.me().first = next;
                    e.boxed("flex items-center justify-between", |e| {
                        e.icon(ICONS[i], "h-[2rem] w-[2rem]").share = 1.6;
                        if now {
                            e.text(&a.t("Now"), "rounded-full bg-on-accent/15 px-[0.7rem] py-[0.2rem] text-[0.8rem] font-bold uppercase tracking-widest");
                        }
                        if next {
                            e.text(&a.t("Next"), "rounded-full bg-accent/20 px-[0.7rem] py-[0.2rem] text-[0.8rem] font-bold uppercase tracking-widest text-accent");
                        }
                    });
                    e.text(&a.t(times::EN[i]), "mt-[2.4rem] text-[1.6rem] font-bold");
                    e.text(times::AR[i], &format!("arabic text-[1.2rem] {soft}"));
                    e.text(&a.time(&when(n.today[i])), "tabular mt-[1rem] text-[2.4rem] font-semibold leading-none tracking-tight");
                    e.text(&if next { until(a, n.today[i]) } else { String::new() }, &format!("mt-[0.6rem] h-[1.4rem] text-[0.95rem] {soft}"));
                });
            }
        });
        e.boxed("mt-[3rem] flex items-center gap-[0.6rem] text-[1.1rem] font-semibold text-ink-dim", |e| {
            e.icon("i:calendar-days", "h-[1.3rem] w-[1.3rem]");
            e.text(&a.t("Upcoming Islamic dates"), "");
        });
        e.boxed("mt-[1rem] grid grid-cols-4 gap-[1.2rem]", |e| {
            for (v, date, days, h) in a.calendar.coming(a.now, plus).into_iter().take(4) {
                e.button(&format!("ev:{}", v.key), "glass rounded-[1.4rem] p-[1.4rem] focus:scale-[1.04] focus:ring-[0.2rem] focus:ring-ink", Act::None, |e| {
                    e.boxed("flex items-baseline justify-between", |e| {
                        e.text(&a.t(v.en), "text-[1.3rem] font-bold");
                        e.text(v.ar, "arabic text-[1.05rem] text-ink-dim");
                    });
                    e.boxed("mt-[0.9rem] flex items-baseline gap-[0.5rem]", |e| {
                        e.text(&days.to_string(), "tabular text-[2.6rem] font-semibold leading-none text-accent");
                        e.text(&a.t(if days == 1 { "day" } else { "days" }), "text-[1.1rem] text-ink-dim");
                    });
                    e.text(&format!("{} · {}", o.words.date(&date, "EEEdMMMyyyy"), h.name(ar)), "mt-[0.5rem] text-[0.95rem] text-ink-faint");
                });
            }
        });
        e.text(&a.t("Dates follow the Umm al-Qura calendar and may shift by a day with local moon sighting. Adjust in Settings → Prayer."), "mt-[1.2rem] text-[0.95rem] text-ink-faint");
    });
}

fn apps(e: &mut Tree, a: &App, l: &Look) {
    let all = a.apps();
    let mut start = true;
    e.boxed("h-full overflow-y-auto pb-[4rem] ps-[9rem] pe-[4rem] pt-[3.5rem]", |e| {
        e.text(&a.t("Apps"), "text-[2.6rem] font-bold tracking-tight");
        e.text(&a.t("Apps open inside YousufOS. Protected services (Netflix, Shahid…) open in Chrome. Press Y on the controller to open any app in Chrome."), "mt-[0.3rem] text-[1.15rem] text-ink-dim");
        for c in a.o.list("categories") {
            let here: Vec<&&Value> = all.iter().filter(|p| p["cat"].as_str().unwrap_or("streaming") == c["id"]).collect();
            if here.is_empty() {
                continue;
            }
            e.boxed("mt-[2.2rem]", |e| {
                e.text(&a.t(&text(c, "label")), "mb-[1rem] text-[1.15rem] font-semibold uppercase tracking-[0.14em] text-accent");
                e.boxed("grid grid-cols-5 gap-x-[1.6rem] gap-y-[1.4rem]", |e| {
                    for p in here {
                        tile(e, a, l, p, "relative", std::mem::take(&mut start))
                    }
                });
            });
        }
    });
}

fn news(e: &mut Tree, a: &App) {
    let now = a.now.timestamp_millis();
    let ago = |at: i64| {
        let m = ((now - at) as f64 / 60000.0).round();
        if m < 0.0 { String::new() } else if m < 60.0 { format!("{m}m") } else if m < 1440.0 { format!("{}h", (m / 60.0).round()) } else { format!("{}d", (m / 1440.0).round()) }
    };
    e.boxed("h-full overflow-hidden pb-[2rem] ps-[9rem] pe-[4rem] pt-[4rem]", |e| {
        e.boxed("flex items-end justify-between", |e| {
            e.boxed("", |e| {
                e.text(&a.t("News"), "text-[2.6rem] font-bold tracking-tight");
                e.text(&a.t("Breaking, regional and UAE headlines. Refreshes every 10 minutes."), "mt-[0.3rem] text-[1.15rem] text-ink-dim");
            });
            if a.news_loading {
                e.text(&a.t("Loading"), "text-ink-dim");
            }
        });
        e.boxed("mt-[2rem] grid h-[calc(100%-7rem)] grid-cols-3 gap-[1.5rem]", |e| {
            for (k, f) in a.o.arr("news.feeds").iter().take(3).enumerate() {
                let none = vec![];
                let items = a.news.get(&text(f, "name")).unwrap_or(&none);
                e.boxed("glass flex min-h-0 flex-col rounded-[1.6rem] p-[1.2rem]", |e| {
                    e.boxed("flex items-center justify-between px-[0.6rem] pb-[0.8rem]", |e| {
                        e.text(&a.t(&text(f, "label")), "text-[0.9rem] font-bold uppercase tracking-[0.18em] text-accent");
                        e.text(&text(f, "name"), "arabic text-[1.3rem] font-bold");
                    });
                    e.boxed("min-h-0 flex-1 space-y-[0.4rem] overflow-y-auto", |e| {
                        e.me().key = format!("news{k}");
                        if items.is_empty() {
                            e.text(if a.news_loading { "جارٍ التحميل…" } else { "لا توجد أخبار متاحة" }, "arabic px-[0.6rem] py-[1rem] text-[1.1rem] text-ink-faint");
                        }
                        for (i, n) in items.iter().enumerate() {
                            e.button(&format!("n{k}.{i}"), "focus-row arabic w-full rounded-[1rem] px-[1rem] py-[0.8rem] text-right", Act::Read(n.link.clone()), |e| {
                                e.text(&n.title, "text-[1.2rem] font-semibold leading-snug text-right");
                                e.text(&ago(n.at), "dim-on-focus mt-[0.25rem] text-[0.9rem] text-ink-faint text-right");
                            });
                        }
                    });
                });
            }
        });
    });
}
