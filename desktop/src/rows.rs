//! The settings' lines (what one says and what the remote does to it), and the windows that open over a page: more lines, a PIN, typing, the countries.
use crate::{
    quran,
    el::{Act, Back, Tree},
    look::{Grad, Look},
    shell::App,
    store::{text, Store},
    Ui,
};
use serde_json::{json, Value};
use std::{collections::HashMap, rc::Rc};

pub type Run = Rc<dyn Fn(&mut Ui)>;
#[derive(Clone, Copy, PartialEq)]
pub enum Kind {
    Title,
    Note,
    Option,
    Toggle,
    Slider,
    Action,
    Drawn,
}
type Draw = Box<dyn Fn(&mut Tree, &App, &Look)>;
type Step = Rc<dyn Fn(&mut Ui, i32)>;
pub struct Row {
    pub kind: Kind,
    pub label: String,
    pub hint: String,
    pub icon: &'static str,
    pub confirm: bool,
    pub danger: bool,
    pub first: bool,
    said: String,
    dots: usize,
    dot: usize,
    on: bool,
    part: f32,
    track: Option<Grad>,
    step: Option<Step>,
    act: Option<Run>,
    draw: Option<Draw>,
}
impl Row {
    pub fn first(&mut self) -> &mut Row {
        self.first = true;
        self
    }
    /// It asks once more.
    pub fn sure(&mut self) -> &mut Row {
        self.confirm = true;
        self
    }
    pub fn danger(&mut self) -> &mut Row {
        self.danger = true;
        self.sure()
    }
}

/// The same value, whichever way a number is written.
pub fn same(a: &Value, b: &Value) -> bool {
    a == b || a.as_f64().zip(b.as_f64()).is_some_and(|(a, b)| (a - b).abs() < 1e-9)
}
pub fn choices<V: Into<Value> + Clone>(l: &[(V, &str)]) -> Vec<(Value, String)> {
    l.iter().map(|(v, s)| (v.clone().into(), s.to_string())).collect()
}

/// Writes lines down, one after the other. Labels and hints are English and are translated here.
pub struct Rows<'a> {
    pub a: &'a App,
    pub list: Vec<Row>,
}
impl<'a> Rows<'a> {
    pub fn new(a: &'a App) -> Rows<'a> {
        Rows { a, list: vec![] }
    }
    pub fn o(&self) -> &'a Store {
        &self.a.o
    }
    pub fn t(&self, s: &str) -> String {
        self.a.t(s)
    }
    pub fn with(&self, s: &str, v: &[(&str, &str)]) -> String {
        self.a.o.words.with(s, v)
    }
    fn add(&mut self, kind: Kind, label: String, hint: String) -> &mut Row {
        self.list.push(Row { kind, label, hint, icon: "", confirm: false, danger: false, first: false, said: String::new(), dots: 0, dot: 0, on: false, part: 0.0, track: None, step: None, act: None, draw: None });
        self.list.last_mut().unwrap()
    }
    pub fn title(&mut self, s: &str) {
        self.add(Kind::Title, self.t(s), String::new());
    }
    /// (Already translated: often something is filled in.)
    pub fn note(&mut self, s: &str) {
        self.add(Kind::Note, self.t(s), String::new());
    }
    /// One of several; now: the value it has.
    pub fn option(&mut self, label: &str, hint: &str, now: &Value, all: Vec<(Value, String)>, set: impl Fn(&mut Ui, &Value) + 'static) -> &mut Row {
        let i = all.iter().position(|x| same(&x.0, now)).unwrap_or(0);
        let said = all.get(i).map_or(String::new(), |x| self.t(&x.1));
        let n = all.len();
        let r = self.add(Kind::Option, self.t(label), self.t(hint));
        (r.said, r.dots, r.dot) = (said, n, i);
        let vals: Vec<Value> = all.into_iter().map(|x| x.0).collect();
        let step: Step = Rc::new(move |u, d| {
            if n > 0 {
                set(u, &vals[(i as i64 + d as i64).rem_euclid(n as i64) as usize])
            }
        });
        let s = step.clone();
        r.act = Some(Rc::new(move |u| s(u, 1)));
        r.step = Some(step);
        r
    }
    pub fn toggle(&mut self, label: &str, hint: &str, now: bool, set: impl Fn(&mut Ui, bool) + 'static) -> &mut Row {
        let r = self.add(Kind::Toggle, self.t(label), self.t(hint));
        r.on = now;
        let set = Rc::new(set);
        let s = set.clone();
        r.act = Some(Rc::new(move |u| s(u, !now)));
        r.step = Some(Rc::new(move |u, _| set(u, !now)));
        r
    }
    #[allow(clippy::too_many_arguments)]
    pub fn slider(&mut self, label: &str, hint: &str, now: f64, min: i32, max: i32, by: i32, say: impl Fn(i32) -> String, track: Option<Grad>, set: impl Fn(&mut Ui, i32) + 'static) -> &mut Row {
        let n = now.round() as i32;
        let said = self.t(&say(n));
        let r = self.add(Kind::Slider, self.t(label), self.t(hint));
        (r.said, r.part, r.track) = (said, ((now - min as f64) / (max - min) as f64).clamp(0.0, 1.0) as f32, track);
        r.step = Some(Rc::new(move |u, d| set(u, (n + d * by).clamp(min, max))));
        r
    }
    pub fn action(&mut self, label: &str, hint: &str, icon: &'static str, run: impl Fn(&mut Ui) + 'static) -> &mut Row {
        let r = self.add(Kind::Action, self.t(label), self.t(hint));
        r.icon = icon;
        r.act = Some(Rc::new(run));
        r
    }
    pub fn drawn(&mut self, f: impl Fn(&mut Tree, &App, &Look) + 'static) {
        self.add(Kind::Drawn, String::new(), String::new()).draw = Some(Box::new(f));
    }
    // What most lines do: one setting, by its path.
    pub fn pick(&mut self, label: &str, hint: &str, path: &'static str, all: Vec<(Value, String)>, or: impl Into<Value>) -> &mut Row {
        let now = Some(self.o().get(path)).filter(|v| !v.is_null() && !all.iter().all(|x| !same(&x.0, v))).cloned().unwrap_or_else(|| or.into());
        self.option(label, hint, &now, all, move |u, v| u.put(path, v.clone()))
    }
    pub fn flip(&mut self, label: &str, hint: &str, path: &'static str, or: bool) -> &mut Row {
        self.toggle(label, hint, self.o().on(path, or), move |u, v| u.put(path, v.into()))
    }
    pub fn percent(&mut self, label: &str, hint: &str, path: &'static str, min: i32, max: i32, by: i32) -> &mut Row {
        self.slider(label, hint, self.o().num(path, 0.0), min, max, by, |n| format!("{n}%"), None, move |u, v| u.put(path, v.into()))
    }
    /// Something for the other version to do.
    pub fn does(&mut self, label: &str, hint: &str, icon: &'static str, what: &'static str) -> &mut Row {
        self.action(label, hint, icon, move |u| u.ask(what, Value::Null, |_, _| {}))
    }
}

const ROW: &str = "focus-row flex min-h-[4.6rem] items-center justify-between gap-[2rem] rounded-[1.1rem] px-[1.5rem] py-[0.9rem] text-start";
/// id: what the lines' names start with, so the highlight finds the same one again.
pub fn draw(e: &mut Tree, a: &App, l: &Look, rows: Vec<Row>, id: &str) {
    let mut seen: HashMap<String, usize> = HashMap::new();
    for (i, r) in rows.into_iter().enumerate() {
        match r.kind {
            Kind::Title => {
                e.text(&r.label, &format!("px-[1.5rem] pb-[0.4rem] {} text-[0.9rem] font-bold uppercase tracking-[0.18em] text-ink-faint", if i > 0 { "pt-[1.6rem]" } else { "" }));
                continue;
            }
            Kind::Note => {
                e.text(&r.label, "px-[1.5rem] pb-[0.4rem] pt-[0.6rem] text-[1rem] leading-relaxed text-ink-faint");
                continue;
            }
            Kind::Drawn => {
                e.boxed("", |e| r.draw.unwrap()(e, a, l));
                continue;
            }
            _ => {}
        }
        let mut k = format!("{id}:{}", r.label);
        let n = seen.entry(k.clone()).and_modify(|n| *n += 1).or_insert(1);
        if *n > 1 {
            k = format!("{k}#{n}")
        }
        let armed = a.armed.as_ref().is_some_and(|x| x.0 == k);
        let (f, key, sure) = (r.act.clone(), k.clone(), r.confirm);
        let act = Act::run(move |u| {
            if sure && u.app.armed.as_ref().is_none_or(|x| x.0 != key) {
                u.app.armed = Some((key.clone(), u.clock + 4000.0));
                u.dirty = true;
            } else if let Some(f) = &f {
                u.app.armed = None;
                f(u)
            }
        });
        e.button(&k, ROW, act, |e| {
            e.me().first = r.first;
            if let Some(f) = r.step.clone() {
                e.me().on_key = Some(Rc::new(move |u, way| {
                    if way % 2 == 0 {
                        f(u, if way == 0 { -1 } else { 1 });
                    }
                    way % 2 == 0
                }));
            }
            e.boxed("min-w-0", |e| {
                e.text(&r.label, "text-[1.25rem] font-semibold");
                let h = if armed { a.t("Press OK again to confirm") } else { r.hint.clone() };
                if !h.is_empty() {
                    e.text(&h, "dim-on-focus mt-[0.15rem] text-[0.95rem] text-ink-faint");
                }
            });
            e.boxed("flex shrink-0 items-center gap-[0.6rem]", |e| match r.kind {
                Kind::Option => {
                    let side = if l.rtl { ["i:chevron-right", "i:chevron-left"] } else { ["i:chevron-left", "i:chevron-right"] };
                    e.icon(side[0], "h-[1.3rem] w-[1.3rem] opacity-0 group-focus:opacity-60");
                    e.text(&r.said, "accent-on-focus min-w-[9rem] text-center text-[1.2rem] font-semibold text-accent");
                    e.icon(side[1], "h-[1.3rem] w-[1.3rem] opacity-0 group-focus:opacity-60");
                    if r.dots <= 7 {
                        e.boxed("ms-[0.4rem] flex gap-[0.3rem]", |e| {
                            for j in 0..r.dots {
                                e.boxed(&format!("h-[0.4rem] w-[0.4rem] rounded-full bg-current {}", if j == r.dot { "" } else { "opacity-25" }), |_| {})
                            }
                        })
                    }
                }
                Kind::Toggle => e.boxed("relative h-[2rem] w-[3.6rem]", |e| {
                    e.boxed(&format!("absolute inset-0 rounded-full {}", if r.on { "bg-accent" } else { "bg-current opacity-30" }), |_| {});
                    e.boxed(&format!("absolute top-[0.25rem] h-[1.5rem] w-[1.5rem] rounded-full bg-white {}", if r.on { "left-[1.85rem]" } else { "left-[0.25rem]" }), |_| {});
                }),
                Kind::Slider => {
                    e.boxed("relative h-[0.5rem] w-[16rem] rounded-full bg-current/20", |e| {
                        e.me().ltr = true;
                        match r.track {
                            Some(g) => e.me().back = Some(Back::Grad(g)),
                            None => e.boxed(&format!("absolute inset-y-0 left-0 rounded-full bg-accent w-[{}%]", r.part * 100.0), |_| {}),
                        }
                        e.boxed(&format!("absolute top-[-0.4rem] h-[1.3rem] w-[1.3rem] rounded-full border-[0.2rem] border-white bg-accent left-[calc({}%-0.65rem)]", r.part * 100.0), |_| {});
                    });
                    e.text(&r.said, "tabular w-[4.5rem] text-right text-[1.15rem] font-semibold");
                }
                _ => {
                    if !r.icon.is_empty() {
                        e.icon(r.icon, &format!("h-[1.6rem] w-[1.6rem] {}", if r.danger { "text-red-400" } else { "accent-on-focus text-accent" }));
                    }
                }
            });
        });
    }
}

// ------------------------------------------------------------------ windows
type Fill = Rc<dyn Fn(&mut Rows)>;
/// A line of a short list, and what it does.
pub struct Item {
    icon: &'static str,
    label: String,
    hint: String,
    on: bool,
    act: Rc<dyn Fn(&mut Ui)>,
}
impl Item {
    pub fn new(icon: &'static str, label: String, act: impl Fn(&mut Ui) + 'static) -> Item {
        Item { icon, label, hint: String::new(), on: false, act: Rc::new(act) }
    }
    pub fn hint(mut self, s: String) -> Item {
        self.hint = s;
        self
    }
    pub fn on(mut self, on: bool) -> Item {
        self.on = on;
        self
    }
}
/// Something over the page that has the keys until it's closed.
pub enum Sheet {
    /// A short list: what can be done with something, or one of them to choose.
    Menu { title: String, items: Rc<dyn Fn(&App) -> Vec<Item>> },
    /// The Qur'an, open; and what a verse of it means.
    Read(quran::Reader),
    Tafsir(usize),
    Lines { title: String, hint: String, done: String, fill: Fill },
    Pin { title: String, hint: String, pin: String, wrong: Option<f64>, check: Rc<dyn Fn(&mut Ui, &str) -> bool> },
    Type { title: String, hint: String, s: String, all: bool, web: bool, port: String, secret: bool, seen: bool, shift: bool, signs: bool, arabic: bool, real: bool, save_as: String, save: Rc<dyn Fn(&mut Ui, String)> },
    Lands { title: String, only: Option<Vec<String>>, many: bool, now: Rc<dyn Fn(&App) -> Vec<String>>, pick: Rc<dyn Fn(&mut Ui, &Value)> },
}
pub struct Over {
    pub sheet: Sheet,
    /// The button the highlight goes back to.
    pub from: String,
    pub id: u32,
}
pub fn lines(title: &str, hint: &str, done: &str, fill: impl Fn(&mut Rows) + 'static) -> Sheet {
    Sheet::Lines { title: title.into(), hint: hint.into(), done: done.into(), fill: Rc::new(fill) }
}
pub fn pin(title: String, hint: String, check: impl Fn(&mut Ui, &str) -> bool + 'static) -> Sheet {
    Sheet::Pin { title, hint, pin: String::new(), wrong: None, check: Rc::new(check) }
}
pub fn typing(a: &App, title: String, hint: String, value: &str, save: impl Fn(&mut Ui, String) + 'static) -> Sheet {
    Sheet::Type { title, hint, s: value.into(), all: !value.is_empty(), web: false, port: String::new(), secret: false, seen: false, shift: false, signs: false, arabic: a.o.words.lang == "ar", real: false, save_as: "Save".into(), save: Rc::new(save) }
}
pub fn lands(title: String, only: Option<Vec<String>>, many: bool, now: impl Fn(&App) -> Vec<String> + 'static, pick: impl Fn(&mut Ui, &Value) + 'static) -> Sheet {
    Sheet::Lands { title, only, many, now: Rc::new(now), pick: Rc::new(pick) }
}
impl Sheet {
    /// An address: other keys, and nothing hidden behind another layer.
    pub fn web(mut self, p: &str) -> Sheet {
        if let Sheet::Type { web, port, .. } = &mut self {
            (*web, *port) = (true, p.into())
        }
        self
    }
    pub fn private(mut self) -> Sheet {
        if let Sheet::Type { secret, arabic, .. } = &mut self {
            (*secret, *arabic) = (true, false)
        }
        self
    }
    /// What's there is only its beginning: typing goes on after it.
    pub fn typed(mut self) -> Sheet {
        if let Sheet::Type { all, arabic, .. } = &mut self {
            (*all, *arabic) = (false, false)
        }
        self
    }
    pub fn button(mut self, s: &str) -> Sheet {
        if let Sheet::Type { save_as, .. } = &mut self {
            *save_as = s.into()
        }
        self
    }
}

pub fn land(o: &Store, code: &str) -> Value {
    let l = o.list("countries");
    l.iter().find(|c| c["code"].as_str().is_some_and(|x| x.eq_ignore_ascii_case(if code.eq_ignore_ascii_case("uk") { "GB" } else { code }))).cloned().unwrap_or(Value::Null)
}
pub fn land_name(c: &Value, ar: bool) -> String {
    let g = |k: &str| c[k].as_str().filter(|s| !s.is_empty()).map(String::from);
    if ar { g("ar") } else { None }.or_else(|| g("short")).or_else(|| g("name")).unwrap_or_default()
}

const LETTERS: &[&str] = &["1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,.-"];
const ARABIC: &[&str] = &["1234567890", "ضصثقفغعهخح", "جدشسيبلاتن", "مكطئءؤرىةو", "زظذأإآ،؟.-"];
const SIGNS: &[&str] = &["!@#$%^&*()", "-_+=?/\\|~`", "[]{}<>;:\"'", "€£¥¢§°•…¿¡"];
const WEB: &[&str] = &["1234567890", "qwertyuiop", "asdfghjkl:", "zxcvbnm./-"];

fn put(u: &mut Ui, x: &str) {
    if let Some(Over { sheet: Sheet::Type { s, all, .. }, .. }) = u.app.sheets.last_mut() {
        if std::mem::take(all) {
            s.clear()
        }
        s.push_str(x);
    }
    u.dirty = true;
}
/// Changes what's typed.
fn edit(u: &mut Ui, f: impl FnOnce(&mut String)) {
    if let Some(Over { sheet: Sheet::Type { s, all, .. }, .. }) = u.app.sheets.last_mut() {
        if std::mem::take(all) {
            s.clear()
        }
        f(s);
    }
    u.dirty = true;
}
fn number(u: &mut Ui, k: &str) {
    let mut full = None;
    if let Some(Over { sheet: Sheet::Pin { pin, wrong, check, .. }, .. }) = u.app.sheets.last_mut() {
        *wrong = None;
        if k == "back" {
            pin.pop();
        } else if pin.len() < 4 {
            pin.push_str(k)
        }
        if pin.len() == 4 {
            full = Some((pin.clone(), check.clone()))
        }
    }
    u.dirty = true;
    if let Some((p, check)) = full {
        if !check(u, &p) {
            let till = u.clock + 900.0;
            if let Some(Over { sheet: Sheet::Pin { pin, wrong, .. }, .. }) = u.app.sheets.last_mut() {
                (*pin, *wrong) = (String::new(), Some(till))
            }
        }
    }
}
fn save(u: &mut Ui) {
    if let Some(Over { sheet: Sheet::Type { s, save, .. }, .. }) = u.app.sheets.last() {
        let (s, save) = (s.clone(), save.clone());
        u.shut();
        save(u, s);
    }
}
/// A key of a real keyboard. False: not for it.
pub fn typed(u: &mut Ui, k: &str) -> bool {
    match u.app.sheets.last_mut().map(|o| &mut o.sheet) {
        Some(Sheet::Type { real, .. }) => match k {
            "Backspace" => {
                edit_back(u);
                true
            }
            // (Once someone types on it, Enter and Space are the keyboard's, too.)
            "Enter" if *real => {
                save(u);
                true
            }
            " " if !*real => false,
            k if k.chars().count() == 1 => {
                *real = true;
                put(u, k);
                true
            }
            _ => false,
        },
        Some(Sheet::Pin { .. }) => match k {
            "Backspace" => {
                number(u, "back");
                true
            }
            k if k.len() == 1 && k.as_bytes()[0].is_ascii_digit() => {
                number(u, k);
                true
            }
            _ => false,
        },
        // The search page has its own line to type in.
        None if u.app.page == "search" && !u.app.menu => match k {
            "Backspace" => crate::search::erase(u),
            " " if u.app.seek.text.is_empty() => false,
            k if k.chars().count() == 1 => {
                crate::search::put(u, k);
                true
            }
            _ => false,
        },
        _ => false,
    }
}
fn edit_back(u: &mut Ui) {
    edit(u, |s| {
        s.pop();
    })
}
/// When something in it changes by itself.
pub fn due(u: &Ui) -> Option<f64> {
    u.app.sheets.last().and_then(|o| if let Sheet::Pin { wrong, .. } = &o.sheet { *wrong } else { None })
}
pub fn late(u: &mut Ui) {
    let clock = u.clock;
    if let Some(Over { sheet: Sheet::Pin { wrong, .. }, .. }) = u.app.sheets.last_mut() {
        if wrong.is_some_and(|t| t <= clock) {
            *wrong = None;
            u.dirty = true;
        }
    }
}

impl Over {
    pub fn build(&self, e: &mut Tree, a: &App, l: &Look) {
        if let Sheet::Read(r) = &self.sheet {
            return r.build(e, a, l);
        }
        let id = format!("sheet{}", self.id);
        e.boxed("fixed inset-0 z-[70] flex items-center justify-center bg-black/65", |e| {
            e.me().modal = true;
            match &self.sheet {
                Sheet::Read(_) => {}
                Sheet::Tafsir(i) => quran::tafsir(e, a, *i),
                Sheet::Menu { title, items } => e.boxed("glass-strong flex max-h-[80vh] w-[34rem] flex-col rounded-[1.6rem] p-[1.6rem] shadow-2xl", |e| {
                    e.text(title, "mb-[1rem] px-[0.4rem] text-[1.3rem] font-bold");
                    e.boxed("min-h-0 flex-1 overflow-y-auto", |e| {
                        e.me().key = id.clone();
                        for (i, x) in items(a).into_iter().enumerate() {
                            e.button(&format!("{id}:{i}"), if x.icon.is_empty() { "focus-row mb-[0.35rem] flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.8rem] text-start text-[1.1rem] font-semibold" } else { "focus-row mb-[0.4rem] flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.85rem] text-start text-[1.15rem] font-semibold" }, Act::Run(x.act), |e| {
                                e.me().first = x.on;
                                if !x.icon.is_empty() {
                                    e.icon(x.icon, "h-[1.3rem] w-[1.3rem] shrink-0 text-accent");
                                }
                                e.boxed("min-w-0 flex-1", |e| {
                                    e.text(&x.label, "truncate");
                                    if !x.hint.is_empty() {
                                        e.text(&x.hint, "truncate text-[0.9rem] font-normal opacity-60");
                                    }
                                });
                                if x.on {
                                    e.boxed("h-[0.7rem] w-[0.7rem] shrink-0 rounded-full bg-accent", |_| {})
                                }
                            })
                        }
                    });
                }),
                Sheet::Lines { title, hint, done, fill } => e.boxed("glass-strong flex max-h-[88vh] w-[56rem] flex-col rounded-[1.8rem] p-[1.6rem] shadow-2xl", |e| {
                    if !title.is_empty() {
                        e.text(title, "px-[0.6rem] text-[1.7rem] font-bold");
                    }
                    if !hint.is_empty() {
                        e.text(hint, "px-[0.6rem] pt-[0.2rem] text-[1.05rem] text-ink-dim");
                    }
                    e.boxed("mt-[1rem] min-h-0 flex-1 overflow-y-auto px-[0.2rem] py-[0.2rem]", |e| {
                        e.me().key = id.clone();
                        let mut r = Rows::new(a);
                        fill(&mut r);
                        draw(e, a, l, r.list, &id);
                        e.boxed("flex pt-[0.8rem] pb-[0.2rem]", |e| {
                            e.button(&format!("{id}:done"), &format!("focus-row rounded-full {} px-[1.6rem] py-[0.7rem] text-[1.15rem]", if done == "Close" { "bg-ink/10 font-semibold" } else { "bg-accent font-bold text-on-accent" }), Act::run(|u| u.shut()), |e| {
                                e.text(&a.t(done), "");
                            })
                        });
                    });
                }),
                Sheet::Pin { title, hint, pin, wrong, .. } => pad(e, a, title, hint, pin.len(), wrong.is_some()),
                Sheet::Type { .. } => keys(e, a, &self.sheet),
                Sheet::Lands { title, only, many, now, .. } => {
                    let chosen = now(a);
                    let ar = a.o.words.lang == "ar";
                    let mut all: Vec<(&Value, String)> = a.o.list("countries").iter().filter(|c| only.as_ref().is_none_or(|l| l.iter().any(|x| c["code"] == x.as_str()))).map(|c| (c, land_name(c, ar))).collect();
                    let plain = |s: &str| s.replace(['أ', 'إ', 'آ'], "ا").replace("Å", "A").to_lowercase();
                    all.sort_by_cached_key(|x| plain(&x.1));
                    let mut firsts: Vec<(String, String)> = vec![];
                    for (c, n) in &all {
                        let x: String = plain(n).chars().take(1).collect::<String>().to_uppercase();
                        if firsts.iter().all(|f| f.0 != x) {
                            firsts.push((x, text(c, "code")))
                        }
                    }
                    e.boxed("glass-strong flex h-[88vh] w-[84rem] flex-col rounded-[2rem] p-[1.8rem] shadow-2xl", |e| {
                        e.boxed("flex items-center justify-between", |e| {
                            e.text(&if title.is_empty() { a.t("Choose your country") } else { title.clone() }, "text-[1.7rem] font-bold");
                            if *many {
                                e.button("country:done", "focus-row rounded-full bg-accent px-[1.6rem] py-[0.6rem] text-[1.15rem] font-bold text-on-accent", Act::run(|u| u.shut()), |e| {
                                    e.text(&a.o.words.with("Done ({n})", &[("n", &chosen.len().to_string())]), "");
                                })
                            }
                        });
                        e.boxed("mt-[1rem] flex flex-wrap gap-[0.4rem]", |e| {
                            for (x, c) in &firsts {
                                let c = c.clone();
                                e.button(&format!("letter:{x}"), "focus-row flex h-[2.6rem] min-w-[2.6rem] items-center justify-center rounded-[0.7rem] bg-ink/10 px-[0.6rem] text-[1.1rem] font-bold", Act::run(move |u| u.highlight(&format!("country:{c}"))), |e| {
                                    e.text(x, "");
                                })
                            }
                        });
                        e.boxed("mt-[1.2rem] min-h-0 flex-1 overflow-y-auto px-[0.4rem] pb-[0.6rem] pt-[0.2rem]", |e| {
                            e.me().key = "countries".into();
                            e.boxed("grid grid-cols-4 gap-[0.6rem]", |e| {
                                for (c, n) in &all {
                                    let code = text(c, "code");
                                    let on = chosen.contains(&code);
                                    let (cc, many) = ((*c).clone(), *many);
                                    let act = Act::run(move |u| {
                                        let Some(Over { sheet: Sheet::Lands { pick, .. }, .. }) = u.app.sheets.last() else { return };
                                        let pick = pick.clone();
                                        if !many {
                                            u.shut()
                                        }
                                        pick(u, &cc);
                                        u.dirty = true;
                                    });
                                    e.button(&format!("country:{code}"), &format!("focus-row flex items-center justify-between gap-[0.6rem] rounded-[0.9rem] px-[1.1rem] py-[0.8rem] text-start text-[1.1rem] font-semibold {}", if on { "bg-accent/20 text-accent" } else { "bg-ink/5" }), act, |e| {
                                        e.me().first = chosen.first() == Some(&code);
                                        e.text(n, "truncate");
                                        if on {
                                            e.icon("i:check", "h-[1.2rem] w-[1.2rem] shrink-0");
                                        }
                                    });
                                }
                            });
                        });
                    });
                }
            }
        });
    }
}

fn pad(e: &mut Tree, a: &App, title: &str, hint: &str, n: usize, wrong: bool) {
    e.boxed("glass-strong flex w-[30rem] flex-col items-center rounded-[2rem] p-[2.2rem] text-center shadow-2xl", |e| {
        e.icon("i:lock", "h-[2.2rem] w-[2.2rem] text-accent");
        e.text(title, "mt-[0.8rem] text-[1.6rem] font-bold");
        if !hint.is_empty() {
            e.text(hint, "mt-[0.3rem] text-[1rem] text-ink-dim");
        }
        e.boxed("mt-[1.4rem] flex justify-center gap-[0.9rem]", |e| {
            e.me().ltr = true;
            for i in 0..4 {
                e.boxed(&format!("h-[1.1rem] w-[1.1rem] rounded-full {}", if wrong { "bg-red-500" } else if i < n { "bg-accent" } else { "bg-current/25" }), |_| {})
            }
        });
        e.text(&if wrong { a.t("Wrong PIN") } else { " ".into() }, "h-[1.6rem] pt-[0.4rem] text-[0.95rem] text-red-400");
        e.boxed("mt-[0.6rem] grid w-full grid-cols-3 gap-[0.8rem]", |e| {
            e.me().ltr = true;
            for k in ["1", "2", "3", "4", "5", "6", "7", "8", "9", "back", "0", "ok"] {
                let act = Act::run(move |u| if k != "ok" { number(u, k) });
                e.button(&format!("pin:{k}"), &format!("focus-row flex h-[4rem] items-center justify-center rounded-[1.1rem] text-[1.6rem] font-semibold {}", if k == "ok" { "bg-accent text-on-accent" } else { "bg-current/10" }), act, |e| {
                    e.me().first = k == "1";
                    match k {
                        "back" => e.icon("i:delete", "h-[1.5rem] w-[1.5rem]"),
                        "ok" => e.text(&a.t("OK"), ""),
                        _ => e.text(k, ""),
                    };
                })
            }
        });
        e.button("pin:cancel", "focus-row mt-[1rem] rounded-full px-[1.4rem] py-[0.6rem] text-[1.05rem] text-ink-dim", Act::run(|u| u.shut()), |e| {
            e.text(&a.t("Cancel"), "");
        });
    });
}

fn keys(e: &mut Tree, a: &App, sheet: &Sheet) {
    let Sheet::Type { title, hint, s, all, web, port, secret, seen, shift, signs, arabic, save_as, .. } = sheet else { return };
    // One of its switches.
    fn set(f: impl Fn(&mut bool, &mut bool, &mut bool, &mut bool) + 'static) -> Act {
        Act::run(move |u| {
            if let Some(Over { sheet: Sheet::Type { shift, signs, arabic, seen, .. }, .. }) = u.app.sheets.last_mut() {
                f(shift, signs, arabic, seen)
            }
            u.dirty = true;
        })
    }
    fn key(e: &mut Tree, id: &str, label: &str, names: &str, act: Act) {
        e.button(&format!("key:{id}"), &format!("focus-row flex h-[3.6rem] items-center justify-center rounded-[0.9rem] {} font-semibold {} {names}", if names.contains("text-[") { "" } else { "text-[1.35rem]" }, if names.contains("bg-") { "" } else { "bg-ink/10" }), act, |e| {
            if label.starts_with("i:") { e.icon(label, "h-[1.5rem] w-[1.5rem]") } else { e.text(label, "whitespace-nowrap") };
        })
    }
    e.boxed("glass-strong w-[64rem] rounded-[2rem] p-[2rem] shadow-2xl", |e| {
        e.me().ltr = true;
        e.text(title, "text-[1.6rem] font-bold");
        if !hint.is_empty() {
            e.text(hint, "mt-[0.3rem] text-[1.05rem] text-ink-dim");
        }
        e.boxed("mt-[1.2rem] flex h-[3.8rem] items-center rounded-[1rem] bg-black/35 px-[1.3rem] text-[1.5rem]", |e| {
            if !s.is_empty() {
                e.text(&if *secret && !seen { "•".repeat(s.chars().count()) } else { s.clone() }, &format!("tabular truncate {}", if *all { "rounded-[0.3rem] bg-accent/35" } else { "" }));
            }
            e.boxed("ms-[0.1rem] h-[1.8rem] w-[0.15rem] shrink-0 bg-accent", |_| {});
        });
        let rows = if *web { WEB } else if *signs { SIGNS } else if *arabic { ARABIC } else { LETTERS };
        for (i, r) in rows.iter().enumerate() {
            e.boxed(&format!("{} grid grid-cols-10 gap-[0.6rem]", if i == 0 { "mt-[1.2rem]" } else { "mt-[0.6rem]" }), |e| {
                for (j, c) in r.chars().enumerate() {
                    let x: String = if *shift && !signs { c.to_uppercase().collect() } else { c.into() };
                    let y = x.clone();
                    key(e, &format!("{i}.{j}"), &x, "", Act::run(move |u| {
                        put(u, &y);
                        if let Some(Over { sheet: Sheet::Type { shift, .. }, .. }) = u.app.sheets.last_mut() {
                            *shift = false
                        }
                    }));
                    if i == 0 && j == 0 {
                        let n = e.n.iter().rposition(|x| x.key == "key:0.0").unwrap();
                        e.n[n].first = true;
                    }
                }
            });
        }
        let small = "text-[1.05rem]";
        e.boxed("mt-[0.6rem] grid grid-cols-10 gap-[0.6rem]", |e| {
            let back = Act::run(edit_back);
            let clear = Act::run(|u| edit(u, |s| s.clear()));
            let done = Act::run(save);
            if *web {
                let front = |p: &'static str| Act::run(move |u| edit(u, |s| if !s.starts_with("http") { s.insert_str(0, p) }));
                key(e, "http", "http://", "col-span-2 text-[1.05rem]", front("http://"));
                if port.is_empty() {
                    key(e, "https", "https://", "col-span-2 text-[1.05rem]", front("https://"))
                } else {
                    let p = format!(":{port}");
                    let q = p.clone();
                    key(e, "port", &p, "col-span-2 text-[1.05rem]", Act::run(move |u| put(u, &q)))
                }
                key(e, "back", "i:delete", "col-span-2", back);
                key(e, "clear", &a.t("Clear"), "col-span-2 text-[1.05rem]", clear);
            } else {
                key(e, "shift", "⇧", if *shift { "bg-accent text-on-accent" } else { "" }, set(|s, _, _, _| *s = !*s));
                key(e, "signs", if *signs { "abc" } else { "#+=" }, small, set(|_, s, _, _| *s = !*s));
                key(e, "space", &a.t("Space"), "col-span-2 text-[1.05rem]", Act::run(|u| put(u, " ")));
                key(e, "letters", if *arabic { "ABC" } else { "ع" }, "text-[1.15rem]", set(|_, s, x, _| (*s, *x) = (false, !*x)));
                if *secret {
                    key(e, "show", &a.t(if *seen { "Hide" } else { "Show" }), "text-[1rem]", set(|_, _, _, s| *s = !*s))
                } else {
                    key(e, "at", "@", "", Act::run(|u| put(u, "@")))
                }
                key(e, "back", "i:delete", "", back);
                key(e, "clear", &a.t("Clear"), "text-[1rem]", clear);
            }
            key(e, "save", &a.t(save_as), "col-span-2 bg-accent text-on-accent text-[1.05rem]", done);
        });
    });
}

/// {"a": 1} with something changed.
pub fn change(v: &Value, k: &str, x: impl Into<Value>) -> Value {
    let mut v = if v.is_object() { v.clone() } else { json!({}) };
    v[k] = x.into();
    v
}
