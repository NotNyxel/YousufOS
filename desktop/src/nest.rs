//! A page, drawn: it's laid out (el.rs), painted, the highlight moves over it, and it scrolls.
//! When something changes the page is made anew and the highlight finds its button by name.
use crate::{
    el::{Act, Back, El, Id, Kind, Tree, With},
    look::{Grad, Look, Rgba, Shape},
    pics::Pics,
    style::{of, Disp, Shade, Style},
};
use skia_safe::{
    canvas::SaveLayerRec, gradient, image_filters, BlurStyle, Canvas, ClipOp, Color, Color4f, MaskFilter, Matrix, Paint, PaintCap, PaintJoin, PaintStyle, Point, RRect, Rect, SamplingOptions, Shader, TileMode, FilterMode, MipmapMode,
};
use std::{collections::HashMap, rc::Rc};

/// What's moving, by the name of its button or box.
#[derive(Clone, Copy)]
struct Live {
    grow: (f32, f32, f32, f64), // now, from, to, since
    s: [(f32, f32, f32, f64); 2],
    a: (f32, f32, f32, f64),
}
const NEVER: f64 = -1.0;
impl Default for Live {
    fn default() -> Self {
        Live { grow: (1.0, 1.0, 1.0, NEVER), s: [(0.0, 0.0, 0.0, NEVER); 2], a: (f32::NAN, 0.0, 0.0, NEVER) }
    }
}
#[derive(Default)]
pub struct Nest {
    pub tree: Tree,
    pub at: String,
    live: HashMap<String, Live>,
    buttons: Vec<Id>,
    clock: f64,
    /// Something isn't where it's going to be yet.
    pub moving: bool,
    /// Tests: everything where it's going to be, at once.
    pub still: bool,
    /// Where the part is that never stands still, and its words' colour; None: there's none, or it's drawn with the rest.
    pub late: Option<(Id, Matrix, Rgba)>,
    /// Leave that part out, for now.
    pub apart: bool,
}

pub enum Went {
    No,
    To,
}

/// The web's cubic-bezier(.2, .8, .2, 1).
fn ease(t: f32) -> f32 {
    let f = |a: f32, b: f32, u: f32| 3.0 * (1.0 - u) * (1.0 - u) * u * a + 3.0 * (1.0 - u) * u * u * b + u * u * u;
    let (mut lo, mut hi) = (0.0, 1.0);
    for _ in 0..18 {
        let u = (lo + hi) / 2.0;
        if f(0.2, 0.2, u) < t { lo = u } else { hi = u }
    }
    f(0.8, 1.0, (lo + hi) / 2.0)
}

impl Nest {
    fn step(&mut self, v: (f32, f32, f32, f64), ms: f64) -> f32 {
        let k = (self.clock - v.3) / ms;
        if self.still || v.3 == NEVER || k >= 1.0 {
            return v.2;
        }
        self.moving = true;
        v.1 + (v.2 - v.1) * ease(k as f32)
    }
    fn life(&mut self, key: &str) -> &mut Live {
        if !self.live.contains_key(key) {
            self.live.insert(key.into(), Live::default());
        }
        self.live.get_mut(key).unwrap()
    }
    fn slid(&self, key: &str) -> (f32, f32) {
        self.live.get(key).map_or((0.0, 0.0), |l| (l.s[0].2, l.s[1].2))
    }

    /// The page, made anew.
    pub fn show(&mut self, tree: Tree, w: &With) {
        self.tree = tree;
        self.tree.dress("", w.look);
        self.buttons.clear();
        self.gather(self.tree.n.iter().rposition(|e| e.modal).unwrap_or(0));
        if !self.buttons.iter().any(|&b| self.tree.n[b].key == self.at) {
            self.at = self.start(false).map_or(String::new(), |b| self.tree.n[b].key.clone());
        }
        self.tree.dress(&self.at, w.look);
        self.tree.lay(w);
        let mut n = 0;
        for e in &mut self.tree.n {
            if (e.st.sx || e.st.sy) && e.key.is_empty() {
                e.key = format!("scroll{n}");
                n += 1;
            }
        }
        if let Some(b) = self.find(&self.at) {
            self.reveal(b, false, w.look);
        }
    }
    fn gather(&mut self, id: Id) {
        if self.tree.n[id].st.disp == Disp::Gone {
            return;
        }
        if self.tree.n[id].nav() {
            self.buttons.push(id)
        }
        for i in 0..self.tree.n[id].kids.len() {
            self.gather(self.tree.n[id].kids[i])
        }
    }
    /// The button to begin with; page: not one of the side menu.
    fn start(&self, page: bool) -> Option<Id> {
        let n = &self.tree.n;
        let mut l = self.buttons.iter().copied().filter(|&b| !n[b].bar);
        let any = l.clone().next();
        l.find(|&b| n[b].first).or(any).or_else(|| if page { None } else { self.buttons.first().copied() })
    }
    /// The highlight to the page's own first button; false: it has none.
    pub fn begin(&mut self, w: &With) -> bool {
        let Some(b) = self.start(true) else { return false };
        self.focus(b, false, w);
        true
    }
    pub fn find(&self, key: &str) -> Option<Id> {
        self.buttons.iter().copied().find(|&b| self.tree.n[b].key == key)
    }
    /// To its top again (another page).
    pub fn top(&mut self) {
        self.live.remove("scroll0");
    }

    /// How large the moving picture is on the screen; None: there's no place for it.
    pub fn film(&self) -> Option<(i32, i32)> {
        self.tree.n.iter().find(|e| e.film).map(|e| (e.w.round() as i32, e.h.round() as i32))
    }
    /// Lists whose names start with this are at their top again.
    pub fn forget(&mut self, name: &str) {
        self.live.retain(|k, _| !k.starts_with(name))
    }

    // ------------------------------------------------------------ the highlight
    /// Where something is on the screen, as it will be when nothing moves any more.
    pub fn seen(&self, id: Id) -> Rect {
        let n = &self.tree.n;
        let (mut x, mut y, mut o) = (0.0, 0.0, Some(id));
        while let Some(i) = o {
            x += n[i].x;
            y += n[i].y;
            o = n[i].over;
            if let Some(p) = o {
                if (n[p].st.sx || n[p].st.sy) && n[i].st.pos != 3 {
                    let s = self.slid(&n[p].key);
                    (x, y) = (x - s.0, y - s.1);
                }
            }
        }
        Rect::from_xywh(x, y, n[id].w, n[id].h)
    }
    pub fn focus(&mut self, b: Id, glide: bool, w: &With) {
        if self.tree.n[b].key != self.at {
            self.at = self.tree.n[b].key.clone();
            self.tree.dress(&self.at, w.look);
        }
        self.reveal(b, glide, w.look);
    }
    /// The button under the pointer.
    pub fn under(&self, x: f32, y: f32) -> Option<Id> {
        let open = self.buttons.iter().any(|&b| self.tree.n[b].bar && self.tree.n[b].key == self.at);
        self.buttons.iter().rev().copied().find(|&b| {
            let r = self.seen(b);
            (self.tree.n[b].bar == open || !open) && x >= r.left && x <= r.right && y >= r.top && y <= r.bottom
        })
    }
    pub fn act(&self) -> Act {
        self.find(&self.at).and_then(|b| self.tree.n[b].act.clone()).unwrap_or(Act::None)
    }
    /// An arrow: 0 left, 1 up, 2 right, 3 down.
    pub fn go(&mut self, way: u8, w: &With) -> Went {
        let Some(cur) = self.find(&self.at) else {
            return if self.begin(w) { Went::To } else { Went::No };
        };
        if way % 2 == 1 && self.within(cur, way, w.look) {
            return Went::To;
        }
        match self.lead(cur, way, w.look) {
            Some(b) => {
                self.focus(b, true, w);
                Went::To
            }
            None => Went::No,
        }
    }
    fn lead(&self, cur: Id, way: u8, l: &Look) -> Option<Id> {
        let (r, px) = (self.seen(cur), l.px);
        let gap = |a0: f32, a1: f32, b0: f32, b1: f32| (b0 - a1).max(a0 - b1).max(0.0);
        let score = |o: Rect| -> Option<f32> {
            let (c, q) = (r.center(), o.center());
            let (first, side, mid) = match way {
                2 if q.x > c.x + px && o.left >= r.left + 2.0 * px => (o.left - r.right, gap(r.top, r.bottom, o.top, o.bottom), q.y - c.y),
                0 if q.x < c.x - px && o.right <= r.right - 2.0 * px => (r.left - o.right, gap(r.top, r.bottom, o.top, o.bottom), q.y - c.y),
                3 if q.y > c.y + px && o.top >= r.top + 2.0 * px => (o.top - r.bottom, gap(r.left, r.right, o.left, o.right), q.x - c.x),
                1 if q.y < c.y - px && o.bottom <= r.bottom - 2.0 * px => (r.top - o.bottom, gap(r.left, r.right, o.left, o.right), q.x - c.x),
                _ => return None,
            };
            Some(first.max(0.0) + side * 4.0 + mid.abs() * 0.15)
        };
        let n = &self.tree.n;
        // Left and Right at the end of a row stop there; Up and Down stay in their part of the page.
        let own = |e: &El| if way % 2 == 0 { !e.line.is_empty() } else { !e.trap.is_empty() };
        let line = self.up(cur, own);
        let mut best = None;
        for &b in self.buttons.iter().filter(|&&b| b != cur && n[b].bar == n[cur].bar && (line.is_none() || self.up(b, own) == line)) {
            if let Some(s) = score(self.seen(b)) {
                if best.is_none_or(|(low, _)| s < low) {
                    best = Some((s, b))
                }
            }
        }
        let best = best?.1;
        // Into a part that says where to begin: there.
        let part = |b| self.up(b, |e| !e.enter.is_empty());
        let p = part(best);
        if p.is_some() && p != part(cur) {
            return self.buttons.iter().copied().find(|&b| n[b].first && part(b) == p).or(Some(best));
        }
        // Into a row of tabs: the chosen one (the nearest would open another page).
        if n[best].among.is_some() && n[best].over != n[cur].over {
            return self.buttons.iter().copied().find(|&b| n[b].among == Some(true) && n[b].over == n[best].over).or(Some(best));
        }
        Some(best)
    }
    /// The first button of a part ("enter").
    pub fn part(&self, name: &str) -> Option<Id> {
        let l = || self.buttons.iter().copied().filter(|&b| self.up(b, |e| e.enter == name).is_some());
        l().find(|&b| self.tree.n[b].first).or_else(|| l().next())
    }
    /// The nearest box it's in (itself first) that's like this.
    fn up(&self, id: Id, f: impl Fn(&El) -> bool) -> Option<Id> {
        let mut o = Some(id);
        while let Some(i) = o {
            if f(&self.tree.n[i]) {
                return o;
            }
            o = self.tree.n[i].over;
        }
        None
    }
    /// How far something is scrolled down (or will be).
    pub fn down(&self, key: &str) -> f32 {
        self.slid(key).1
    }
    /// It's on the page, but not on its first button.
    pub fn away(&self) -> bool {
        self.start(true).is_some_and(|b| self.tree.n[b].key != self.at)
    }
    /// Taller than what it scrolls in: first through the rest of it, then on to the next.
    fn within(&mut self, cur: Id, way: u8, l: &Look) -> bool {
        let mut p = self.tree.n[cur].over;
        while let Some(i) = p {
            if self.tree.n[i].st.sy && self.room(i).1 > 1.0 {
                break;
            }
            p = self.tree.n[i].over;
        }
        let Some(p) = p else { return false };
        let (r, pr) = (self.seen(cur), self.seen(p));
        if r.height() <= pr.height() * 0.8 {
            return false;
        }
        let pad = (pr.height() * 0.12).min(120.0 * l.px);
        let (sx, sy) = self.slid(&self.tree.n[p].key);
        let left = if way == 3 { (r.bottom - pr.bottom + pad).min(self.room(p).1 - sy) } else { (pr.top + pad - r.top).min(sy) };
        if left < 8.0 * l.px {
            return false;
        }
        self.scroll(p, sx, sy + left.min(pr.height() * 0.6) * if way == 3 { 1.0 } else { -1.0 }, true);
        true
    }
    /// How far it can go.
    fn room(&self, p: Id) -> (f32, f32) {
        let e = &self.tree.n[p];
        let far = if !e.st.sx {
            0.0
        } else if e.rtl {
            e.w - e.kids.iter().map(|&k| self.tree.n[k].x).fold(0.0, f32::min) + e.st.p[0] - e.w
        } else {
            e.kids.iter().map(|&k| self.tree.n[k].x + self.tree.n[k].w).fold(0.0, f32::max) + e.st.p[2] - e.w
        };
        (far.max(0.0), (e.in_h - e.h).max(0.0))
    }
    /// Scrolls whatever it's in until it shows with some room around it.
    pub fn reveal(&mut self, b: Id, glide: bool, l: &Look) {
        let mut p = self.tree.n[b].over;
        while let Some(i) = p {
            let st = self.tree.n[i].st.clone();
            if st.sx || st.sy {
                let (mx, my) = self.room(i);
                let (r, pr) = (self.seen(b), self.seen(i));
                let (sx, sy) = self.slid(&self.tree.n[i].key);
                let (mut dx, mut dy) = (0.0, 0.0);
                if st.sy && my > 1.0 {
                    let pad = (pr.height() * 0.12).min(120.0 * l.px);
                    let line = self.up(b, |e| e.row).map_or(r, |i| self.seen(i));
                    if self.tree.n[i].snap {
                        dy = line.top - pr.top
                    } else if self.up(b, |e| e.top).is_some() {
                        dy = -sy
                    } else if line.top < pr.top + pad {
                        dy = line.top - pr.top - pad
                    } else if line.bottom > pr.bottom - pad {
                        dy = (line.bottom - pr.bottom + pad).min(line.top - pr.top - pad)
                    }
                }
                if st.sx && mx > 1.0 {
                    let pad = (pr.width() * 0.06).min(120.0 * l.px);
                    if r.left < pr.left + pad {
                        dx = r.left - pr.left - pad
                    } else if r.right > pr.right - pad {
                        dx = r.right - pr.right + pad
                    }
                }
                self.scroll(i, sx + dx, sy + dy, glide);
            }
            p = self.tree.n[i].over;
        }
    }
    fn scroll(&mut self, p: Id, x: f32, y: f32, glide: bool) {
        let ((mx, my), rtl, key) = (self.room(p), self.tree.n[p].rtl, self.tree.n[p].key.clone());
        let to = [if rtl { x.clamp(-mx, 0.0) } else { x.clamp(0.0, mx) }, y.clamp(0.0, my)];
        let (still, clock) = (self.still, self.clock);
        let l = self.life(&key);
        for (s, to) in l.s.iter_mut().zip(to) {
            if to != s.2 {
                *s = if glide && !still { (s.0, s.0, to, clock) } else { (to, to, to, NEVER) }
            }
        }
    }

    // ------------------------------------------------------------------ paint
    pub fn draw(&mut self, c: &Canvas, w: &With, clock: f64) {
        self.clock = clock;
        self.moving = false;
        self.late = None;
        self.paint(c, 0, w.look.ink, w);
    }
    /// The part that never stands still.
    pub fn draw_late(&mut self, c: &Canvas, w: &With, clock: f64) {
        self.clock = clock;
        if let Some((id, m, words)) = self.late {
            c.save();
            c.concat(&m);
            let s = self.tree.n[id].st.clone();
            let was = std::mem::take(&mut self.apart);
            self.body(c, id, &s, words, w);
            self.apart = was;
            c.restore();
        }
    }
    fn paint(&mut self, c: &Canvas, id: Id, words: Rgba, w: &With) {
        let s = self.tree.n[id].st.clone();
        if s.disp == Disp::Gone {
            return;
        }
        let tint = s.color.map_or(words, |x| x.on(words));
        let mut alpha = s.opacity;
        let key = self.tree.n[id].key.clone();
        for (k, to, begin) in [
            key.starts_with("fade:").then(|| (key.clone(), self.tree.n[id].gone, 1.0 - self.tree.n[id].gone)),
            (!self.tree.n[id].shows_for.is_empty()).then(|| {
                let k = &self.tree.n[id].shows_for;
                let v = if *k == self.at { 1.0 } else { 0.0 };
                (format!("for:{k}"), v, v)
            }),
        ]
        .into_iter()
        .flatten()
        {
            let clock = self.clock;
            let l = self.life(&k);
            if l.a.0.is_nan() {
                l.a = (begin, begin, begin, NEVER)
            }
            if l.a.2 != to {
                l.a = (l.a.0, l.a.0, to, clock)
            }
            let a = l.a;
            let now = self.step(a, 200.0);
            self.life(&k).a.0 = now;
            alpha *= now;
        }
        if alpha <= 0.004 {
            return;
        }
        let e = &self.tree.n[id];
        let (x, y, ew, eh, nav) = (e.x, e.y, e.w, e.h, e.nav());
        let save = c.save();
        c.translate((x + if s.tx.is_some() { of(s.tx, ew) } else { 0.0 }, y + if s.ty.is_some() { of(s.ty, eh) } else { 0.0 }));
        let mut grow = s.scale;
        if nav {
            let clock = self.clock;
            let l = self.life(&key);
            if l.grow.2 != s.scale {
                l.grow = (l.grow.0, l.grow.0, s.scale, clock)
            }
            let g = l.grow;
            grow = self.step(g, 170.0);
            self.life(&key).grow.0 = grow;
        }
        if grow != 1.0 || s.turn != 0.0 {
            let mid = ew * self.tree.n[id].pivot;
            c.translate((mid, eh / 2.0));
            c.rotate(s.turn, None);
            c.scale((grow, grow));
            c.translate((-mid, -eh / 2.0));
        }
        if alpha < 0.996 {
            c.save_layer_alpha_f(None, alpha);
        }
        if self.tree.n[id].slide > 0.0 {
            // From half of it out on the left, to the right.
            let k = if self.still { 0.0 } else { (self.clock / 1000.0 / self.tree.n[id].slide as f64).fract() as f32 };
            c.translate(((k - 1.0) * ew / 2.0, 0.0));
        }
        if self.tree.n[id].late {
            self.late = Some((id, c.local_to_device_as_3x3(), tint));
        }
        if !(self.tree.n[id].late && self.apart) {
            self.body(c, id, &s, tint, w);
        }
        c.restore_to_count(save);
    }

    fn body(&mut self, c: &Canvas, id: Id, s: &Rc<Style>, tint: Rgba, w: &With) {
        let l = w.look;
        let (ew, eh, nav) = (self.tree.n[id].w, self.tree.n[id].h, self.tree.n[id].nav());
        let half = ew.min(eh) / 2.0;
        let round = if s.pill { [half; 4] } else { s.round.map(|r| r.min(half)) };
        let r = Rect::from_wh(ew, eh);
        let shape = corners(r, round, 0.0);
        if s.glass && !l.calm && l.blur > 0.0 {
            // What's behind it, out of focus.
            c.save();
            c.clip_rrect(shape, ClipOp::Intersect, true);
            if let Some(f) = image_filters::blur((l.blur, l.blur), TileMode::Clamp, None, None) {
                c.save_layer(&SaveLayerRec::default().bounds(&r).backdrop(&f));
                c.restore();
            }
            c.restore();
        }
        for h in s.shades.iter().filter(|h| !(l.calm && nav && h.blur > 0.0)) {
            shade(c, &shape, r, round, h);
        }
        if s.ring > 0.0 {
            edge(c, r, round, s.ring, s.ring_c.map_or(tint, |x| x.on(tint)), !s.ring_in);
        }
        let mut p = Paint::default();
        p.set_anti_alias(true);
        if let Some(b) = s.bg {
            c.draw_rrect(shape, p.set_color(Color::new(b.on(tint))));
        }
        let back = self.tree.n[id].back.clone();
        let g = match &back {
            Some(Back::Grad(g)) => Some(g),
            _ => s.grad.as_ref(),
        };
        if let Some(g) = g {
            c.draw_rrect(shape, &shaded(g, ew, eh));
        }
        if s.toward > 0 {
            let [a, m, b] = s.stops.map(|x| x.map(|x| x.on(tint)));
            // (To nothing: the same colour thinning out, not through grey.)
            let a1 = a.filter(|x| *x != 0).unwrap_or(m.or(b).unwrap_or(0) & 0xffffff);
            let b1 = b.filter(|x| *x != 0).unwrap_or(m.or(a).unwrap_or(0) & 0xffffff);
            let colors = if let Some(m) = m { vec![a1, m, b1] } else { vec![a1, b1] };
            let at = (0..colors.len()).map(|i| i as f32 / (colors.len() - 1) as f32).collect();
            c.draw_rrect(shape, &shaded(&Grad { angle: [0.0, 90.0, 180.0, 270.0][s.toward as usize - 1], colors, at, shape: Shape::Line }, ew, eh));
        }
        if let Some(Back::Color(b)) = back {
            c.draw_rrect(shape, p.set_color(Color::new(b)));
        }
        if let Some(b) = s.bc.filter(|_| s.bw.iter().any(|x| *x > 0.0)) {
            p.set_color(Color::new(b.on(tint)));
            if s.bw.iter().all(|x| *x == s.bw[0]) {
                let inner = r.with_inset((s.bw[0], s.bw[0]));
                c.draw_drrect(shape, corners(inner, round, -s.bw[0]), &p);
            } else {
                let [a, t, z, b] = s.bw;
                for q in [Rect::from_wh(ew, t), Rect::from_xywh(0.0, eh - b, ew, b), Rect::from_wh(a, eh), Rect::from_xywh(ew - z, 0.0, z, eh)] {
                    c.draw_rect(q, &p);
                }
            }
        }
        match self.tree.n[id].kind {
            Kind::Words => self.letters(c, id, s, tint, w),
            Kind::Icon => {
                let e = &self.tree.n[id];
                icon(c, w.pics, &e.s, ew, eh, e.share, tint, s.fill.map(|x| x.on(tint)))
            }
            Kind::Picture => {
                if let Some(i) = w.pics.get(&self.tree.n[id].s) {
                    let (iw, ih) = (i.width() as f32, i.height() as f32);
                    let k = if s.cover { (ew / iw).max(eh / ih) } else { (ew / iw).min(eh / ih) };
                    let d = Rect::from_xywh((ew - iw * k) / 2.0, (eh - ih * k) / 2.0, iw * k, ih * k);
                    c.save();
                    if s.cover || round.iter().any(|x| *x > 0.5) {
                        c.clip_rrect(if s.cover { shape } else { corners(d, round, 0.0) }, ClipOp::Intersect, true);
                    }
                    let mut p = Paint::default();
                    if let Some(h) = s.drop.filter(|_| !l.calm) {
                        p.set_image_filter(image_filters::drop_shadow((h.x, h.y), (h.blur, h.blur), Color::new(h.c), None, None, None));
                    }
                    c.draw_image_rect_with_sampling_options(i, None, d, SMOOTH, &p);
                    c.restore();
                }
            }
            Kind::Leaf => {
                let (n, lit) = self.tree.n[id].leaf;
                if let Some(p) = w.fonts.leaf(n, &self.tree.pen(id, l), ew - s.p[0] - s.p[2], l) {
                    p.draw(c, lit, l)
                }
            }
            Kind::Box => {
                let e = &self.tree.n[id];
                if e.film {
                    crate::video::FRAME.with_borrow(|f| {
                        if let Some(i) = f {
                            c.draw_image_rect_with_sampling_options(i, None, Rect::from_wh(ew, eh), SamplingOptions::new(FilterMode::Linear, MipmapMode::None), &Paint::default());
                        }
                    })
                }
                if e.wheel {
                    wheel(c, ew, eh)
                }
                if !e.qr.is_empty() {
                    code(c, &e.qr, ew)
                }
            }
        }
        if self.tree.n[id].kids.is_empty() {
            return;
        }
        let save = c.save();
        if s.clip {
            let inner = Rect::new(s.bw[0], s.bw[1], ew - s.bw[2], eh - s.bw[3]);
            c.clip_rrect(corners(inner, round, -s.bw[0]), ClipOp::Intersect, true);
        }
        let mut sy = 0.0;
        if s.sx || s.sy {
            let (key, (mx, my)) = (self.tree.n[id].key.clone(), self.room(id));
            let mut l = *self.life(&key);
            for (v, most) in l.s.iter_mut().zip([mx, my]) {
                if v.2.abs() > most {
                    let to = most.copysign(v.2);
                    *v = (to, to, to, NEVER);
                }
                v.0 = self.step(*v, 260.0);
            }
            self.live.insert(key, l);
            sy = l.s[1].0;
            c.translate((-l.s[0].0, -sy));
        }
        // What's meant to lie under or over the rest: in that order.
        let n = &self.tree.n;
        let place = |k: &Id| {
            let e = &n[*k];
            if e.st.z != 0 { e.st.z * 4 } else if e.nav() && e.key == self.at { 3 } else { (e.st.pos > 0) as i32 }
        };
        let mut order = n[id].kids.clone();
        order.sort_by_key(place);
        for k in order {
            // Far outside of what shows: nothing to draw.
            let e = &self.tree.n[k];
            if s.sy && e.st.pos != 3 && (e.y + e.h < sy - 80.0 * l.px || e.y > sy + eh + 80.0 * l.px) {
                continue;
            }
            self.paint(c, k, tint, w);
        }
        c.restore_to_count(save);
    }

    fn letters(&self, c: &Canvas, id: Id, s: &Style, tint: Rgba, w: &With) {
        let e = &self.tree.n[id];
        let t = self.tree.shown(id);
        if t.is_empty() {
            return;
        }
        let (left, top) = (s.p[0] + s.bw[0], s.p[1] + s.bw[1]);
        let p = w.fonts.lay(&t, &self.tree.pen(id, w.look), (e.w - left - s.p[2] - s.bw[2]).max(0.0), tint, e.mark.map(|(a, b)| (a, b, w.look.accent, e.bold)));
        p.paint(c, (left, top));
    }
}

/// All colours around, grey in the middle.
fn wheel(c: &Canvas, w: f32, h: f32) {
    let q = |colors: &[u32]| colors.iter().map(|x| Color::new(*x).into()).collect::<Vec<Color4f>>();
    let mid = Point::new(w / 2.0, h / 2.0);
    let mut p = Paint::default();
    p.set_anti_alias(true);
    let turn = Matrix::rotate_deg_pivot(-90.0, mid);
    let all = q(&crate::settings::RAINBOW);
    p.set_shader(gradient::shaders::sweep_gradient(mid, (0.0, 360.0), &gradient::Gradient::new(gradient::Colors::new(&all, None, TileMode::Clamp, None), gradient::Interpolation::default()), &turn));
    c.draw_circle(mid, w / 2.0, &p);
    let grey = q(&[0xff808080, 0x00808080]);
    p.set_shader(gradient::shaders::radial_gradient((mid, w / 2.0), &gradient::Gradient::new(gradient::Colors::new(&grey, None, TileMode::Clamp, None), gradient::Interpolation::default()), None));
    c.draw_circle(mid, w / 2.0, &p);
}
fn code(c: &Canvas, s: &str, w: f32) {
    let Ok(q) = qrcodegen::QrCode::encode_text(s, qrcodegen::QrCodeEcc::Medium) else { return };
    let n = q.size();
    // Whole dots, or phones see lines between them.
    let k = (w / (n + 4) as f32).floor().max(1.0);
    let at = ((w - k * n as f32) / 2.0).round();
    let mut p = Paint::default();
    p.set_color(Color::BLACK);
    for y in 0..n {
        for x in (0..n).filter(|&x| q.get_module(x, y)) {
            c.draw_rect(Rect::from_xywh(at + x as f32 * k, at + y as f32 * k, k, k), &p);
        }
    }
}

pub const SMOOTH: SamplingOptions = SamplingOptions { max_aniso: 0, use_cubic: false, cubic: skia_safe::CubicResampler { b: 0.0, c: 0.0 }, filter: FilterMode::Linear, mipmap: MipmapMode::Linear };

fn corners(r: Rect, round: [f32; 4], more: f32) -> RRect {
    RRect::new_rect_radii(r, &round.map(|q| if q > 0.0 { let q = (q + more).max(0.0); Point::new(q, q) } else { Point::default() }))
}
pub fn shaded(g: &Grad, w: f32, h: f32) -> Paint {
    let colors: Vec<Color4f> = g.colors.iter().map(|x| Color::new(*x).into()).collect();
    let q = gradient::Gradient::new(gradient::Colors::new(&colors, Some(&g.at), TileMode::Clamp, None), gradient::Interpolation::default());
    let (cx, cy) = (w / 2.0, h / 2.0);
    let s: Option<Shader> = match g.shape {
        Shape::Oval => {
            let mut m = Matrix::scale((cx.max(1.0), cy.max(1.0)));
            m.post_translate((cx, cy));
            gradient::shaders::radial_gradient(((0.0, 0.0), 1.0), &q, &m)
        }
        Shape::Radial => gradient::shaders::radial_gradient(((cx, cy), (w.hypot(h) / 2.0).max(1.0)), &q, None),
        Shape::Line => {
            let a = g.angle.to_radians();
            let (dx, dy) = (a.sin(), -a.cos());
            let l = ((w * dx).abs() + (h * dy).abs()) / 2.0;
            gradient::shaders::linear_gradient(((cx - dx * l, cy - dy * l), (cx + dx * l, cy + dy * l)), &q, None)
        }
    };
    let mut p = Paint::default();
    p.set_anti_alias(true).set_dither(true).set_shader(s);
    p
}
/// A line around it: outside, or just within.
fn edge(c: &Canvas, r: Rect, round: [f32; 4], w: f32, col: Rgba, out: bool) {
    let mut p = Paint::default();
    p.set_anti_alias(true).set_color(Color::new(col));
    if out {
        c.draw_drrect(corners(r.with_outset((w, w)), round, w), corners(r, round, 0.0), &p);
    } else {
        c.draw_drrect(corners(r, round, 0.0), corners(r.with_inset((w, w)), round, -w), &p);
    }
}
fn shade(c: &Canvas, shape: &RRect, r: Rect, round: [f32; 4], h: &Shade) {
    if h.blur <= 0.0 && h.x == 0.0 && h.y == 0.0 {
        return edge(c, r, round, h.spread, h.c, true);
    }
    let mut p = Paint::default();
    p.set_anti_alias(true).set_color(Color::new(h.c));
    if h.blur > 0.0 {
        p.set_mask_filter(MaskFilter::blur(BlurStyle::Normal, h.blur / 2.0, None));
    }
    c.save();
    // (Not under the box itself: it can be glass.)
    c.clip_rrect(shape, ClipOp::Difference, true);
    c.draw_rrect(corners(r.with_outset((h.spread, h.spread)).with_offset((h.x, h.y)), round, h.spread), &p);
    c.restore();
}
#[allow(clippy::too_many_arguments)]
fn icon(c: &Canvas, pics: &Pics, name: &str, w: f32, h: f32, share: f32, tint: Rgba, fill: Option<Rgba>) {
    let Some(i) = pics.icons.get(name.trim_start_matches("i:")) else { return };
    let k = (w / i.w).min(h / i.h);
    c.save();
    c.translate(((w - i.w * k) / 2.0, (h - i.h * k) / 2.0));
    c.scale((k, k));
    let mut p = Paint::default();
    p.set_anti_alias(true).set_stroke_cap(PaintCap::Round).set_stroke_join(PaintJoin::Round).set_stroke_width(if share > 0.0 { share } else { i.sw });
    for q in &i.parts {
        if q.fill || fill.is_some() {
            c.draw_path(&q.path, p.set_style(PaintStyle::Fill).set_color(Color::new(fill.unwrap_or(tint))));
        }
        if q.line {
            c.draw_path(&q.path, p.set_style(PaintStyle::Stroke).set_color(Color::new(tint)));
        }
    }
    c.restore();
}
