//! How something looks and where it goes, read from the same names the web version of a page used.
use crate::look::{css, fade, gradient, mix, Grad, Look, Rgba};
use std::{cell::RefCell, collections::HashMap, rc::Rc};

/// A length: a number of pixels, a share of what it's in (and some), or the size of what's inside (NaN).
#[derive(Clone, Copy)]
pub enum Len {
    Px(f32),
    Part(f32, f32),
    Fit,
}
impl Len {
    pub fn of(self, whole: f32) -> f32 {
        match self {
            Len::Px(v) => v,
            Len::Part(p, more) => p * whole + more, // (NaN stays NaN)
            Len::Fit => f32::NAN,
        }
    }
    fn minus(self) -> Len {
        match self {
            Len::Px(v) => Len::Px(-v),
            Len::Part(p, m) => Len::Part(-p, -m),
            x => x,
        }
    }
}
/// The length, or NaN when there's none.
pub fn of(l: Option<Len>, whole: f32) -> f32 {
    l.map_or(f32::NAN, |x| x.of(whole))
}

#[derive(Clone, Copy)]
pub enum Tint {
    Is(Rgba),
    /// The colour of the words around it, this strong.
    Same(f32),
}
impl Tint {
    pub fn on(self, words: Rgba) -> Rgba {
        match self {
            Tint::Is(c) => c,
            Tint::Same(a) => fade(words, a),
        }
    }
}
#[derive(Clone, Copy)]
pub struct Shade {
    pub x: f32,
    pub y: f32,
    pub blur: f32,
    pub spread: f32,
    pub c: Rgba,
}
/// One column or row: fixed, a share of what's left, or as large as what's in it.
#[derive(Clone, Copy)]
pub enum Track {
    Px(f32),
    Fr(f32),
    Auto,
}
#[derive(Clone, Copy, PartialEq)]
pub enum Disp {
    Block,
    Flex,
    Grid,
    Gone,
}

#[derive(Clone)]
pub struct Style {
    pub disp: Disp,
    pub fits: bool,
    pub col: bool,
    pub wrap: bool,
    pub justify: u8,
    pub items: i8,
    pub this: i8,
    pub gap_x: f32,
    pub gap_y: f32,
    pub grow: f32,
    pub shrink: f32,
    pub basis: Option<Len>,
    /// Left, top, right, bottom.
    pub p: [f32; 4],
    pub m: [f32; 4],
    /// Which margins take what's left: bits, in the same order.
    pub auto: u8,
    pub space_y: f32,
    pub w: Option<Len>,
    pub h: Option<Len>,
    pub min_w: Option<Len>,
    pub min_h: Option<Len>,
    pub max_w: Option<Len>,
    pub max_h: Option<Len>,
    pub aspect: f32,
    /// 0 in the flow, 1 "relative", 2 "absolute", 3 "fixed".
    pub pos: u8,
    pub ins: [Option<Len>; 4],
    pub cols: Option<Vec<Track>>,
    pub rows: Option<Vec<Track>>,
    pub span: [usize; 2],
    pub bg: Option<Tint>,
    pub toward: u8,
    pub stops: [Option<Tint>; 3],
    pub grad: Option<Grad>,
    pub color: Option<Tint>,
    pub size: f32,
    pub weight: i32,
    pub lead: f32,
    pub lead_px: f32,
    pub track: f32,
    pub align: i8,
    pub upper: i8,
    pub tab: bool,
    pub trunc: bool,
    pub clamp: usize,
    pub one_line: bool,
    pub face: u8, // 0 none, 1 ui, 2 the Qur'an's
    pub round: [f32; 4],
    pub pill: bool,
    pub bw: [f32; 4],
    pub bc: Option<Tint>,
    pub ring: f32,
    pub ring_c: Option<Tint>,
    pub ring_in: bool,
    pub shades: Vec<Shade>,
    pub opacity: f32,
    pub clip: bool,
    pub sx: bool,
    pub sy: bool,
    pub z: i32,
    pub scale: f32,
    pub tx: Option<Len>,
    pub ty: Option<Len>,
    pub turn: f32,
    pub cover: bool,
    pub glass: bool,
    pub fill: Option<Tint>,
    /// A picture's own shadow.
    pub drop: Option<Shade>,
}
impl Default for Style {
    fn default() -> Self {
        Style {
            disp: Disp::Block, fits: false, col: false, wrap: false, justify: 0, items: 0, this: -1, gap_x: 0.0, gap_y: 0.0, grow: 0.0, shrink: 1.0, basis: None,
            p: [0.0; 4], m: [0.0; 4], auto: 0, space_y: 0.0, w: None, h: None, min_w: None, min_h: None, max_w: None, max_h: None, aspect: 0.0, pos: 0, ins: [None; 4],
            cols: None, rows: None, span: [1, 1], bg: None, toward: 0, stops: [None; 3], grad: None, color: None, size: 0.0, weight: 0, lead: 0.0, lead_px: 0.0,
            track: f32::NAN, align: -1, upper: -1, tab: false, trunc: false, clamp: 0, one_line: false, face: 0, round: [0.0; 4], pill: false, bw: [0.0; 4], bc: None,
            ring: 0.0, ring_c: None, ring_in: false, shades: vec![], opacity: 1.0, clip: false, sx: false, sy: false, z: 0, scale: 1.0, tx: None, ty: None, turn: 0.0,
            cover: false, glass: false, fill: None, drop: None,
        }
    }
}

thread_local!(static KNOWN: RefCell<HashMap<(String, u8), Rc<Style>>> = RefCell::default());
/// Another theme or size: everything is read again.
pub fn forget() {
    KNOWN.with(|k| k.borrow_mut().clear());
}

impl Style {
    /// on: it has the highlight; near: the button it's in has it.
    pub fn of(names: &str, on: bool, near: bool, l: &Look) -> Rc<Style> {
        let key = (names.to_string(), if on { 1 } else if near { 2 } else { 0 });
        if let Some(s) = KNOWN.with(|k| k.borrow().get(&key).cloned()) {
            return s;
        }
        let s = Rc::new(read(names, on, near, l));
        KNOWN.with(|k| k.borrow_mut().insert(key, s.clone()));
        s
    }
}

fn read(names: &str, on: bool, near: bool, l: &Look) -> Style {
    let mut s = Style::default();
    let mut late = vec![];
    for n in names.split_whitespace() {
        let (mut x, mut ok, mut after) = (n, true, false);
        while let Some(i) = x.find(':') {
            if x.find('[').is_some_and(|b| b < i) {
                break;
            }
            match &x[..i] {
                "focus" => (ok, after) = (ok && on, true),
                "group-focus" => (ok, after) = (ok && (near || on), true),
                "rtl" => (ok, after) = (ok && l.rtl, true),
                _ => ok = false,
            }
            x = &x[i + 1..];
        }
        if ok && after {
            late.push(x);
        } else if ok {
            one(&mut s, x, l);
        }
    }
    let r = l.rem;
    if on && names.contains("focus-row") {
        s.bg = Some(Tint::Is(l.ink));
        s.color = Some(Tint::Is(l.canvas));
        if !l.calm {
            s.scale = 1.015;
            s.shades = vec![Shade { x: 0.0, y: r, blur: 2.5 * r, spread: 0.0, c: 0x59000000 }];
        }
    }
    if on && names.contains("ring-out") {
        s.shades = vec![Shade { x: 0.0, y: 0.0, blur: 0.0, spread: 0.55 * r, c: l.ink }, Shade { x: 0.0, y: 0.0, blur: 0.0, spread: 0.3 * r, c: l.canvas }];
    }
    if near && names.contains("dim-on-focus") {
        s.color = Some(Tint::Is(fade(l.canvas, 0.7)));
    }
    if near && names.contains("accent-on-focus") {
        s.color = Some(Tint::Is(mix(l.canvas, l.accent, 0.6)));
    }
    for x in late {
        one(&mut s, x, l);
    }
    s
}

fn num(t: &str, l: &Look) -> f32 {
    let f = |s: &str| s.parse::<f32>().unwrap_or(0.0);
    if let Some(v) = t.strip_suffix("rem") {
        f(v) * l.rem
    } else if let Some(v) = t.strip_suffix("px") {
        f(v) * l.px
    } else if let Some(v) = t.strip_suffix("vh") {
        f(v) / 100.0 * l.high
    } else if let Some(v) = t.strip_suffix("vw") {
        f(v) / 100.0 * l.wide
    } else {
        f(t) * l.rem / 4.0
    }
}
fn bare(t: &str) -> &str {
    t.strip_prefix('[').and_then(|x| x.strip_suffix(']')).unwrap_or(t)
}
/// "[1.2rem]", "4", "1/2", "full", "px" …
fn len(t: &str, l: &Look) -> Len {
    match t {
        "full" => return Len::Part(1.0, 0.0),
        "fit" | "max" | "auto" | "min" => return Len::Fit,
        "px" => return Len::Px(l.px),
        "screen" => return Len::Px(l.high),
        "none" => return Len::Px(1e7),
        _ => {}
    }
    if t.starts_with('[') {
        let v = bare(t);
        if let Some(c) = v.strip_prefix("calc(") {
            // "100%-7rem"
            let c = c.trim_end_matches(')');
            if let Some(i) = c[1..].find(['-', '+']).map(|i| i + 1) {
                let b = num(c[i + 1..].trim(), l) * if c.as_bytes()[i] == b'-' { -1.0 } else { 1.0 };
                return match c[..i].strip_suffix('%') {
                    Some(p) => Len::Part(p.parse::<f32>().unwrap_or(0.0) / 100.0, b),
                    None => Len::Px(num(&c[..i], l) + b),
                };
            }
        }
        return match v.strip_suffix('%') {
            Some(p) => Len::Part(p.parse::<f32>().unwrap_or(0.0) / 100.0, 0.0),
            None => Len::Px(num(v, l)),
        };
    }
    if let Some((a, b)) = t.split_once('/') {
        return Len::Part(a.parse::<f32>().unwrap_or(0.0) / b.parse::<f32>().unwrap_or(1.0), 0.0);
    }
    Len::Px(num(t, l))
}
fn tint(t: &str, l: &Look) -> Option<Tint> {
    let i = if t.starts_with('[') && t.ends_with(']') { None } else { t.rfind('/') };
    let (n, a) = match i {
        Some(i) if i > 0 => (&t[..i], if t[i + 1..].starts_with('[') { bare(&t[i + 1..]).parse().ok()? } else { t[i + 1..].parse::<f32>().ok()? / 100.0 }),
        _ => (t, 1.0),
    };
    let c = match n {
        "white" => 0xffffffff,
        "black" => 0xff000000,
        "transparent" => 0,
        "ink" => l.ink,
        "ink-dim" => l.dim,
        "ink-faint" => l.faint,
        "accent" => l.accent,
        "on-accent" => l.on_accent,
        "canvas" => l.canvas,
        "panel" => l.panel,
        "panel-strong" => l.strong,
        "line" => l.line,
        "current" => return Some(Tint::Same(a)),
        "red-300" => 0xffffa2a2,
        "red-400" => 0xffff6467,
        "red-500" => 0xfffb2c36,
        "red-600" => 0xffe7000b,
        "amber-300" => 0xffffd230,
        "amber-400" => 0xffffb900,
        "emerald-300" => 0xff5ee9b5,
        "emerald-400" => 0xff00d492,
        "emerald-500" => 0xff00bc7d,
        "sky-400" => 0xff00bcff,
        "rose-400" => 0xffff637e,
        x if x.starts_with('[') => css(bare(x), l)?,
        _ => return None,
    };
    Some(Tint::Is(if a == 1.0 { c } else { fade(c, a) }))
}
fn tracks(t: &str, l: &Look) -> Vec<Track> {
    if !t.starts_with('[') {
        return vec![Track::Fr(1.0); t.parse().unwrap_or(1)];
    }
    bare(t)
        .split('_')
        .map(|x| match x {
            x if x.starts_with("minmax") => Track::Fr(1.0),
            x if x.ends_with("fr") => Track::Fr(x.trim_end_matches("fr").parse().unwrap_or(1.0)),
            x if x == "auto" || x.starts_with("max") => Track::Auto,
            x => Track::Px(num(x, l)),
        })
        .collect()
}
/// "[0_1rem_2rem_rgb(0_0_0/0.4)]"
fn shade(t: &str, l: &Look) -> Shade {
    let t = bare(t);
    let i = t.find("rgb").or_else(|| t.find('#')).unwrap_or(t.len());
    let n: Vec<f32> = t[..i].split('_').filter(|x| !x.is_empty()).map(|x| if x == "0" { 0.0 } else { num(x, l) }).collect();
    let g = |i: usize| n.get(i).copied().unwrap_or(0.0);
    Shade { x: g(0), y: g(1), blur: g(2), spread: g(3), c: css(&t[i..].replace('_', " "), l).unwrap_or(0x66000000) }
}

fn one(s: &mut Style, name: &str, l: &Look) {
    let minus = name.starts_with('-');
    let n = name.trim_start_matches('-');
    let px = l.px;
    let drop = |y: f32, blur: f32, spread: f32, c: Rgba| Shade { x: 0.0, y: y * px, blur: blur * px, spread: spread * px, c };
    match n {
        "flex" => return s.disp = Disp::Flex,
        "grid" => return s.disp = Disp::Grid,
        "hidden" => return s.disp = Disp::Gone,
        "block" => {
            s.disp = Disp::Block;
            return s.fits = false;
        }
        "inline-block" | "inline" => return s.fits = true,
        "inline-flex" => {
            s.disp = Disp::Flex;
            return s.fits = true;
        }
        "flex-col" => return s.col = true,
        "flex-row" => return s.col = false,
        "flex-wrap" => return s.wrap = true,
        "grow" => return s.grow = 1.0,
        "shrink-0" => return s.shrink = 0.0,
        "flex-1" => {
            (s.grow, s.shrink, s.basis) = (1.0, 1.0, Some(Len::Px(0.0)));
            return;
        }
        "relative" => return s.pos = 1,
        "absolute" => return s.pos = 2,
        "fixed" => return s.pos = 3,
        "truncate" => {
            (s.trunc, s.one_line) = (true, true);
            s.min_w = s.min_w.or(Some(Len::Px(0.0)));
            return;
        }
        "whitespace-nowrap" => return s.one_line = true,
        "uppercase" => return s.upper = 1,
        "normal-case" => return s.upper = 0,
        "tabular" => return s.tab = true,
        "overflow-hidden" => return s.clip = true,
        "overflow-y-auto" => return (s.clip, s.sy) = (true, true),
        "overflow-x-auto" => return (s.clip, s.sx) = (true, true),
        "glass" | "glass-strong" => {
            s.bg = Some(Tint::Is(if n == "glass" { l.panel } else { l.strong }));
            s.bw = [px; 4];
            s.bc = Some(Tint::Is(l.line));
            return s.glass = true;
        }
        "arabic" => return s.face = 1,
        "quran" | "mushaf" => return s.face = 2,
        "aspect-video" => return s.aspect = 16.0 / 9.0,
        "aspect-square" => return s.aspect = 1.0,
        "object-cover" => return s.cover = true,
        "object-contain" => return s.cover = false,
        "border" => return s.bw = [px; 4],
        "border-b" => return s.bw[3] = px,
        "border-t" => return s.bw[1] = px,
        "border-x-0" => return (s.bw[0], s.bw[2]) = (0.0, 0.0),
        "border-b-0" => return s.bw[3] = 0.0,
        "rounded-full" => return s.pill = true,
        "shadow-2xl" => return s.shades = vec![drop(25.0, 50.0, -12.0, 0x40000000)],
        "shadow-xl" => return s.shades = vec![drop(20.0, 25.0, -5.0, 0x1a000000), drop(8.0, 10.0, -6.0, 0x1a000000)],
        "shadow-lg" => return s.shades = vec![drop(10.0, 15.0, -3.0, 0x1a000000), drop(4.0, 6.0, -4.0, 0x1a000000)],
        "ring-inset" => return s.ring_in = true,
        _ => {}
    }
    let Some((k, v)) = n.split_once('-') else { return };
    let (start, end) = if l.rtl { (2, 0) } else { (0, 2) };
    let size = |v: &str| {
        let x = len(v, l).of(f32::NAN);
        if minus { -x } else { x }
    };
    let part = |v: &str| {
        let x = len(v, l);
        if minus { x.minus() } else { x }
    };
    let share = |v: &str| if v.starts_with('[') { bare(v).parse().unwrap_or(1.0) } else { v.parse::<f32>().unwrap_or(100.0) / 100.0 };
    let mut margin = |i: usize, v: &str| if v == "auto" { s.auto |= 1 << i } else { s.m[i] = size(v) };
    match k {
        "p" => s.p = [size(v); 4],
        "px" => (s.p[0], s.p[2]) = (size(v), size(v)),
        "py" => (s.p[1], s.p[3]) = (size(v), size(v)),
        "pt" => s.p[1] = size(v),
        "pb" => s.p[3] = size(v),
        "ps" => s.p[start] = size(v),
        "pe" => s.p[end] = size(v),
        "pl" => s.p[0] = size(v),
        "pr" => s.p[2] = size(v),
        "m" => (0..4).for_each(|i| margin(i, v)),
        "mx" => [0, 2].into_iter().for_each(|i| margin(i, v)),
        "my" => [1, 3].into_iter().for_each(|i| margin(i, v)),
        "mt" => margin(1, v),
        "mb" => margin(3, v),
        "ms" => margin(start, v),
        "me" => margin(end, v),
        "ml" => margin(0, v),
        "mr" => margin(2, v),
        "gap" => {
            if let Some(v) = v.strip_prefix("x-") {
                s.gap_x = size(v)
            } else if let Some(v) = v.strip_prefix("y-") {
                s.gap_y = size(v)
            } else {
                (s.gap_x, s.gap_y) = (size(v), size(v))
            }
        }
        "space" => s.space_y = v.strip_prefix("y-").map_or(s.space_y, size),
        "w" => s.w = Some(len(v, l)),
        "h" => s.h = Some(len(v, l)),
        "min" if v.starts_with('w') => s.min_w = Some(len(&v[2..], l)),
        "min" => s.min_h = Some(len(&v[2..], l)),
        "max" if v.starts_with('w') => s.max_w = Some(len(&v[2..], l)),
        "max" => s.max_h = Some(len(&v[2..], l)),
        "aspect" => s.aspect = bare(v).split_once('/').map_or(1.0, |(a, b)| a.parse::<f32>().unwrap_or(1.0) / b.parse::<f32>().unwrap_or(1.0)),
        "flex" => (s.grow, s.shrink, s.basis) = (bare(v).parse().unwrap_or(1.0), 1.0, Some(Len::Px(0.0))),
        "items" => s.items = ["stretch", "start", "center", "end", "baseline"].iter().position(|x| *x == v).unwrap_or(0) as i8,
        "self" => s.this = ["stretch", "start", "center", "end"].iter().position(|x| *x == v).unwrap_or(0) as i8,
        "justify" => s.justify = ["start", "center", "end", "between"].iter().position(|x| *x == v).unwrap_or(0) as u8,
        "grid" => {
            if let Some(v) = v.strip_prefix("cols-") {
                s.cols = Some(tracks(v, l))
            } else if let Some(v) = v.strip_prefix("rows-") {
                s.rows = Some(tracks(v, l))
            }
        }
        "col" | "row" => {
            if let Some(v) = v.strip_prefix("span-") {
                s.span[(k == "row") as usize] = v.parse().unwrap_or(1)
            }
        }
        "inset" => {
            let x = part(v.trim_start_matches("x-").trim_start_matches("y-"));
            if !v.starts_with("y-") {
                (s.ins[0], s.ins[2]) = (Some(x), Some(x))
            }
            if !v.starts_with("x-") {
                (s.ins[1], s.ins[3]) = (Some(x), Some(x))
            }
        }
        "left" => s.ins[0] = Some(part(v)),
        "top" => s.ins[1] = Some(part(v)),
        "right" => s.ins[2] = Some(part(v)),
        "bottom" => s.ins[3] = Some(part(v)),
        "start" => s.ins[start] = Some(part(v)),
        "end" => s.ins[end] = Some(part(v)),
        "z" => s.z = bare(v).parse::<i32>().unwrap_or(0) * if minus { -1 } else { 1 },
        "bg" => {
            if let Some(d) = v.strip_prefix("gradient-to-") {
                s.toward = ["t", "r", "b", "l"].iter().position(|x| *x == d).unwrap_or(2) as u8 + 1
            } else if v.starts_with("[linear") || v.starts_with("[radial") {
                s.grad = gradient(&bare(v).replace('_', " "), l)
            } else if let Some(c) = tint(v, l) {
                s.bg = Some(c)
            }
        }
        "from" => s.stops[0] = tint(v, l),
        "via" => s.stops[1] = tint(v, l),
        "to" => s.stops[2] = tint(v, l),
        "text" => match v {
            "start" => s.align = 0,
            "center" => s.align = 1,
            "end" => s.align = 2,
            "left" => s.align = 3,
            "right" => s.align = 4,
            _ if v.starts_with('[') && v[1..].starts_with(|c: char| c.is_ascii_digit() || c == '.') => s.size = num(bare(v), l),
            _ => s.color = tint(v, l).or(s.color),
        },
        "font" => {
            s.weight = match v {
                "extralight" => 200,
                "light" => 300,
                "normal" => 400,
                "medium" => 500,
                "semibold" => 600,
                "bold" => 700,
                "extrabold" => 800,
                "black" => 900,
                _ => s.weight,
            }
        }
        "leading" => {
            s.lead = match v {
                "none" => 1.0,
                "tight" => 1.25,
                "snug" => 1.375,
                "normal" => 1.5,
                "relaxed" => 1.625,
                _ if v.ends_with("rem]") => {
                    s.lead_px = num(bare(v), l);
                    s.lead
                }
                _ => bare(v).parse().unwrap_or(1.5),
            }
        }
        "tracking" => {
            s.track = match v {
                "tighter" => -0.05,
                "tight" => -0.025,
                "normal" => 0.0,
                "wide" => 0.025,
                "wider" => 0.05,
                "widest" => 0.1,
                _ => bare(v).trim_end_matches("em").parse().unwrap_or(0.0),
            }
        }
        "line" => s.clamp = v.strip_prefix("clamp-").and_then(|x| x.parse().ok()).unwrap_or(0),
        "rounded" => {
            let (side, t) = if v.as_bytes().get(1) == Some(&b'-') { (&v[..1], &v[2..]) } else { ("", v) };
            let q = match t {
                "lg" => 0.5 * l.rem,
                "xl" => 0.75 * l.rem,
                "2xl" => l.rem,
                "none" => 0.0,
                _ => len(t, l).of(0.0),
            };
            match side {
                "t" => (s.round[0], s.round[1]) = (q, q),
                "b" => (s.round[2], s.round[3]) = (q, q),
                _ => s.round = [q; 4],
            }
        }
        "border" | "ring" => {
            let n = if v.starts_with(|c: char| c.is_ascii_digit()) {
                v.parse::<f32>().ok().map(|x| x * px)
            } else if v.starts_with('[') && !v.starts_with("[#") {
                Some(size(v))
            } else {
                None
            };
            match (k, n) {
                ("border", Some(n)) => s.bw = [n; 4],
                ("border", None) => s.bc = tint(v, l).or(s.bc),
                (_, Some(n)) => s.ring = n,
                (_, None) => s.ring_c = tint(v, l).or(s.ring_c),
            }
        }
        "drop" => s.drop = v.strip_prefix("shadow-").map(|v| shade(v, l)),
        "shadow" if v == "none" => s.shades = vec![],
        "shadow" if v.starts_with('[') => s.shades = vec![shade(v, l)],
        "opacity" => s.opacity = share(v),
        "scale" => s.scale = share(v),
        "translate" if v.starts_with('x') => s.tx = Some(part(&v[2..])),
        "translate" => s.ty = Some(part(&v[2..])),
        "rotate" => s.turn = bare(v).trim_end_matches("deg").parse::<f32>().unwrap_or(0.0) * if minus { -1.0 } else { 1.0 },
        "fill" => s.fill = tint(v, l),
        _ => {}
    }
}
