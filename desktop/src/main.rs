//! YousufOS on a computer without a web engine (Falcon Mode, Settings -> Experimental).
//! The other version starts this and still has the pages that aren't here yet; they
//! tell each other where to go on, one line of JSON at a time (src-tauri/src/nest.rs).
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
mod cams;
mod el;
mod homes;
mod lists;
mod look;
mod nest;
mod news;
mod pics;
mod quran;
mod rows;
mod search;
mod settings;
mod shell;
mod sound;
mod store;
mod style;
mod text;
mod times;
mod tv;
mod video;
mod wall;
mod weather;
mod window;

use chrono::{DateTime, Local, TimeZone};
use el::{Act, With};
use look::Look;
use nest::{Nest, Went};
use serde_json::{json, Value};
use shell::App;
use std::{
    collections::HashMap,
    io::Write,
    path::PathBuf,
    sync::{Arc, OnceLock},
};

/// The pages that are here.
const PAGES: [&str; 9] = ["home", "livetv", "cameras", "prayer", "quran", "apps", "news", "settings", "search"];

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
    /// The part of the settings it's passing over, and when it shows.
    part_at: Option<(String, f64)>,
    pub slide_at: f64,
    /// The other version showed a page of its own since.
    pub left: bool,
    /// How often this changed a setting (what the other version had before that is old), and what it was asked.
    sets: i64,
    asked: u32,
    answers: HashMap<u32, Then>,
    learn: Option<f64>,
    /// Someone was here: the other version is told now and then.
    active: f64,
    /// Whoever recites; and where reading stopped, until it's saved.
    reciter: Option<std::sync::mpsc::Sender<sound::Do>>,
    read_at: Option<(usize, f64)>,
}
type Then = Box<dyn FnOnce(&mut Ui, Value)>;

pub fn say(v: Value) {
    let mut o = std::io::stdout().lock();
    let _ = writeln!(o, "{v}");
    let _ = o.flush();
}

impl Ui {
    /// Tests: the lists it wants, at once.
    fn lists_now(&mut self) {
        self.ready();
        let dir = self.app.o.dir.clone();
        for f in std::mem::take(&mut self.app.tv.want) {
            tv::came(self, f.go(&dir))
        }
    }
    /// wake: something has come that a page may show.
    fn new(o: store::Store, look: Look, wake: Arc<dyn Fn() + Send + Sync>) -> Ui {
        let (res, dir) = (o.res.clone(), o.dir.clone());
        let kept = quran::Kept::new(quran::dir(&o), wake);
        let now = Local::now();
        let app = App {
            calendar: times::Calendar::new(&o), times: times::now(&o, now), o, page: "home".into(), menu: false, weather: None, news: Default::default(), news_loading: false, now, sleep: String::new(),
            photo: Default::default(), one: 0, slide: 0, deep: false, about: String::new(), menu_at: String::new(), family: vec![], eid: String::new(), ramadan: None,
            section: "appearance".into(), find: String::new(), unlocked: false, armed: None, sheets: vec![], toast: None, info: json!({}), seek: Default::default(),
            part: "surahs".into(), recite: Default::default(), kept, tv: Default::default(), cams: Default::default(),
        };
        Ui { app, nest: Nest::default(), wall: Default::default(), look, fonts: text::Type::new(res.clone()), pics: pics::Pics::new(res, dir.join("pics")), dirty: true, shown: false, peek: None, told: None, clock: 0.0, look_at: None, part_at: None, slide_at: 14000.0, left: false, sets: 0, asked: 0, answers: HashMap::new(), learn: None, active: f64::MIN, reciter: None, read_at: None }
    }
    fn bar(&self) -> &'static str {
        homes::bar(&self.app.o.str("layout"))
    }
    pub fn make(&mut self) {
        if self.app.page == "livetv" && self.app.tv.play.is_none() {
            tv::ready(&mut self.app)
        }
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
    /// n: how many of this version's own changes are in it already.
    pub fn settings(&mut self, v: Value, n: Option<i64>) {
        if n.is_some_and(|n| n < self.sets) {
            return;
        }
        let was = std::mem::take(&mut self.app.o.all);
        self.app.o.put(v);
        // (Mostly it only says again what was changed here.)
        if was != self.app.o.all {
            if cams::changed(&was, &self.app.o.all) {
                self.app.cams = Default::default()
            }
            self.fresh()
        }
    }
    /// Settings changed: everything as they say.
    fn fresh(&mut self) {
        self.app.tick(self.app.now);
        self.resize(self.look.wide, self.look.high, self.look.px);
        self.wall.choose(&self.app.o, self.app.times.night);
    }
    /// One setting, changed here: it shows at once, and the other version saves it.
    pub fn put(&mut self, path: &str, v: Value) {
        self.save(path, v);
        self.fresh()
    }
    pub fn save(&mut self, path: &str, v: Value) {
        self.sets += 1;
        self.app.o.set(path, v.clone());
        say(json!({ "nest-set": { "path": path, "value": v, "n": self.sets } }));
    }
    /// The other version does something; then: with what came of it.
    pub fn ask(&mut self, what: &str, args: Value, then: impl FnOnce(&mut Ui, Value) + 'static) {
        self.asked += 1;
        self.answers.insert(self.asked, Box::new(then));
        say(json!({ "nest-do": { "id": self.asked, "what": what, "args": args } }));
    }
    pub fn answer(&mut self, v: &Value) {
        if let Some(f) = self.answers.remove(&(v["id"].as_u64().unwrap_or(0) as u32)) {
            f(self, v["value"].clone());
            self.dirty = true;
        }
    }
    /// What some settings show that only the other version knows.
    fn learn(&mut self) {
        let (k, s) = match self.app.section.as_str() {
            "phone" | "cameras" => ("panel", true),
            "prayer" => ("voices", self.app.info["voices"].is_null()),
            _ => return,
        };
        if s && self.app.page == "settings" {
            self.ask(k, Value::Null, move |u, v| u.app.info[k] = v)
        }
    }
    pub fn learn_soon(&mut self) {
        self.learn = Some(self.clock + 700.0)
    }
    /// A word along the bottom.
    pub fn toast(&mut self, s: String) {
        let long = (s.chars().count() as f64 * 90.0).max(6000.0);
        self.app.toast = (!s.is_empty()).then_some((s, self.clock + long));
        self.dirty = true;
    }
    /// Opens a window over the page.
    pub fn open(&mut self, sheet: rows::Sheet) {
        self.asked += 1;
        let from = self.nest.at.clone();
        self.app.sheets.push(rows::Over { sheet, from, id: self.asked });
        self.make();
        self.begin();
    }
    pub fn shut(&mut self) {
        if let Some(s) = self.app.sheets.pop() {
            self.make();
            self.highlight(&s.from);
        }
    }
    pub fn type_in(&mut self, title: &str, hint: &str, path: &'static str, clean: fn(&str) -> String) {
        let s = rows::typing(&self.app, self.app.t(title), self.app.t(hint), &self.app.o.str(path), move |u, v| u.put(path, json!(clean(&v))));
        self.open(s)
    }
    /// The highlight into a part of the page.
    pub fn into(&mut self, part: &str) {
        self.ready();
        if let Some(b) = self.nest.part(part) {
            self.nest.focus(b, true, &With { look: &self.look, fonts: &self.fonts, pics: &self.pics });
        }
    }
    fn begin(&mut self) -> bool {
        self.nest.begin(&With { look: &self.look, fonts: &self.fonts, pics: &self.pics })
    }
    fn close_all(&mut self) {
        self.app.sheets.clear();
        self.app.armed = None;
    }
    pub fn show(&mut self, page: &str, section: &str, menu: bool) {
        let menu = menu && self.bar() != "none";
        if std::mem::take(&mut self.left) {
            self.close_all();
            self.app.unlocked = false;
            self.app.page.clear();
        }
        let section = if section == self.app.section { "" } else { section };
        self.section(section);
        // It was here already, behind something else: just as it was.
        if !menu && !self.app.menu && self.app.page == page && section.is_empty() && !self.nest.at.starts_with("menu:") {
            (self.shown, self.told, self.dirty) = (true, None, true);
            return;
        }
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
    /// A part of the settings.
    fn section(&mut self, s: &str) {
        if settings::is_section(s) {
            (self.app.section, self.dirty) = (s.into(), true);
            self.app.find.clear();
            say(json!({ "nest-section": s }));
            self.learn();
        }
    }
    /// Someone is here (the other version starts the screensaver when nobody is).
    pub fn here(&mut self) {
        if self.clock - self.active > 15000.0 {
            self.active = self.clock;
            say(json!({ "nest-active": true }));
        }
    }
    fn page(&mut self, p: &str) {
        if self.app.page != p {
            self.close_all();
            self.app.unlocked &= p == "settings";
            if self.app.page == "search" {
                self.app.seek = Default::default();
            }
            self.app.page = p.into();
            tv::stop(self);
            if p == "quran" {
                self.app.kept.refresh();
            }
            self.nest.top();
            self.told = Some(self.clock + 700.0);
        }
        self.wall.page(p == "home", self.clock);
        self.dirty = true;
    }
    pub fn highlight(&mut self, key: &str) {
        self.ready();
        if let Some(b) = self.nest.find(key) {
            self.nest.focus(b, true, &With { look: &self.look, fonts: &self.fonts, pics: &self.pics });
        }
    }
    /// The highlight onto the page; a page without buttons keeps it in the menu.
    fn inside(&mut self) {
        self.ready();
        // (Live TV: onto the channels, if they're there already.)
        if self.app.page == "livetv" && !self.app.tv.shown.is_empty() {
            return self.into("tv:list");
        }
        if !self.begin() {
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
    /// It's here. (Live TV: when there's something to play it with.)
    fn has(&self, page: &str) -> bool {
        PAGES.contains(&page) && (!["livetv", "cameras"].contains(&page) || !self.app.tv.none)
    }
    pub fn go(&mut self, page: &str, section: &str) {
        self.peek = None;
        if self.has(page) {
            self.section(section);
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
            Act::Run(f) => {
                f(self);
                self.moved()
            }
            Act::Go(p, s) => self.go(&p, &s),
            Act::App(id) => say(json!({ "nest-go": { "app": id } })),
            Act::Read(url) => say(json!({ "nest-go": { "read": url } })),
            Act::Watch(i) => {
                let l = self.app.channels().into_iter().map(|c| std::sync::Arc::new(lists::Stream::of(c))).collect();
                tv::play(self, l, i)
            }
        }
    }
    /// A key. False: it's nothing here.
    pub fn key(&mut self, k: &str) -> bool {
        if tv::key(self, k) {
            return true;
        }
        match k {
            "ArrowLeft" => self.arrow(0),
            "ArrowUp" => self.arrow(1),
            "ArrowRight" => self.arrow(2),
            "ArrowDown" => self.arrow(3),
            "Enter" => self.press(),
            "Escape" | "GoBack" => self.back(),
            _ => return false,
        }
        true
    }
    /// An arrow: 0 left, 1 up, 2 right, 3 down.
    pub fn arrow(&mut self, way: u8) {
        self.ready();
        let rtl = self.app.o.words.rtl;
        let (out, inward) = if self.bar() == "top" { (1, 3) } else if rtl { (2, 0) } else { (0, 2) };
        let at = self.nest.find(&self.nest.at);
        if let Some(f) = at.and_then(|b| self.nest.tree.n[b].on_key.clone()) {
            if f(self, way) {
                return;
            }
        }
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
            Went::No if way == out && !self.app.menu && self.app.sheets.is_empty() => self.menu(),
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
        // Passing over a part of the settings shows it.
        if self.app.page == "settings" && self.app.sheets.is_empty() {
            let s = self.nest.at.strip_prefix("sec:").filter(|s| settings::is_section(s) && (*s != self.app.section || !self.app.find.is_empty())).map(String::from);
            self.part_at = s.map(|s| (s, self.clock + 60.0));
            if self.app.armed.as_ref().is_some_and(|a| a.0 != self.nest.at) {
                (self.app.armed, self.dirty) = (None, true);
            }
        }
        self.quran_moved();
        self.tv_moved();
        if self.app.page == "quran" && self.app.armed.as_ref().is_some_and(|a| a.0 != self.nest.at) {
            (self.app.armed, self.dirty) = (None, true);
        }
        self.look_at = (self.app.about != self.nest.at && self.app.page == "home" && self.app.o.str("layout") == "discover").then_some(self.clock + 110.0);
    }
    /// Resting on an entry of the side menu shows its page.
    fn rested(&mut self) {
        self.peek = self.nest.at.strip_prefix("menu:").filter(|p| self.has(p) && *p != self.app.page).map(|p| (p.into(), self.clock + 120.0));
    }
    pub fn back(&mut self) {
        if !self.app.sheets.is_empty() {
            return self.shut();
        }
        if self.app.page == "settings" && !self.app.menu && !self.app.locked() && !self.nest.at.starts_with("sec:") {
            let to = if self.app.find.is_empty() { format!("sec:{}", self.app.section) } else { "sec:find".into() };
            self.highlight(&to);
            return self.moved();
        }
        if self.app.page == "livetv" && !self.app.menu && self.nest.at.starts_with("ch:") {
            self.into("tv:cats");
            return self.moved();
        }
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
            self.moved();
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
        if let Some((s, _)) = self.part_at.clone().filter(|x| x.1 <= clock) {
            self.part_at = None;
            self.section(&s);
        }
        if self.learn.is_some_and(|t| t <= clock) {
            self.learn = None;
            self.learn();
        }
        for t in [&mut self.app.armed, &mut self.app.toast] {
            if t.as_ref().is_some_and(|x| x.1 <= clock) {
                (*t, self.dirty) = (None, true);
            }
        }
        rows::late(self);
        search::late(self);
        let reading = self.quran_late();
        let tv = self.tv_late();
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
        [tv, self.peek.as_ref().map(|x| x.1), self.told, self.look_at, self.learn, self.app.seek.due[0], self.app.seek.due[1], reading, rows::due(self), self.part_at.as_ref().map(|x| x.1), self.app.armed.as_ref().map(|x| x.1), self.app.toast.as_ref().map(|x| x.1)].into_iter().flatten().reduce(f64::min)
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
    let tell: Arc<OnceLock<window::Tell>> = Arc::default();
    let t = tell.clone();
    let ui = Ui::new(o, look, Arc::new(move || if let Some(t) = t.get() { t(window::Msg::Wake) }));
    if let Some(f) = arg("--check") {
        return check(&ui, &f);
    }
    if let Some(f) = arg("--player") {
        std::process::exit(video::test(&f));
    }
    if let Some(f) = arg("--shots") {
        return shots(ui, &f);
    }
    let mut ui = ui;
    ui.app.tv.alone = arg("--watch").is_some();
    window::run(ui, &tell);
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
        ui.app.info = q["info"].clone();
        ui.close_all();
        (ui.app.page, ui.app.toast, ui.app.part) = (String::new(), None, "surahs".into());
        ui.app.section = "appearance".into();
        ui.show(q["page"].as_str().unwrap_or("home"), q["section"].as_str().unwrap_or(""), q["menu"] == true);
        ui.app.recite = sound::State { active: q["recite"].is_u64(), playing: true, index: q["recite"].as_u64().unwrap_or(0) as usize, who: "ar.husary".into(), times: 1, ..Default::default() };
        ui.dirty = true;
        for k in q["keys"].as_str().unwrap_or("").chars() {
            match k {
                'l' => drop(ui.key("ArrowLeft")),
                'u' => drop(ui.key("ArrowUp")),
                'r' => drop(ui.key("ArrowRight")),
                'd' => drop(ui.key("ArrowDown")),
                'o' => drop(ui.key("Enter")),
                'b' => drop(ui.key("Escape")),
                'y' | 'x' => drop(ui.key(&k.to_string())),
                'P' => drop(ui.key("PageDown")),
                _ => {}
            }
            let c = ui.clock + 1000.0;
            ui.late(c);
            ui.lists_now();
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
