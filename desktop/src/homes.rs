//! The other looks: Cinema, Discover, Mosaic and Calm, the menu along the top, and what all home screens share.
use crate::{
    el::{Act, Back, Tree},
    look::{css, fade, mix, Grad, Look, Shape},
    shell::{act, ayah_of, face, hijri, paint_of, wash, weather, when, App},
    store::text,
    times,
};
use serde_json::Value;

/// Which menu a layout has: "side", "top" or "none".
pub fn bar(layout: &str) -> &'static str {
    match layout {
        "cinema" | "discover" => "top",
        "calm" => "none",
        _ => "side",
    }
}
/// Pages are written for the rail at the side: with a menu on top, or none, the room it needed goes back to them.
pub fn fit(names: &str, bar: &str) -> String {
    let s = names.replace("ps-[9rem]", "ps-[5rem]");
    if bar == "top" { s.replace("pt-[3.5rem]", "pt-[1.2rem]").replace("pt-[4rem]", "pt-[1.2rem]") } else { s }
}

const MAIN: [(&str, &str); 8] = [("home", "Home"), ("livetv", "Live TV"), ("apps", "Apps"), ("games", "Games"), ("prayer", "Prayer"), ("quran", "Qur'an"), ("cameras", "Cameras"), ("news", "News")];
/// The menu along the top. Passing over a page shows it; Down or OK goes into it.
pub fn top_nav(e: &mut Tree, a: &App) {
    let tabs = a.o.str("layout") == "discover";
    let item = |e: &mut Tree, id: &str, label: &str, icon: &str| {
        let here = a.page == id;
        let look = if here && tabs { "text-ink" } else if here { "bg-ink/18 text-ink" } else { "text-ink-dim" };
        let size = if icon.is_empty() { "px-[1.4rem]" } else { "w-[3rem]" };
        e.button(&format!("menu:{id}"), &format!("focus-row relative flex h-[3rem] shrink-0 items-center justify-center whitespace-nowrap rounded-full text-[1.25rem] font-semibold {size} {look}"), act(id), |e| {
            (e.me().bar, e.me().first) = (true, here);
            if here && tabs && !(a.menu && a.menu_at == id) {
                e.boxed("absolute inset-x-0 bottom-0 h-[0.18rem] bg-accent", |_| {});
            }
            if icon.is_empty() { e.text(label, "") } else { e.icon(icon, "h-[1.4rem] w-[1.4rem]") };
        });
    };
    e.boxed(&format!("fixed inset-x-0 top-0 z-30 flex h-[6.4rem] items-center {} ps-[5rem] pe-[4rem]", if tabs { "justify-start gap-[1.6rem]" } else { "justify-between" }), |e| {
        e.boxed(&format!("flex {} items-center gap-[0.8rem] text-accent", if tabs { "" } else { "w-[14rem]" }), |e| {
            e.icon("i:logo", "h-[2.2rem] w-[2.2rem]");
            if !a.sleep.is_empty() {
                e.text(&a.sleep, "truncate text-[1rem] text-ink-dim");
            }
        });
        e.boxed(&format!("flex items-center gap-[0.2rem] {}", if tabs { "" } else { "glass rounded-full p-[0.35rem]" }), |e| {
            item(e, "search", "", "i:search");
            for (id, label) in MAIN {
                item(e, id, &a.t(label), "");
            }
            item(e, "sleep", "", "i:moon-star");
            item(e, "settings", "", "i:settings");
        });
        e.text(&a.time(&a.now), &format!("tabular w-[14rem] text-end text-[1.6rem] font-semibold text-ink {}", if tabs { "ms-auto" } else { "" }));
    });
}

// ------------------------------------------------------------- what they share
/// The apps that are shown, the pinned ones first.
pub fn usable(a: &App) -> Vec<&Value> {
    let l: Vec<&Value> = a.apps().into_iter().filter(|p| p["hidden"] != true).collect();
    l.iter().filter(|p| p["pinned"] == true).chain(l.iter().filter(|p| p["pinned"] != true)).copied().collect()
}
fn day(a: &App) -> String {
    a.o.words.date(&a.now, "EEEEMMMMd")
}
fn remaining(a: &App) -> String {
    a.o.words.with("{time} remaining", &[("time", &times::left(a.times.next_at - a.now.timestamp_millis(), &a.o.words))])
}
fn prayer(a: &App, i: usize, at: i64) -> String {
    format!("{} · {}", a.t(times::EN[i]), a.time(&when(at)))
}
fn season(a: &App) -> &'static str {
    if a.ramadan.is_some() { "Ramadan" } else { "Next prayer" }
}
/// An app in a layout's own shape.
fn app(e: &mut Tree, a: &App, l: &Look, p: &Value, names: &str, start: bool) {
    let id = text(p, "id");
    e.button(&format!("app:{id}"), names, Act::App(id.clone()), |e| {
        (e.me().first, e.me().back) = (start, paint_of(p["bg"].as_str().unwrap_or("#1b1d24"), l));
        face(e, a, p);
    });
}
fn logo(e: &mut Tree, c: &Value, names: &str) {
    match crate::shell::logo(c) {
        Some(s) => e.picture(s, names),
        None => e.text(&text(c, "name"), "line-clamp-2 px-[1.2rem] text-center text-[1.6rem] font-extrabold leading-tight opacity-85"),
    };
}
/// A titled row that scrolls sideways; the page scrolls to show all of it.
fn row(e: &mut Tree, a: &App, title: &str, id: &str, f: impl FnOnce(&mut Tree)) {
    e.boxed("", |e| {
        (e.me().row, e.me().line) = (true, id.into());
        e.text(&a.t(title), "mb-[0.5rem] text-[1.45rem] font-bold text-ink");
        e.boxed("-mx-[1.2rem] flex gap-[1.3rem] overflow-x-auto px-[1.2rem] py-[1.1rem]", |e| {
            e.me().key = format!("row:{id}");
            f(e)
        });
    });
}
/// What the family should know now; OK opens the board.
pub fn family(e: &mut Tree, a: &App, names: &str, card: &str, most: usize) {
    if a.family.is_empty() {
        return;
    }
    e.boxed(&format!("flex gap-[0.7rem] {} {names}", if names.contains("row:") { "" } else { "flex-col" }).replace("row:", ""), |e| {
        (e.me().row, e.me().line) = (true, "family".into());
        for x in a.family.iter().take(most) {
            e.button(&format!("family:{}", text(x, "id")), &format!("glass-strong ring-out flex items-center gap-[1rem] rounded-[1.2rem] px-[1.2rem] py-[0.8rem] text-start text-ink focus:z-10 focus:scale-[1.04] {card}"), act("board"), |e| {
                e.icon(match x["kind"].as_str() { Some("match") => "i:trophy", Some("birthday") => "i:cake", Some("shopping") => "i:shopping-cart", _ => "i:sticky-note" }, "h-[1.8rem] w-[1.8rem] shrink-0 text-accent").share = 1.8;
                e.boxed("min-w-0 flex-1", |e| {
                    e.text(&text(x, "title"), "truncate text-[1.25rem] font-bold leading-snug");
                    if x["sub"].as_str().is_some_and(|s| !s.is_empty()) {
                        e.text(&text(x, "sub"), "truncate text-[1.02rem] text-ink-dim");
                    }
                });
            });
        }
    });
}
pub fn mubarak(e: &mut Tree, a: &App, names: &str) {
    if !a.eid.is_empty() {
        e.boxed("flex justify-end", |e| {
            e.text(&a.t(&format!("{} Mubarak", a.eid)), &format!("w-fit rounded-full bg-accent font-bold text-on-accent {names}"));
        });
    }
}
/// The next of suhoor and iftar, with how long until then.
pub fn ramadan(e: &mut Tree, a: &App, names: &str) {
    let Some(r) = &a.ramadan else { return };
    let w = &a.o.words;
    e.button("ramadan", &format!("glass rounded-[1.5rem] px-[1.6rem] py-[1.1rem] text-start shadow-2xl focus:scale-[1.03] focus:ring-[0.2rem] focus:ring-ink {names}"), act("prayer"), |e| {
        e.boxed("flex items-center justify-between text-[0.85rem] font-semibold uppercase tracking-[0.16em] text-accent", |e| {
            e.boxed("flex items-center gap-[0.5rem]", |e| {
                e.icon("i:moon", "h-[1rem] w-[1rem]");
                e.text(&w.with("Ramadan · day {n}", &[("n", &r.day.to_string())]), "");
            });
            e.text("رمضان كريم", "arabic text-[1rem] tracking-normal");
        });
        e.text(&a.t(if r.fasting { "Iftar in" } else { "Suhoor ends in" }), "mt-[0.5rem] text-[1.05rem] text-ink-dim");
        e.text(&times::left(if r.fasting { r.iftar } else { r.suhoor } - a.now.timestamp_millis(), w), "tabular text-[2.2rem] font-semibold leading-tight");
        e.boxed("mt-[0.5rem] flex gap-[1.4rem] text-[1rem] text-ink-dim", |e| {
            for (i, l, at) in [("i:sunrise", "Suhoor", r.suhoor), ("i:sunset", "Iftar", r.iftar)] {
                e.boxed("flex items-center gap-[0.4rem]", |e| {
                    e.icon(i, "h-[1.05rem] w-[1.05rem]");
                    e.text(&format!("{} {}", a.t(l), a.time(&when(at))), "");
                });
            }
        });
        if r.night >= 21 && r.night % 2 == 1 {
            e.text(&w.with("Tonight may be Laylat al-Qadr (night {n})", &[("n", &r.night.to_string())]), "mt-[0.5rem] text-[0.95rem] font-semibold text-accent");
        }
        if r.preview {
            e.text(&a.t("Preview: Ramadan mode is switched on in Settings"), "mt-[0.4rem] text-[0.85rem] text-ink-faint");
        }
    });
}
fn sky(e: &mut Tree, a: &App) {
    if let Some(w) = a.weather.as_ref().filter(|_| a.o.on("showWeather", true)) {
        e.boxed("flex justify-end", |e| weather(e, a, w));
    }
}

// --------------------------------------------------------------------- Cinema
struct Slide {
    id: &'static str,
    kicker: String,
    title: String,
    text: String,
    button: &'static str,
    act: Act,
    long: bool,
}
fn slides(a: &App) -> Vec<Slide> {
    let mut out = vec![];
    let slide = |id, kicker, title, text, button, act, long| Slide { id, kicker, title, text, button, act, long };
    if let Some(c) = a.channels().first() {
        out.push(slide("tv", a.t("Keep watching"), text(c, "name"), String::new(), "Watch", Act::Watch(0), false));
    }
    out.push(slide("prayer", a.t(season(a)), prayer(a, a.times.next, a.times.next_at), remaining(a), "Prayer times", act("prayer"), false));
    let (q, ar) = (ayah_of(a), a.o.words.lang == "ar");
    out.push(slide("ayah", format!("{} · {}", a.t("Ayah of the day"), text(q, if ar { "surahAr" } else { "surah" })), text(q, "ar"), if ar { String::new() } else { text(q, "en") }, "Read the Qur'an", act("quran"), true));
    if let Some((from, title)) = a.headlines().first().filter(|_| a.o.on("news.enabled", true)) {
        out.push(slide("news", format!("{} · {from}", a.t("News")), title.to_string(), String::new(), "All the news", act("news"), true));
    }
    out
}
pub fn cinema(e: &mut Tree, a: &App, l: &Look) {
    let all = usable(a);
    let (dock, rest) = all.split_at(all.len().min(7));
    if l.light {
        wash(e, l)
    }
    e.boxed("fixed inset-0 -z-10", |e| {
        let m = e.me();
        (m.key, m.gone, m.back) = ("fade:shade".into(), if a.deep { 1.0 } else { 0.001 }, Some(Back::Color(fade(l.canvas, 0.78))));
    });
    e.boxed("h-full overflow-y-auto ps-[5rem] pe-[4rem]", |e| {
        e.me().key = "cinema".into();
        e.boxed(&format!("flex h-[{}rem] items-end gap-[3rem] pt-[1rem]", (l.high / l.rem - 21.5).min(35.0)), |e| {
            (e.me().top, e.me().line) = (true, "top".into());
            let all = slides(a);
            let i = a.slide.rem_euclid(all.len() as i64) as usize;
            let s = &all[i];
            e.boxed("flex min-w-0 flex-1 flex-col items-start justify-end", |e| {
                e.boxed("max-w-[62rem]", |e| {
                    e.me().key = format!("fade:slide-{}", s.id);
                    e.text(&s.kicker, "text-[1.15rem] font-bold uppercase tracking-[0.16em] text-accent");
                    let how = if s.id == "ayah" { "mushaf mt-[-0.44rem] pt-[2.08rem] leading-[1.7]" } else { "mt-[0.6rem] font-bold leading-[1.15] tracking-tight" };
                    e.text(&s.title, &format!("line-clamp-2 text-ink {how} {}", if s.long { "text-[2.6rem]" } else { "text-[4.4rem]" })).glow = true;
                    if !s.text.is_empty() {
                        e.text(&s.text, "mt-[0.6rem] line-clamp-2 text-[1.45rem] text-ink-dim");
                    }
                });
                e.boxed("mt-[1.5rem] flex items-center gap-[1.6rem]", |e| {
                    e.button("slide", "focus-row flex items-center gap-[0.7rem] rounded-full bg-ink/20 px-[2rem] py-[0.8rem] text-[1.35rem] font-bold", s.act.clone(), |e| {
                        e.me().turns = true;
                        if s.id == "tv" {
                            e.icon("i:play", "h-[1.3rem] w-[1.3rem] fill-current");
                        }
                        e.text(&a.t(s.button), "");
                    });
                    e.boxed("flex gap-[0.45rem]", |e| (0..all.len()).for_each(|k| e.boxed(&format!("h-[0.5rem] rounded-full {}", if k == i { "w-[1.7rem] bg-ink" } else { "w-[0.5rem] bg-ink/35" }), |_| {})));
                });
            });
            e.boxed("shrink-0 pb-[0.4rem] text-end", |e| {
                mubarak(e, a, "mb-[0.8rem] px-[1.2rem] py-[0.4rem] text-[1.05rem]");
                e.text(&day(a), "text-[1.45rem] font-semibold text-ink").glow = true;
                e.text(&hijri(a), "mb-[0.3rem] mt-[0.1rem] text-[1.2rem] font-semibold text-accent").glow = true;
                sky(e, a);
                family(e, a, "mt-[1.4rem] items-end", "w-[24rem]", 3);
            });
        });
        // (With only a few apps the tiles keep their size, or one alone would fill the screen.)
        e.boxed(&format!("glass mt-[2.4rem] grid grid-cols-{} gap-[1.2rem] rounded-[2rem] p-[1.4rem] {}", dock.len().max(1), if dock.len() < 5 { format!("w-[{}%]", dock.len() * 20) } else { String::new() }), |e| {
            (e.me().top, e.me().line) = (true, "dock".into());
            for (i, p) in dock.iter().enumerate() {
                app(e, a, l, p, "relative flex aspect-video items-center justify-center overflow-hidden rounded-[1.25rem] shadow-lg focus:z-10 focus:scale-[1.12] focus:shadow-[0_1.6rem_3rem_rgb(0_0_0/0.55)] focus:ring-[0.2rem] focus:ring-white", i == 0);
            }
        });
        e.boxed("space-y-[1.4rem] pb-[6rem] pt-[2.2rem]", |e| {
            let channels = a.channels();
            if !channels.is_empty() {
                row(e, a, "My channels", "tv", |e| {
                    for (i, c) in channels.iter().enumerate() {
                        let light = c["light"] == true;
                        e.button(&format!("ch{i}"), "w-[19rem] shrink-0 text-start focus:z-10 focus:scale-[1.07]", Act::Watch(i), |e| {
                            e.boxed(&format!("flex h-[10.7rem] items-center justify-center rounded-[1.25rem] group-focus:ring-[0.2rem] group-focus:ring-white {}", if light { "bg-white/90 text-black" } else { "" }), |e| {
                                if !light {
                                    e.me().back = Some(Back::Color(fade(mix(l.canvas, l.ink, 10.0 / 82.0), 0.82)));
                                }
                                logo(e, c, "max-h-[6rem] max-w-[70%]");
                            });
                            e.text(&text(c, "name"), "mt-[0.7rem] truncate text-[1.2rem] font-semibold");
                            e.boxed("h-[1.4rem]", |_| {});
                        });
                    }
                });
            }
            if !rest.is_empty() {
                row(e, a, "More apps", "more", |e| {
                    for p in rest {
                        e.boxed("w-[14.5rem] shrink-0", |e| {
                            app(e, a, l, p, "relative flex aspect-video w-full items-center justify-center overflow-hidden rounded-[1.1rem] focus:z-10 focus:scale-[1.1] focus:ring-[0.2rem] focus:ring-white", false);
                            e.text(&text(p, "name"), "mt-[0.8rem] truncate text-center text-[1.05rem] font-semibold text-ink-dim group-focus:text-ink").lit_by = format!("app:{}", text(p, "id"));
                        });
                    }
                });
            }
        });
    });
}

// ------------------------------------------------------------------- Discover
const CARD: &str = "relative flex shrink-0 items-center justify-center overflow-hidden rounded-[1rem] ring-out focus:z-10 focus:scale-[1.05]";
/// What the top says: (a line over it, the title, a line under it, it's long).
fn about(a: &App) -> (String, String, String, bool) {
    let w = &a.o.words;
    let k = a.about.as_str();
    let n = |p: &str| k.strip_prefix(p).and_then(|x| x.parse::<usize>().ok());
    if let Some(p) = k.strip_prefix("app:").and_then(|id| a.apps().into_iter().find(|p| p["id"] == id)) {
        return (a.t("App"), text(p, "name"), a.t(p["desc"].as_str().filter(|s| !s.is_empty()).unwrap_or("Press OK to open it")), false);
    }
    if let Some(c) = n("ch").and_then(|i| a.channels().get(i).copied()) {
        return (a.t("Live TV"), text(c, "name"), a.t("Press OK to watch"), false);
    }
    if let Some(i) = n("pr").filter(|i| *i < 6) {
        let at = if i == a.times.next { a.times.next_at } else { a.times.today[i] };
        let left = at - a.now.timestamp_millis();
        return (a.t(if a.ramadan.is_some() { "Ramadan" } else { "Prayer times" }), prayer(a, i, at), if left > 0 { w.with("{time} remaining", &[("time", &times::left(left, w))]) } else { a.t("Earlier today") }, false);
    }
    if let Some((from, s)) = n("story").and_then(|i| a.stories().get(i).copied()) {
        return (format!("{} · {from}", a.t("News")), s.title.clone(), a.time(&when(s.at)), true);
    }
    (if a.eid.is_empty() { a.t("Next prayer") } else { a.t(&format!("{} Mubarak", a.eid)) }, prayer(a, a.times.next, a.times.next_at), remaining(a), false)
}
pub fn discover(e: &mut Tree, a: &App, l: &Look) {
    let c = |k: f32| fade(l.canvas, k);
    let (kicker, title, words, long) = about(a);
    e.boxed("flex h-full flex-col", |e| {
        if l.light {
            wash(e, l)
        }
        e.boxed("fixed inset-0 -z-10", |e| {
            e.me().back = Some(Back::Grad(Grad { angle: 0.0, colors: vec![l.canvas, l.canvas, c(0.7), c(0.0)], at: vec![0.0, 0.34, 0.54, 0.78], shape: Shape::Line }));
            e.boxed("absolute inset-0", |e| e.me().back = Some(Back::Grad(Grad { angle: if l.rtl { 270.0 } else { 90.0 }, colors: vec![c(0.88), c(0.45), c(0.0)], at: vec![0.0, 0.36, 0.62], shape: Shape::Line })));
        });
        e.boxed("flex h-[21rem] shrink-0 items-end justify-between gap-[3rem] ps-[5rem] pe-[4rem] pb-[1.6rem]", |e| {
            e.boxed("min-w-0 max-w-[66rem]", |e| {
                e.text(&kicker, "truncate text-[1.2rem] font-semibold text-accent");
                e.text(&title, &format!("mt-[0.5rem] line-clamp-2 font-bold leading-[1.15] tracking-tight {}", if long { "text-[2.5rem]" } else { "text-[3.9rem]" }));
                e.text(&words, "mt-[0.7rem] line-clamp-2 min-h-[1.9rem] text-[1.35rem] text-ink-dim");
            });
            e.boxed("shrink-0 self-start pt-[1.4rem] text-end", |e| {
                e.text(&day(a), "text-[1.35rem] font-semibold");
                e.text(&hijri(a), "mb-[0.3rem] text-[1.15rem] font-semibold text-accent");
                sky(e, a);
            });
        });
        e.boxed("min-h-0 flex-1 space-y-[0.9rem] overflow-y-auto ps-[5rem] pe-[4rem] pb-[32rem]", |e| {
            (e.me().key, e.me().snap) = ("discover".into(), true);
            row(e, a, "Your apps", "apps", |e| usable(a).iter().enumerate().for_each(|(i, p)| app(e, a, l, p, &format!("{CARD} h-[7.6rem] w-[13.5rem]"), i == 0)));
            family(e, a, "row: gap-[1.3rem] py-[0.6rem]", "w-[27rem]", 3);
            let channels = a.channels();
            if !channels.is_empty() {
                row(e, a, "On now", "tv", |e| {
                    for (i, ch) in channels.iter().enumerate() {
                        let light = ch["light"] == true;
                        e.button(&format!("ch{i}"), &format!("{CARD} h-[11.2rem] w-[19.8rem] flex-col {}", if light { "bg-white/90 text-black" } else { "" }), Act::Watch(i), |e| {
                            if !light {
                                e.me().back = Some(Back::Color(mix(l.canvas, l.ink, 0.16)));
                            }
                            e.boxed("flex min-h-0 w-full flex-1 items-center justify-center", |e| logo(e, ch, "max-h-[5rem] max-w-[60%]"));
                            if crate::shell::logo(ch).is_some() {
                                e.boxed("w-full bg-black/45 px-[0.9rem] py-[0.5rem] text-start text-white", |e| {
                                    e.text(&text(ch, "name"), "truncate text-[1.05rem] font-semibold");
                                });
                            }
                        });
                    }
                });
            }
            row(e, a, "Prayer times", "prayer", |e| {
                for i in [0, 2, 3, 4, 5] {
                    let next = i == a.times.next;
                    let at = if next { a.times.next_at } else { a.times.today[i] };
                    e.button(&format!("pr{i}"), &format!("{CARD} h-[8.4rem] flex-1 flex-col gap-[0.3rem] {}", if next { "bg-accent text-on-accent" } else { "glass" }), act("prayer"), |e| {
                        e.text(&a.t(times::EN[i]), "text-[1.3rem] font-semibold");
                        e.text(&a.time(&when(at)), &format!("tabular text-[1.9rem] font-bold {}", if at < a.now.timestamp_millis() && !next { "opacity-50" } else { "" }));
                    });
                }
            });
            let stories = a.stories();
            if a.o.on("news.enabled", true) && !stories.is_empty() {
                row(e, a, "News", "news", |e| {
                    for (i, (from, s)) in stories.iter().take(10).enumerate() {
                        e.button(&format!("story{i}"), &format!("{CARD} glass h-[11.2rem] w-[23rem] flex-col items-start justify-between p-[1.2rem] text-start"), act("news"), |e| {
                            e.text(&s.title, "line-clamp-3 w-full text-[1.2rem] font-semibold leading-snug");
                            e.text(from, "text-[1rem] text-accent");
                        });
                    }
                });
            }
        });
    });
}

// --------------------------------------------------------------------- Mosaic
fn blend(a: &str, b: &str, l: &Look) -> Option<Back> {
    Some(Back::Grad(Grad::two(140.0, css(a, l)?, css(b, l)?)))
}
#[allow(clippy::too_many_arguments)]
fn tile(e: &mut Tree, id: &str, area: [usize; 4], icon: &str, label: &str, names: &str, does: Act, back: Option<Back>, f: impl FnOnce(&mut Tree)) {
    e.button(id, &format!("ring-out relative flex min-w-0 flex-col overflow-hidden rounded-[1.4rem] p-[1.5rem] text-start focus:z-10 focus:scale-[1.025] {names}"), does, |e| {
        let m = e.me();
        (m.area, m.first, m.back) = (Some(area), area[0] == 1 && area[1] == 1, back);
        e.boxed("flex items-center gap-[0.6rem] text-[1.05rem] font-bold uppercase tracking-[0.12em] opacity-85", |e| {
            e.icon(icon, "h-[1.4rem] w-[1.4rem]").share = 2.0;
            e.text(label, "");
        });
        f(e)
    });
}
pub fn mosaic(e: &mut Tree, a: &App, l: &Look) {
    let channels = a.channels();
    let (c, n, q, ar) = (channels.first(), &a.times, ayah_of(a), a.o.words.lang == "ar");
    e.boxed("h-full pb-[2.6rem] ps-[9rem] pe-[3.5rem] pt-[2.6rem]", |e| {
        if l.light {
            wash(e, l)
        }
        e.boxed("grid h-full grid-cols-12 grid-rows-7 gap-[1.2rem]", |e| {
            tile(e, "ch0", [1, 1, 4, 6], "i:tv", &a.t(if c.is_some() { "Keep watching" } else { "Live TV" }), "text-white", if c.is_some() { Act::Watch(0) } else { act("livetv") }, blend("#1f4e8c", "#142c54", l), |e| {
                e.boxed("mt-auto w-full", |e| {
                    e.text(&c.map_or(a.t("Live TV"), |c| text(c, "name")), "line-clamp-2 text-[2.7rem] font-bold leading-[1.2]");
                    e.boxed("mt-[0.4rem] flex items-center gap-[0.7rem] text-[1.3rem] opacity-80", |e| {
                        e.icon("i:play", "h-[1.2rem] w-[1.2rem] fill-current");
                        e.text(&a.t("Watch"), "");
                    });
                });
            });
            e.boxed("glass-strong flex flex-col justify-center rounded-[1.4rem] px-[1.8rem]", |e| {
                e.me().area = Some([1, 6, 3, 10]);
                e.text(&a.time(&a.now), "tabular text-[5rem] leading-none tracking-[-0.03em]").wish = a.o.int("clockWeight", 200) as i32;
                e.boxed("mt-[0.7rem] flex items-end justify-between gap-[1rem]", |e| {
                    e.boxed("min-w-0", |e| {
                        e.text(&day(a), "truncate text-[1.25rem] font-semibold");
                        e.text(&if a.eid.is_empty() { hijri(a) } else { a.t(&format!("{} Mubarak", a.eid)) }, "truncate text-[1.1rem] font-semibold text-accent");
                    });
                    if let Some(w) = a.weather.as_ref().filter(|_| a.o.on("showWeather", true)) {
                        weather(e, a, w)
                    }
                });
            });
            tile(e, "prayer", [1, 10, 3, 13], "i:mosque", &a.t(season(a)), "bg-accent text-on-accent", act("prayer"), None, |e| {
                e.boxed("mt-auto w-full", |e| {
                    e.boxed("flex items-baseline justify-between text-[2.2rem] font-bold leading-tight", |e| {
                        e.text(&a.t(times::EN[n.next]), "");
                        e.text(&a.time(&when(n.next_at)), "tabular text-[1.7rem]");
                    });
                    e.boxed("mt-[0.6rem] h-[0.3rem] overflow-hidden rounded-full bg-current/25", |e| e.boxed(&format!("h-full bg-current w-[{}%]", n.progress * 100.0), |_| {}));
                    e.text(&remaining(a), "mt-[0.5rem] text-[1.1rem] font-medium opacity-80");
                });
            });
            tile(e, "ayah", [3, 6, 6, 13], "i:book-open-text", &format!("{} · {} {}", a.t("Ayah of the day"), text(q, if ar { "surahAr" } else { "surah" }), text(q, "ref")), "text-white", act("quran"), blend("#1d6b4f", "#0f3a2c", l), |e| {
                e.boxed("flex min-h-0 w-full flex-1 flex-col justify-center", |e| {
                    e.text(&text(q, "ar"), "mushaf -mt-[1.89rem] line-clamp-3 pt-[1.89rem] text-start text-[2.1rem] leading-[1.85]");
                    if !ar {
                        e.text(&text(q, "en"), "mt-[0.5rem] line-clamp-2 text-[1.15rem] opacity-80").ltr = true;
                    }
                });
            });
            if a.family.is_empty() {
                let l = if a.o.on("news.enabled", true) { a.headlines() } else { vec![] };
                let s = (!l.is_empty()).then(|| l[(a.now.timestamp() / 60) as usize % l.len()]);
                tile(e, "news", [4, 1, 6, 6], "i:newspaper", &s.map_or(a.t("News"), |s| format!("{} · {}", a.t("News"), s.0)), "glass-strong text-ink", act("news"), None, |e| {
                    e.text(&s.map_or(a.t("All the news"), |s| s.1.to_string()), "mt-auto line-clamp-2 w-full text-[1.7rem] font-semibold leading-snug");
                });
            } else {
                tile(e, "family", [4, 1, 6, 6], "i:users", &a.t("Family board"), "glass-strong text-ink", act("board"), None, |e| {
                    e.boxed("mt-auto w-full space-y-[0.3rem]", |e| {
                        for (i, x) in a.family.iter().take(3).enumerate() {
                            let sub = text(x, "sub");
                            let s = if sub.is_empty() || x["kind"] == "shopping" { text(x, "title") } else { format!("{} · {sub}", text(x, "title")) };
                            e.text(&s, &format!("truncate font-semibold {}", if i > 0 { "text-[1.2rem] text-ink-dim" } else { "text-[1.7rem]" }));
                        }
                    });
                });
            }
            for (i, p) in usable(a).iter().take(6).enumerate() {
                e.boxed("min-w-0", |e| {
                    e.me().area = Some([6, 1 + i * 2, 8, 3 + i * 2]);
                    app(e, a, l, p, "ring-out relative flex h-full w-full items-center justify-center overflow-hidden rounded-[1.4rem] focus:z-10 focus:scale-[1.04]", false);
                });
            }
        });
    });
}

// ----------------------------------------------------------------------- Calm
/// The picture, the time, and a short list of words. No menu: this is it.
pub fn calm(e: &mut Tree, a: &App, l: &Look) {
    let channels = a.channels();
    let c = channels.first();
    let side = if l.rtl { 1.0 } else { 0.0 };
    e.boxed("flex h-full items-end justify-between px-[6rem] pb-[5rem] pt-[4rem]", |e| {
        e.boxed("fixed inset-0 -z-10", |e| e.me().back = Some(if l.light { Back::Color(fade(l.canvas, 0.72)) } else { Back::Grad(Grad { angle: 0.0, colors: vec![fade(l.canvas, 0.74), fade(l.canvas, 0.18)], at: vec![0.0, 0.7], shape: Shape::Line }) }));
        e.boxed("flex flex-col items-start", |e| {
            let word = |e: &mut Tree, id: &str, label: &str, does: Act, sub: &str, start: bool| {
                e.button(id, "flex w-[46rem] items-baseline gap-[1rem] py-[0.35rem] text-start text-[2.1rem] font-medium text-ink/55 focus:font-bold focus:text-ink focus:scale-[1.12]", does, |e| {
                    (e.me().first, e.me().pivot) = (start, side);
                    e.text(label, "truncate").glow = true;
                    if !sub.is_empty() {
                        e.text(sub, "truncate text-[1.2rem] font-medium text-accent").glow = true;
                    }
                });
            };
            e.boxed("flex flex-col items-start", |e| {
                e.me().line = "words".into();
                if let Some(c) = c {
                    word(e, "ch0", &text(c, "name"), Act::Watch(0), &a.t("Keep watching"), true);
                }
                word(e, "livetv", &a.t("Live TV"), act("livetv"), "", c.is_none());
                for p in usable(a).iter().take(5) {
                    word(e, &format!("app:{}", text(p, "id")), &text(p, "name"), Act::App(text(p, "id")), "", false);
                }
                if let Some(x) = a.family.first() {
                    word(e, "family", &a.t("Family board"), act("board"), &text(x, "title"), false);
                }
                word(e, "quran", &a.t("Qur'an"), act("quran"), "", false);
                word(e, "prayer", &a.t("Prayer"), act("prayer"), "", false);
            });
            e.boxed("mt-[1.6rem] flex gap-[2.2rem]", |e| {
                e.me().line = "more".into();
                for (id, label) in [("search", "Search"), ("apps", "Apps"), ("games", "Games"), ("news", "News"), ("cameras", "Cameras"), ("settings", "Settings"), ("sleep", "Sleep timer")] {
                    e.button(&format!("go:{id}"), "text-[1.35rem] font-medium text-ink/60 focus:font-bold focus:text-ink focus:scale-[1.12]", act(id), |e| {
                        e.me().pivot = side;
                        e.text(&a.t(label), "whitespace-nowrap").glow = true;
                    });
                }
            });
        });
        e.boxed("shrink-0 text-end", |e| {
            if !a.eid.is_empty() {
                e.text(&a.t(&format!("{} Mubarak", a.eid)), "mb-[1rem] text-[1.6rem] font-bold text-accent").glow = true;
            }
            let t = a.time(&a.now);
            let bare = ["AM", "PM", "ص", "م"].iter().find_map(|x| t.strip_suffix(x)).unwrap_or(&t).trim_end().to_string();
            let e2 = e.text(&bare, "tabular text-[12rem] leading-[0.95] tracking-[-0.04em]");
            (e2.glow, e2.wish) = (true, a.o.int("clockWeight", 200) as i32);
            e.text(&day(a), "mt-[1rem] text-[1.6rem] font-medium").glow = true;
            e.text(&hijri(a), "mt-[0.2rem] text-[1.3rem] font-semibold text-accent").glow = true;
            e.boxed("mb-[0.6rem] mt-[1rem] flex justify-end gap-[0.4rem] text-[1.4rem] font-medium", |e| {
                e.text(&format!("{} {}", a.t(times::EN[a.times.next]), a.time(&when(a.times.next_at))), "").glow = true;
                e.text(&format!("· {}", a.o.words.with("in {time}", &[("time", &times::left(a.times.next_at - a.now.timestamp_millis(), &a.o.words))])), "text-ink-dim").glow = true;
            });
            sky(e, a);
        });
    });
}

/// Everything the screens need about Ramadan right now; None outside it.
pub struct Ramadan {
    pub preview: bool,
    pub day: i64,
    pub fasting: bool,
    pub iftar: i64,
    pub suhoor: i64,
    pub night: i64,
}
impl Ramadan {
    pub fn now(a: &App) -> Option<Ramadan> {
        let mode = a.o.str("ramadan.mode");
        let h = a.calendar.of(a.now.date_naive(), a.o.int("prayer.hijriOffset", 0));
        let real = h.month == 9;
        if mode == "off" || (!real && mode != "on") {
            return None;
        }
        let day = if real { h.day as i64 } else { 1 };
        let (n, now) = (&a.times, a.now.timestamp_millis());
        let (early, late) = (now < n.today[0], now >= n.today[4]);
        Some(Ramadan { preview: !real, day, fasting: !early && !late, iftar: n.today[4], suhoor: if early { n.today[0] } else { n.tomorrow[0] }, night: if late { day + 1 } else if early { day } else { 0 } })
    }
}
pub fn eid(a: &App) -> String {
    let h = a.calendar.of(a.now.date_naive(), a.o.int("prayer.hijriOffset", 0));
    match (h.month, h.day) {
        (10, 1..=3) => "Eid al-Fitr",
        (12, 10..=13) => "Eid al-Adha",
        _ => "",
    }
    .into()
}
