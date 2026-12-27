//! YousufOS on a computer without a web engine (Falcon Mode, Settings -> Experimental).
//! The other version starts this and still has the pages that aren't here yet; they
//! tell each other where to go on, one line of JSON at a time (src-tauri/src/nest.rs).
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
mod el;
mod homes;
mod look;
mod nest;
mod news;
mod pics;
mod shell;
mod store;
mod style;
mod text;
mod times;
mod wall;
mod weather;
mod window;

use chrono::{DateTime, Local, TimeZone};
use el::{Act, With};
use look::Look;
use nest::{Nest, Went};
use serde_json::{json, Value};
use shell::App;
use std::{io::Write, path::PathBuf};

/// The pages that are here.
const PAGES: [&str; 4] = ["home", "prayer", "apps", "news"];

/// Everything on the screen, and what the keys do to it.
pub struct Ui {
    pub app: App,
    pub nest: Nest,
    pub wall: wall::Wall,
    pub look: Look,
    pub fonts: text::Type,
    pub pics: pics::Pics,
    /// It has to be made anew before it's drawn.
    pub dirty: bool,
    pub shown: bool,
    /// An entry of the side menu it's resting on, and since when: its page is shown.
    peek: Option<(String, f64)>,
    /// The other version isn't told yet which page this is on.
    told: Option<f64>,
    pub clock: f64,
    /// Discover tells about what the highlight rests on, a moment later; Cinema's next slide.
    look_at: Option<f64>,
    pub slide_at: f64,
}

pub fn say(v: Value) {
    let mut o = std::io::stdout().lock();
    let _ = writeln!(o, "{v}");
    let _ = o.flush();
}

impl Ui {
    fn new(o: store::Store, look: Look) -> Ui {
        let (res, dir) = (o.res.clone(), o.dir.clone());
        let now = Local::now();
        let app = App {
            calendar: times::Calendar::new(&o), times: times::now(&o, now), o, page: "home".into(), menu: false, weather: None, news: Default::default(), news_loading: false, now, sleep: String::new(),
            photo: Default::default(), one: 0, line: 0, slide: 0, deep: false, about: String::new(), menu_at: String::new(), family: vec![], eid: String::new(), ramadan: None,
        };
        Ui { app, nest: Nest::default(), wall: Default::default(), look, fonts: text::Type::new(res.join("fonts")), pics: pics::Pics::new(res, dir.join("pics")), dirty: true, shown: false, peek: None, told: None, clock: 0.0, look_at: None, slide_at: 14000.0 }
    }
    fn bar(&self) -> &'static str {
        homes::bar(&self.app.o.str("layout"))
    }
    pub fn make(&mut self) {
        let tree = shell::build(&self.app, &self.look);
        self.nest.show(tree, &With { look: &self.look, fonts: &self.fonts, pics: &self.pics });
        self.dirty = false;
    }
    fn ready(&mut self) {
        if self.dirty {
            self.make()
        }
    }
    /// The screen's size, the theme or the text size changed.
    pub fn resize(&mut self, w: f32, h: f32, scale: f32) {
        self.look = Look::new(&self.app.o, w, h, scale);
        style::forget();
        self.dirty = true;
    }
    pub fn settings(&mut self, v: Value) {
        self.app.o.put(v);
        self.app.tick(self.app.now);
        self.resize(self.look.wide, self.look.high, self.look.px);
        self.wall.choose(&self.app.o, self.app.times.night);
    }
    pub fn show(&mut self, page: &str, menu: bool) {
        let menu = menu && self.bar() != "none";
        self.app.menu = menu;
        self.page(page);
        self.ready();
        if menu {
            self.highlight(&format!("menu:{page}"));
        } else {
            self.inside();
        }
        self.moved();
        (self.shown, self.told) = (true, None);
    }
    fn page(&mut self, p: &str) {
        if self.app.page != p {
            self.app.page = p.into();
            self.nest.top();
            self.told = Some(self.clock + 700.0);
        }
        self.wall.page(p == "home", self.clock);
        self.dirty = true;
    }
    fn highlight(&mut self, key: &str) {
        if let Some(b) = self.nest.find(key) {
            self.nest.focus(b, true, &With { look: &self.look, fonts: &self.fonts, pics: &self.pics });
        }
    }
    /// The highlight onto the page; a page without buttons keeps it in the menu.
    fn inside(&mut self) {
        self.ready();
        if !self.nest.begin(&With { look: &self.look, fonts: &self.fonts, pics: &self.pics }) {
            self.menu();
        }
    }
    fn menu(&mut self) {
        if self.bar() == "none" {
            return;
        }
        self.app.menu = true;
        self.make();
        self.highlight(&format!("menu:{}", self.app.page));
    }
    fn close_menu(&mut self) {
        self.app.menu = false;
        self.dirty = true;
        self.inside();
        self.moved();
    }
    fn go(&mut self, page: &str, section: &str) {
        self.peek = None;
        if PAGES.contains(&page) {
            self.page(page);
            self.close_menu();
        } else {
            say(json!({ "nest-go": { "page": page, "section": section } }));
        }
    }
    pub fn press(&mut self) {
        self.ready();
        match self.nest.act() {
            Act::None => {}
            Act::Go(p, s) => self.go(&p, &s),
            Act::App(id) => say(json!({ "nest-go": { "app": id } })),
            Act::Read(url) => say(json!({ "nest-go": { "read": url } })),
            Act::Watch(i) => {
                if let Some(c) = self.app.channels().get(i) {
                    say(json!({ "nest-go": { "watch": c } }))
                }
            }
        }
    }
    /// An arrow: 0 left, 1 up, 2 right, 3 down.
    pub fn arrow(&mut self, way: u8) {
        self.ready();
        let rtl = self.app.o.words.rtl;
        let (out, inward) = if self.bar() == "top" { (1, 3) } else if rtl { (2, 0) } else { (0, 2) };
        let at = self.nest.find(&self.nest.at);
        let (bar, turns) = at.map_or((false, false), |b| (self.nest.tree.n[b].bar, self.nest.tree.n[b].turns));
        if bar && way == inward {
            let id = self.nest.at.trim_start_matches("menu:").to_string();
            return if id == "sleep" { self.close_menu() } else { self.go(&id, "") };
        }
        if turns && way % 2 == 0 && self.nest.at == "slide" {
            self.app.slide += if (way == 2) != rtl { 1 } else { -1 };
            (self.slide_at, self.dirty) = (self.clock + 14000.0, true);
            return;
        }
        if turns && way % 2 == 0 {
            let n = self.app.one as i64 + if way == 0 { -1 } else { 1 };
            if n >= 0 && (n as usize) < self.app.apps().len() {
                self.app.one = n as usize;
                self.dirty = true;
                return;
            }
        }
        let w = With { look: &self.look, fonts: &self.fonts, pics: &self.pics };
        match self.nest.go(way, &w) {
            Went::No if way == out && !self.app.menu => self.menu(),
            _ => {}
        }
        self.moved();
        self.rested();
    }
    /// What depends on where the highlight and the page are.
    fn moved(&mut self) {
        let at = self.nest.at.strip_prefix("menu:").unwrap_or("").to_string();
        let deep = self.nest.down("cinema") > 60.0 * self.look.px;
        if (deep, &at) != (self.app.deep, &self.app.menu_at) {
            (self.app.deep, self.app.menu_at, self.dirty) = (deep, at, true);
        }
        self.look_at = (self.app.about != self.nest.at && self.app.page == "home" && self.app.o.str("layout") == "discover").then_some(self.clock + 110.0);
    }
    /// Resting on an entry of the side menu shows its page.
    fn rested(&mut self) {
        self.peek = self.nest.at.strip_prefix("menu:").filter(|p| PAGES.contains(p) && *p != self.app.page).map(|p| (p.into(), self.clock + 120.0));
    }
    pub fn back(&mut self) {
        match (self.app.menu, self.app.page == "home") {
            (false, true) if self.nest.away() => self.inside(),
            (false, _) if self.bar() != "none" => self.menu(),
            (false, true) => {}
            (false, false) => self.go("home", ""),
            (true, true) => self.close_menu(),
            (true, false) => self.go("home", ""),
        }
    }
    pub fn point(&mut self, x: f32, y: f32) -> bool {
        self.ready();
        let Some(b) = self.nest.under(x, y) else { return false };
        let key = self.nest.tree.n[b].key.clone();
        if key != self.nest.at {
            let bar = self.nest.tree.n[b].bar;
            if bar != self.app.menu {
                self.app.menu = bar;
                self.make();
            }
            self.highlight(&key);
            self.rested();
        }
        true
    }
    /// What was waiting for its time. Gives when to look again.
    pub fn late(&mut self, clock: f64) -> Option<f64> {
        self.clock = clock;
        if let Some((p, _)) = self.peek.clone().filter(|x| x.1 <= clock) {
            self.peek = None;
            self.page(&p);
        }
        if self.look_at.is_some_and(|t| t <= clock) {
            self.look_at = None;
            (self.app.about, self.dirty) = (self.nest.at.clone(), true);
        }
        if self.slide_at <= clock {
            self.slide_at = clock + 14000.0;
            if self.app.page == "home" && self.app.o.str("layout") == "cinema" {
                self.app.slide += 1;
                self.dirty = true;
            }
        }
        if self.told.is_some_and(|t| t <= clock) {
            self.told = None;
            say(json!({ "nest-page": self.app.page }));
        }
        [self.peek.as_ref().map(|x| x.1), self.told, self.look_at].into_iter().flatten().reduce(f64::min)
    }
    /// True while something moves.
    pub fn draw(&mut self, c: &skia_safe::Canvas, clock: f64) -> bool {
        self.nest.apart = !self.nest.still && !self.app.menu;
        self.clock = clock;
        if self.pics.take() {
            self.dirty = true;
        }
        if self.app.photo != self.wall.name {
            self.app.photo = self.wall.name.clone();
            self.dirty = true;
        }
        self.ready();
        let full = self.app.o.str("effects") == "full";
        let a = self.wall.draw(c, &self.look, full, clock, self.nest.still);
        self.nest.draw(c, &With { look: &self.look, fonts: &self.fonts, pics: &self.pics }, clock);
        a || self.nest.moving
    }
    /// The part that never stands still, over a picture of the rest. False: there's none.
    pub fn draw_late(&mut self, c: &skia_safe::Canvas, clock: f64) -> bool {
        if self.nest.apart && self.nest.late.is_some() {
            self.nest.draw_late(c, &With { look: &self.look, fonts: &self.fonts, pics: &self.pics }, clock);
        }
        self.nest.late.is_some()
    }
}

fn arg(name: &str) -> Option<String> {
    let mut a = std::env::args().skip_while(|x| x != name);
    a.next()?;
    a.next()
}

fn main() {
    let res = PathBuf::from(arg("--res").unwrap_or_else(|| ".".into()));
    let dir = PathBuf::from(arg("--data").unwrap_or_else(|| ".".into()));
    let _ = std::fs::create_dir_all(&dir);
    let own = arg("--conf").and_then(|f| std::fs::read(f).ok()).and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_else(|| json!({}));
    let o = match store::Store::new(res, dir, own) {
        Ok(o) => o,
        Err(e) => {
            eprintln!("nothing to start from: {e}");
            std::process::exit(2);
        }
    };
    let look = Look::new(&o, 1920.0, 1080.0, 1.0);
    let ui = Ui::new(o, look);
    if let Some(f) = arg("--check") {
        return check(&ui, &f);
    }
    if let Some(f) = arg("--shots") {
        return shots(ui, &f);
    }
    window::run(ui);
}

/// Tests: prayer times against the web version's.
fn check(ui: &Ui, file: &str) {
    let (mut n, mut bad) = (0, 0);
    for l in std::fs::read_to_string(file).unwrap().lines() {
        let q: Vec<&str> = l.split(' ').collect();
        let i: i64 = q[3].parse().unwrap();
        let d = chrono::NaiveDate::from_ymd_opt(2026, 1, 1).unwrap() + chrono::TimeDelta::days(i);
        let t = times::of(d, q[1].parse().unwrap(), q[2].parse().unwrap(), q[0], i % 2 == 1, &json!({ "fajr": i % 3 }));
        let h = ui.app.calendar.of(d, 0);
        let mine = format!("{} {} {} {}", t.map(|x| x.to_string()).join(" "), h.day, h.month, h.year);
        n += 1;
        if mine != q[4..].join(" ") {
            bad += 1;
            if bad < 5 {
                println!("DIFF {l}\n  mine {mine}");
            }
        }
    }
    println!("TIMES {n} checked, {bad} different");
}
/// Tests: pages as pictures. The file: one JSON a line, {out, page, menu, now, conf, photo, keys, wall}.
fn shots(mut ui: Ui, file: &str) {
    ui.nest.still = true;
    ui.pics.now = true;
    for l in std::fs::read_to_string(file).unwrap().lines() {
        let q: Value = serde_json::from_str(l).unwrap();
        ui.app.o.put(q["conf"].clone());
        ui.app.tick(q["now"].as_i64().and_then(|t| Local.timestamp_millis_opt(t).single()).unwrap_or_else(Local::now) as DateTime<Local>);
        ui.resize(1920.0, 1080.0, 1.0);
        ui.app.news = ui.app.o.arr("news.feeds").iter().filter_map(|f| Some((store::text(f, "name"), news::read(q["feed"].as_str()?, false)?))).collect();
        ui.app.weather = weather::kept(&ui.app.o.dir, 25.3463, 55.4209, ui.app.now);
        ui.wall.photo(&q["photo"]);
        ui.wall.choose(&ui.app.o, false);
        if let Some(w) = ui.wall.wants() {
            if let Some(p) = wall::load(&w, &ui.app.o.res, &ui.app.o.dir) {
                ui.wall.came(&w, p, 0.0)
            }
        }
        let t = std::time::Instant::now();
        ui.show(q["page"].as_str().unwrap_or("home"), q["menu"] == true);
        for k in q["keys"].as_str().unwrap_or("").chars() {
            match k {
                'l' => ui.arrow(0),
                'u' => ui.arrow(1),
                'r' => ui.arrow(2),
                'd' => ui.arrow(3),
                'o' => ui.press(),
                'b' => ui.back(),
                _ => {}
            }
            let c = ui.clock + 1000.0;
            ui.late(c);
        }
        let made = t.elapsed();
        let mut s = skia_safe::surfaces::raster_n32_premul((1920, 1080)).unwrap();
        let clock = ui.clock;
        ui.draw(s.canvas(), clock);
        let t = std::time::Instant::now();
        ui.dirty = true;
        ui.make();
        let again = t.elapsed();
        let png = s.image_snapshot().encode(None, skia_safe::EncodedImageFormat::PNG, None).unwrap();
        std::fs::write(q["out"].as_str().unwrap(), png.as_bytes()).unwrap();
        println!("PAGE {} at {} page {} menu {} made {:?} again {:?}", q["out"], ui.nest.at, ui.app.page, ui.app.menu, made, again);
    }
}
