//! What's on a page, and where everything goes: rows, columns, grids and things laid on top, by the web's rules (the part of them that's used here).
use crate::{
    look::{Grad, Look, Rgba},
    pics::Pics,
    style::{of, Disp, Style, Track},
    text::{Pen, Type},
    Ui,
};
use std::rc::Rc;

pub type Id = usize;

/// What a button does.
#[derive(Clone)]
pub enum Act {
    None,
    Go(String, String),
    App(String),
    Watch(usize),
    Read(String),
    Run(Rc<dyn Fn(&mut Ui)>),
}
impl Act {
    pub fn run(f: impl Fn(&mut Ui) + 'static) -> Act {
        Act::Run(Rc::new(f))
    }
}
/// Takes a key itself; false: it's an arrow like any other.
pub type Keys = Rc<dyn Fn(&mut Ui, u8) -> bool>;
#[derive(Clone, Copy, PartialEq)]
pub enum Kind {
    Box,
    Words,
    Icon,
    Picture,
    /// A page of the mushaf.
    Leaf,
}
#[derive(Clone)]
pub enum Back {
    Color(Rgba),
    Grad(Grad),
}

pub struct El {
    pub kind: Kind,
    pub names: String,
    pub over: Option<Id>,
    pub kids: Vec<Id>,
    /// The words, or the name of the icon or picture.
    pub s: String,
    /// A button: its name (the highlight finds it again by it when the page is made anew) and what it does.
    pub key: String,
    pub act: Option<Act>,
    pub first: bool,
    /// One of a row of tabs; true: the chosen one. Coming from elsewhere starts at that.
    pub among: Option<bool>,
    pub bar: bool,
    pub back: Option<Back>,
    /// An icon's lines.
    pub share: f32,
    /// A shadow under the words.
    pub glow: bool,
    pub ltr: bool,
    /// Its words say which way they run.
    pub auto: bool,
    /// Fading: where to (keys that start with "fade:").
    pub gone: f32,
    pub wish: i32,
    /// Only there while this button has the highlight.
    pub shows_for: String,
    /// Looks as if it were in this button ("group-focus:").
    pub lit_by: String,
    /// Where it grows from: 0 its left side, 0.5 the middle.
    pub pivot: f32,
    /// Its place in a grid: first row, first column, and those after its last ones.
    pub area: Option<[usize; 4]>,
    /// Left and right stay within it; the page scrolls all the way up for it; all of it is shown; the row with the highlight stands at the top.
    pub line: String,
    pub top: bool,
    pub row: bool,
    pub snap: bool,
    /// These bytes in the accent colour.
    pub mark: Option<(usize, usize)>,
    pub bold: bool,
    /// A window over the rest: only its buttons get the highlight. Up and down stay in this part; coming into this one from the side starts at its first button.
    pub modal: bool,
    pub trap: String,
    pub enter: String,
    pub on_key: Option<Keys>,
    /// A circle of all colours; a code for phones.
    pub wheel: bool,
    pub qr: String,
    /// Which page of the mushaf, and which verse of it is being recited.
    pub leaf: (usize, Option<usize>),
    /// The moving picture goes here (video.rs).
    pub film: bool,
    /// Left and right are its own.
    pub turns: bool,
    /// Goes by without end: seconds for half of its width.
    pub slide: f32,
    /// Drawn last, over a picture of the rest (what's in it never stands still).
    pub late: bool,
    // Worked out:
    pub st: Rc<Style>,
    pub x: f32,
    pub y: f32,
    pub w: f32,
    pub h: f32,
    pub in_w: f32,
    pub in_h: f32,
    fix: (f32, f32),
    full: f32,
    least: f32,
    for_: (f32, f32),
    set: bool,
    // Words take their looks from what they're in.
    pub size: f32,
    pub weight: i32,
    lead: f32,
    lead_px: f32,
    track: f32,
    align: i8,
    upper: bool,
    tab: bool,
    quran: bool,
    pub rtl: bool,
}
impl El {
    pub fn nav(&self) -> bool {
        self.act.is_some()
    }
}

pub struct Tree {
    pub n: Vec<El>,
    at: Id,
    /// Which menu the layout has (homes.rs): pages are written for the one at the side.
    pub bar: &'static str,
}

/// Making a page: boxes in boxes.
impl Default for Tree {
    fn default() -> Self {
        Tree::new("relative h-full w-full overflow-hidden text-ink")
    }
}
impl Tree {
    pub fn new(names: &str) -> Tree {
        let mut t = Tree { n: vec![], at: 0, bar: "side" };
        t.add(Kind::Box, names, "");
        t.n[0].over = None;
        t.n[0].kids.clear();
        t
    }
    fn add(&mut self, kind: Kind, names: &str, s: &str) -> &mut El {
        let id = self.n.len();
        self.n.push(El {
            kind, names: names.into(), over: Some(self.at), kids: vec![], s: s.into(), key: String::new(), act: None, first: false, among: None, bar: false, back: None, share: -1.0, glow: false, ltr: false, auto: false,
            gone: 1.0, wish: 0, shows_for: String::new(), lit_by: String::new(), pivot: 0.5, area: None, line: String::new(), top: false, row: false, snap: false, mark: None, bold: false, modal: false, trap: String::new(), enter: String::new(), on_key: None, wheel: false, qr: String::new(), leaf: (0, None), film: false, turns: false, slide: 0.0, late: false, st: Rc::default(), x: 0.0, y: 0.0, w: 0.0, h: 0.0, in_w: 0.0, in_h: 0.0, fix: (0.0, 0.0), full: f32::NAN,
            least: f32::NAN, for_: (f32::NAN, f32::NAN), set: false, size: 0.0, weight: 400, lead: 1.5, lead_px: 0.0, track: 0.0, align: 0, upper: false, tab: false, quran: false, rtl: false,
        });
        if id != self.at {
            let at = self.at;
            self.n[at].kids.push(id);
        }
        &mut self.n[id]
    }
    /// The box that's being filled.
    pub fn me(&mut self) -> &mut El {
        let at = self.at;
        &mut self.n[at]
    }
    pub fn boxed(&mut self, names: &str, f: impl FnOnce(&mut Tree)) {
        let was = self.at;
        let id = self.n.len();
        if self.bar == "side" || !names.contains("[") {
            self.add(Kind::Box, names, "");
        } else {
            self.add(Kind::Box, &crate::homes::fit(names, self.bar), "");
        }
        self.at = id;
        f(self);
        self.at = was;
    }
    pub fn button(&mut self, key: &str, names: &str, act: Act, f: impl FnOnce(&mut Tree)) {
        self.boxed(names, |t| {
            let e = t.me();
            e.key = key.into();
            e.act = Some(act);
            f(t);
        });
    }
    pub fn text(&mut self, s: &str, names: &str) -> &mut El {
        self.add(Kind::Words, names, s)
    }
    pub fn leaf(&mut self, n: usize, lit: Option<usize>, names: &str) {
        self.add(Kind::Leaf, names, "").leaf = (n, lit)
    }
    pub fn icon(&mut self, s: &str, names: &str) -> &mut El {
        self.add(Kind::Icon, names, s)
    }
    pub fn picture(&mut self, s: &str, names: &str) -> &mut El {
        self.add(Kind::Picture, names, s)
    }
}

/// What laying out needs to know.
pub struct With<'a> {
    pub look: &'a Look,
    pub fonts: &'a Type,
    pub pics: &'a Pics,
}

fn pad_x(s: &Style) -> f32 {
    s.p[0] + s.p[2] + s.bw[0] + s.bw[2]
}
fn pad_y(s: &Style) -> f32 {
    s.p[1] + s.p[3] + s.bw[1] + s.bw[3]
}
fn margin(s: &Style, a: usize) -> f32 {
    [a, a + 2].iter().map(|&i| if s.auto & (1 << i) == 0 { s.m[i] } else { 0.0 }).sum()
}
fn mx(s: &Style) -> f32 {
    margin(s, 0)
}
fn my(s: &Style) -> f32 {
    margin(s, 1)
}
fn keep(v: f32, lo: f32, hi: f32) -> f32 {
    let v = if hi.is_nan() { v } else { v.min(hi) };
    (if lo.is_nan() { v } else { v.max(lo) }).max(0.0)
}
fn lim_w(s: &Style, w: f32, inside: f32) -> f32 {
    keep(w, of(s.min_w, inside), of(s.max_w, inside))
}
fn lim_h(s: &Style, h: f32, inside: f32) -> f32 {
    keep(h, of(s.min_h, inside), of(s.max_h, inside))
}
/// The first that's a number.
fn or(a: f32, b: impl FnOnce() -> f32) -> f32 {
    if a.is_nan() { b() } else { a }
}
fn same(a: f32, b: f32) -> bool {
    a == b || (a.is_nan() && b.is_nan())
}

impl Tree {
    /// Reads the names, and hands down what words inherit.
    pub fn dress(&mut self, on: &str, l: &Look) {
        self.dress_one(0, on, false, l);
    }
    fn dress_one(&mut self, id: Id, on: &str, near: bool, l: &Look) {
        let lit = self.n[id].nav() && self.n[id].key == on;
        let near = near || (!self.n[id].lit_by.is_empty() && self.n[id].lit_by == on);
        let st = Style::of(&self.n[id].names, lit, near, l);
        let up = self.n[id].over.map(|o| {
            let o = &self.n[o];
            (o.size, o.weight, o.lead, o.lead_px, o.track, o.align, o.upper, o.tab, o.quran, o.rtl)
        });
        let e = &mut self.n[id];
        (e.size, e.weight, e.lead, e.lead_px, e.track, e.align, e.upper, e.tab, e.quran, e.rtl) = up.unwrap_or((l.rem, 400, 1.5, 0.0, 0.0, 0, false, false, false, l.rtl));
        if st.size > 0.0 {
            e.size = st.size
        }
        if st.weight > 0 {
            e.weight = st.weight
        }
        if st.lead > 0.0 {
            (e.lead, e.lead_px) = (st.lead, 0.0)
        }
        if st.lead_px > 0.0 {
            e.lead_px = st.lead_px
        }
        if !st.track.is_nan() {
            e.track = st.track
        }
        if st.align >= 0 {
            e.align = st.align
        }
        if st.upper >= 0 {
            e.upper = st.upper == 1
        }
        e.tab |= st.tab;
        if st.face > 0 {
            e.quran = st.face == 2;
            e.rtl = true;
        }
        if e.wish > 0 {
            e.weight = e.wish
        }
        if e.ltr {
            e.rtl = false
        }
        if e.auto {
            // (The first letter that has a direction.)
            e.rtl = e.s.chars().find_map(|c| match c {
                '\u{590}'..='\u{8ff}' | '\u{fb1d}'..='\u{fdff}' | '\u{fe70}'..='\u{fefc}' => Some(true),
                c if c.is_alphabetic() => Some(false),
                _ => None,
            }).unwrap_or(false);
        }
        e.st = st;
        for k in 0..self.n[id].kids.len() {
            self.dress_one(self.n[id].kids[k], on, near || lit, l);
        }
    }
    /// How its words look.
    pub fn pen(&self, id: Id, l: &Look) -> Pen {
        let e = &self.n[id];
        // Arabic hangs lower: tight lines of it get more room when there are several.
        let lead = if e.st.clamp > 0 && e.lead < 1.45 && e.s.chars().any(|c| ('\u{600}'..='\u{6ff}').contains(&c)) { 1.45 } else { e.lead };
        Pen {
            face: if e.quran { l.quran.clone() } else { l.ui.clone() },
            weight: e.weight,
            size: e.size,
            track: e.track,
            tab: e.tab,
            line: if e.lead_px > 0.0 { e.lead_px } else { e.size * lead },
            rtl: e.rtl,
            align: e.align,
            max: if e.st.trunc { 1 } else { e.st.clamp },
            one: e.st.one_line,
            shadow: e.glow.then_some((0.15 * l.rem, 1.2 * l.rem, l.hero_shade)),
        }
    }
    pub fn shown(&self, id: Id) -> String {
        let e = &self.n[id];
        if e.upper { e.s.to_uppercase() } else { e.s.clone() }
    }
    fn words(&self, id: Id, w: &With, width: f32) -> Rc<skia_safe::textlayout::Paragraph> {
        w.fonts.lay(&self.shown(id), &self.pen(id, w.look), width, 0xff000000, None)
    }
    fn flow(&self, id: Id) -> Vec<Id> {
        self.n[id].kids.iter().copied().filter(|&k| self.n[k].st.disp != Disp::Gone && self.n[k].st.pos < 2).collect()
    }

    pub fn lay(&mut self, w: &With) {
        self.put(0, w.look.wide, w.look.high, w);
        self.pin(0, 0.0, 0.0);
    }
    /// What stands by the screen's edges, now that it's known where the rest is.
    fn pin(&mut self, id: Id, x: f32, y: f32) {
        for i in 0..self.n[id].kids.len() {
            let k = self.n[id].kids[i];
            let e = &mut self.n[k];
            if e.st.pos == 3 {
                (e.x, e.y) = (e.fix.0 - x, e.fix.1 - y);
            }
            let (kx, ky) = (x + e.x, y + e.y);
            self.pin(k, kx, ky);
        }
    }

    /// As wide as it would like to be.
    fn wide(&mut self, id: Id, w: &With) -> f32 {
        if !self.n[id].full.is_nan() {
            return self.n[id].full;
        }
        let s = self.n[id].st.clone();
        let own = of(s.w, f32::NAN);
        let high = of(s.h, f32::NAN);
        let v = if !own.is_nan() {
            own
        } else if s.aspect > 0.0 && !high.is_nan() {
            high * s.aspect
        } else {
            match self.n[id].kind {
                Kind::Words => self.words(id, w, f32::INFINITY).max_intrinsic_width() + pad_x(&s),
                Kind::Icon => 1.5 * w.look.rem,
                Kind::Leaf => pad_x(&s),
                Kind::Picture => {
                    let h = or(high, || of(s.max_h, f32::NAN));
                    w.pics.size(&self.n[id].s).map_or(0.0, |(a, b)| if h.is_nan() { a * w.look.px } else { h * a / b })
                }
                Kind::Box => {
                    let k = self.flow(id);
                    let gaps = |n: usize| s.gap_x * n.saturating_sub(1) as f32;
                    pad_x(&s)
                        + if k.is_empty() {
                            0.0
                        } else if s.disp == Disp::Flex && !s.col {
                            k.iter().map(|&c| self.wide(c, w) + mx(&self.n[c].st)).sum::<f32>() + gaps(k.len())
                        } else if s.disp == Disp::Grid {
                            let n = s.cols.as_ref().map_or(1, |c| c.len());
                            let most = k.iter().map(|&c| self.wide(c, w) / self.n[c].st.span[0] as f32).fold(0.0, f32::max);
                            most * n as f32 + gaps(n)
                        } else {
                            k.iter().map(|&c| self.wide(c, w) + mx(&self.n[c].st)).fold(0.0, f32::max)
                        }
                }
            }
        };
        let v = lim_w(&s, v, f32::NAN);
        self.n[id].full = v;
        v
    }
    /// As narrow as it can be without cutting anything.
    fn thin(&mut self, id: Id, w: &With) -> f32 {
        if !self.n[id].least.is_nan() {
            return self.n[id].least;
        }
        let s = self.n[id].st.clone();
        let own = of(s.w, f32::NAN);
        let v = if !own.is_nan() {
            own
        } else {
            match self.n[id].kind {
                Kind::Words if !s.one_line => self.words(id, w, f32::INFINITY).min_intrinsic_width() + pad_x(&s),
                Kind::Box => {
                    let k = self.flow(id);
                    pad_x(&s)
                        + if k.is_empty() || s.clip {
                            0.0
                        } else if s.disp == Disp::Flex && !s.col && !s.wrap {
                            k.iter().map(|&c| self.floor(c, w) + mx(&self.n[c].st)).sum::<f32>() + s.gap_x * (k.len() - 1) as f32
                        } else if s.disp == Disp::Grid {
                            self.wide(id, w) - pad_x(&s)
                        } else {
                            k.iter().map(|&c| self.thin(c, w) + mx(&self.n[c].st)).fold(0.0, f32::max)
                        }
                }
                _ => self.wide(id, w),
            }
        };
        let v = lim_w(&s, v, f32::NAN);
        self.n[id].least = v;
        v
    }
    /// What a part of a row won't get smaller than.
    fn floor(&mut self, id: Id, w: &With) -> f32 {
        let s = self.n[id].st.clone();
        or(of(s.min_w, f32::NAN), || if s.clip { 0.0 } else { self.thin(id, w).min(or(of(s.w, f32::NAN), || f32::MAX)) })
    }
    fn high(&self, id: Id, w: f32, inside: f32) -> f32 {
        let s = &self.n[id].st;
        let h = of(s.h, inside);
        if !h.is_nan() {
            lim_h(s, h, inside)
        } else if s.aspect > 0.0 && !w.is_nan() {
            lim_h(s, w / s.aspect, inside)
        } else {
            f32::NAN
        }
    }

    /// Gives it a width, a height when that's known, and places what's in it.
    fn put(&mut self, id: Id, width: f32, height: f32, w: &With) {
        if self.n[id].set && same(self.n[id].for_.0, width) && same(self.n[id].for_.1, height) {
            return;
        }
        self.n[id].for_ = (width, height);
        self.n[id].set = true;
        let s = self.n[id].st.clone();
        let iw = (width - pad_x(&s)).max(0.0);
        let ih = if height.is_nan() { f32::NAN } else { (height - pad_y(&s)).max(0.0) };
        let mut need = pad_y(&s)
            + match self.n[id].kind {
                Kind::Words => {
                    if self.n[id].s.is_empty() {
                        0.0
                    } else {
                        self.words(id, w, iw).height()
                    }
                }
                Kind::Icon => or(ih, || iw),
                Kind::Leaf => w.fonts.leaf(self.n[id].leaf.0, &self.pen(id, w.look), iw, w.look).map_or(0.0, |l| l.high),
                Kind::Picture => or(ih, || w.pics.size(&self.n[id].s).map_or(0.0, |(a, b)| iw * b / a.max(1.0))),
                Kind::Box => self.kids(id, iw, ih, w),
            };
        self.n[id].in_h = need;
        if height.is_nan() {
            let lim = lim_h(&s, need, f32::NAN);
            if (lim - need).abs() > 0.01 && self.n[id].kind == Kind::Box {
                self.kids(id, iw, lim - pad_y(&s), w);
            }
            need = lim;
        }
        self.n[id].w = width;
        self.n[id].h = or(height, || need);
        for i in 0..self.n[id].kids.len() {
            let k = self.n[id].kids[i];
            if self.n[k].st.disp != Disp::Gone && self.n[k].st.pos >= 2 {
                self.laid(id, k, w);
            }
        }
    }

    /// On top of what it's in, by its distances from the edges.
    fn laid(&mut self, id: Id, k: Id, w: &With) {
        let s = self.n[id].st.clone();
        let q = self.n[k].st.clone();
        let fixed = q.pos == 3;
        let (bx, by) = if fixed { (0.0, 0.0) } else { (s.bw[0], s.bw[1]) };
        let (aw, ah) = if fixed { (w.look.wide, w.look.high) } else { (self.n[id].w - s.bw[0] - s.bw[2], self.n[id].h - s.bw[1] - s.bw[3]) };
        let [l, t, r, b] = [of(q.ins[0], aw), of(q.ins[1], ah), of(q.ins[2], aw), of(q.ins[3], ah)];
        let mut width = of(q.w, aw);
        if width.is_nan() {
            width = if !l.is_nan() && !r.is_nan() && q.w.is_none() {
                aw - l - r - mx(&q)
            } else {
                let hh = self.high(k, f32::NAN, ah);
                if q.aspect > 0.0 && !hh.is_nan() { hh * q.aspect } else if q.w.is_some() { self.wide(k, w) } else { self.wide(k, w).min(aw - or(l, || 0.0) - or(r, || 0.0)) }
            }
        }
        width = lim_w(&q, width, aw);
        let mut height = self.high(k, width, ah);
        if height.is_nan() && !t.is_nan() && !b.is_nan() && q.h.is_none() {
            height = ah - t - b - my(&q)
        }
        self.put(k, width, height, w);
        let h = self.n[k].h;
        let x = bx
            + if !l.is_nan() && (r.is_nan() || q.auto & 1 == 0) {
                l + q.m[0]
            } else if !l.is_nan() {
                (aw - width) / 2.0
            } else if !r.is_nan() {
                aw - r - width - q.m[2]
            } else if self.n[id].rtl {
                aw - s.p[2] - width
            } else {
                s.p[0] + q.m[0]
            };
        let y = by + if !t.is_nan() { t + q.m[1] } else if !b.is_nan() { ah - b - h - q.m[3] } else { s.p[1] + q.m[1] };
        let e = &mut self.n[k];
        (e.x, e.y) = (x, y);
        e.fix = (x, y);
    }

    fn kids(&mut self, id: Id, iw: f32, ih: f32, w: &With) -> f32 {
        let s = self.n[id].st.clone();
        let k = self.flow(id);
        if k.is_empty() {
            return 0.0;
        }
        let need = match s.disp {
            Disp::Flex if !s.col => self.row(id, &s, &k, iw, ih, w),
            Disp::Flex => self.column(id, &s, &k, iw, ih, w),
            Disp::Grid => self.grid(&s, &k, iw, ih, w),
            _ => self.block(id, &s, &k, iw, ih, w),
        };
        let rtl = self.n[id].rtl;
        for c in k {
            let e = &mut self.n[c];
            if rtl {
                e.x = iw - e.x - e.w
            }
            e.x += s.p[0] + s.bw[0];
            e.y += s.p[1] + s.bw[1];
        }
        need
    }

    /// As wide as its words, or as told, wherever it is.
    fn fits(&self, id: Id) -> bool {
        self.n[id].kind == Kind::Icon || self.n[id].kind == Kind::Picture
    }
    fn block(&mut self, id: Id, s: &Style, k: &[Id], iw: f32, ih: f32, w: &With) -> f32 {
        let (align, rtl) = (self.n[id].align, self.n[id].rtl);
        let (mut y, mut under) = (0.0f32, 0.0f32);
        for (i, &c) in k.iter().enumerate() {
            let q = self.n[c].st.clone();
            let a = of(q.w, iw);
            let fit = q.fits || self.fits(c) || matches!(q.w, Some(crate::style::Len::Fit));
            let width = if !a.is_nan() {
                a
            } else if q.aspect > 0.0 && q.h.is_some() {
                of(q.h, ih) * q.aspect
            } else if fit {
                self.wide(c, w).min(iw)
            } else {
                iw - mx(&q)
            };
            let width = lim_w(&q, width, iw);
            let h = self.high(c, width, ih);
            self.put(c, width, h, w);
            let over = q.m[1] + if i > 0 { s.space_y } else { 0.0 };
            y += if i == 0 { over } else if over < 0.0 { under + over } else { under.max(over) };
            let e = &mut self.n[c];
            e.y = y;
            e.x = if q.auto & 5 == 5 {
                (iw - e.w) / 2.0
            } else if q.auto & (if rtl { 4 } else { 1 }) != 0 {
                iw - e.w - q.m[2]
            } else if fit {
                // (Before turning round for right to left.)
                match align {
                    1 => (iw - e.w) / 2.0,
                    2 => iw - e.w,
                    3 if rtl => iw - e.w,
                    4 if !rtl => iw - e.w,
                    _ => 0.0,
                }
            } else {
                q.m[if rtl { 2 } else { 0 }]
            };
            y += e.h;
            under = q.m[3];
        }
        y + under
    }

    fn row(&mut self, id: Id, s: &Style, all: &[Id], iw: f32, ih: f32, w: &With) -> f32 {
        let want: Vec<f32> = all
            .iter()
            .map(|&c| {
                let q = self.n[c].st.clone();
                let b = of(q.basis.or(q.w), iw);
                let hh = self.high(c, f32::NAN, ih);
                let v = if !b.is_nan() { b.max(pad_x(&q)) } else if q.aspect > 0.0 && !hh.is_nan() { hh * q.aspect } else { self.wide(c, w) };
                if q.basis.is_some() && !b.is_nan() { v } else { lim_w(&q, v, iw) }
            })
            .collect();
        let (mut top, mut i, mut n) = (0.0, 0, 0);
        while i < all.len() {
            let (mut j, mut sum) = (i, 0.0);
            while j < all.len() {
                let v = want[j] + mx(&self.n[all[j]].st);
                if s.wrap && j > i && sum + v + s.gap_x > iw + 0.5 {
                    break;
                }
                sum += v + if j > i { s.gap_x } else { 0.0 };
                j += 1;
            }
            if n > 0 {
                top += s.gap_y
            }
            n += 1;
            top += self.line(id, s, &all[i..j], &want[i..j], iw, if s.wrap { f32::NAN } else { ih }, top, w);
            i = j;
        }
        top
    }
    #[allow(clippy::too_many_arguments)]
    fn line(&mut self, id: Id, s: &Style, k: &[Id], want: &[f32], iw: f32, ih: f32, top: f32, w: &With) -> f32 {
        let rtl = self.n[id].rtl;
        let gaps = s.gap_x * (k.len() - 1) as f32 + k.iter().map(|&c| mx(&self.n[c].st)).sum::<f32>();
        let lim: Vec<(f32, f32)> = k.iter().map(|&c| { let most = or(of(self.n[c].st.max_w, iw), || f32::MAX); (self.floor(c, w).min(most), most) }).collect();
        let ws = self.share(k, want, iw - gaps, &lim);
        let (mut high, mut up, mut down) = (0.0f32, 0.0f32, 0.0f32);
        let how = |q: &Style| if q.this >= 0 { q.this } else { s.items };
        for (i, &c) in k.iter().enumerate() {
            let q = self.n[c].st.clone();
            let a = how(&q);
            let mut h = self.high(c, ws[i], ih);
            if h.is_nan() && a == 0 && !ih.is_nan() && q.auto & 10 == 0 && !self.fits(c) {
                h = lim_h(&q, ih - my(&q), ih)
            }
            self.put(c, ws[i], h, w);
            let ch = self.n[c].h + my(&q);
            if a == 4 {
                let b = self.first_line(c, w) + q.m[1];
                up = up.max(b);
                down = down.max(ch - b);
            }
            high = high.max(ch);
        }
        high = high.max(up + down);
        let cross = or(ih, || high);
        let mut free = iw - ws.iter().sum::<f32>() - gaps;
        let autos: u32 = k.iter().map(|&c| (self.n[c].st.auto & 5).count_ones()).sum();
        let per = if autos > 0 { free.max(0.0) / autos as f32 } else { 0.0 };
        if autos > 0 {
            free = 0.0
        }
        let mut x = match s.justify {
            1 => free / 2.0,
            2 => free,
            _ => 0.0,
        };
        let between = if s.justify == 3 && k.len() > 1 { free.max(0.0) / (k.len() - 1) as f32 } else { 0.0 };
        for (i, &c) in k.iter().enumerate() {
            let q = self.n[c].st.clone();
            let a = how(&q);
            if a == 0 && ih.is_nan() && q.auto & 10 == 0 && self.high(c, ws[i], ih).is_nan() && !self.fits(c) {
                self.put(c, ws[i], lim_h(&q, cross - my(&q), ih), w)
            }
            let (before, after) = if rtl { (2, 0) } else { (0, 2) };
            let side = |i: usize| if q.auto & (1 << i) != 0 { per } else { q.m[i] };
            x += side(before);
            let base = if a == 4 { self.first_line(c, w) } else { 0.0 };
            let e = &mut self.n[c];
            e.x = x;
            x += e.w + side(after) + s.gap_x + between;
            e.y = top
                + if q.auto & 10 == 10 {
                    (cross - e.h) / 2.0
                } else if q.auto & 2 != 0 || a == 3 {
                    cross - e.h - q.m[3]
                } else if a == 2 {
                    (cross - e.h - my(&q)) / 2.0 + q.m[1]
                } else if a == 4 {
                    up - base
                } else {
                    q.m[1]
                };
        }
        high
    }
    /// Shares out what's left (or what's missing), nobody below or above their limits.
    fn share(&self, k: &[Id], want: &[f32], room: f32, lim: &[(f32, f32)]) -> Vec<f32> {
        let n = k.len();
        let mut v = want.to_vec();
        let mut done = vec![false; n];
        let more = want.iter().sum::<f32>() < room;
        let part = |i: usize| if more { self.n[k[i]].st.grow } else { self.n[k[i]].st.shrink * want[i] };
        let at = |x: f32, i: usize| x.max(lim[i].0).min(lim[i].1.max(lim[i].0));
        for _ in 0..n {
            let (mut free, mut parts) = (room, 0.0);
            for i in 0..n {
                if done[i] {
                    free -= v[i]
                } else {
                    free -= want[i];
                    parts += part(i);
                }
            }
            if parts <= 0.0 {
                (0..n).filter(|&i| !done[i]).for_each(|i| v[i] = at(want[i], i));
                break;
            }
            let mut off = 0.0;
            for i in (0..n).filter(|&i| !done[i]) {
                let t = want[i] + free * part(i) / parts;
                v[i] = at(t, i);
                off += v[i] - t;
            }
            if off.abs() < 0.01 {
                break;
            }
            for i in 0..n {
                let t = want[i] + free * part(i) / parts;
                if !done[i] && ((off > 0.0 && v[i] > t) || (off < 0.0 && v[i] < t)) {
                    done[i] = true
                }
            }
        }
        v
    }
    /// Down to where its first words stand.
    fn first_line(&self, id: Id, w: &With) -> f32 {
        let e = &self.n[id];
        if e.kind == Kind::Words {
            return e.st.p[1] + e.st.bw[1] + self.words(id, w, (e.w - pad_x(&e.st)).max(0.0)).alphabetic_baseline();
        }
        self.flow(id).first().map_or(e.h, |&k| self.n[k].y + self.first_line(k, w))
    }

    fn column(&mut self, id: Id, s: &Style, k: &[Id], iw: f32, ih: f32, w: &With) -> f32 {
        let rtl = self.n[id].rtl;
        let n = k.len();
        let how = |q: &Style| if q.this >= 0 { q.this } else { s.items };
        let mut ws = vec![0.0; n];
        let mut natural = vec![0.0; n];
        for (i, &c) in k.iter().enumerate() {
            let q = self.n[c].st.clone();
            let (v, h) = (of(q.w, iw), of(q.h, ih));
            let v = if !v.is_nan() {
                v
            } else if q.aspect > 0.0 && !h.is_nan() {
                h * q.aspect
            } else if how(&q) == 0 && q.auto & 5 == 0 && !self.fits(c) && !q.fits && q.w.is_none() {
                iw - mx(&q)
            } else {
                self.wide(c, w).min(iw - mx(&q))
            };
            ws[i] = lim_w(&q, v, iw);
            let h = self.high(c, ws[i], ih);
            self.put(c, ws[i], h, w);
            natural[i] = self.n[c].h;
        }
        let gaps = (s.gap_y + s.space_y) * (n - 1) as f32 + k.iter().map(|&c| my(&self.n[c].st)).sum::<f32>();
        let high = if ih.is_nan() {
            natural.clone()
        } else {
            let want: Vec<f32> = k.iter().enumerate().map(|(i, &c)| or(of(self.n[c].st.basis, ih), || natural[i]).max(if self.n[c].st.basis.is_some() { pad_y(&self.n[c].st) } else { 0.0 })).collect();
            let lim: Vec<(f32, f32)> = k.iter().enumerate().map(|(i, &c)| {
                let q = &self.n[c].st;
                (or(of(q.min_h, ih), || if q.clip { 0.0 } else { natural[i] }), or(of(q.max_h, ih), || f32::MAX))
            }).collect();
            self.share(k, &want, ih - gaps, &lim)
        };
        let sum = high.iter().sum::<f32>() + gaps;
        let mut free = if ih.is_nan() { 0.0 } else { ih - sum };
        let autos: u32 = k.iter().map(|&c| (self.n[c].st.auto & 10).count_ones()).sum();
        let per = if autos > 0 { free.max(0.0) / autos as f32 } else { 0.0 };
        if autos > 0 {
            free = 0.0
        }
        let mut y = match s.justify {
            1 => free / 2.0,
            2 => free,
            _ => 0.0,
        };
        let between = if s.justify == 3 && n > 1 { free.max(0.0) / (n - 1) as f32 } else { 0.0 };
        for (i, &c) in k.iter().enumerate() {
            let q = self.n[c].st.clone();
            if !ih.is_nan() {
                self.put(c, ws[i], high[i], w)
            }
            y += (if q.auto & 2 != 0 { per } else { q.m[1] }) + if i > 0 { s.space_y } else { 0.0 };
            let e = &mut self.n[c];
            e.y = y;
            y += e.h + (if q.auto & 8 != 0 { per } else { q.m[3] }) + s.gap_y + between;
            e.x = if q.auto & 5 == 5 {
                (iw - e.w) / 2.0
            } else if q.auto & (if rtl { 4 } else { 1 }) != 0 {
                iw - e.w
            } else {
                match how(&q) {
                    2 => (iw - e.w - mx(&q)) / 2.0 + q.m[0],
                    3 => iw - e.w - q.m[2],
                    _ => q.m[if rtl { 2 } else { 0 }],
                }
            };
        }
        sum
    }

    fn grid(&mut self, s: &Style, k: &[Id], iw: f32, ih: f32, w: &With) -> f32 {
        let one = vec![Track::Fr(1.0)];
        let cols = s.cols.as_ref().unwrap_or(&one);
        let n = cols.len();
        // Where each goes: the next free place.
        let mut taken = std::collections::HashSet::new();
        let mut at = vec![(0, 0); k.len()];
        let spans: Vec<[usize; 2]> = k.iter().map(|&c| self.n[c].area.map_or(self.n[c].st.span, |a| [a[3] - a[1], a[2] - a[0]])).collect();
        let (mut cell, mut rows) = (0, 0);
        for (i, &c) in k.iter().enumerate() {
            if let Some(a) = self.n[c].area {
                at[i] = (a[1] - 1, a[0] - 1);
                rows = rows.max(a[2] - 1);
                continue;
            }
            let [sx, sy] = spans[i];
            loop {
                let (x, y) = (cell % n, cell / n);
                if x + sx <= n && (0..sy).all(|b| (0..sx).all(|a| !taken.contains(&((y + b) * n + x + a)))) {
                    break;
                }
                cell += 1;
            }
            at[i] = (cell % n, cell / n);
            for b in 0..sy {
                for a in 0..sx {
                    taken.insert((at[i].1 + b) * n + at[i].0 + a);
                }
            }
            rows = rows.max(at[i].1 + sy);
        }
        let mut wide = vec![0.0f32; n];
        for x in 0..n {
            wide[x] = match cols[x] {
                Track::Px(v) => v,
                Track::Auto => (0..k.len()).fold(0.0, |most, i| if at[i].0 == x && spans[i][0] == 1 { self.wide(k[i], w).max(most) } else { most }),
                Track::Fr(_) => 0.0,
            }
        }
        let frs: f32 = cols.iter().map(|c| if let Track::Fr(v) = c { *v } else { 0.0 }).sum();
        let left = (iw - wide.iter().sum::<f32>() - s.gap_x * (n - 1) as f32).max(0.0);
        for x in 0..n {
            if let Track::Fr(v) = cols[x] {
                wide[x] = left * v / frs
            }
        }
        let mut x0 = vec![0.0; n + 1];
        (0..n).for_each(|x| x0[x + 1] = x0[x] + wide[x] + s.gap_x);
        let mut high = vec![0.0f32; rows];
        let fr = |t: &Track| if let Track::Fr(v) = t { *v } else { 0.0 };
        let all_fr = s.rows.as_ref().is_some_and(|r| r.iter().all(|t| matches!(t, Track::Fr(_))));
        let span = |i: usize, _: &Tree| x0[at[i].0 + spans[i][0]] - s.gap_x - x0[at[i].0];
        if all_fr && !ih.is_nan() {
            let r = s.rows.as_ref().unwrap();
            let per = (ih - s.gap_y * (r.len() - 1) as f32) / r.iter().map(fr).sum::<f32>();
            (0..rows).for_each(|y| high[y] = per * r.get(y).map_or(0.0, fr));
        } else {
            for (i, &c) in k.iter().enumerate() {
                let width = self.cell(c, span(i, self), w);
                let h = self.high(c, width, f32::NAN);
                self.put(c, width, h, w);
                if spans[i][1] == 1 {
                    high[at[i].1] = high[at[i].1].max(self.n[c].h + my(&self.n[c].st))
                }
            }
            if all_fr {
                let most = high.iter().copied().fold(0.0, f32::max);
                high.fill(most);
            }
            let rest = if ih.is_nan() { 0.0 } else { ih - high.iter().sum::<f32>() - s.gap_y * (rows - 1) as f32 };
            if rest > 0.0 {
                high.iter_mut().for_each(|h| *h += rest / rows as f32)
            } else if rest < 0.0 {
                // Rows of things that may be smaller than what's in them ("min-h-0") give way.
                let soft: Vec<usize> = (0..rows).filter(|&y| (0..k.len()).all(|i| at[i].1 != y || self.n[k[i]].st.clip || of(self.n[k[i]].st.min_h, ih) == 0.0)).collect();
                let sum: f32 = soft.iter().map(|&y| high[y]).sum();
                soft.iter().for_each(|&y| high[y] = (high[y] + rest * high[y] / sum.max(1.0)).max(0.0));
            }
        }
        let mut y0 = vec![0.0; rows + 1];
        (0..rows).for_each(|y| y0[y + 1] = y0[y] + high[y] + s.gap_y);
        for (i, &c) in k.iter().enumerate() {
            let q = self.n[c].st.clone();
            let a = if q.this >= 0 { q.this } else { s.items };
            let room = span(i, self);
            let width = self.cell(c, room, w);
            let hh = y0[at[i].1 + spans[i][1]] - s.gap_y - y0[at[i].1];
            let own = self.high(c, width, hh);
            self.put(c, width, if !own.is_nan() { own } else if a == 0 { lim_h(&q, hh - my(&q), hh) } else { f32::NAN }, w);
            let e = &mut self.n[c];
            e.x = x0[at[i].0] + if q.auto & 5 == 5 { (room - e.w) / 2.0 } else { q.m[0] };
            e.y = y0[at[i].1]
                + match a {
                    2 => (hh - e.h) / 2.0,
                    3 => hh - e.h,
                    _ => q.m[1],
                };
        }
        y0[rows] - s.gap_y
    }
    fn cell(&mut self, c: Id, room: f32, w: &With) -> f32 {
        let q = self.n[c].st.clone();
        let own = of(q.w, room);
        let v = if !own.is_nan() {
            own
        } else if self.fits(c) || q.fits || matches!(q.w, Some(crate::style::Len::Fit)) {
            self.wide(c, w).min(room)
        } else {
            room - mx(&q)
        };
        lim_w(&q, v, room)
    }
}
