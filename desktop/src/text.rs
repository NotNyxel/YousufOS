//! Letters: shaped and broken into lines by Skia's own text layout (the same parts Chrome uses).
use crate::{look::{Look, Rgba}, quran::{sign, Book}};
use skia_safe::{
    font_arguments::{variation_position::Coordinate, VariationPosition},
    font_style::{Slant, Weight, Width},
    textlayout::{FontCollection, Paragraph, RectHeightStyle, RectWidthStyle, ParagraphBuilder, ParagraphStyle, StrutStyle, TextAlign, TextDirection, TextShadow, TextStyle, TypefaceFontProvider},
    Canvas, Color, FontArguments, FontHinting, FontMgr, FontStyle, FourByteTag, Paint, PaintStyle, Rect, Typeface,
};
use std::{cell::RefCell, collections::HashMap, path::PathBuf, rc::Rc};

/// How words look; everything but their colour.
#[derive(Clone, PartialEq)]
pub struct Pen {
    pub face: String,
    pub weight: i32,
    pub size: f32,
    /// Of the size.
    pub track: f32,
    pub tab: bool,
    pub line: f32,
    pub rtl: bool,
    pub align: i8,
    pub max: usize,
    /// Kept on one line, however long.
    pub one: bool,
    pub shadow: Option<(f32, f32, Rgba)>,
}
impl Pen {
    fn key(&self) -> String {
        format!("{}/{}/{}/{}/{}/{}/{}/{}/{}/{}/{:?}", self.face, self.weight, self.size, self.track, self.tab, self.line, self.rtl, self.align, self.max, self.one, self.shadow)
    }
}

/// The files of a face, the first that has a letter draws it. ("+": any thickness.)
fn files(face: &str) -> (&'static [&'static str], &'static [i32]) {
    match face {
        "amiri" => (&["amiri"], &[]),
        "inter" => (&["+inter", "+kufi", "+inter-ext"], &[]),
        "outfit" => (&["+outfit", "+kufi", "+manrope-ext"], &[]),
        "cairo" => (&["+cairo", "+cairo-ar"], &[]),
        "readex" => (&["+readex", "+readex-ar"], &[]),
        "tajawal" => (&["tajawal", "tajawal-ar"], &[400, 500, 700]),
        "plex" => (&["plex", "plex-ar"], &[300, 400, 600, 700]),
        "scheherazade" => (&["scheherazade"], &[400, 700]),
        "naskh" => (&["+naskh"], &[]),
        "kufi" => (&["+kufi", "+manrope"], &[]),
        _ => (&["+manrope", "+kufi", "+manrope-ext"], &[]),
    }
}

/// Paragraphs by what they say and how, how wide, and in which colours.
type Made = HashMap<(String, String, u32, Rgba, Rgba), Rc<Paragraph>>;
pub struct Type {
    dir: PathBuf,
    all: RefCell<TypefaceFontProvider>,
    fonts: RefCell<FontCollection>,
    known: RefCell<HashMap<String, Option<Vec<String>>>>,
    base: RefCell<HashMap<String, Option<Typeface>>>,
    made: RefCell<Made>,
    leaf: RefCell<Option<(String, Rc<Leaf>)>>,
    res: PathBuf,
}

impl Type {
    pub fn new(res: PathBuf) -> Type {
        let dir = res.join("fonts");
        let all = TypefaceFontProvider::new();
        let mut fonts = FontCollection::new();
        fonts.set_asset_font_manager(Some(all.clone().into()));
        fonts.set_default_font_manager(FontMgr::new(), None);
        Type { dir, all: all.into(), fonts: fonts.into(), known: Default::default(), base: Default::default(), made: Default::default(), leaf: Default::default(), res }
    }
    /// The names its files go by, in this thickness.
    fn names(&self, face: &str, weight: i32) -> Vec<String> {
        let (list, steps) = files(face);
        let w = steps.iter().copied().min_by_key(|x| (x - weight).abs()).unwrap_or(if list[0].starts_with('+') { weight.clamp(200, 900) } else { 400 });
        let id = format!("{face}{w}");
        if let Some(n) = self.known.borrow().get(&id) {
            return n.clone().unwrap_or_default();
        }
        let mut out = vec![];
        for f in list {
            let any = f.starts_with('+');
            let file = format!("{}{}.ttf", f.trim_start_matches('+'), if steps.is_empty() { String::new() } else { format!("-{w}") });
            let base = self.base.borrow_mut().entry(file.clone()).or_insert_with(|| std::fs::read(self.dir.join(&file)).ok().and_then(|b| FontMgr::new().new_from_data(skia_safe::Data::new_copy(&b), None))).clone();
            let Some(base) = base else { continue };
            let face = if any {
                let c = [Coordinate { axis: FourByteTag::from(('w', 'g', 'h', 't')), value: w as f32 }];
                let args = FontArguments::new().set_variation_design_position(VariationPosition { coordinates: &c });
                let made = base.clone_with_arguments(&args);
                made.unwrap_or(base)
            } else {
                base
            };
            let name = format!("{file}@{w}");
            self.all.borrow_mut().register_typeface(face, Some(name.as_str()));
            out.push(name);
        }
        self.known.borrow_mut().insert(id, Some(out.clone()));
        out
    }
    fn styles(&self, pen: &Pen, color: Rgba) -> (ParagraphStyle, TextStyle) {
        let names = self.names(&pen.face, pen.weight);
        let mut t = TextStyle::new();
        t.set_font_families(&names).set_font_size(pen.size).set_letter_spacing(pen.track * pen.size).set_color(color).set_subpixel(true).set_font_hinting(FontHinting::None);
        t.set_font_style(FontStyle::new(Weight::NORMAL, Width::NORMAL, Slant::Upright));
        if pen.tab {
            t.add_font_feature("tnum", 1);
        }
        if let Some((y, blur, c)) = pen.shadow {
            t.add_shadow(TextShadow::new(c, (0.0, y), blur as f64 / 2.0));
        }
        let mut ps = ParagraphStyle::new();
        ps.set_text_style(&t).set_apply_rounding_hack(false).turn_hinting_off();
        ps.set_text_direction(if pen.rtl { TextDirection::RTL } else { TextDirection::LTR });
        ps.set_text_align(match pen.align {
            1 => TextAlign::Center,
            2 => TextAlign::End,
            3 => TextAlign::Left,
            4 => TextAlign::Right,
            5 => TextAlign::Justify,
            _ => TextAlign::Start,
        });
        if pen.max > 0 {
            ps.set_max_lines(pen.max).set_ellipsis("…");
        }
        // Every line as high as the first face makes it, whatever letters are in it.
        let mut strut = StrutStyle::new();
        strut.set_font_families(&names[..names.len().min(1)]).set_font_size(pen.size).set_height(pen.line / pen.size).set_height_override(true).set_half_leading(true).set_strut_enabled(true).set_force_strut_height(true);
        ps.set_strut_style(strut);
        (ps, t)
    }
    /// marked: these bytes of it in another colour (and bold).
    pub fn lay(&self, s: &str, pen: &Pen, width: f32, color: Rgba, marked: Option<(usize, usize, Rgba, bool)>) -> Rc<Paragraph> {
        let key = (s.to_string(), pen.key(), width.to_bits(), color, marked.map_or(0, |m| m.2));
        if let Some(p) = self.made.borrow().get(&key) {
            return p.clone();
        }
        let (ps, t) = self.styles(pen, color);
        let mut b = ParagraphBuilder::new(&ps, self.fonts.borrow().clone());
        b.push_style(&t);
        match marked {
            Some((from, to, c, bold)) if from < s.len() && s.is_char_boundary(from) => {
                let to = to.min(s.len());
                b.add_text(&s[..from]);
                let mut u = t.clone();
                u.set_color(c);
                if bold {
                    u.set_font_families(&self.names(&pen.face, 600));
                }
                b.push_style(&u);
                b.add_text(&s[from..to]);
                b.pop();
                b.add_text(&s[to..]);
            }
            _ => {
                b.add_text(s);
            }
        }
        let mut p = b.build();
        p.layout(f32::MAX);
        let full = p.max_intrinsic_width();
        if width.is_finite() {
            // (A hair too narrow for one line is still one line.)
            p.layout(if full <= width + 0.5 || (pen.one && pen.max == 0) { width.max(full + 0.01) } else { width });
        }
        // Cut off inside an Arabic word its letters would change shape: after a whole one instead.
        if width.is_finite() && pen.max > 0 && p.did_exceed_max_lines() && s.chars().any(|c| ('\u{600}'..='\u{6ff}').contains(&c)) {
            let end = p.get_line_metrics().last().map_or(0, |l| l.end_index);
            let mut n = 0;
            let at = s.char_indices().find(|(_, c)| { n += c.len_utf16(); n > end }).map_or(s.len(), |x| x.0);
            let cut = s[..at].trim_end();
            if let Some(i) = cut.rfind(' ').filter(|i| *i * 2 > cut.len()) {
                let again = self.lay(&format!("{}…", cut[..i].trim_end()), pen, width, color, marked);
                self.made.borrow_mut().insert(key, again.clone());
                return again;
            }
        }
        let p = Rc::new(p);
        let mut made = self.made.borrow_mut();
        if made.len() > 9000 {
            made.clear();
        }
        made.insert(key, p.clone());
        p
    }
}

// ------------------------------------------------------- a page of the mushaf
/// Its verses run on, with even edges; the surahs that begin on it have their headings.
pub struct Leaf {
    parts: Vec<Piece>,
    pub high: f32,
}
enum Piece {
    /// Where it begins, the words, how wide they are.
    Head(f32, Paragraph, f32),
    Line(f32, Paragraph),
    /// All of it with even edges, but its last line in the middle: that one is laid out by itself. With where each verse is in it.
    Text { y: f32, all: Paragraph, cut: f32, last: Paragraph, from: usize, verses: Vec<(usize, usize, usize)> },
}
impl Type {
    pub fn leaf(&self, n: usize, pen: &Pen, wide: f32, l: &Look) -> Option<Rc<Leaf>> {
        let key = format!("{n}/{}/{wide}/{}/{:x}/{:x}", pen.size, pen.face, l.ink, l.accent);
        if let Some((k, p)) = &*self.leaf.borrow() {
            if *k == key {
                return Some(p.clone());
            }
        }
        let q = Book::get(&self.res)?;
        let pen = Pen { rtl: true, max: 0, one: false, tab: false, shadow: None, ..pen.clone() };
        let plain = |s: &str, align: i8, c: Rgba| {
            let (ps, t) = self.styles(&Pen { align, ..pen.clone() }, c);
            let mut b = ParagraphBuilder::new(&ps, self.fonts.borrow().clone());
            b.push_style(&t);
            b.add_text(s);
            let mut p = b.build();
            p.layout(wide);
            p
        };
        // The signs at the ends of the verses are in the accent colour.
        let run = |l0: &[(String, bool)], align: i8| {
            let (ps, t) = self.styles(&Pen { align, ..pen.clone() }, l.ink);
            let mut gold = t.clone();
            gold.set_color(l.accent);
            let mut b = ParagraphBuilder::new(&ps, self.fonts.borrow().clone());
            for (s, sign) in l0 {
                b.push_style(if *sign { &gold } else { &t });
                b.add_text(s);
                b.pop();
            }
            let mut p = b.build();
            p.layout(wide);
            p
        };
        let (mut parts, mut y) = (vec![], 0.0);
        let gap = 0.6 * l.rem;
        let mut at = q.on(n);
        while let Some(i) = at.next() {
            let s = q.surah(i);
            if s.start == i {
                y += gap;
                let p = plain(&format!("سُورَةُ {}", s.ar), 1, l.accent);
                let (h, w) = (p.height(), p.max_intrinsic_width());
                parts.push(Piece::Head(y, p, w));
                y += h;
                if s.n != 1 && s.n != 9 {
                    let p = plain(&q.bismillah, 1, l.ink);
                    let h = p.height();
                    parts.push(Piece::Line(y, p));
                    y += h;
                }
                y += gap;
            }
            let end = at.end.min(s.start + s.count);
            let (mut words, mut verses, mut k) = (vec![], vec![], 0);
            for v in i..end {
                let (a, z) = (format!("{} ", q.verses[v].text), sign(v - s.start + 1));
                let long = |s: &str| s.encode_utf16().count();
                verses.push((v, k, k + long(&a) + long(&z)));
                k += long(&a) + long(&z);
                words.push((a, false));
                words.push((z, true));
                if v + 1 < end {
                    words.push((" ".into(), false));
                    k += 1;
                }
            }
            at.start = end;
            let all = run(&words, 5);
            let (from, cut) = all.get_line_metrics().last().map_or((0, 0.0), |m| (m.start_index, all.height() - m.height as f32));
            // What the last line has.
            let (mut rest, mut k) = (vec![], 0);
            for (s, g) in words {
                let mut part = String::new();
                for c in s.chars() {
                    if k >= from {
                        part.push(c)
                    }
                    k += c.len_utf16();
                }
                if !part.is_empty() {
                    rest.push((part, g))
                }
            }
            let last = run(&rest, 1);
            let h = all.height();
            parts.push(Piece::Text { y, all, cut, last, from, verses });
            y += h;
        }
        let p = Rc::new(Leaf { parts, high: y });
        *self.leaf.borrow_mut() = Some((key, p.clone()));
        Some(p)
    }
}
impl Leaf {
    /// lit: the verse that's being recited.
    pub fn draw(&self, c: &Canvas, lit: Option<usize>, l: &Look) {
        let mut p = Paint::default();
        p.set_anti_alias(true);
        let fill = |p: &mut Paint, r: Rect, round: f32, k: f32| {
            p.set_color(Color::new(l.accent)).set_alpha_f(k).set_style(PaintStyle::Fill);
            c.draw_round_rect(r, round, round, p);
        };
        for x in &self.parts {
            match x {
                Piece::Head(y, words, w) => {
                    let mid = words.max_width() / 2.0;
                    let r = Rect::from_ltrb(mid - w / 2.0 - 2.4 * l.rem, *y, mid + w / 2.0 + 2.4 * l.rem, y + words.height());
                    fill(&mut p, r, 0.8 * l.rem, 0.1);
                    p.set_alpha_f(0.4).set_style(PaintStyle::Stroke).set_stroke_width(l.px);
                    c.draw_round_rect(r, 0.8 * l.rem, 0.8 * l.rem, &p);
                    words.paint(c, (0.0, *y));
                }
                Piece::Line(y, words) => words.paint(c, (0.0, *y)),
                Piece::Text { y, all, cut, last, from, verses } => {
                    if let Some((_, a, b)) = verses.iter().find(|v| Some(v.0) == lit) {
                        for (t, a, b, top) in [(all, *a, (*b).min(*from), 0.0), (last, a.max(from) - from, b.max(from) - from, *cut)] {
                            if a < b {
                                for r in t.get_rects_for_range(a..b, RectHeightStyle::Tight, RectWidthStyle::Tight) {
                                    fill(&mut p, r.rect.with_offset((0.0, y + top)), 0.4 * l.rem, 0.25)
                                }
                            }
                        }
                    }
                    c.save();
                    c.clip_rect(Rect::from_ltrb(-l.rem * 4.0, *y - l.rem, all.max_width() + l.rem * 4.0, y + cut), None, true);
                    all.paint(c, (0.0, *y));
                    c.restore();
                    last.paint(c, (0.0, y + cut));
                }
            }
        }
    }
}
