//! The theme and the size of the screen: what the names in style.rs mean right now.
use crate::store::Store;

/// Colours are 0xAARRGGBB.
pub type Rgba = u32;

#[derive(Clone, Copy, PartialEq)]
pub enum Shape {
    Line,
    Radial,
    /// To the middle of each side.
    Oval,
}

/// Colours along a line; the angle as in CSS (180: downwards).
#[derive(Clone)]
pub struct Grad {
    pub angle: f32,
    pub colors: Vec<Rgba>,
    pub at: Vec<f32>,
    pub shape: Shape,
}
impl Grad {
    pub fn two(angle: f32, a: Rgba, b: Rgba) -> Grad {
        Grad { angle, colors: vec![a, b], at: vec![0.0, 1.0], shape: Shape::Line }
    }
}

#[derive(Clone, Default)]
pub struct Look {
    pub wide: f32,
    pub high: f32,
    /// 1rem, and one of the page's own pixels.
    pub rem: f32,
    pub px: f32,
    pub rtl: bool,
    pub light: bool,
    /// "Performance" in Settings: no blur, rows don't grow, and there are no shadows on buttons.
    pub calm: bool,
    /// How far out of focus it is behind a card.
    pub blur: f32,
    pub canvas: Rgba,
    pub ink: Rgba,
    pub dim: Rgba,
    pub faint: Rgba,
    pub accent: Rgba,
    pub on_accent: Rgba,
    pub panel: Rgba,
    pub strong: Rgba,
    pub line: Rgba,
    pub glow: Rgba,
    pub hero_shade: Rgba,
    pub wall_dim: f32,
    pub wall_tint: Option<Grad>,
    pub scrim_top: Rgba,
    pub scrim_bottom: Rgba,
    pub ui: String,
    pub quran: String,
}

pub fn fade(c: Rgba, a: f32) -> Rgba {
    (c & 0xffffff) | (((((c >> 24) as f32) * a) as u32).min(255) << 24)
}
pub fn mix(a: Rgba, b: Rgba, k: f32) -> Rgba {
    let q = |s: u32| {
        let (x, y) = (((a >> s) & 255) as f32, ((b >> s) & 255) as f32);
        ((x + (y - x) * k + 0.5) as u32) << s
    };
    q(24) | q(16) | q(8) | q(0)
}
fn rgb(t: &str, a: f32) -> Rgba {
    let n: Vec<u32> = t.split_whitespace().filter_map(|x| x.parse().ok()).collect();
    (((a * 255.0 + 0.5) as u32) << 24) | (n[0] << 16) | (n[1] << 8) | n[2]
}

impl Look {
    pub fn new(o: &Store, w: f32, h: f32, scale: f32) -> Look {
        let mut l = Look { wide: w, high: h, px: scale, ..Default::default() };
        l.rem = w / 120.0 * o.num("uiScale", 100.0) as f32 / 100.0;
        l.rtl = o.words.rtl;
        l.calm = o.str("effects") == "performance";
        l.blur = o.num("blur", 28.0) as f32 * scale;
        let themes = &o.base["themes"];
        let name = o.str("theme");
        let t = themes.get(if name == "amoled" { "onyx" } else { &name }).unwrap_or(&themes["dark"]);
        let s = |k: &str| t[k].as_str().unwrap_or("").to_string();
        l.light = s("scheme") == "light";
        l.canvas = css(&s("canvas"), &l).unwrap_or(0xff07080b);
        let ink = s("ink");
        l.ink = rgb(&ink, 1.0);
        l.dim = rgb(&ink, 0.72);
        l.faint = rgb(&ink, 0.45);
        let a = (o.num("panelOpacity", 46.0) as f32 / 100.0).clamp(0.05, 1.0);
        let panel = s("panel");
        // (Without blur behind them they're less see-through.)
        l.panel = rgb(&panel, if l.calm { (a + 0.3).min(1.0) } else { a });
        l.strong = rgb(&panel, (a + if l.calm { 0.45 } else { 0.32 }).min(1.0));
        l.line = if l.light { 0x1a000000 } else { 0x1fffffff };
        l.glow = if l.light { 0x8cffffff } else { 0x61000000 };
        l.hero_shade = if l.light { 0x80ffffff } else { 0x73000000 };
        l.scrim_top = if l.light { 0x26ffffff } else { 0x59000000 };
        l.scrim_bottom = if l.light { 0xc7ffffff } else { 0xd1000000 };
        l.wall_dim = (o.num("wallDim", 0.0) as f32 / 100.0 + t["dim"].as_f64().unwrap_or(0.0) as f32).min(0.9);
        l.wall_tint = t["tint"].as_str().and_then(|x| gradient(x, &l));
        let pick = o.str("accent");
        let c = match pick.as_str() {
            "theme" => s("accent"),
            "custom" => o.str("customAccent"),
            q => o.base["accents"][q].as_str().unwrap_or("#d9b45a").to_string(),
        };
        l.accent = css(&c, &l).unwrap_or(0xffd9b45a);
        let part = |s: u32| ((l.accent >> s) & 255) as f32;
        l.on_accent = if (0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)) / 255.0 > 0.55 { 0xff14110a } else { 0xffffffff };
        l.ui = o.str("uiFont");
        l.quran = o.str("arabicFont");
        l
    }
}

/// "#fff", "rgb(0 0 0 / 0.5)", "rgba(0,0,0,.5)", "var(--ink)"
pub fn css(t: &str, l: &Look) -> Option<Rgba> {
    let t = t.trim();
    if let Some(h) = t.strip_prefix('#') {
        let n = u32::from_str_radix(h, 16).ok()?;
        return match h.len() {
            3 => Some(0xff000000 | ((n >> 8) & 15) * 0x110000 | ((n >> 4) & 15) * 0x1100 | (n & 15) * 0x11),
            6 => Some(0xff000000 | n),
            8 => Some((n & 255) << 24 | n >> 8),
            _ => None,
        };
    }
    match t {
        "white" => return Some(0xffffffff),
        "black" => return Some(0xff000000),
        "transparent" => return Some(0),
        _ => {}
    }
    if let Some(v) = t.strip_prefix("var(--") {
        return Some(match v.trim_end_matches(')') {
            "canvas" => l.canvas,
            "ink" => l.ink,
            "ink-dim" => l.dim,
            "ink-faint" => l.faint,
            "accent" => l.accent,
            "panel" => l.panel,
            "panel-strong" => l.strong,
            "line" => l.line,
            "hero-glow" => l.glow,
            "hero-shadow" => l.hero_shade,
            _ => return None,
        });
    }
    if !t.starts_with("rgb") {
        return None;
    }
    let inside = &t[t.find('(')? + 1..t.rfind(')')?];
    let n: Vec<f32> = inside
        .split([' ', ',', '/', '_'])
        .filter(|x| !x.is_empty())
        .filter_map(|x| if let Some(p) = x.strip_suffix('%') { p.parse::<f32>().ok().map(|v| v / 100.0) } else { x.parse().ok() })
        .collect();
    if n.len() < 3 {
        return None;
    }
    Some((((n.get(3).unwrap_or(&1.0) * 255.0 + 0.5) as u32) << 24) | (n[0] as u32) << 16 | (n[1] as u32) << 8 | n[2] as u32)
}

/// "linear-gradient(160deg, #123 0%, rgb(…) 60%)"
pub fn gradient(t: &str, l: &Look) -> Option<Grad> {
    let radial = t.starts_with("radial");
    let inside = &t[t.find('(')? + 1..t.rfind(')')?];
    let mut parts = vec![];
    let (mut deep, mut from) = (0, 0);
    for (i, c) in inside.char_indices() {
        match c {
            '(' => deep += 1,
            ')' => deep -= 1,
            ',' if deep == 0 => {
                parts.push(inside[from..i].trim());
                from = i + 1;
            }
            _ => {}
        }
    }
    parts.push(inside[from..].trim());
    let first = parts[0];
    let mut angle = 180.0;
    let mut skip = false;
    if let Some(d) = first.strip_suffix("deg") {
        angle = d.parse().ok()?;
        skip = true;
    } else if let Some(d) = first.strip_prefix("to ") {
        angle = match d {
            "top" => 0.0,
            "right" => 90.0,
            "bottom" => 180.0,
            "left" => 270.0,
            "bottom right" => 135.0,
            _ => 225.0,
        };
        skip = true;
    } else if radial && css(first.rsplit_once(' ').map_or(first, |x| x.0), l).is_none() {
        skip = true;
    }
    let list = &parts[skip as usize..];
    if list.len() < 2 {
        return None;
    }
    let (mut colors, mut at) = (vec![], vec![]);
    for (i, x) in list.iter().enumerate() {
        let (c, p) = match x.rsplit_once(' ') {
            Some((c, p)) if p.ends_with('%') => (c, p.trim_end_matches('%').parse::<f32>().ok()? / 100.0),
            _ => (*x, i as f32 / (list.len() - 1) as f32),
        };
        colors.push(css(c, l)?);
        at.push(p);
    }
    Some(Grad { angle, colors, at, shape: if radial { Shape::Radial } else { Shape::Line } })
}
