//! Letters: shaped and broken into lines by Skia's own text layout (the same parts Chrome uses).
use crate::look::Rgba;
use skia_safe::{
    font_arguments::{variation_position::Coordinate, VariationPosition},
    font_style::{Slant, Weight, Width},
    textlayout::{FontCollection, Paragraph, ParagraphBuilder, ParagraphStyle, StrutStyle, TextAlign, TextDirection, TextShadow, TextStyle, TypefaceFontProvider},
    FontArguments, FontHinting, FontMgr, FontStyle, FourByteTag, Typeface,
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
}

impl Type {
    pub fn new(dir: PathBuf) -> Type {
        let all = TypefaceFontProvider::new();
        let mut fonts = FontCollection::new();
        fonts.set_asset_font_manager(Some(all.clone().into()));
        fonts.set_default_font_manager(FontMgr::new(), None);
        Type { dir, all: all.into(), fonts: fonts.into(), known: Default::default(), base: Default::default(), made: Default::default() }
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
    /// marked: these bytes of it in another colour (and bold).
    pub fn lay(&self, s: &str, pen: &Pen, width: f32, color: Rgba, marked: Option<(usize, usize, Rgba, bool)>) -> Rc<Paragraph> {
        let key = (s.to_string(), pen.key(), width.to_bits(), color, marked.map_or(0, |m| m.2));
        if let Some(p) = self.made.borrow().get(&key) {
            return p.clone();
        }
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
            _ => TextAlign::Start,
        });
        if pen.max > 0 {
            ps.set_max_lines(pen.max).set_ellipsis("…");
        }
        // Every line as high as the first face makes it, whatever letters are in it.
        let mut strut = StrutStyle::new();
        strut.set_font_families(&names[..names.len().min(1)]).set_font_size(pen.size).set_height(pen.line / pen.size).set_height_override(true).set_half_leading(true).set_strut_enabled(true).set_force_strut_height(true);
        ps.set_strut_style(strut);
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
        if made.len() > 3000 {
            made.clear();
        }
        made.insert(key, p.clone());
        p
    }
}
