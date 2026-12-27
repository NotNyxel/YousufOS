//! The wallpaper behind the pages: one photo at a time, fading into the next.
use crate::{
    look::{fade, Grad, Look, Shape},
    nest::{shaded, SMOOTH},
    pics,
    store::{text, Store},
};
use skia_safe::{surfaces, Canvas, Color, Image, Paint, Rect};

#[derive(Default)]
pub struct Wall {
    list: Vec<(String, String)>, // picture, title
    at: usize,
    pub every: f64,
    /// One the web version chose: address, title, who took it.
    one: Option<(String, String, String)>,
    pub name: (String, String),
    asked: String,
    pic: Option<Image>,
    old: Option<Image>,
    soft: Option<Image>,
    since: f64,
    deep: (f32, f32, f64), // now, from, since
    home: bool,
}
/// A photo, and the same one out of focus.
pub type Photo = (Image, Option<Image>);

pub fn load(src: &str, res: &std::path::Path, keep: &std::path::Path) -> Option<Photo> {
    let i = pics::read(src, res, keep)?;
    // Made very small, softened, and drawn large again.
    let mut soft = Some(i.clone());
    for (w, h) in [(96, 54), (24, 14), (96, 54)] {
        soft = soft.and_then(|i| {
            let mut s = surfaces::raster_n32_premul((w, h))?;
            s.canvas().draw_image_rect_with_sampling_options(i, None, Rect::from_iwh(w, h), SMOOTH, &Paint::default());
            Some(s.image_snapshot())
        });
    }
    Some((i, soft))
}

impl Wall {
    pub fn choose(&mut self, o: &Store, night: bool) {
        let c = o.str("backgrounds.collection");
        let all = o.list("walls");
        let pool: Vec<_> = all.iter().filter(|w| c.is_empty() || c == "all" || c == "custom" || w["category"] == c.as_str()).collect();
        let pool = if pool.is_empty() { all.iter().collect() } else { pool };
        let now: Vec<_> = pool.iter().copied().filter(|w| w["night"] == night).collect();
        let mut list: Vec<_> = if now.is_empty() { pool } else { now }.into_iter().map(|w| (text(w, "src").replace("pics/", "wall/"), text(w, "title"))).collect();
        self.every = o.num("backgrounds.interval", 60.0).max(10.0) * 1000.0;
        let mut was = self.list.clone();
        was.sort();
        list.sort();
        if was != list {
            // In a new order every time.
            let mut seed = chrono::Utc::now().timestamp_micros() as u64 | 1;
            for i in (1..list.len()).rev() {
                seed ^= seed << 13;
                seed ^= seed >> 7;
                seed ^= seed << 17;
                list.swap(i, seed as usize % (i + 1));
            }
            (self.list, self.at) = (list, 0);
        }
    }
    pub fn photo(&mut self, v: &serde_json::Value) {
        let url = text(v, "url");
        self.one = (!url.is_empty()).then(|| (url, text(v, "title"), text(v, "credit")));
    }
    pub fn turn(&mut self) {
        self.at += 1
    }
    /// The picture that should be there and isn't yet.
    pub fn wants(&mut self) -> Option<String> {
        let src = match &self.one {
            Some(o) => o.0.clone(),
            None => self.list.get(self.at % self.list.len().max(1))?.0.clone(),
        };
        (src != self.asked).then(|| {
            self.asked = src.clone();
            src
        })
    }
    pub fn came(&mut self, src: &str, p: Photo, clock: f64) {
        if src != self.asked {
            return;
        }
        self.name = match &self.one {
            Some(o) if o.0 == src => (o.1.clone(), o.2.clone()),
            _ => (self.list.iter().find(|w| w.0 == src).map_or(String::new(), |w| w.1.clone()), String::new()),
        };
        self.old = self.pic.replace(p.0);
        (self.soft, self.since) = (p.1, clock);
    }
    pub fn page(&mut self, home: bool, clock: f64) {
        if home != self.home {
            self.home = home;
            self.deep = (self.deep.0, self.deep.0, clock);
        }
    }
    /// True while it's changing.
    pub fn draw(&mut self, c: &Canvas, l: &Look, full: bool, clock: f64, still: bool) -> bool {
        let r = Rect::from_wh(l.wide, l.high);
        c.clear(Color::new(l.canvas));
        let part = |t: f64, ms: f64| if still { 1.0 } else { ((clock - t) / ms).clamp(0.0, 1.0) as f32 };
        let (k, d) = (part(self.since, 1200.0), part(self.deep.2, 220.0));
        self.deep.0 = self.deep.1 + (if self.home { 0.0 } else { 1.0 } - self.deep.1) * d;
        let deep = self.deep.0;
        let mut p = Paint::default();
        let mut put = |i: &Option<Image>, a: f32| {
            if let Some(i) = i {
                p.set_alpha_f(a);
                let (iw, ih) = (i.width() as f32, i.height() as f32);
                let k = (l.wide / iw).max(l.high / ih);
                let q = Rect::from_xywh((l.wide - iw * k) / 2.0, (l.high - ih * k) / 2.0, iw * k, ih * k);
                c.draw_image_rect_with_sampling_options(i, None, q, SMOOTH, &p);
            }
        };
        let soft = l.calm || full;
        if deep < 1.0 || !soft {
            if k < 1.0 {
                put(&self.old, 1.0)
            } else {
                self.old = None
            }
            put(&self.pic, k);
            if l.wall_dim > 0.0 {
                c.draw_color(Color::from_argb((l.wall_dim * 255.0) as u8, 0, 0, 0), None);
            }
            if let Some(g) = &l.wall_tint {
                c.draw_rect(r, &shaded(g, l.wide, l.high));
            }
            let g = Grad { angle: 180.0, colors: vec![l.scrim_top, l.scrim_top & 0xffffff, l.scrim_bottom & 0xffffff, l.scrim_bottom], at: vec![0.0, 0.3, 0.45, 1.0], shape: Shape::Line };
            c.draw_rect(r, &shaded(&g, l.wide, l.high));
        }
        if deep > 0.0 {
            if soft {
                put(&self.soft, deep)
            }
            c.draw_color(Color::new(fade(l.canvas, if full { 0.62 } else { 0.8 } * deep)), None);
        }
        k < 1.0 || d < 1.0
    }
}
