//! Cameras: a stream's address (RTSP, HLS, a picture) or one of Home Assistant's. New pictures of
//! all of them every few seconds; OK watches one on the whole screen.
use crate::{
    el::{Act, Tree},
    lists::Stream,
    shell::{act, App},
    store::{text, Store},
    tv, Ui,
};
use serde_json::Value;
use skia_safe::{Data, Image};
use std::{
    collections::HashMap,
    io::Read,
    path::{Path, PathBuf},
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc,
    },
    time::Duration,
};

/// Where to watch it, and where to get a picture of it.
#[derive(Clone)]
pub struct Cam {
    id: String,
    name: String,
    stream: String,
    still: String,
    headers: Vec<String>,
}
pub fn all(o: &Store) -> Vec<Cam> {
    let mut b = Some(o.str("appUrls.homeassistant")).filter(|s| !s.trim().is_empty()).unwrap_or("http://homeassistant.local:8123".into()).trim().trim_end_matches('/').to_string();
    let low = b.to_lowercase();
    if !low.starts_with("http://") && !low.starts_with("https://") {
        b = format!("http://{b}")
    }
    let host = b.split("://").nth(1).unwrap_or("");
    if !host.rsplit_once(':').is_some_and(|(_, p)| !p.is_empty() && p.bytes().all(|c| c.is_ascii_digit())) {
        b += ":8123"
    }
    let key = o.str("cameras.haToken");
    o.arr("cameras.list").iter().map(|c| {
        let (e, url) = (text(c, "entity"), text(c, "url"));
        let (stream, still, headers) = if e.is_empty() {
            (url.clone(), Some(text(c, "snapshot")).filter(|s| !s.is_empty()).unwrap_or(url), vec![])
        } else {
            (format!("{b}/api/camera_proxy_stream/{e}"), format!("{b}/api/camera_proxy/{e}"), if key.is_empty() { vec![] } else { vec![format!("Authorization: Bearer {key}")] })
        };
        Cam { id: text(c, "id"), name: text(c, "name"), stream, still, headers }
    }).collect()
}

/// A picture of it, now.
fn shot(c: &Cam, dir: &Path) -> Result<Image, String> {
    let small = |b: &[u8]| -> Option<Image> {
        let i = Image::from_encoded(Data::new_copy(b))?;
        let k = (720.0 / i.width() as f32).min(1.0);
        let to = ((i.width() as f32 * k) as i32, (i.height() as f32 * k) as i32);
        let mut s = skia_safe::surfaces::raster_n32_premul(to)?;
        s.canvas().draw_image_rect_with_sampling_options(&i, None, skia_safe::Rect::from_iwh(to.0, to.1), skia_safe::SamplingOptions::new(skia_safe::FilterMode::Linear, skia_safe::MipmapMode::Linear), &Default::default());
        Some(s.image_snapshot())
    };
    let low = c.still.to_lowercase();
    if low.starts_with("http") && !low.contains(".m3u8") {
        let mut q = ureq::AgentBuilder::new().try_proxy_from_env(false).timeout_connect(Duration::from_secs(8)).timeout(Duration::from_secs(12)).build().get(&c.still);
        for h in &c.headers {
            if let Some((k, v)) = h.split_once(": ") {
                q = q.set(k, v)
            }
        }
        let r = q.call().map_err(|e| match e {
            ureq::Error::Status(n, _) => format!("HTTP {n}"),
            _ => "the camera didn't answer".into(),
        })?;
        // (One that never ends is a stream: its first picture comes from the player.)
        if r.content_type().starts_with("image/") {
            let mut b = vec![];
            r.into_reader().take(20_000_000).read_to_end(&mut b).map_err(|_| "the camera didn't answer")?;
            return small(&b).ok_or("?".into());
        }
    }
    let b = crate::video::still(&c.still, &c.headers, &dir.join("cams").join(c.id.chars().filter(|x| x.is_ascii_alphanumeric()).collect::<String>())).ok_or("the camera didn't send a picture")?;
    small(&b).ok_or("?".into())
}

#[derive(Default)]
pub struct Cams {
    /// The last picture of each came; or why it didn't.
    pub have: HashMap<String, Option<String>>,
    run: Option<Arc<AtomicBool>>,
}
impl Drop for Cams {
    fn drop(&mut self) {
        self.stop()
    }
}
impl Cams {
    fn stop(&mut self) {
        if let Some(r) = self.run.take() {
            r.store(false, Ordering::Relaxed)
        }
    }
    /// Goes round them while the page is there.
    pub fn go(&mut self, on: bool, l: impl FnOnce() -> Vec<Cam>, dir: &PathBuf, tell: impl Fn(String, Result<Image, String>) + Send + 'static) {
        if !on {
            return self.stop();
        }
        if self.run.is_some() {
            return;
        }
        let l = l();
        let run = Arc::new(AtomicBool::new(true));
        self.run = Some(run.clone());
        let dir = dir.clone();
        if l.is_empty() {
            return;
        }
        std::thread::spawn(move || loop {
            for c in &l {
                let r = shot(c, &dir);
                if !run.load(Ordering::Relaxed) {
                    return;
                }
                tell(c.id.clone(), r)
            }
            for _ in 0..24 {
                std::thread::sleep(Duration::from_millis(250));
                if !run.load(Ordering::Relaxed) {
                    return;
                }
            }
        });
    }
}
fn watch(u: &mut Ui, c: &Cam) {
    let mut s = Stream::default();
    (s.name, s.url, s.headers, s.camera) = (c.name.clone(), c.stream.clone(), c.headers.clone(), true);
    tv::play(u, vec![Arc::new(s)], 0)
}

pub fn build(e: &mut Tree, a: &App) {
    let l = all(&a.o);
    let ring = a.o.str("cameras.doorbell.camera");
    e.boxed("h-full overflow-y-auto pb-[4rem] ps-[9rem] pe-[4rem] pt-[3.5rem]", |e| {
        e.me().key = "cams".into();
        e.boxed("flex items-end justify-between", |e| {
            e.boxed("", |e| {
                e.text(&a.t("Cameras"), "text-[2.6rem] font-bold tracking-tight");
                e.text(&a.t("Pictures refresh every few seconds. Press OK to watch a camera full screen."), "mt-[0.3rem] text-[1.15rem] text-ink-dim");
            });
            let Act::Go(p, _) = act("settings") else { return };
            e.button("cams:add", "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", Act::Go(p, "cameras".into()), |e| {
                e.me().top = true;
                e.icon("i:plus", "h-[1.2rem] w-[1.2rem]");
                e.text(&a.t("Add or change cameras"), "whitespace-nowrap");
            })
        });
        if l.is_empty() {
            return e.boxed("glass mt-[2rem] flex max-w-[60rem] items-start gap-[1.4rem] rounded-[1.6rem] p-[2rem]", |e| {
                e.icon("i:cctv", "h-[2.6rem] w-[2.6rem] shrink-0 text-accent");
                e.boxed("min-w-0 flex-1 text-[1.15rem] leading-relaxed text-ink-dim", |e| {
                    e.text(&a.t("No cameras yet"), "text-[1.4rem] font-bold text-ink");
                    e.text(&a.t("Add a camera that has a stream address (RTSP, HLS or a picture link, usually found in its app under ONVIF / RTSP / NVR), or a camera from Home Assistant."), "");
                })
            });
        }
        e.boxed("mt-[2rem] grid grid-cols-3 gap-[1.6rem]", |e| for (i, c) in l.into_iter().enumerate() {
            let k = c.clone();
            e.button(&format!("cam:{}", c.id), "relative aspect-video overflow-hidden rounded-[1.4rem] bg-black/40 text-start shadow-xl ring-1 ring-white/10 focus:scale-[1.04] focus:ring-[0.22rem] focus:ring-white", Act::run(move |u| watch(u, &k)), |e| {
                e.me().first = i == 0;
                let had = a.cams.have.get(&c.id);
                if had.is_some_and(|x| x.is_none()) {
                    e.picture(&format!("cam:{}", c.id), "absolute inset-0 h-full w-full object-cover");
                } else {
                    e.boxed("absolute inset-0 flex flex-col items-center justify-center gap-[0.6rem] p-[1rem] text-center text-[1rem] text-ink-faint", |e| match had {
                        Some(Some(why)) => {
                            e.icon("i:cctv", "h-[2rem] w-[2rem]");
                            e.text(&a.o.words.with("No picture: {error}", &[("error", &a.t(why))]), "");
                        }
                        _ => { e.icon("i:refresh-cw", "h-[2rem] w-[2rem] opacity-60"); }
                    })
                }
                e.boxed("absolute inset-x-0 bottom-0 flex items-center gap-[0.6rem] bg-gradient-to-t from-black/85 to-transparent px-[1.2rem] pb-[0.8rem] pt-[2rem] text-[1.15rem] font-bold text-white", |e| {
                    e.text(&c.name, "truncate").auto = true;
                    if !ring.is_empty() && ring == c.id {
                        e.icon("i:bell-ring", "h-[1.1rem] w-[1.1rem] shrink-0 text-amber-300");
                    }
                })
            })
        })
    })
}
/// The settings have other cameras now.
pub fn changed(was: &Value, now: &Value) -> bool {
    was["cameras"] != now["cameras"] || was["appUrls"]["homeassistant"] != now["appUrls"]["homeassistant"]
}
