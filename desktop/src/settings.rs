//! The settings: the sections at the side, what's in one beside them. Each line writes its setting at once.
use crate::{
    el::{Act, Back, Tree},
    look::{css, mix, Grad, Look, Shape},
    rows::{change, choices, draw, land, land_name, lands, lines, pin, typing, Rows},
    shell::App,
    store::{text, Store},
    Ui,
};
use serde_json::{json, Value};

const GROUPS: [(&str, &[(&str, &str, &str)]); 6] = [
    ("Look", &[("appearance", "Appearance", "i:palette"), ("home", "Home Screen", "i:house"), ("backgrounds", "Backgrounds", "i:image"), ("screensaver", "Screensaver", "i:monitor-play"), ("language", "Language", "i:languages"), ("fun", "Fun", "i:party-popper")]),
    ("TV and apps", &[("livetv", "Live TV", "i:tv"), ("simple", "Simple mode", "i:accessibility"), ("apps", "Apps", "i:app-window")]),
    ("Prayer and reminders", &[("prayer", "Prayer & Adhan", "i:mosque"), ("reminders", "Reminders", "i:bell-ring"), ("location", "Location", "i:map-pin")]),
    ("Sound and news", &[("sound", "Ambient Sound", "i:music"), ("news", "News", "i:newspaper")]),
    ("Family", &[("phone", "Phone & Remote", "i:smartphone"), ("kids", "Kids profile", "i:baby"), ("cameras", "Cameras", "i:cctv")]),
    ("This device", &[("updates", "Updates", "i:download"), ("system", "System", "i:cpu"), ("experimental", "Experimental", "i:flask-conical")]),
];
pub fn is_section(id: &str) -> bool {
    GROUPS.iter().any(|g| g.1.iter().any(|s| s.0 == id))
}
const SIDE: &str = "focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.62rem] text-start text-[1.15rem] font-semibold";

pub fn build(e: &mut Tree, a: &App, l: &Look) {
    let q = &a.find;
    e.boxed("flex h-full gap-[2.5rem] pb-[3rem] ps-[9rem] pe-[4rem] pt-[4rem]", |e| {
        e.boxed("flex w-[20rem] shrink-0 flex-col", |e| {
            e.me().trap = "sections".into();
            e.text(&a.t("Settings"), "mb-[1.2rem] text-[2.6rem] font-bold tracking-tight");
            e.boxed("-mx-[0.6rem] min-h-0 flex-1 overflow-y-auto px-[0.6rem] pb-[0.6rem]", |e| {
                e.me().key = "sections".into();
                let find = Act::run(|u| {
                    let s = typing(&u.app, u.app.t("Find a setting"), u.app.t("Part of its name is enough, e.g. adhan, clock, wallpaper"), &u.app.find, |u, v| {
                        u.app.find = v.trim().into();
                        u.dirty = true;
                        if !u.app.find.is_empty() {
                            u.highlight("found:0")
                        }
                    });
                    u.open(s.button("Search"))
                });
                e.button("sec:find", &format!("{SIDE} {}", if q.is_empty() { "text-ink-dim" } else { "bg-ink/10 text-ink" }), find, |e| {
                    e.icon("i:search", "h-[1.5rem] w-[1.5rem]").share = 1.8;
                    e.text(&if q.is_empty() { a.t("Find a setting") } else { format!("“{q}”") }, "truncate");
                });
                for (g, items) in GROUPS {
                    e.text(&a.t(g), "px-[1.2rem] pb-[0.2rem] pt-[1rem] text-[0.85rem] font-bold uppercase tracking-[0.14em] text-ink-faint");
                    for (id, label, icon) in items {
                        let here = a.section == *id && q.is_empty();
                        e.button(&format!("sec:{id}"), &format!("{SIDE} {}", if here { "bg-ink/10 text-ink" } else { "text-ink-dim" }), Act::run(|u| u.into("panel")), |e| {
                            e.me().first = a.section == *id;
                            e.icon(icon, "h-[1.5rem] w-[1.5rem] shrink-0").share = 1.8;
                            e.text(&a.t(label), "truncate");
                            if *id == "updates" && a.told("fresh") == true {
                                e.boxed("ms-auto h-[0.8rem] w-[0.8rem] shrink-0 rounded-full bg-accent", |_| {})
                            }
                        })
                    }
                }
            });
        });
        e.boxed("glass min-w-0 flex-1 overflow-y-auto rounded-[1.8rem] p-[1.2rem]", |e| {
            (e.me().enter, e.me().key) = ("panel".into(), format!("panel:{}", if q.is_empty() { a.section.clone() } else { format!("?{q}") }));
            if q.is_empty() { draw(e, a, l, section(a, l, &a.section).list, "set") } else { found(e, a, l) }
        });
    });
}
/// The settings have a PIN.
pub fn locked(e: &mut Tree, a: &App) {
    e.boxed("flex h-full flex-col items-center justify-center gap-[1.4rem] text-center", |e| {
        e.icon("i:lock", "h-[5rem] w-[5rem] text-accent").share = 1.6;
        e.text(&a.t("The settings are locked"), "text-[2.4rem] font-bold");
        let ask = Act::run(|u| {
            let s = pin(u.app.t("Settings PIN"), String::new(), |u, p| {
                let ok = p == u.app.o.str("lock.pin");
                if ok {
                    u.app.unlocked = true;
                    u.shut();
                    let at = format!("sec:{}", u.app.section);
                    u.highlight(&at)
                }
                ok
            });
            u.open(s)
        });
        e.button("unlock", "focus-row rounded-full bg-accent px-[2.6rem] py-[0.9rem] text-[1.4rem] font-bold text-on-accent", ask, |e| {
            e.me().first = true;
            e.text(&a.t("Enter the PIN"), "");
        });
    });
}

/// Small letters, without what Arabic writes in different ways.
fn plain(s: &str) -> String {
    s.to_lowercase().chars().filter(|c| !('\u{64b}'..='\u{652}').contains(c)).map(|c| match c { 'أ' | 'إ' | 'آ' => 'ا', 'ة' => 'ه', 'ى' => 'ي', '’' => '\'', c => c }).collect()
}
fn found(e: &mut Tree, a: &App, l: &Look) {
    let q = plain(&a.find);
    let words: Vec<&str> = q.split_whitespace().collect();
    let mut hits = vec![];
    for (id, title) in GROUPS.iter().flat_map(|g| g.1).map(|s| (s.0, a.t(s.1))) {
        for r in section(a, l, id).list {
            if r.label.is_empty() || matches!(r.kind, crate::rows::Kind::Title | crate::rows::Kind::Note | crate::rows::Kind::Drawn) {
                continue;
            }
            let n = plain(&r.label);
            let all = format!("{n} {} {}", plain(&r.hint), plain(&title));
            if words.iter().all(|w| all.contains(w)) {
                let s = if !words.iter().all(|w| n.contains(w)) { 1 } else if n.starts_with(words[0]) { 3 } else { 2 };
                hits.push((s, id, title.clone(), r.label, r.hint));
            }
        }
    }
    hits.sort_by_key(|h| -h.0);
    let head = if hits.is_empty() { "No setting matches “{q}”." } else { "Settings matching “{q}”" };
    e.text(&a.o.words.with(head, &[("q", &a.find)]), "px-[1.5rem] pb-[0.6rem] text-[1.1rem] text-ink-dim");
    for (i, (_, id, title, label, hint)) in hits.into_iter().take(30).enumerate() {
        let to = format!("set:{label}");
        let act = Act::run(move |u| {
            (u.app.section, u.app.find, u.dirty) = (id.into(), String::new(), true);
            u.highlight(&to)
        });
        e.button(&format!("found:{i}"), "focus-row flex min-h-[4.4rem] w-full items-center justify-between gap-[2rem] rounded-[1.1rem] px-[1.5rem] py-[0.8rem] text-start", act, |e| {
            e.me().first = i == 0;
            e.boxed("min-w-0", |e| {
                e.text(&label, "text-[1.25rem] font-semibold");
                if !hint.is_empty() {
                    e.text(&hint, "dim-on-focus truncate text-[0.95rem] text-ink-faint");
                }
            });
            e.text(&title, "accent-on-focus shrink-0 text-[1.05rem] font-semibold text-accent");
        })
    }
}

fn section<'a>(a: &'a App, l: &Look, id: &str) -> Rows<'a> {
    let mut r = Rows::new(a);
    let f = match id {
        "appearance" => {
            appearance(&mut r, l);
            return r;
        }
        "home" => home,
        "backgrounds" => backgrounds,
        "screensaver" => screensaver,
        "language" => language,
        "fun" => fun,
        "livetv" => livetv,
        "simple" => simple,
        "apps" => apps,
        "prayer" => prayer,
        "reminders" => reminders,
        "location" => location,
        "sound" => sound,
        "news" => news,
        "phone" => phone,
        "kids" => kids,
        "cameras" => cameras,
        "updates" => updates,
        "system" => system,
        _ => experimental,
    };
    f(&mut r);
    r
}

fn pairs(o: &Store, name: &str) -> Vec<(Value, String)> {
    o.list(name).iter().map(|p| (p[0].clone(), p[1].as_str().unwrap_or("").into())).collect()
}
fn strings(v: &Value) -> Vec<String> {
    v.as_array().into_iter().flatten().filter_map(|x| x.as_str().map(String::from)).collect()
}
fn minutes(r: &Rows, l: &[i64]) -> Vec<(Value, String)> {
    l.iter().map(|n| (json!(n), r.with("{n} min", &[("n", &n.to_string())]))).collect()
}
fn place(r: &Rows, code: &str) -> String {
    land_name(&land(r.o(), code), r.o().words.lang == "ar")
}
/// Puts something into a list of names, or takes it out.
fn flip_in(u: &mut Ui, path: &str, v: &str, or: &[&str]) {
    let now = u.app.o.get(path);
    let mut l = if now.is_array() { strings(now) } else { or.iter().map(|x| x.to_string()).collect() };
    match l.iter().position(|x| x == v) {
        Some(i) => drop(l.remove(i)),
        None => l.push(v.into()),
    }
    u.put(path, json!(l))
}
/// One thing in a list, known by its id.
fn change_in(u: &mut Ui, path: &str, id: &str, f: impl Fn(&mut Value)) {
    let l: Vec<Value> = u.app.o.arr(path).iter().cloned().map(|mut x| {
        if x["id"] == id {
            f(&mut x)
        }
        x
    }).collect();
    u.put(path, json!(l))
}
fn without(u: &mut Ui, path: &str, k: &str, v: &str) {
    let l: Vec<Value> = u.app.o.arr(path).iter().filter(|x| x[k] != v).cloned().collect();
    u.put(path, json!(l))
}
fn and(u: &mut Ui, path: &str, x: Value) {
    let mut l = u.app.o.arr(path).to_vec();
    l.push(x);
    u.put(path, json!(l))
}
pub fn new_id() -> String {
    let mut n = chrono::Utc::now().timestamp_millis();
    let mut s = vec![];
    while n > 0 {
        s.push(b"0123456789abcdefghijklmnopqrstuvwxyz"[(n % 36) as usize]);
        n /= 36;
    }
    s.reverse();
    String::from_utf8(s).unwrap()
}
fn chance(n: usize) -> Vec<u8> {
    let mut b = vec![0; n];
    getrandom::getrandom(&mut b).expect("chance");
    b
}
fn topic() -> String {
    "yousufos-".to_string() + &chance(14).iter().map(|b| b"0123456789abcdefghijklmnopqrstuv"[(b & 31) as usize] as char).collect::<String>()
}
fn new_pin() -> String {
    format!("{:06}", u32::from_le_bytes(chance(4).try_into().unwrap()) % 1_000_000)
}

// ------------------------------------------------------------------- the look
fn appearance(r: &mut Rows, l: &Look) {
    let o = r.o();
    r.title("Layout");
    r.drawn(layouts);
    r.title("Theme");
    let theme = match o.str("theme").as_str() { "amoled" => "onyx".to_string(), x => x.into() };
    let all = o.base["themes"].as_object().into_iter().flatten().map(|(k, v)| (json!(k), text(v, "label"))).collect();
    r.option("Theme", "", &json!(theme), all, |u, v| u.put("theme", v.clone()));
    let mut all = choices(&[("theme", "Match theme")]);
    all.extend(o.base["accents"].as_object().into_iter().flatten().filter(|x| *x.0 != "theme").map(|(k, _)| (json!(k), k[..1].to_uppercase() + &k[1..])));
    all.push((json!("custom"), "Custom".into()));
    r.pick("Accent colour", "", "accent", all, "gold");
    r.title("Cards & background");
    r.percent("Card opacity", "Lower = more see-through glass", "panelOpacity", 5, 100, 5);
    r.slider("Card blur", "Blur behind cards (off in Performance mode)", o.num("blur", 28.0), 0, 48, 4, |n| if n > 0 { format!("{n}px") } else { "Off".into() }, None, |u, v| u.put("blur", v.into()));
    r.percent("Wallpaper dimming", "", "wallDim", 0, 70, 5);
    let hint = match o.str("effects").as_str() { "full" => "Moving wallpapers and blurred pages (needs a good GPU)", "performance" => "No blur at all: smoothest on slower laptops", _ => "Recommended for most TVs" };
    r.pick("Visual effects", hint, "effects", choices(&[("full", "Full"), ("balanced", "Balanced"), ("performance", "Performance")]), "balanced");
    r.title("Text & clock");
    r.pick("Interface font", "", "uiFont", pairs(o, "uiFonts"), "manrope");
    r.pick("Qur'an & hadith font", "", "arabicFont", pairs(o, "arabicFonts"), "amiri");
    r.percent("Interface size", "Scales everything, like zoom", "uiScale", 80, 130, 5);
    r.pick("Clock style", "", "clockWeight", choices(&[(200, "Light"), (400, "Regular"), (700, "Bold")]), 200);
    r.pick("Clock format", "", "clock24", choices(&[(false, "12-hour"), (true, "24-hour")]), false);
    if o.str("accent") == "custom" {
        let c = css(&o.str("customAccent"), l).unwrap_or(0xffc79bff);
        let rgb = [(c >> 16 & 255) as i32, (c >> 8 & 255) as i32, (c & 255) as i32];
        let hsl = to_hsl(rgb);
        fn put(u: &mut Ui, c: [i32; 3]) {
            u.put("customAccent", json!(format!("#{:02x}{:02x}{:02x}", c[0], c[1], c[2])))
        }
        r.title("Custom colour");
        r.drawn(move |e, a, _| wheel(e, a, c, hsl));
        let rainbow = Grad { angle: 90.0, colors: RAINBOW.to_vec(), at: (0..7).map(|i| i as f32 / 6.0).collect(), shape: Shape::Line };
        r.slider("Hue", "", hsl[0] as f64, 0, 359, 5, |n| format!("{n}°"), Some(rainbow), move |u, v| put(u, from_hsl([v as f32, hsl[1], hsl[2]])));
        r.slider("Saturation", "", hsl[1] as f64 * 100.0, 0, 100, 5, |n| format!("{n}%"), None, move |u, v| put(u, from_hsl([hsl[0], v as f32 / 100.0, hsl[2]])));
        r.slider("Brightness", "", hsl[2] as f64 * 100.0, 10, 90, 5, |n| format!("{n}%"), None, move |u, v| put(u, from_hsl([hsl[0], hsl[1], v as f32 / 100.0])));
        for (i, n) in ["Red", "Green", "Blue"].into_iter().enumerate() {
            let with = move |v: i32| {
                let mut c = rgb;
                c[i] = v;
                c
            };
            let full = |v: i32| with(v).iter().fold(0xffu32, |o, x| o << 8 | *x as u32);
            r.slider(n, "", rgb[i] as f64, 0, 255, 5, |n| n.to_string(), Some(Grad::two(90.0, full(0), full(255))), move |u, v| put(u, with(v)));
        }
    }
}
pub const RAINBOW: [u32; 7] = [0xffff0000, 0xffffff00, 0xff00ff00, 0xff00ffff, 0xff0000ff, 0xffff00ff, 0xffff0000];
fn to_hsl(c: [i32; 3]) -> [f32; 3] {
    let [r, g, b] = c.map(|x| x as f32 / 255.0);
    let (hi, lo) = (r.max(g).max(b), r.min(g).min(b));
    let (d, l) = (hi - lo, (hi + lo) / 2.0);
    if d == 0.0 {
        return [0.0, 0.0, l];
    }
    let h = if hi == r { ((g - b) / d).rem_euclid(6.0) } else if hi == g { (b - r) / d + 2.0 } else { (r - g) / d + 4.0 };
    [h * 60.0, d / (1.0 - (2.0 * l - 1.0).abs()), l]
}
fn from_hsl(h: [f32; 3]) -> [i32; 3] {
    let c = (1.0 - (2.0 * h[2] - 1.0).abs()) * h[1];
    [0.0, 8.0, 4.0].map(|n: f32| {
        let k = (n + h[0] / 30.0).rem_euclid(12.0);
        ((h[2] - c / 2.0 * (k - 3.0).min(9.0 - k).clamp(-1.0, 1.0)) * 255.0).round() as i32
    })
}
/// The six looks, drawn small. OK wears one straight away.
fn layouts(e: &mut Tree, a: &App, l: &Look) {
    let now = Some(a.o.str("layout")).filter(|x| !x.is_empty()).unwrap_or("classic".into());
    e.boxed("grid grid-cols-3 gap-[1.2rem] px-[0.8rem] py-[0.6rem]", |e| {
        for x in a.o.list("layouts") {
            let (id, label) = (text(x, "id"), a.t(&text(x, "label")));
            let on = id == now;
            e.button(&format!("set:{label}"), "rounded-[1.2rem] text-start focus:z-10 focus:scale-[1.04]", Act::run(move |u| u.put("layout", json!(id))), |e| {
                e.me().first = on;
                e.boxed(&format!("relative aspect-video overflow-hidden rounded-[1rem] group-focus:ring-[0.25rem] group-focus:ring-ink {}", if on { "ring-[0.18rem] ring-accent" } else { "ring-1 ring-line" }), |e| {
                    e.me().ltr = true;
                    e.me().back = Some(Back::Grad(Grad { angle: 170.0, colors: vec![mix(l.canvas, 0xff3b6ea5, 0.3), l.canvas], at: vec![0.0, 0.75], shape: Shape::Line }));
                    for b in x["draw"].as_array().into_iter().flatten() {
                        let n = |i: usize| b[i].as_f64().unwrap_or(0.0);
                        let c = b[4].as_str().unwrap_or("");
                        let round = if n(5) == 9.0 { "rounded-full".to_string() } else { format!("rounded-[{}rem]", n(5) / 12.0) };
                        e.boxed(&format!("absolute left-[{}%] top-[{}%] w-[{}%] h-[{}%] {round} {}", n(0), n(1), n(2), n(3), if c.starts_with('#') { String::new() } else { format!("bg-{c}") }), |e| {
                            if c.starts_with('#') {
                                e.me().back = css(c, l).map(Back::Color)
                            }
                        })
                    }
                    if on {
                        e.boxed("absolute end-[0.6rem] top-[0.6rem] flex h-[1.9rem] w-[1.9rem] items-center justify-center rounded-full bg-accent text-on-accent", |e| e.icon("i:check", "h-[1.2rem] w-[1.2rem]").share = 3.0)
                    }
                });
                e.text(&label, "mt-[0.6rem] px-[0.3rem] text-[1.2rem] font-bold");
                e.text(&a.t(&text(x, "hint")), "min-h-[2.6rem] px-[0.3rem] text-[0.95rem] leading-snug text-ink-dim");
            })
        }
    })
}
fn wheel(e: &mut Tree, a: &App, c: u32, h: [f32; 3]) {
    let g = (h[0] - 90.0).to_radians();
    let at = [50.0 + h[1] * 46.0 * g.cos(), 50.0 + h[1] * 46.0 * g.sin()];
    e.boxed("flex items-center gap-[2rem] px-[1.5rem] py-[1rem]", |e| {
        e.boxed("relative h-[11rem] w-[11rem] shrink-0 rounded-full", |e| {
            e.me().ltr = true;
            e.me().wheel = true;
            e.boxed(&format!("absolute left-[calc({}%-0.8rem)] top-[calc({}%-0.8rem)] h-[1.6rem] w-[1.6rem] rounded-full border-[0.25rem] border-white shadow-lg", at[0], at[1]), |e| e.me().back = Some(Back::Color(c)));
        });
        e.boxed("", |e| {
            e.boxed("h-[4rem] w-[9rem] rounded-[1rem] shadow-lg", |e| e.me().back = Some(Back::Color(c)));
            e.text(&format!("#{:06x}", c & 0xffffff), "tabular mt-[0.6rem] text-[1.2rem] font-semibold uppercase");
            e.text(&a.t("Use the sliders below"), "text-[0.95rem] text-ink-faint");
        });
    })
}
fn home(r: &mut Rows) {
    let o = r.o();
    let (quran, apps) = (o.on("showQuran", o.str("homeLayout") != "row"), o.on("showApps", o.str("homeLayout") != "quran"));
    let how = || choices(&[("both", "Arabic and English"), ("ar", "Arabic only"), ("en", "English only")]);
    r.title("Home screen");
    r.toggle("Show app cards", if quran && apps { "One large app card (← → to switch) next to the Ayah of the day" } else { "Your pinned apps" }, apps, |u, v| u.put("showApps", v.into())).first();
    r.toggle("Show the Ayah of the day", "Qur'an verse with translation and tafsir", quran, |u, v| u.put("showQuran", v.into()));
    if quran {
        r.pick("Ayah of the day: text", "", "quranCardText", how(), "both");
    }
    r.flip("Show today's hadith", "A short authentic hadith that changes daily", "showHadith", true);
    if o.on("showHadith", true) {
        r.pick("Today's hadith: text", "", "hadithCardText", how(), "both");
    }
    r.flip("Show news ticker", "", "news.enabled", true);
    r.flip("Show weather", "Today's temperature for your location, under the clock", "showWeather", true);
}
fn world(r: &Rows) -> String {
    let c = place(r, &r.o().str("location.country"));
    let city = Some(r.o().str("location.city")).filter(|x| !x.is_empty()).unwrap_or(c.clone());
    r.with("Photos of {place} and the rest of {country} from Wikimedia Commons, changing through the day (needs internet)", &[("place", &city), ("country", &c)])
}
fn from(o: &Store) -> String {
    let s = o.str("backgrounds.source");
    if !s.is_empty() { s } else if o.str("backgrounds.collection") == "custom" { "custom".into() } else if o.on("backgrounds.local", false) { "local".into() } else { "builtin".into() }
}
fn come_from(u: &mut Ui, v: &str) {
    u.put("backgrounds.source", v.into());
    u.put("backgrounds.local", (v == "local").into())
}
fn backgrounds(r: &mut Rows) {
    let o = r.o();
    let f = from(o);
    let photos = || Some(strings(&o.base["photoCountries"]));
    let mine = move |o: &Store| Some(o.str("backgrounds.country")).filter(|x| !x.is_empty()).unwrap_or(o.str("location.country"));
    let hint = match f.as_str() {
        "local" => world(r),
        "builtin" => "The built-in 4K photos of the UAE (no internet needed)".into(),
        "world" => "Photos from around the world, a new mix every day (needs internet)".into(),
        "country" => "Photos of the country you choose (needs internet)".into(),
        "countries" => "Photos of the countries you choose, mixed (needs internet)".into(),
        _ => String::from("Your own photos, from the folder below"),
    };
    r.title("Wallpapers");
    let all = choices(&[("local", "Your country"), ("builtin", "UAE collection"), ("world", "Around the world"), ("country", "A country"), ("countries", "Several countries"), ("custom", "Your own images")]);
    r.option("Wallpapers from", &hint, &json!(f), all, |u, v| come_from(u, v.as_str().unwrap_or(""))).first();
    if f == "local" {
        let how = r.t(if o.str("location.mode") == "auto" { "detected automatically" } else { "chosen by you" });
        r.note(&r.with("Your country comes from Settings → Location ({how}). Change it there to see another one.", &[("how", &how)]));
    }
    if f == "country" {
        let l = photos();
        r.action("Country", &place(r, &mine(o)), "i:globe", move |u| {
            let s = lands(u.app.t("Choose a country for the wallpapers"), l.clone(), false, move |a| vec![mine(&a.o)], |u, c| u.put("backgrounds.country", c["code"].clone()));
            u.open(s)
        });
    }
    if f == "countries" {
        let l = photos();
        let now = strings(o.get("backgrounds.countries")).iter().map(|c| place(r, c)).collect::<Vec<_>>().join(" · ");
        r.action("Countries", if now.is_empty() { "None chosen yet: photos from around the world" } else { &now }, "i:globe", move |u| {
            let s = lands(u.app.t("Choose countries for the wallpapers"), l.clone(), true, |a| strings(a.o.get("backgrounds.countries")), |u, c| flip_in(u, "backgrounds.countries", &text(c, "code"), &[]));
            u.open(s)
        });
    }
    if f == "builtin" || f == "local" {
        let now = match o.str("backgrounds.collection").as_str() { "custom" | "" => "all".to_string(), x => x.into() };
        r.option("Collection", if f == "local" { "Used when your country's photos can't be loaded" } else { "" }, &json!(now), pairs(o, "collections").into_iter().filter(|x| x.0 != "custom").collect(), |u, v| u.put("backgrounds.collection", v.clone()));
    }
    let every = [30, 60, 120, 300, 600].iter().map(|n| (json!(n), if *n < 60 { r.with("{n} sec", &[("n", &n.to_string())]) } else { r.with("{n} min", &[("n", &(n / 60).to_string())]) })).collect();
    r.pick("Change every", "", "backgrounds.interval", every, 60);
    if f == "custom" || f == "builtin" {
        let d = Some(o.str("backgrounds.customDir")).filter(|x| !x.is_empty()).unwrap_or("~/Pictures/YousufOS".into());
        let d = if let Some(n) = r.a.told("images").as_i64() { format!("{d} · {}", r.with("{n} found", &[("n", &n.to_string())])) } else { d };
        r.action("Custom images folder", &d, "i:refresh-cw", |u| u.ask("action:rescanImages", Value::Null, |u, n| {
            let m = u.app.o.words.with("Found {n} custom images", &[("n", &n.to_string())]);
            u.toast(m)
        }));
    }
    r.note("Night photos (file names containing “night”) are shown after Maghrib, daytime photos after sunrise.");
}
fn screensaver(r: &mut Rows) {
    let o = r.o();
    r.title("Screensaver");
    let mut all = minutes(r, &[1, 2, 5, 10, 15, 30]);
    all.extend(choices(&[(60, "1 hour"), (0, "Never")]));
    r.pick("Start after", "", "screensaver.timeout", all, 5).first();
    r.pick("Style", "", "screensaver.mode", choices(&[("clock", "Clock"), ("prayer", "Prayer Focus"), ("photos", "UAE Photography")]), "clock");
    r.does("Preview", "Press any key to exit", "i:play", "action:previewScreensaver");
    r.note("OLED protection is always on: the screensaver content drifts slightly every minute.");
    r.title("Morning screen");
    r.flip("Morning screen", "Once a day: the date, weather, today's prayer times and a hadith", "morning.enabled", false);
    if o.on("morning.enabled", false) {
        r.pick("Time", "", "morning.time", halves(4 * 60, 23 * 30), "07:00");
        let days: Vec<i64> = o.arr("morning.days").iter().filter_map(|x| x.as_i64()).collect();
        let now = if days == [1, 2, 3, 4, 5] { "week" } else if days == [0, 1, 2, 3, 4] { "uae" } else { "all" };
        r.option("Days", "", &json!(now), choices(&[("all", "Every day"), ("uae", "Sunday – Thursday"), ("week", "Monday – Friday")]), |u, v| {
            u.put("morning.days", match v.as_str() { Some("week") => json!([1, 2, 3, 4, 5]), Some("uae") => json!([0, 1, 2, 3, 4]), _ => json!([0, 1, 2, 3, 4, 5, 6]) })
        });
        r.pick("Stays for", "", "morning.minutes", minutes(r, &[5, 10, 20, 30, 60]), 10);
        r.flip("Gentle chime", "", "morning.chime", true);
        r.does("Show it now", "", "i:sunrise", "action:previewMorning");
    }
}
/// Every half hour from … to …, in minutes.
fn halves(a: i32, b: i32) -> Vec<(Value, String)> {
    (a..=b).step_by(30).map(|m| format!("{:02}:{:02}", m / 60, m % 60)).map(|x| (json!(x), x)).collect()
}
fn language(r: &mut Rows) {
    r.title("Language");
    let all = r.o().list("languages").iter().map(|x| (x["code"].clone(), text(x, "name"))).collect();
    r.pick("Language", "Interface language · لغة الواجهة", "language", all, "en").first();
    r.note("Arabic, Urdu and Persian switch the whole screen to right-to-left. Qur'an and hadith always show in Arabic with an English translation.");
}
fn fun(r: &mut Rows) {
    let o = r.o();
    let pet = o.str("fun.pet");
    r.title("The home screen");
    r.flip("A living sky", "A drawn wallpaper that follows the sun, the moon and the weather", "fun.sky", false).first();
    r.pick("A little friend on the home screen", "It sleeps at night and wears a hat on birthdays. OK pokes it", "fun.pet", choices(&[("off", "Nobody"), ("falcon", "A falcon"), ("oryx", "An oryx")]), "off");
    if !matches!(pet.as_str(), "" | "off") {
        let name = Some(o.str("fun.petName")).filter(|x| !x.is_empty()).unwrap_or(if pet == "oryx" { "Reem" } else { "Saqr" }.into());
        r.action("Its name", &name, "i:pencil", |u| u.type_in("Its name", "", "fun.petName", |v| v.trim().chars().take(20).collect()));
    }
    r.title("When the TV turns on");
    r.flip("A welcome when the TV turns on", "A short animation with a tune, different on Eid, National Day and birthdays. Silent at night", "fun.intro", false);
    r.does("Show it now", "", "i:play", "event:yos-intro");
    r.title("Together");
    r.flip("Reactions from phones", "Emoji from the phone panel float up over what you're watching", "fun.reactions", true);
    r.flip("Badges", "Silly things to earn. What's counted stays on this TV", "fun.badges", true);
    r.action("See the badges", "", "i:award", |u| u.ask("event:yos-fun", json!("badges"), |_, _| {}));
    r.action("Your family's year", "The year so far, as a short story", "i:calendar-heart", |u| u.ask("event:yos-fun", json!("story"), |_, _| {}));
    r.note("Psst: some four-digit numbers do something on the home screen.");
}

// --------------------------------------------------------------- TV and apps
fn kinds(r: &Rows) -> Vec<String> {
    let mut l: Vec<String> = r.o().list("satCategories").iter().map(|x| x[1].as_str().unwrap_or("").into()).collect();
    l.extend(strings(&r.o().base["typeOrder"]));
    let mut seen = std::collections::HashSet::new();
    l.retain(|x| x != "Other" && x != "General" && seen.insert(x.clone()));
    l
}
fn livetv(r: &mut Rows) {
    let o = r.o();
    let (hold, by, player) = (o.str("iptv.holdOk"), o.str("iptv.groupBy"), o.str("iptv.player"));
    r.title("Live TV");
    let hint = match player.as_str() { "builtin" => "Only the built-in player", "mpv" => "mpv plays almost every stream (installed with YousufOS)", _ => "The built-in player first; if a channel won't play, mpv takes over" };
    r.pick("Player", hint, "iptv.player", choices(&[("auto", "Automatic"), ("builtin", "Built-in"), ("mpv", "mpv")]), "auto").first();
    r.pick("Y on a channel", if hold == "menu" { "A quick menu: play, favourite, small window or record" } else { "Adds it to Favourites (or removes it)" }, "iptv.holdOk", choices(&[("fav", "Favourite"), ("menu", "Quick menu")]), "fav");
    r.pick("Sort the channel lists by", match by.as_str() { "country" => "Country", "language" => "Language", _ => "Kind of channel: News, Religious, Kids, Movies, Music…" }, "iptv.groupBy", choices(&[("type", "Type"), ("country", "Country"), ("language", "Language")]), "type");
    r.title("Tidy up the channels");
    r.flip("Remove test channels", "Anything called TEST, Test 1, تجريبي and the like", "iptv.noTest", true);
    let n = o.arr("iptv.hiddenChannels").len();
    let hint = if n > 0 { r.with("{n} channels: press to bring them back", &[("n", &n.to_string())]) } else { "None".into() };
    r.action("Hidden channels", &hint, "i:eye-off", |u| {
        let s = lines(&u.app.t("Hidden channels"), &u.app.t("OK on a channel brings it back"), "Close", |r| {
            let mine = r.o().arr("iptv.hiddenChannels");
            if mine.is_empty() {
                r.note("No hidden channels.")
            }
            if mine.len() > 1 {
                r.action("Bring all of them back", "", "i:rotate-ccw", |u| u.put("iptv.hiddenChannels", json!([]))).sure().first();
            }
            for h in mine {
                let k = text(h, "key");
                r.action(&text(h, "name"), "Hidden by you", "i:rotate-ccw", move |u| without(u, "iptv.hiddenChannels", "key", &k));
            }
        });
        u.open(s)
    });
    // One's own categories.
    r.title("My categories");
    for c in o.arr("iptv.custom") {
        let id = text(c, "id");
        r.action(&text(c, "name"), &about(r, c), "i:pencil", move |u| category(u, &id));
    }
    r.action("New category", "For example “Grandma”: Egypt + series, or channels you pick one by one", "i:folder-plus", |u| {
        let s = typing(&u.app, u.app.t("Name of the category"), String::new(), "", |u, v| {
            if !v.trim().is_empty() {
                let id = new_id();
                and(u, "iptv.custom", json!({ "id": id, "name": v.trim(), "types": [], "countries": [], "channels": [] }));
                category(u, &id)
            }
        });
        u.open(s)
    });
    r.title("Categories in Live TV");
    let y = r.t("Y");
    r.note(&r.with("Turn off what you don't want to see. In Live TV, {key} on a category hides it too.", &[("key", &y)]));
    let hidden = strings(o.get("iptv.hidden"));
    let mut all: Vec<(String, String)> = strings(&o.base["typeOrder"]).into_iter().map(|l| (l.to_lowercase(), l)).collect();
    for k in &hidden {
        if all.iter().all(|x| x.0 != *k) {
            let name = if k.len() == 2 { place(r, k) } else { String::new() };
            all.push((k.clone(), if name.is_empty() { k.chars().take(1).collect::<String>().to_uppercase() + &k.chars().skip(1).collect::<String>() } else { name }))
        }
    }
    for (k, l) in all {
        r.toggle(&l, "", !hidden.contains(&k), move |u, _| flip_in(u, "iptv.hidden", &k, &[]));
    }
    r.title("Regions in your channel lists");
    let some = strings(&o.base["someRegions"]);
    let on = Some(o.get("iptv.regions")).filter(|v| v.is_array()).map_or(some, strings);
    for x in o.list("regions") {
        let id = text(x, "id");
        let hint = match SAMPLE.iter().find(|s| s.0 == id) {
            Some((_, l)) => l.iter().map(|c| place(r, c)).collect::<Vec<_>>().join(", ") + "…",
            None => r.t(if id == "intl" { "Channels made for the whole world" } else { "Everywhere else" }),
        };
        let has = on.contains(&id);
        r.toggle(&text(x, "label"), &hint, has, move |u, _| flip_in(u, "iptv.regions", &id, &["gulf", "levant", "nafrica", "intl", "uk_us"]));
    }
    r.note("“Official channels” are the broadcasters' own live streams. Other lists are free streams collected by iptv-org; some are blocked outside their home country.");
    r.note("Add your own playlists in config.json under iptv.playlists, e.g. [{ \"label\": \"My list\", \"url\": \"https://…/list.m3u\" }].");
    // Through a computer in another country.
    let (url, when) = (o.str("iptv.proxy.url"), o.str("iptv.proxy.when"));
    let proxy = a_str(r.a.told("proxy"));
    r.title("Through another country (Tailscale)");
    let hint = if url.is_empty() { "Not set up yet: add the address of the computer first (see docs/live-tv-proxy.md)".into() } else if proxy.is_empty() { "Off".into() } else { r.with("On now: Live TV goes through {url}", &[("url", &proxy)]) };
    r.pick("Use it", &hint, "iptv.proxy.when", choices(&[("off", "Off"), ("auto", "Automatic"), ("always", "Always")]), "off");
    r.action("Computer's address", if url.is_empty() { "Its Tailscale address and port, e.g. 100.101.102.103:8888" } else { &url }, "i:pencil", |u| u.type_in("Computer's address", "Its Tailscale address and port, e.g. 100.101.102.103:8888", "iptv.proxy.url", |v| v.trim().into()));
    if when == "auto" {
        fn at(o: &Store) -> Vec<String> {
            Some(strings(o.get("iptv.proxy.countries"))).filter(|l| !l.is_empty()).unwrap_or(vec!["AE".into()])
        }
        r.action("Only in", &at(o).iter().map(|c| place(r, c)).collect::<Vec<_>>().join(" · "), "i:globe", |u| {
            let s = lands(u.app.t("Use it while the TV is in"), None, true, |a| at(&a.o), |u, c| flip_in(u, "iptv.proxy.countries", &text(c, "code"), &["AE"]));
            u.open(s)
        });
    }
    r.note("For channels that only play in another country: Live TV (and its small window and recordings) goes through a computer there, over Tailscale. Everything else stays direct. Check the local rules before using it.");
    r.title("Small window (picture-in-picture)");
    r.pick("Corner", "", "pip.corner", choices(&[("br", "Bottom right"), ("bl", "Bottom left"), ("tr", "Top right"), ("tl", "Top left")]), "br");
    r.pick("Size", "", "pip.size", choices(&[(400, "Small"), (480, "Medium"), (640, "Large")]), 480);
    r.flip("Start it muted", "", "pip.muted", false);
}
const SAMPLE: [(&str, &[&str]); 10] = [
    ("gulf", &["ae", "sa", "kw", "qa", "bh"]), ("levant", &["jo", "lb", "sy", "iq", "ps"]), ("nafrica", &["eg", "ly", "tn", "dz", "ma"]), ("uk_us", &["gb", "us", "ca", "ie"]), ("europe", &["fr", "de", "it", "es", "pt"]),
    ("sasia", &["in", "pk", "bd", "lk", "np"]), ("asia", &["cn", "jp", "kr", "kp", "tw"]), ("africa", &["ng", "ke", "za"]), ("latam", &["mx", "br", "ar", "cl", "co"]), ("oceania", &["au", "nz", "fj", "pg", "ws"]),
];
fn a_str(v: &Value) -> String {
    v.as_str().unwrap_or("").into()
}
fn about(r: &Rows, c: &Value) -> String {
    let mut l: Vec<String> = strings(&c["types"]).iter().map(|x| r.t(x)).collect();
    l.extend(strings(&c["countries"]).iter().map(|x| place(r, x)));
    if let Some(n) = c["channels"].as_array().map(|x| x.len()).filter(|n| *n > 0) {
        l.push(r.with("{n} channels", &[("n", &n.to_string())]))
    }
    if l.is_empty() { "Empty: press to choose what goes in it".into() } else { l.join(" · ") }
}
fn category(u: &mut Ui, id: &str) {
    fn my(o: &Store, id: &str) -> Value {
        o.arr("iptv.custom").iter().find(|c| c["id"] == id).cloned().unwrap_or(json!({}))
    }
    fn turn(u: &mut Ui, id: &str, k: &str, v: &str) {
        change_in(u, "iptv.custom", id, |c| {
            let mut l = strings(&c[k]);
            match l.iter().position(|x| x == v) {
                Some(i) => drop(l.remove(i)),
                None => l.push(v.into()),
            }
            c[k] = json!(l)
        })
    }
    let id = id.to_string();
    let s = lines(&text(&my(&u.app.o, &id), "name"), &u.app.t("Channels that are any of these kinds, from any of these countries"), "Done", move |r| {
        let c = my(r.o(), &id);
        let i = id.clone();
        let name = text(&c, "name");
        r.action("Name", &name, "i:pencil", move |u| {
            let i = i.clone();
            let s = typing(&u.app, u.app.t("Name of the category"), String::new(), &text(&my(&u.app.o, &i), "name"), move |u, v| {
                if !v.trim().is_empty() {
                    change_in(u, "iptv.custom", &i, |c| c["name"] = json!(v.trim()))
                }
            });
            u.open(s)
        }).first();
        let l = strings(&c["countries"]).iter().map(|x| place(r, x)).collect::<Vec<_>>().join(", ");
        let i = id.clone();
        r.action("Countries", if l.is_empty() { "Any country" } else { &l }, "i:globe", move |u| {
            let (i, j) = (i.clone(), i.clone());
            let s = lands(u.app.t("Countries"), None, true, move |a| strings(&my(&a.o, &i)["countries"]).iter().map(|x| x.to_uppercase()).collect(), move |u, c| turn(u, &j, "countries", &text(c, "code").to_lowercase()));
            u.open(s)
        });
        r.title("Kinds of channel");
        let has = strings(&c["types"]);
        for k in kinds(r) {
            let (i, x) = (id.clone(), k.clone());
            r.toggle(&k, "", has.contains(&k), move |u, _| turn(u, &i, "types", &x));
        }
        r.title("Chosen channels");
        for x in c["channels"].as_array().into_iter().flatten() {
            let (i, k) = (id.clone(), text(x, "key"));
            r.action(&x["ch"]["name"].as_str().map_or(k.clone(), String::from), "Press to take it out", "i:x", move |u| {
                change_in(u, "iptv.custom", &i, |c| c["channels"] = c["channels"].as_array().into_iter().flatten().filter(|x| x["key"] != k.as_str()).cloned().collect())
            });
        }
        let i = id.clone();
        r.action("Delete this category", "", "i:trash-2", move |u| {
            u.shut();
            without(u, "iptv.custom", "id", &i)
        }).danger();
    });
    u.open(s)
}
fn simple(r: &mut Rows) {
    let o = r.o();
    let now = Some(o.get("simple.tiles")).filter(|v| v.is_array()).map_or(vec!["tv:news".into(), "app:youtube".into(), "tv:quran".into()], strings);
    let (tv, app) = (r.t("TV"), r.t("App"));
    let mut all: Vec<(Value, String)> = vec![(json!(""), "Nothing".into())];
    let mut kinds: Vec<(String, String)> = vec![("all".into(), "All channels".into()), ("fav".into(), "My channels".into())];
    kinds.extend(o.list("satCategories").iter().filter(|x| x[0] != "other").map(|x| (a_str(&x[0]), if x[0] == "quran" { "Qur'an channels".into() } else { a_str(&x[1]) })));
    all.extend(kinds.iter().map(|(k, l)| (json!(format!("tv:{k}")), format!("{tv}: {}", r.t(l)))));
    all.extend(o.arr("iptv.custom").iter().map(|c| (json!(format!("tv:my:{}", text(c, "id"))), format!("{tv}: {}", text(c, "name")))));
    all.extend(choices(&[("help:call", "Report a bug"), ("page:quran", "Read the Qur'an"), ("page:prayer", "Prayer times")]));
    all.extend(r.a.apps().iter().map(|p| (json!(format!("app:{}", text(p, "id"))), format!("{app}: {}", text(p, "name")))));
    r.title("Simple mode");
    r.flip("Simple mode", "A home screen with a few big buttons, and nothing else", "simple.active", false).first();
    r.title("The big buttons");
    for i in 0..6 {
        let v = json!(now.get(i).cloned().unwrap_or_default());
        let was = now.clone();
        let label = r.with("Button {n}", &[("n", &(i + 1).to_string())]);
        r.option(&label, "", &v, all.clone(), move |u, v| {
            let l: Vec<Value> = (0..6).map(|j| if i == j { v.clone() } else { json!(was.get(j).cloned().unwrap_or_default()) }).collect();
            u.put("simple.tiles", json!(l))
        });
    }
    let first = o.str("simple.start") != "last";
    r.pick("TV buttons start with", if first { "Always the first channel in the list" } else { "The channel that was on last time" }, "simple.start", choices(&[("first", "First channel"), ("last", "Last channel")]), "first");
    r.note("To leave Simple mode, press that button again, or hold OK on “Full menu” at the bottom of the screen. “My channels” are your Live TV favourites.");
}
fn address(o: &Store, id: &str) -> String {
    let own = a_str(&o.get("appUrls")[id]);
    if own.is_empty() { o.list("apps").iter().find(|a| a["id"] == id).map_or(String::new(), |a| text(a, "url")) } else { own }
}
fn apps(r: &mut Rows) {
    fn edit(u: &mut Ui, id: &'static str, port: &'static str, title: &str, hint: &str) {
        let s = typing(&u.app, u.app.t(title), u.app.t(hint), &address(&u.app.o, id), move |u, v| {
            let mut v = v.trim().trim_end_matches('/').to_string();
            if !v.is_empty() && !v.to_lowercase().starts_with("http://") && !v.to_lowercase().starts_with("https://") {
                v = format!("http://{v}")
            }
            if let Some((way, rest)) = v.clone().split_once("://") {
                let (host, path) = rest.split_once('/').map_or((rest, String::new()), |(h, p)| (h, format!("/{p}")));
                if !host.rsplit(':').next().is_some_and(|p| host.contains(':') && p.parse::<u16>().is_ok()) {
                    v = format!("{way}://{host}:{port}{path}")
                }
            }
            let mut all = change(u.app.o.get("appUrls"), id, v.clone());
            if v.is_empty() {
                all.as_object_mut().unwrap().remove(id);
            }
            u.put("appUrls", all);
            let m = if v.is_empty() { u.app.t("Back to the default address") } else { u.app.o.words.with("Saved: {url}", &[("url", &v)]) };
            u.toast(m)
        });
        u.open(s.web(port))
    }
    let o = r.o();
    let chrome = o.str("appView.mode") == "chrome";
    r.title("Opening apps");
    r.pick("Open apps", if chrome { "Every app opens in Google Chrome" } else { "Inside YousufOS, no extra windows. Netflix, Shahid and other protected services always use Chrome" }, "appView.mode", choices(&[("auto", "Inside YousufOS"), ("chrome", "Always in Chrome")]), "auto").first();
    r.note("Cookie pop-ups are accepted automatically and links stay in the same screen. If an app doesn't work well inside YousufOS, set it to Chrome below (or press Y on its tile).");
    r.flip("On-screen keyboard in apps", "Opens when the controller selects a text box (X also opens it)", "osk", true);
    r.flip("Remote navigation in apps", "The D-pad and remote arrows jump between buttons, posters and links on web apps like Netflix, with a highlight. The left stick still moves a pointer.", "dpad", true);
    r.title("Servers on your network");
    r.action("Jellyfin server", &address(o, "jellyfin"), "i:pencil", |u| edit(u, "jellyfin", "8096", "Jellyfin server", "The address of the PC running Jellyfin, e.g. 192.168.1.20 (Jellyfin on that PC: Dashboard → Networking)"));
    r.flip("YousufOS Jellyfin app", "Jellyfin in the YousufOS style, made for the remote and controller. Off: Jellyfin's own web page (Y on the tile also opens it).", "jellyfin.native", true);
    let auth = o.get("jellyfin.auth");
    if !auth.is_null() {
        r.action("Sign out of Jellyfin", &r.with("Signed in as {name}", &[("name", auth["userName"].as_str().unwrap_or("?"))]), "i:log-out", |u| u.put("jellyfin.auth", Value::Null));
    }
    r.action("Home Assistant address", &address(o, "homeassistant"), "i:pencil", |u| edit(u, "homeassistant", "8123", "Home Assistant address", "e.g. homeassistant.local or 192.168.1.30"));
    if !chrome {
        r.title("Per app");
        let out = strings(o.get("appView.chromeApps"));
        for p in r.a.apps() {
            if p["drm"] != true && p["chrome"] != true {
                let id = text(p, "id");
                let x = out.contains(&id);
                r.toggle(&text(p, "name"), if x { "Opens in Chrome" } else { "Opens inside YousufOS" }, !x, move |u, _| flip_in(u, "appView.chromeApps", &id, &[]));
            }
        }
    }
}

// ------------------------------------------------------ prayer and reminders
fn prayer(r: &mut Rows) {
    let o = r.o();
    r.title("Calculation");
    r.pick("Calculation method", "", "prayer.method", pairs(o, "methods"), "uae").first();
    r.pick("Asr time", "", "prayer.madhab", choices(&[("shafi", "Standard"), ("hanafi", "Hanafi")]), "shafi");
    let days = (-2..=2).map(|n: i32| (json!(n), if n == 0 { r.t("None") } else { r.with("{n} day", &[("n", &format!("{n:+}"))]) })).collect();
    r.pick("Hijri date adjustment", "Match local moon sighting", "prayer.hijriOffset", days, 0);
    r.title("Adhan");
    r.flip("Play Adhan at prayer times", "", "adhan.enabled", true);
    let hint = match o.str("adhan.voice").as_str() {
        "makkah" => "Masjid al-Haram, Makkah".into(),
        "madinah" => "Masjid an-Nabawi, Madinah".into(),
        "mishary" => "Sheikh Mishary Rashid Alafasy".into(),
        "dubai" => "Sheikh Abdulrahman Al Hindi".into(),
        "sheikhzayed" => "Plays ~/Music/Adhan/sheikhzayed.mp3. Until you add it, the Dubai adhan plays".into(),
        _ => Some(o.str("adhan.customPath")).filter(|x| !x.is_empty()).unwrap_or("Set adhan.customPath in config.json".into()),
    };
    r.pick("Adhan voice", &hint, "adhan.voice", choices(&[("makkah", "Makkah"), ("madinah", "Madinah"), ("sheikhzayed", "Sheikh Zayed Mosque"), ("dubai", "Dubai"), ("mishary", "Mishary Alafasy"), ("custom", "Custom")]), "makkah");
    r.slider("Volume", "", o.num("adhan.volume", 0.8) * 100.0, 0, 100, 5, |n| format!("{n}%"), None, |u, v| u.put("adhan.volume", json!(v as f64 / 100.0)));
    r.flip("Pause other media during Adhan", "Pauses YouTube, Netflix etc. and brings YousufOS to the front", "adhan.muteMedia", true);
    r.flip("Carry on watching after the Adhan", "The same video continues from where it paused", "adhan.resumeMedia", true);
    r.flip("Dua after the Adhan", "اللهم رب هذه الدعوة التامة… shown and read aloud when the Adhan ends", "adhan.dua", true);
    if o.on("adhan.dua", true) {
        let v = Some(o.str("adhan.duaVoice")).filter(|x| !x.is_empty()).unwrap_or("kareem".into());
        let more: Vec<(Value, String)> = r.a.told("voices").as_array().into_iter().flatten().map(|x| (x["id"].clone(), text(x, "label"))).collect();
        let hint = if more.is_empty() { "Built-in voices (this device has no Arabic voice of its own)" } else { "Built-in voices, or this device's own Arabic voices" };
        let mut all = pairs(o, "duaVoices");
        all.extend(more);
        if v != "off" && all.iter().all(|x| x.0 != v.as_str()) {
            all.push((json!(v), "Device voice (not found)".into()))
        }
        all.push((json!("off"), "Text only (no voice)".into()));
        r.option("Dua voice", hint, &json!(v), all, |u, v| u.put("adhan.duaVoice", v.clone()));
        r.pick("How long the dua stays", "After the voice has finished", "adhan.duaStay", choices(&[(5, "5 seconds"), (10, "10 seconds"), (20, "20 seconds"), (30, "30 seconds"), (60, "1 minute"), (120, "2 minutes"), (300, "5 minutes"), (0, "Until someone presses OK")]), 5);
        r.action("Hear the dua", "Plays it now with this voice", "i:play", move |u| u.ask("dua", json!(if v == "off" { "kareem" } else { &v }), |_, _| {}));
    }
    r.flip("Special Fajr Adhan", "Mishary Alafasy, maqam Hijaz, with “prayer is better than sleep”", "adhan.useFajrFile", true);
    r.does("Test Adhan", "Shows the fullscreen notification now", "i:play", "action:testAdhan");
    r.title("Ramadan · رمضان");
    r.pick("Ramadan mode", match o.str("ramadan.mode").as_str() { "on" => "On now, even outside Ramadan (to try it)", "off" => "Off", _ => "Turns on by itself when Ramadan begins" }, "ramadan.mode", choices(&[("auto", "Automatic"), ("on", "On"), ("off", "Off")]), "auto");
    r.flip("Suhoor alarm", "A chime and a message on the TV (and your phones) before Fajr", "ramadan.suhoorAlarm", true);
    if o.on("ramadan.suhoorAlarm", true) {
        r.pick("Before Fajr", "", "ramadan.suhoorMinutes", minutes(r, &[15, 20, 30, 45, 60, 90]), 30);
    }
    r.flip("Dua for breaking the fast at Maghrib", "", "ramadan.iftarDua", true);
    r.flip("Laylat al-Qadr reminders", "On the odd nights of the last ten, after Isha", "ramadan.qadr", true);
    r.flip("Suhoor and iftar on my phones", "Needs phone notifications (Settings → Phone & Remote)", "ramadan.notify", true);
    r.does("Preview the suhoor alarm", "", "i:bell-ring", "action:previewSuhoor");
    r.does("Preview the iftar screen", "", "i:moon", "action:previewIftar");
    r.note("Ramadan mode adds suhoor and iftar times to Home, and Taraweeh and Qur'an khatm trackers to the Prayer page.");
}
fn every(r: &Rows, l: &[i64]) -> Vec<(Value, String)> {
    l.iter().map(|n| (json!(n), if *n < 60 { r.with("Every {n} min", &[("n", &n.to_string())]) } else { r.with("Every {n} hr", &[("n", &(*n as f64 / 60.0).to_string())]) })).collect()
}
/// The name of a weekday (0: Sunday).
fn day(r: &Rows, d: i64, short: bool) -> String {
    a_str(&r.o().base["dates"][&r.o().words.lang][if short { "EEEdMMMyyyy" } else { "EEEEMMMMd" }]["w"][d as usize])
}
fn hm(s: &str) -> (i64, i64) {
    s.split_once(':').map_or((8, 0), |(h, m)| (h.parse().unwrap_or(8), m.parse().unwrap_or(0)))
}
fn clock(r: &Rows, h: i64, m: i64) -> String {
    use chrono::TimeZone;
    r.a.time(&chrono::Local.with_ymd_and_hms(2026, 1, 1, h.clamp(0, 23) as u32, m.clamp(0, 59) as u32, 0).unwrap())
}
fn days_of(n: &Value) -> Vec<i64> {
    n["days"].as_array().map_or((0..7).collect(), |l| l.iter().filter_map(|x| x.as_i64()).collect())
}
fn reminders(r: &mut Rows) {
    let o = r.o();
    r.title("Reminders at a set time");
    for n in o.arr("notes.list") {
        let d = days_of(n);
        let once = text(n, "date");
        let when = if n["on"] == false {
            r.t("Off")
        } else if let Ok(x) = chrono::NaiveDate::parse_from_str(&once, "%Y-%m-%d") {
            use chrono::TimeZone;
            chrono::Local.from_local_datetime(&x.and_hms_opt(12, 0, 0).unwrap()).earliest().map_or(once, |x| o.words.date(&x, "EEEEMMMMd"))
        } else if d.len() == 7 {
            r.t("Every day")
        } else if d.is_empty() {
            r.t("No days")
        } else {
            d.iter().map(|x| day(r, *x, true)).collect::<Vec<_>>().join(", ")
        };
        let ((h, m), id) = (hm(&text(n, "time")), text(n, "id"));
        r.action(&format!("{} · {}", clock(r, h, m), r.t(&text(n, "text"))), &when, "i:pencil", move |u| reminder(u, &id));
    }
    r.action("New reminder", "A big message with a sound, for medicine or anything else. The channel pauses until someone presses OK", "i:bell-plus", |u| {
        let id = new_id();
        let t = u.app.o.base["noteTexts"][0].clone();
        and(u, "notes.list", json!({ "id": id, "text": t, "time": "08:00", "days": [0, 1, 2, 3, 4, 5, 6], "sound": true, "on": true }));
        reminder(u, &id)
    }).first();
    r.title("Istighfar · أستغفر الله");
    r.flip("Istighfar reminders", "A gentle reminder now and then to say Astaghfirullah", "reminders.istighfar", false);
    r.pick("How often", "", "reminders.istighfarEvery", every(r, &[5, 10, 15, 20, 30, 45, 60, 90, 120, 180]), 60);
    r.flip("Quiet at night", "None from an hour after Isha until Fajr", "reminders.quietAtNight", true);
    r.flip("Soft chime", "", "reminders.chime", false);
    r.does("Preview reminder", "", "i:play", "action:previewIstighfar");
    r.title("Eid takbir · تكبيرات العيد");
    r.flip("Eid takbir", "Eve of Eid al-Fitr until Dhuhr · Day of Arafah until Asr on 13 Dhul-Hijjah", "reminders.takbir", false);
    r.pick("How often", "", "reminders.takbirEvery", every(r, &[5, 10, 15, 20, 30, 45, 60, 120]), 30);
    r.flip("Play takbir audio", "Sheikh Ali Mullah, Masjid al-Haram", "reminders.takbirSound", true);
    r.does("Preview takbir", "", "i:play", "action:previewTakbir");
    r.note("Istighfar and takbir reminders never interrupt an open app or the Adhan.");
}
fn reminder(u: &mut Ui, id: &str) {
    let id = id.to_string();
    let s = lines(&u.app.t("Reminder"), "", "Done", move |r| {
        let n = r.o().arr("notes.list").iter().find(|n| n["id"] == id.as_str()).cloned().unwrap_or(json!({}));
        let now = text(&n, "text");
        let mut texts = strings(&r.o().base["noteTexts"]);
        let own = if texts.contains(&now) { String::new() } else { now.clone() };
        if !own.is_empty() {
            texts.push(own.clone())
        }
        let (h, m) = hm(n["time"].as_str().unwrap_or("08:00"));
        // Writes one thing of it.
        let set = |k: &'static str| {
            let id = id.clone();
            move |u: &mut Ui, v: Value| change_in(u, "notes.list", &id, |x| x[k] = v.clone())
        };
        let f = set("text");
        r.option("Message", "", &json!(now), texts.into_iter().map(|x| (json!(x), x)).collect(), move |u, v| f(u, v.clone())).first();
        let i = id.clone();
        let was = own.clone();
        r.action("Write your own message", if own.is_empty() { "In English or Arabic; you can also type it on the phone remote" } else { &own }, "i:pencil", move |u| {
            let i = i.clone();
            let s = typing(&u.app, u.app.t("Message"), String::new(), &was, move |u, v| if !v.trim().is_empty() { change_in(u, "notes.list", &i, |x| x["text"] = json!(v.trim())) });
            u.open(s)
        });
        let f = set("time");
        r.option("Hour", "", &json!(h), (0..24).map(|x| (json!(x), clock(r, x, m))).collect(), move |u, v| f(u, json!(format!("{:02}:{m:02}", v.as_i64().unwrap_or(8)))));
        let f = set("time");
        r.option("Minutes", "", &json!(m), (0..12).map(|x| (json!(x * 5), format!("{:02}", x * 5))).collect(), move |u, v| f(u, json!(format!("{h:02}:{:02}", v.as_i64().unwrap_or(0)))));
        let f = set("sound");
        r.toggle("Sound", "Rings again every minute until OK is pressed", n["sound"] != false, move |u, v| f(u, v.into()));
        let f = set("on");
        r.toggle("On", "", n["on"] != false, move |u, v| f(u, v.into()));
        let x = n.clone();
        r.action("Show it now", "", "i:play", move |u| {
            u.shut();
            u.ask("action:previewNote", x.clone(), |_, _| {})
        });
        if text(&n, "date").is_empty() {
            r.title("Days");
            let d = days_of(&n);
            for x in 0..7 {
                let (f, d) = (set("days"), d.clone());
                r.toggle(&day(r, x, false), "", d.contains(&x), move |u, v| {
                    let mut l: Vec<i64> = d.iter().copied().filter(|y| *y != x).collect();
                    if v {
                        l.push(x)
                    }
                    l.sort();
                    f(u, json!(l))
                });
            }
        }
        let i = id.clone();
        r.action("Delete this reminder", "", "i:trash-2", move |u| {
            u.shut();
            without(u, "notes.list", "id", &i)
        }).danger();
    });
    u.open(s)
}
fn location(r: &mut Rows) {
    fn go(u: &mut Ui, land: &Value, city: &Value) {
        let mut l = u.app.o.get("location").clone();
        for (k, v) in [("country", land["code"].clone()), ("city", city["name"].clone()), ("lat", city["lat"].clone()), ("lng", city["lng"].clone()), ("label", json!(format!("{}, {}", text(city, "name"), land_name(land, false))))] {
            l[k] = v
        }
        u.put("location", l)
    }
    fn find(u: &mut Ui) {
        u.ask("action:detectLocation", Value::Null, |u, m| if let Some(m) = m.as_str() { u.toast(m.into()) })
    }
    let o = r.o();
    let ar = o.words.lang == "ar";
    let c = land(o, &o.str("location.country"));
    let auto = o.str("location.mode") == "auto";
    r.title("Location");
    r.option("Mode", if auto { "Detected from your internet connection" } else { "Pick a country and city below" }, &json!(o.str("location.mode")), choices(&[("auto", "Auto Detect"), ("manual", "Manual")]), |u, v| if v == "auto" { find(u) } else { u.put("location.mode", v.clone()) }).first();
    if auto {
        r.action("Detect again", &format!("Currently {}", o.str("location.label")), "i:locate-fixed", find);
    } else {
        let code = text(&c, "code");
        r.action("Country", &land_name(&c, ar), "i:globe", move |u| {
            let code = code.clone();
            let s = lands(String::new(), None, false, move |_| vec![code.clone()], |u, x| {
                let f = x["cities"][0].clone();
                go(u, x, &f);
                u.put("prayer.method", x["method"].clone());
                let how = pairs(&u.app.o, "methods").into_iter().find(|m| m.0 == x["method"]).map_or(text(x, "method"), |m| m.1);
                let how = u.app.t(&how);
                let m = u.app.o.words.with("Location set to {place}. Prayer times use the {method} method.", &[("place", &format!("{}, {}", text(&f, "name"), land_name(x, u.app.o.words.lang == "ar"))), ("method", &how)]);
                u.toast(m)
            });
            u.open(s)
        });
        let name = |x: &Value| x["ar"].as_str().filter(|s| ar && !s.is_empty()).map_or(text(x, "name"), String::from);
        let all = c["cities"].as_array().into_iter().flatten().map(|x| (x["name"].clone(), name(x))).collect();
        r.option("City", "", &json!(o.str("location.city")), all, move |u, v| {
            let x = c["cities"].as_array().into_iter().flatten().find(|x| x["name"] == *v).cloned().unwrap_or_default();
            go(u, &c, &x)
        });
    }
    r.title("Wallpapers");
    r.toggle("Wallpapers from your location", &world(r), from(o) == "local", |u, v| come_from(u, if v { "local" } else { "builtin" }));
    r.note(&format!("{} {:.4}, {:.4}", r.t("Coordinates"), o.num("location.lat", 0.0), o.num("location.lng", 0.0)));
}

// -------------------------------------------------------------- sound and news
fn sound(r: &mut Rows) {
    let o = r.o();
    r.title("Ambient sound");
    r.pick("Sound", if o.str("ambient.sound").starts_with("quran") { "Streams from quranicaudio.com" } else { "Created live on the device, never repeats" }, "ambient.sound", pairs(o, "ambient"), "off").first();
    r.percent("Volume", "", "ambient.volume", 5, 100, 5);
    r.pick("Play on", "", "ambient.onlyHome", choices(&[(true, "Home & screensaver"), (false, "All YousufOS screens")]), true);
    r.note("Ambient sound pauses for the Adhan, takbir, Live TV and apps.");
}
fn news(r: &mut Rows) {
    r.title("News ticker");
    r.flip("Show news ticker on Home", "", "news.enabled", true).first();
    for f in r.o().arr("news.feeds") {
        let (label, name) = (text(f, "label"), text(f, "name"));
        r.drawn(move |e, a, _| e.boxed("flex items-center justify-between px-[1.5rem] py-[0.8rem]", |e| {
            e.text(&a.t(&label), "text-[1.15rem] font-semibold");
            e.text(&name, "arabic text-[1.15rem] text-ink-dim");
        }));
    }
    r.note("Feeds can be changed in config.json under news.feeds.");
}

// --------------------------------------------------------------------- family
const CARD: &str = "mx-[1.5rem] my-[0.6rem] flex items-center gap-[2rem] rounded-[1.2rem] bg-white/5 p-[1.4rem]";
fn qr(e: &mut Tree, s: &str, size: i32) {
    e.boxed(&format!("h-[{size}rem] w-[{size}rem] shrink-0 rounded-[0.8rem] bg-white"), |e| e.me().qr = s.into())
}
fn panel(a: &App) -> Option<String> {
    let i = a.told("panel");
    Some(format!("http://{}:{}", i["addresses"][0].as_str()?, i["port"]))
}
fn phone(r: &mut Rows) {
    let o = r.o();
    let on = o.on("admin.enabled", false);
    r.title("Admin panel");
    r.toggle("Control YousufOS from your phone", "A remote, keyboard, apps, Live TV, recordings, settings and more, on any phone, tablet or computer on your Wi-Fi", on, |u, v| {
        if v && u.app.o.str("admin.pin").is_empty() {
            u.put("admin.pin", json!(new_pin()))
        }
        u.put("admin.enabled", v.into());
        u.learn_soon()
    }).first();
    if on {
        r.drawn(|e, a, _| e.boxed(CARD, |e| {
            let at = panel(a);
            if let Some(x) = &at {
                qr(e, x, 11)
            }
            e.boxed("min-w-0", |e| {
                e.text(&a.t("On your phone, scan the code or open"), "text-[1rem] text-ink-faint");
                e.text(&at.unwrap_or(a.t("(connecting to the network…)")), "tabular text-[1.6rem] font-bold").ltr = true;
                e.text(&a.t("PIN"), "mt-[0.8rem] text-[1rem] text-ink-faint");
                e.text(&a.o.str("admin.pin"), "tabular text-[2.4rem] font-bold tracking-[0.3em] text-accent").ltr = true;
                e.text(&a.t("Then Share → Add to Home Screen, and it opens like an app."), "mt-[0.4rem] text-[0.95rem] text-ink-faint");
            });
        }));
        r.action("New PIN", "Phones already paired stay paired", "i:key-round", |u| u.put("admin.pin", json!(new_pin())));
        let l = o.arr("admin.devices");
        if l.len() > 1 {
            for (i, d) in l.iter().enumerate() {
                let label = r.with("{name}: full control", &[("name", &text(d, "name"))]);
                r.toggle(&label, "Off: this phone can watch, send files and use the remote, but not change the TV", d["role"] != "basic", move |u, v| {
                    let mut l = u.app.o.arr("admin.devices").to_vec();
                    if let Some(d) = l.get_mut(i) {
                        d["role"] = json!(if v { "full" } else { "basic" })
                    }
                    u.put("admin.devices", json!(l))
                });
            }
        }
        for (i, d) in l.iter().enumerate() {
            let date = o.words.date(&crate::shell::when(d["added"].as_i64().unwrap_or(0)), "EEEdMMMyyyy");
            r.action(&text(d, "name"), &r.with("Paired {date} · OK to remove", &[("date", &date)]), "i:trash-2", move |u| {
                let mut l = u.app.o.arr("admin.devices").to_vec();
                if i < l.len() {
                    l.remove(i);
                }
                u.put("admin.devices", json!(l))
            }).danger();
        }
    }
    let server = Some(o.str("notify.server")).filter(|x| !x.is_empty()).unwrap_or("https://ntfy.sh".into());
    let name = o.str("notify.topic");
    let ntfy = format!("{}/{name}", server.trim_end_matches('/'));
    let has = |u: &mut Ui| if u.app.o.str("notify.topic").is_empty() { u.put("notify.topic", json!(topic())) };
    let call = o.on("help.call", false);
    r.title("Bug reports");
    r.toggle("Report a bug", "A button anyone can press when something goes wrong: your phone gets the details", call, move |u, v| {
        if v {
            has(u)
        }
        u.put("help.call", v.into())
    });
    if call {
        let who = o.str("help.name");
        r.action("This TV's name", if who.is_empty() { "For example Living room: shown in the report" } else { &who }, "i:pencil", |u| u.type_in("This TV's name", "", "help.name", |v| v.trim().chars().take(40).collect()));
        let (link, n) = (ntfy.clone(), name.clone());
        r.drawn(move |e, a, _| e.boxed(CARD, |e| {
            if !n.is_empty() {
                qr(e, &link, 9)
            }
            e.boxed("min-w-0 text-[1.05rem] leading-relaxed text-ink-dim", |e| {
                e.text(&a.t("With ntfy (it can answer “seen”): install it on your phone, tap + and subscribe to"), "");
                e.text(&n, "my-[0.3rem] text-[1.5rem] font-bold text-accent").ltr = true;
                e.text(&a.t("Keep it private: anyone who knows it gets the messages. Tapping the notification tells the TV you saw it."), "");
            });
        }));
        let bot = o.get("help.bot");
        if bot["token"].as_str().is_some_and(|x| !x.is_empty()) {
            let hint = r.with("On: {name} messages {who}. Press to turn it off", &[("name", &text(bot, "name")), ("who", bot["userName"].as_str().unwrap_or("Discord"))]);
            r.action("Discord messages to you", &hint, "i:message-circle", |u| u.put("help.bot", Value::Null)).sure();
        } else {
            r.action("Discord messages to you", "A message from your own bot, and your reply shows on the TV. Set it up from the phone panel, on its Settings tab", "i:message-circle", |_| {});
        }
        if o.str("help.discord").is_empty() {
            r.action("Discord webhook", "Easiest from your phone: turn on the admin panel above, then paste it on its Settings tab", "i:globe", |_| {});
        } else {
            r.action("Discord webhook", "On: reports also go to your Discord server. Press to turn it off", "i:globe", |u| u.put("help.discord", json!(""))).sure();
        }
        r.does("Report a bug now", "", "i:bug", "event:yos-report");
        r.note("Put it on the home screen in Settings → Simple mode → The big buttons, or on a remote button in Settings → System → Remote buttons.");
    }
    let phones = o.on("notify.enabled", false);
    r.title("Phone notifications");
    r.toggle("Send notifications to phones", "The adhan and finished recordings, through the free ntfy app (iPhone and Android)", phones, move |u, v| {
        if v {
            has(u)
        }
        u.put("notify.enabled", v.into())
    });
    if phones && !name.is_empty() {
        r.drawn(move |e, a, _| e.boxed(CARD, |e| {
            qr(e, &ntfy, 9);
            e.boxed("min-w-0 text-[1.05rem] leading-relaxed text-ink-dim", |e| {
                e.text(&a.t("1. Install “ntfy” from the App Store or Google Play."), "");
                e.text(&a.t("2. Tap + and subscribe to this topic:"), "");
                e.text(&name, "my-[0.3rem] text-[1.5rem] font-bold text-accent").ltr = true;
                e.text(&a.t("Or scan the code. Keep the topic private: anyone who knows it gets the notifications."), "");
            });
        }));
        r.flip("When the adhan starts", "", "notify.adhan", true);
        r.flip("When a recording finishes", "", "notify.recordings", true);
        r.action("Send a test notification", "", "i:send", |u| {
            let m = u.app.t("Test notification from your TV");
            u.ask("ntfy", json!(m), |u, _| {
                let m = u.app.t("Sent. It should arrive in a few seconds.");
                u.toast(m)
            })
        });
        r.action("New topic", "Phones will need to subscribe again", "i:refresh-cw", |u| u.put("notify.topic", json!(topic()))).sure();
    }
}
/// A new PIN, typed twice.
fn twice(u: &mut Ui, title: &str, hint: &'static str, ok: fn(&mut Ui, &str)) {
    let s = pin(u.app.t(title), u.app.t(hint), move |u, x| {
        let x = x.to_string();
        u.shut();
        let s = pin(u.app.t("Type it again"), u.app.t(hint), move |u, y| {
            let same = x == y;
            if same {
                u.shut();
                ok(u, y)
            }
            same
        });
        u.open(s);
        true
    });
    u.open(s)
}
fn kids(r: &mut Rows) {
    let o = r.o();
    let none = o.str("kids.pin").is_empty();
    r.title("Kids profile");
    r.note("A simpler YousufOS for children: only the apps and channels you allow, a daily time limit and a bedtime. Leaving it needs your PIN.");
    if !none {
        r.action("Switch to the Kids profile now", "Leave it from the sidebar with your PIN", "i:baby", |u| u.ask("action:setKids", json!(true), |_, _| {})).first();
    }
    r.action(if none { "Set a parent PIN" } else { "Change the parent PIN" }, if none { "Needed before the Kids profile can be used" } else { "" }, "i:key-round", |u| twice(u, "New parent PIN", "4 digits", |u, p| {
        u.put("kids.pin", json!(p));
        let m = u.app.t("Parent PIN saved");
        u.toast(m)
    })).first = none;
    r.title("What the kids can use");
    r.flip("Live TV", "Kids channels and the Makkah and Madinah channels only", "kids.tv", true);
    r.flip("Games", "", "kids.games", true);
    r.flip("Qur'an", "", "kids.quran", true);
    let accounts = o.arr("jellyfin.accounts");
    let mut all = choices(&[("", "Not in the Kids profile")]);
    all.extend(accounts.iter().map(|x| (x["userId"].clone(), text(x, "userName"))));
    r.pick("Jellyfin", if accounts.is_empty() { "Sign in to Jellyfin on this TV first" } else { "Sign in a child's Jellyfin account on this TV to choose it here" }, "kids.jellyfin", all, "");
    let has = strings(o.get("kids.apps"));
    for p in r.a.apps() {
        let id = text(p, "id");
        if p["hidden"] != true && id != "jellyfin" {
            r.toggle(&text(p, "name"), "", has.contains(&id), move |u, _| flip_in(u, "kids.apps", &id, &[]));
        }
    }
    r.title("Time");
    let limit = o.int("kids.limit", 120);
    let used = if o.str("kids.usage.date") == r.a.now.format("%a %b %d %Y").to_string() { o.int("kids.usage.minutes", 0) } else { 0 };
    let hint = if limit > 0 { r.with("{used} of {limit} minutes used today", &[("used", &used.to_string()), ("limit", &limit.to_string())]) } else { String::new() };
    let mut all = choices(&[(0, "No limit")]);
    all.extend(minutes(r, &[30, 45, 60, 90, 120, 180, 240]));
    r.pick("Each day", &hint, "kids.limit", all, 120);
    let mut all = choices(&[("", "None")]);
    all.extend(halves(18 * 60, 23 * 60));
    r.pick("Bedtime", "", "kids.bedtime", all, "20:30");
    if !o.str("kids.bedtime").is_empty() {
        r.pick("Morning", "When bedtime ends", "kids.wake", halves(5 * 60, 9 * 60), "06:30");
    }
}
fn cameras(r: &mut Rows) {
    fn add(u: &mut Ui, ha: bool) {
        let s = typing(&u.app, u.app.t("Camera name"), u.app.t("e.g. Front door"), "", move |u, name| {
            let (title, hint, begin) = if ha { ("Home Assistant camera", "The entity, e.g. camera.front_door", "camera.") } else { ("Camera address", "rtsp://user:password@192.168.1.40:554/stream1, or an http(s) address", "rtsp://") };
            let s = typing(&u.app, u.app.t(title), u.app.t(hint), begin, move |u, x| {
                let x = x.trim();
                if x.is_empty() {
                    return;
                }
                let id = new_id();
                let name = if name.trim().is_empty() { u.app.t("Camera") } else { name.trim().into() };
                let mut c = json!({ "id": id, "name": name });
                c[if ha { "entity" } else { "url" }] = json!(x);
                and(u, "cameras.list", c);
                if u.app.o.str("cameras.doorbell.camera").is_empty() {
                    u.put("cameras.doorbell.camera", json!(id))
                }
            });
            u.open(s.typed())
        });
        u.open(s)
    }
    let o = r.o();
    r.title("Cameras");
    r.note("Cameras show on the Cameras page and pop up when the doorbell rings. Any camera with a stream address works (RTSP, HLS, MJPEG), and so does any camera in Home Assistant.");
    for c in o.arr("cameras.list") {
        let id = text(c, "id");
        let at = c["entity"].as_str().or(c["url"].as_str()).unwrap_or("");
        r.action(&text(c, "name"), &format!("{} · {}", hush(at), r.t("OK to remove")), "i:trash-2", move |u| without(u, "cameras.list", "id", &id)).danger();
    }
    r.action("Add a camera", "With its stream address", "i:plus", |u| add(u, false)).first();
    r.action("Add a Home Assistant camera", &r.with("From {address}", &[("address", &address(o, "homeassistant"))]), "i:plus", |u| add(u, true));
    r.action("Home Assistant access token", if o.str("cameras.haToken").is_empty() { "Home Assistant → your profile → Security → Long-lived access tokens" } else { "Saved. OK to replace it." }, "i:key-round", |u| {
        let s = typing(&u.app, u.app.t("Home Assistant access token"), String::new(), "", |u, v| u.put("cameras.haToken", json!(v.trim())));
        u.open(s.private())
    });
    r.title("Doorbell");
    r.flip("Show the doorbell camera when it rings", "A small window with the camera, a chime and a message on your phones", "cameras.doorbell.enabled", true);
    let mut all = choices(&[("", "None")]);
    all.extend(o.arr("cameras.list").iter().map(|x| (x["id"].clone(), text(x, "name"))));
    r.pick("Doorbell camera", "", "cameras.doorbell.camera", all, "");
    let all = [20, 30, 45, 60, 90, 120].iter().map(|n| (json!(n), r.with("{n} sec", &[("n", &n.to_string())]))).collect();
    r.pick("Window stays for", "", "cameras.doorbell.seconds", all, 45);
    r.flip("Doorbell chime on the TV", "", "cameras.doorbell.chime", true);
    let ring = o.str("cameras.doorbell.entity");
    let hint = if ring.is_empty() { "The doorbell's button or ring entity, e.g. binary_sensor.doorbell_ring".into() } else { r.with("Watching {entity}", &[("entity", &ring)]) };
    r.action("Ring from Home Assistant", &hint, "i:bell-ring", |u| u.type_in("Doorbell ring entity", "binary_sensor.… or event.…", "cameras.doorbell.entity", |v| v.trim().into()));
    let key = o.str("cameras.doorbell.key");
    if !key.is_empty() {
        if o.on("admin.enabled", false) {
            let at = panel(r.a).map_or("…".into(), |x| format!("{x}/api/doorbell?key={key}"));
            r.note(&r.with("Or ring it from anything on your network (a Home Assistant automation, a script): {address}", &[("address", &at)]))
        } else {
            r.note("To ring it from other devices too, turn on the admin panel (Settings → Phone & Remote).")
        }
    }
    r.does("Test the doorbell", "", "i:bell-ring", "action:ringDoorbell");
}
/// An address without the password that can be in it.
fn hush(s: &str) -> String {
    match (s.find("://"), s.rfind('@')) {
        (Some(a), Some(b)) if a < b => format!("{}://…{}", &s[..a], &s[b..]),
        _ => s.into(),
    }
}

// ---------------------------------------------------------------- this device
fn updates(r: &mut Rows) {
    let o = r.o();
    r.drawn(|e, a, l| {
        let fresh = a.told("fresh") == true;
        e.button(&format!("set:{}", a.t("Updates")), "focus-row mb-[0.8rem] flex w-full items-center gap-[1.6rem] rounded-[1.4rem] bg-ink/8 px-[1.8rem] py-[1.5rem] text-start", Act::run(|u| u.ask("event:yos-updates", Value::Null, |_, _| {})), |e| {
            e.me().first = true;
            e.boxed("flex h-[4.4rem] w-[4.4rem] shrink-0 items-center justify-center rounded-full bg-accent text-on-accent", |e| {
                e.icon(if fresh { "i:download" } else { "i:refresh-cw" }, "h-[2.2rem] w-[2.2rem]");
            });
            e.boxed("min-w-0 flex-1", |e| {
                e.text(&a.t(if fresh { "A new version is here" } else { "Updates and what's new" }), "text-[1.6rem] font-bold");
                e.text(&if fresh { a.o.words.with("Version {version} is available", &[("version", a.told("latest").as_str().unwrap_or(""))]) } else { a.o.words.with("This TV has {version}", &[("version", a.told("version").as_str().unwrap_or("…"))]) }, "dim-on-focus mt-[0.2rem] text-[1.1rem] text-ink-dim");
            });
            e.icon(if l.rtl { "i:chevron-left" } else { "i:chevron-right" }, "h-[1.8rem] w-[1.8rem] shrink-0 opacity-60");
        })
    });
    r.flip("Check every day", "", "updates.auto", true);
    let repo = Some(o.str("updates.repo")).filter(|x| !x.is_empty()).unwrap_or("NotNyxel/YousufOS".into());
    r.action("GitHub repository", &repo, "i:pencil", |u| u.type_in("GitHub repository", "For example: yousuf/yousufos", "updates.repo", |v| {
        let v = v.trim().trim_start_matches("https://").trim_start_matches("http://").trim_start_matches("www.").trim_start_matches("github.com/").trim_end_matches(".git");
        let p: Vec<&str> = v.split('/').take(2).filter(|x| !x.is_empty() && x.chars().all(|c| c.is_ascii_alphanumeric() || "-_.".contains(c))).collect();
        if p.len() == 2 { p.join("/") } else { String::new() }
    }));
    let k = o.str("updates.token");
    let hint = if k.is_empty() { "Not needed for a public repository. For a private one: a fine-grained token with read access to its contents".into() } else { r.with("Saved ({tail})", &[("tail", &format!("…{}", k.chars().rev().take(4).collect::<Vec<_>>().into_iter().rev().collect::<String>()))]) };
    r.action("GitHub token", &hint, "i:key-round", |u| {
        let s = typing(&u.app, u.app.t("GitHub token"), u.app.t("Typing is easier from the phone remote (Admin panel → Remote → Keyboard)."), "", |u, v| u.put("updates.token", json!(v.replace(|c: char| c.is_whitespace() || "\"'`".contains(c), ""))));
        u.open(s.private())
    });
}
const KEYS: [(&str, &[(&str, &str)]); 3] = [
    ("Keyboard", &[("← ↑ ↓ →", "Move"), ("Enter", "Open"), ("Esc", "Back"), ("Shift + Enter", "Favourite, options, or hide a category"), ("Ctrl + 1 … 9", "Home, Live TV, Apps, Games, Prayer, Qur'an, Cameras, News, Settings"), ("Ctrl + F", "Search"), ("Ctrl + M", "Simple mode on / off"), ("Ctrl + ↑ / ↓", "Volume"), ("Page Up / Down", "Next page, or a screenful of channels in Live TV"), ("F11", "Window or full screen"), ("F1", "This list")]),
    ("Mouse", &[("Click", "Open"), ("Right click", "Favourite, options, or hide a category"), ("Side button", "Back")]),
    ("Controller", &[("D-pad / left stick", "Move"), ("A · B", "Open · Back"), ("Y", "Favourite, options, or hide a category"), ("LB / RB", "Switch pages"), ("LT / RT", "Volume"), ("Menu · View", "Side menu · Home"), ("Xbox", "Back to YousufOS from any app")]),
];
fn system(r: &mut Rows) {
    let o = r.o();
    let does = |what: &'static str, args: Value| move |u: &mut Ui| u.ask(what, args.clone(), |u, m| if let Some(m) = m.as_str().filter(|m| !m.is_empty()) { u.toast(m.into()) });
    r.title("Startup");
    r.toggle("Launch YousufOS at login", "", o.on("autostart", false), |u, v| {
        u.put("autostart", v.into());
        u.ask("autostart", v.into(), |u, m| if let Some(m) = m.as_str().filter(|m| !m.is_empty()) { u.toast(m.into()) })
    }).first();
    r.pick("Browser for protected apps", "Google Chrome is needed for Netflix and Prime Video (DRM)", "browser", choices(&[("", "Automatic"), ("google-chrome", "Google Chrome"), ("chromium", "Chromium"), ("microsoft-edge", "Edge")]), "");
    r.title("Backup");
    r.action("Save a backup", "To a USB drive if one is plugged in, otherwise your home folder (YousufOS-Backups)", "i:save", does("backup", Value::Null));
    let l = r.a.told("backups");
    let hint = match l.as_array() { Some(l) => r.with("{n} found. Choose one below.", &[("n", &l.len().to_string())]), None => "Shows backups on this TV and USB drives".into() };
    r.action("Restore a backup", &hint, "i:upload", |u| u.ask("backups", Value::Null, |u, l| {
        u.app.info["backups"] = if l.is_array() { l } else { json!([]) };
        u.dirty = true
    }));
    for b in l.as_array().into_iter().flatten() {
        let date = o.words.date(&crate::shell::when(b["modified"].as_i64().unwrap_or(0) * 1000), "EEEdMMMyyyy");
        r.action(&text(b, "name"), &r.with("{where} · {date} · OK twice to restore", &[("where", &text(b, "where")), ("date", &date)]), "i:upload", does("restore", b["path"].clone())).sure();
    }
    r.note("Backups can also be downloaded to a phone and restored from it: admin panel → Settings.");
    for (title, l) in KEYS {
        r.title(title);
        r.drawn(move |e, a, _| e.boxed("grid grid-cols-[auto_1fr] items-center gap-x-[1.4rem] gap-y-[0.55rem] px-[1.5rem] py-[0.5rem] text-[1.05rem]", |e| {
            for (k, v) in l {
                e.boxed("flex", |e| e.text(&a.t(k), "whitespace-nowrap rounded-[0.5rem] bg-ink/10 px-[0.7rem] py-[0.2rem] font-semibold text-ink").ltr = true);
                e.text(&a.t(v), "text-ink-dim");
            }
        }))
    }
    r.title("Settings lock");
    r.toggle("Lock the settings", "Optional: asks for a PIN, so nobody changes things by accident", o.on("lock.on", false), |u, v| {
        if !v {
            return u.put("lock.on", false.into());
        }
        twice(u, "Choose a PIN", "4 numbers", |u, p| {
            u.app.unlocked = true;
            u.put("lock.pin", json!(p));
            u.put("lock.on", true.into())
        })
    });
    if o.on("lock.on", false) {
        r.flip("Also to leave Simple mode", "", "lock.simple", false);
        r.action("Change the PIN", "", "i:key-round", |u| twice(u, "Choose a PIN", "4 numbers", |u, p| u.put("lock.pin", json!(p))));
    }
    r.note("Forgot it? A paired phone shows the PIN on its Settings tab.");
    r.title("Setup");
    r.action("Run the setup again", "Language, city, permissions, channels and Simple mode, step by step", "i:rotate-ccw", |u| u.put("setup.done", false.into()));
    r.title("Power");
    r.action("Window or full screen", "F11", "i:app-window", |u| u.ask("system", json!("window"), |_, _| {}));
    r.action(if cfg!(windows) { "Exit to the Windows desktop" } else { "Exit to Ubuntu desktop" }, "Closes the launcher", "i:log-out", does("system", json!("exit"))).sure();
    r.does("Reload YousufOS", "", "i:rotate-ccw", "restart");
    r.action("Sleep", "", "i:moon", does("system", json!("suspend"))).sure();
    r.action("Restart computer", "", "i:rotate-ccw", does("system", json!("reboot"))).danger();
    r.action("Shut down", "", "i:power", does("system", json!("poweroff"))).danger();
    r.note(&format!("YousufOS {} · {}", r.a.told("version").as_str().unwrap_or(""), r.t("Desktop runtime")));
}
fn experimental(r: &mut Rows) {
    r.note("New things that are still being tried out. They come in the small updates (3.7.1, 3.7.2…); if one misbehaves, switch it off here.");
    r.toggle("Falcon Mode", "The screens are written in Rust and drawn by the graphics card, instead of the web engine: much quicker.", true, |u, v| {
        u.put("experimental", json!({ "falcon": v }));
        u.ask("restart", Value::Null, |_, _| {})
    }).first();
    r.note("Home in every layout, Prayer, Apps, News and Settings no longer need the web engine at all. The others follow.");
    r.note("YousufOS starts again when you switch it.");
    r.note("Everything looks the same. If something doesn't, switch it off to compare, and tell us with a bug report.");
}
