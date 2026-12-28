//! Pictures by address ("pics/x.jpg" comes with YousufOS, "/…" is a file, "http…" is kept for next time) and the line icons.
use skia_safe::{Data, Image, Path};
use std::{
    cell::RefCell,
    collections::{HashMap, HashSet},
    path::PathBuf,
    sync::mpsc::{channel, Receiver, Sender},
    time::{Duration, Instant, SystemTime},
};

pub struct Part {
    pub path: Path,
    pub fill: bool,
    pub line: bool,
}
pub struct Icon {
    pub w: f32,
    pub h: f32,
    pub sw: f32,
    pub parts: Vec<Part>,
}

type Came = (String, Option<Image>);
pub struct Pics {
    res: PathBuf,
    keep: PathBuf,
    /// Tests load them at once.
    pub now: bool,
    have: RefCell<HashMap<String, Image>>,
    asked: RefCell<HashSet<String>>,
    lost: RefCell<HashMap<String, Instant>>,
    tell: Sender<Came>,
    come: Receiver<Came>,
    wake: RefCell<Box<dyn Fn() -> Wake>>,
    pub icons: HashMap<String, Icon>,
}
pub type Wake = Box<dyn Fn() + Send>;

/// How many come from the internet at the same time.
static BUSY: (std::sync::Mutex<u32>, std::sync::Condvar) = (std::sync::Mutex::new(0), std::sync::Condvar::new());

pub fn read(src: &str, res: &std::path::Path, keep: &std::path::Path) -> Option<Image> {
    // A logo in a long list: some are thousands of dots wide.
    if let Some(s) = src.strip_prefix("small:") {
        let i = read(s, res, keep)?;
        let k = 240.0 / i.width().max(i.height()) as f32;
        if k >= 1.0 {
            return Some(i);
        }
        let to = ((i.width() as f32 * k).max(1.0) as i32, (i.height() as f32 * k).max(1.0) as i32);
        let mut s = skia_safe::surfaces::raster_n32_premul(to)?;
        s.canvas().draw_image_rect_with_sampling_options(&i, None, skia_safe::Rect::from_iwh(to.0, to.1), skia_safe::SamplingOptions::new(skia_safe::FilterMode::Linear, skia_safe::MipmapMode::Linear), &Default::default());
        return Some(s.image_snapshot());
    }
    let bytes = if src.starts_with("http") {
        fetched(src, keep)?
    } else if std::path::Path::new(src).is_absolute() {
        std::fs::read(src).ok()?
    } else if let Some(f) = src.strip_prefix("wall/") {
        // The computer's screen gets the large ones.
        std::fs::read(res.join("wallpapers").join(f)).or_else(|_| std::fs::read(res.join("native/pics").join(f))).ok()?
    } else {
        std::fs::read(res.join("native").join(src)).ok()?
    };
    Image::from_encoded(Data::new_copy(&bytes))?.make_raster_image(None, None)
}
fn fetched(url: &str, keep: &std::path::Path) -> Option<Vec<u8>> {
    use std::hash::{Hash, Hasher};
    let mut h = std::collections::hash_map::DefaultHasher::new();
    url.hash(&mut h);
    let f = keep.join(format!("{:016x}", h.finish()));
    if let Ok(b) = std::fs::read(&f) {
        return Some(b);
    }
    let b = get(url)?;
    let _ = std::fs::create_dir_all(keep);
    let _ = std::fs::write(&f, &b);
    // Not more than about a hundred, the oldest go first.
    let mut all: Vec<(SystemTime, PathBuf)> = std::fs::read_dir(keep).ok()?.flatten().filter_map(|e| Some((e.metadata().ok()?.modified().ok()?, e.path()))).collect();
    if all.len() > 900 {
        all.sort();
        all.iter().take(200).for_each(|x| {
            let _ = std::fs::remove_file(&x.1);
        });
    }
    Some(b)
}
/// A page or file from the internet.
pub fn get(url: &str) -> Option<Vec<u8>> {
    use std::io::Read;
    let r = ureq::AgentBuilder::new().timeout(Duration::from_secs(20)).user_agent("Mozilla/5.0 (X11; Linux x86_64) YousufOS").build().get(url).call().ok()?;
    let mut b = vec![];
    r.into_reader().take(30_000_000).read_to_end(&mut b).ok()?;
    Some(b)
}

impl Pics {
    pub fn new(res: PathBuf, keep: PathBuf) -> Pics {
        let (tell, come) = channel();
        let mut icons = HashMap::new();
        if let Some(serde_json::Value::Object(all)) = std::fs::read(res.join("native/icons.json")).ok().and_then(|b| serde_json::from_slice(&b).ok()) {
            for (k, q) in all {
                let (solid, line) = (q["solid"] == 1, q["line"] == true);
                let parts = q["parts"].as_array().into_iter().flatten().filter_map(|p| Some(Part { path: Path::from_svg(p["d"].as_str()?)?, fill: solid || p["f"] == 1, line: line && p["s"] != 0 })).collect();
                let n = |k: &str| q[k].as_f64().unwrap_or(24.0) as f32;
                icons.insert(k, Icon { w: n("w"), h: n("h"), sw: n("sw"), parts });
            }
        }
        Pics { res, keep, now: false, have: Default::default(), asked: Default::default(), lost: Default::default(), tell, come, wake: RefCell::new(Box::new(|| Box::new(|| {}))), icons }
    }
    /// How to say that one has come.
    pub fn on_wake(&self, f: Box<dyn Fn() -> Wake>) {
        *self.wake.borrow_mut() = f;
    }
    /// Takes in what has come: true when there's something new.
    pub fn take(&self) -> bool {
        let mut some = false;
        while let Ok((k, i)) = self.come.try_recv() {
            self.asked.borrow_mut().remove(&k);
            match i {
                Some(i) => {
                    if self.have.borrow().len() > 700 {
                        self.have.borrow_mut().retain(|k, _| !k.starts_with("small:"))
                    }
                    self.have.borrow_mut().insert(k, i);
                    some = true;
                }
                None => {
                    self.lost.borrow_mut().insert(k, Instant::now());
                }
            }
        }
        some
    }
    /// One that was made here.
    pub fn put(&self, name: String, i: Image) {
        self.have.borrow_mut().insert(name, i);
    }
    pub fn get(&self, src: &str) -> Option<Image> {
        if src.is_empty() {
            return None;
        }
        if let Some(i) = self.have.borrow().get(src) {
            return Some(i.clone());
        }
        if self.lost.borrow().get(src).is_some_and(|t| t.elapsed() < Duration::from_secs(60)) {
            return None;
        }
        if self.now {
            let i = read(src, &self.res, &self.keep)?;
            self.have.borrow_mut().insert(src.into(), i.clone());
            return Some(i);
        }
        if self.asked.borrow_mut().insert(src.into()) {
            let (s, res, keep, tell, wake) = (src.to_string(), self.res.clone(), self.keep.clone(), self.tell.clone(), (self.wake.borrow())());
            std::thread::spawn(move || {
                let (n, free) = &BUSY;
                if let Ok(n) = n.lock() {
                    if let Ok(mut n) = free.wait_while(n, |n| *n >= 8) {
                        *n += 1
                    }
                }
                let i = read(&s, &res, &keep);
                if let Ok(mut n) = n.lock() {
                    *n = n.saturating_sub(1);
                    free.notify_one()
                }
                let _ = tell.send((s, i));
                wake();
            });
        }
        None
    }
    pub fn size(&self, src: &str) -> Option<(f32, f32)> {
        self.get(src).map(|i| (i.width() as f32, i.height() as f32))
    }
}
