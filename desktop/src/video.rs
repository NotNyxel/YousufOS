//! Moving pictures: channels, cameras, films. mpv's library plays them into a texture that the
//! rest is drawn over. It's looked for when it's first needed; without it the other version plays.
use libloading::Library;
use std::{
    ffi::{c_char, c_int, c_void, CStr, CString},
    ptr::{null, null_mut},
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc,
    },
};

type Mpv = *mut c_void;
type Ctx = *mut c_void;
#[repr(C)]
struct Param {
    kind: c_int,
    data: *mut c_void,
}
#[repr(C)]
struct GlInit {
    get: extern "C" fn(*mut c_void, *const c_char) -> *mut c_void,
    ctx: *mut c_void,
}
#[repr(C)]
struct Fbo {
    fbo: c_int,
    w: c_int,
    h: c_int,
    format: c_int,
}
#[repr(C)]
struct Event {
    id: c_int,
    error: c_int,
    reply: u64,
    data: *mut c_void,
}
#[repr(C)]
struct EndFile {
    reason: c_int,
    error: c_int,
}
const NONE: c_int = 0;
const SHUTDOWN: c_int = 1;
const START: c_int = 6;
const END: c_int = 7;
const PLAYING: c_int = 21;

struct Lib {
    create: unsafe extern "C" fn() -> Mpv,
    initialize: unsafe extern "C" fn(Mpv) -> c_int,
    destroy: unsafe extern "C" fn(Mpv),
    set: unsafe extern "C" fn(Mpv, *const c_char, *const c_char) -> c_int,
    get: unsafe extern "C" fn(Mpv, *const c_char) -> *mut c_char,
    free: unsafe extern "C" fn(*mut c_void),
    command: unsafe extern "C" fn(Mpv, u64, *const *const c_char) -> c_int,
    event: unsafe extern "C" fn(Mpv, f64) -> *mut Event,
    wakeup: unsafe extern "C" fn(Mpv, extern "C" fn(*mut c_void), *mut c_void),
    error: unsafe extern "C" fn(c_int) -> *const c_char,
    r_create: unsafe extern "C" fn(*mut Ctx, Mpv, *mut Param) -> c_int,
    r_told: unsafe extern "C" fn(Ctx, extern "C" fn(*mut c_void), *mut c_void),
    r_update: unsafe extern "C" fn(Ctx) -> u64,
    r_render: unsafe extern "C" fn(Ctx, *mut Param) -> c_int,
    r_free: unsafe extern "C" fn(Ctx),
    _lib: Library,
}
impl Lib {
    fn find() -> Option<Lib> {
        let beside = std::env::current_exe().ok().and_then(|p| Some(p.parent()?.to_path_buf()));
        #[cfg(windows)]
        let names = ["libmpv-2.dll"];
        #[cfg(target_os = "macos")]
        let names = ["libmpv.2.dylib"];
        #[cfg(all(unix, not(target_os = "macos")))]
        let names = ["libmpv.so.2", "libmpv.so.1"];
        let near = names.iter().filter_map(|n| Some(beside.as_ref()?.join(n))).filter(|p| p.exists());
        // (Only from its own folder on Windows: not one that lies around somewhere.)
        #[cfg(windows)]
        let all: Vec<std::path::PathBuf> = near.collect();
        #[cfg(not(windows))]
        let all: Vec<std::path::PathBuf> = near.chain(names.iter().map(Into::into)).collect();
        let lib = all.iter().find_map(|p| unsafe { Library::new(p) }.ok())?;
        macro_rules! f {
            ($n:literal) => {
                *unsafe { lib.get(concat!($n, "\0").as_bytes()) }.ok()?
            };
        }
        Some(Lib {
            create: f!("mpv_create"), initialize: f!("mpv_initialize"), destroy: f!("mpv_terminate_destroy"), set: f!("mpv_set_property_string"), get: f!("mpv_get_property_string"), free: f!("mpv_free"),
            command: f!("mpv_command_async"), event: f!("mpv_wait_event"), wakeup: f!("mpv_set_wakeup_callback"), error: f!("mpv_error_string"),
            r_create: f!("mpv_render_context_create"), r_told: f!("mpv_render_context_set_update_callback"), r_update: f!("mpv_render_context_update"), r_render: f!("mpv_render_context_render"), r_free: f!("mpv_render_context_free"),
            _lib: lib,
        })
    }
}

thread_local! {
    /// The picture as it is now, for whoever draws the page.
    pub static FRAME: std::cell::RefCell<Option<skia_safe::Image>> = const { std::cell::RefCell::new(None) };
}

/// There's something to play with on this computer.
pub fn there() -> bool {
    Lib::find().is_some()
}

/// How the graphics chip's functions are found.
pub type Find = Box<dyn Fn(&CStr) -> *const c_void>;
extern "C" fn proc(ctx: *mut c_void, name: *const c_char) -> *mut c_void {
    unsafe { (*(ctx as *const Find))(CStr::from_ptr(name)) as *mut c_void }
}
struct Bell {
    ring: Box<dyn Fn() + Send + Sync>,
    /// It has rung, and nobody has looked yet.
    rung: AtomicBool,
}
extern "C" fn told(b: *mut c_void) {
    let b = unsafe { &*(b as *const Bell) };
    if !b.rung.swap(true, Ordering::AcqRel) {
        (b.ring)()
    }
}

/// What to play.
#[derive(Clone, Default, PartialEq, Debug)]
pub struct Source {
    pub url: String,
    pub ua: String,
    pub referer: String,
    /// Lines "Name: value".
    pub headers: Vec<String>,
    pub proxy: String,
    /// From where, in seconds.
    pub at: f64,
    pub silent: bool,
    /// Goes on for ever: nothing to go back to.
    pub live: bool,
}
#[derive(Clone, Copy, PartialEq, Debug, Default)]
pub enum How {
    #[default]
    Nothing,
    /// Asked for, no picture yet.
    Coming,
    Playing,
    /// It couldn't be played, or stopped.
    Failed,
    /// To its end.
    Done,
}
pub struct Video {
    lib: Lib,
    mpv: Mpv,
    ctx: Ctx,
    bell: Arc<Bell>,
    _find: Box<Find>,
    pub how: How,
    /// Why it couldn't, in mpv's words.
    pub why: String,
    pub now: Source,
    /// Which one of those asked for it's at: news of one before it says nothing.
    asked: u32,
    begun: u32,
    tex: u32,
    fbo: u32,
    size: (i32, i32),
}
fn c(s: &str) -> CString {
    CString::new(s.replace('\0', "")).unwrap()
}
const UA: &str = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36";

impl Video {
    /// Needs the window's OpenGL, now and whenever it's drawn. ring: something changed; look and draw.
    pub fn new(find: Find, ring: Box<dyn Fn() + Send + Sync>) -> Option<Video> {
        let lib = Lib::find()?;
        // (It insists on dots in numbers.)
        #[cfg(unix)]
        unsafe {
            libc::setlocale(libc::LC_NUMERIC, c"C".as_ptr());
        }
        let mpv = unsafe { (lib.create)() };
        if mpv.is_null() {
            return None;
        }
        let set = |k: &str, v: &str| {
            if unsafe { (lib.set)(mpv, c(k).as_ptr(), c(v).as_ptr()) } < 0 {
                eprintln!("mpv doesn't know {k}={v}")
            }
        };
        for (k, v) in [
            ("vo", "libmpv"), ("idle", "yes"), ("config", "no"), ("osc", "no"), ("osd-level", "0"), ("input-default-bindings", "no"), ("input-vo-keyboard", "no"), ("ytdl", "no"), ("load-scripts", "no"),
            ("hwdec", "auto-safe"), ("cache", "yes"), ("demuxer-max-bytes", "64MiB"), ("demuxer-max-back-bytes", "16MiB"), ("network-timeout", "15"), ("keep-open", "no"), ("terminal", "no"),
            ("audio-client-name", "YousufOS"), ("title", "YousufOS"), ("sub-auto", "no"), ("audio-file-auto", "no"), ("video-timing-offset", "0"),
        ] {
            set(k, v);
        }
        if unsafe { (lib.initialize)(mpv) } < 0 {
            unsafe { (lib.destroy)(mpv) };
            return None;
        }
        let find = Box::new(find);
        let mut init = GlInit { get: proc, ctx: &*find as *const Find as *mut c_void };
        let mut ctx: Ctx = null_mut();
        let mut p = [Param { kind: 1, data: c"opengl".as_ptr() as *mut c_void }, Param { kind: 2, data: &mut init as *mut _ as *mut c_void }, Param { kind: 0, data: null_mut() }];
        if unsafe { (lib.r_create)(&mut ctx, mpv, p.as_mut_ptr()) } < 0 {
            unsafe { (lib.destroy)(mpv) };
            return None;
        }
        let bell = Arc::new(Bell { ring, rung: AtomicBool::new(false) });
        let b = Arc::as_ptr(&bell) as *mut c_void;
        unsafe {
            (lib.r_told)(ctx, told, b);
            (lib.wakeup)(mpv, told, b)
        }
        Some(Video { lib, mpv, ctx, bell, _find: find, how: How::Nothing, why: String::new(), now: Source::default(), asked: 0, begun: 0, tex: 0, fbo: 0, size: (0, 0) })
    }
    pub fn set(&self, k: &str, v: &str) {
        unsafe { (self.lib.set)(self.mpv, c(k).as_ptr(), c(v).as_ptr()) };
    }
    pub fn get(&self, k: &str) -> Option<String> {
        unsafe {
            let p = (self.lib.get)(self.mpv, c(k).as_ptr());
            if p.is_null() {
                return None;
            }
            let s = CStr::from_ptr(p).to_string_lossy().into_owned();
            (self.lib.free)(p as *mut c_void);
            Some(s)
        }
    }
    pub fn num(&self, k: &str) -> f64 {
        self.get(k).and_then(|s| s.parse().ok()).unwrap_or(0.0)
    }
    pub fn command(&self, a: &[&str]) {
        let a: Vec<CString> = a.iter().map(|s| c(s)).collect();
        let mut p: Vec<*const c_char> = a.iter().map(|s| s.as_ptr()).collect();
        p.push(null());
        unsafe { (self.lib.command)(self.mpv, 0, p.as_ptr()) };
    }
    pub fn play(&mut self, s: Source) {
        self.set("user-agent", if s.ua.is_empty() { UA } else { &s.ua });
        self.set("referrer", &s.referer);
        self.set("http-header-fields", &fields(&s.headers));
        self.set("http-proxy", &s.proxy);
        self.set("start", &if s.at > 0.0 { format!("{:.1}", s.at) } else { "none".into() });
        self.set("mute", if s.silent { "yes" } else { "no" });
        self.set("pause", "no");
        self.command(&["loadfile", &s.url, "replace"]);
        (self.now, self.how) = (s, How::Coming);
        self.why.clear();
        self.asked += 1;
    }
    pub fn stop(&mut self) {
        if self.how != How::Nothing {
            self.command(&["stop"]);
            (self.how, self.now) = (How::Nothing, Source::default());
        }
    }
    /// What has happened; true: something to draw anew.
    pub fn look(&mut self) -> bool {
        self.bell.rung.store(false, Ordering::Release);
        let was = self.how;
        loop {
            let e = unsafe { &*(self.lib.event)(self.mpv, 0.0) };
            match e.id {
                NONE | SHUTDOWN => break,
                START => self.begun += 1,
                PLAYING if self.begun >= self.asked && self.how == How::Coming => self.how = How::Playing,
                END if !e.data.is_null() && self.how != How::Nothing => {
                    let d = unsafe { &*(e.data as *const EndFile) };
                    // 0: to its end; 4: it couldn't; the rest: something else was asked for.
                    if self.begun >= self.asked && (d.reason == 0 || d.reason == 4) {
                        self.how = if d.reason == 0 && !self.now.live { How::Done } else { How::Failed };
                        self.why = if d.reason == 4 { unsafe { CStr::from_ptr((self.lib.error)(d.error)) }.to_string_lossy().into_owned() } else { String::new() };
                        eprintln!("couldn't play it: {} ({})", self.why, d.reason);
                    }
                }
                _ => {}
            }
        }
        unsafe { (self.lib.r_update)(self.ctx) & 1 != 0 || self.how != was }
    }
    /// The picture as it is now, this large. (Skia has to be told that OpenGL was used.)
    pub fn picture(&mut self, w: i32, h: i32) -> Option<u32> {
        if w < 2 || h < 2 || self.how == How::Nothing {
            return None;
        }
        unsafe {
            if self.size != (w, h) {
                self.drop_it();
                gl::GenTextures(1, &mut self.tex);
                gl::BindTexture(gl::TEXTURE_2D, self.tex);
                gl::TexImage2D(gl::TEXTURE_2D, 0, gl::RGBA8 as i32, w, h, 0, gl::RGBA, gl::UNSIGNED_BYTE, null());
                gl::TexParameteri(gl::TEXTURE_2D, gl::TEXTURE_MIN_FILTER, gl::LINEAR as i32);
                gl::TexParameteri(gl::TEXTURE_2D, gl::TEXTURE_MAG_FILTER, gl::LINEAR as i32);
                gl::GenFramebuffers(1, &mut self.fbo);
                gl::BindFramebuffer(gl::FRAMEBUFFER, self.fbo);
                gl::FramebufferTexture2D(gl::FRAMEBUFFER, gl::COLOR_ATTACHMENT0, gl::TEXTURE_2D, self.tex, 0);
                self.size = (w, h);
            }
            let mut f = Fbo { fbo: self.fbo as c_int, w, h, format: gl::RGBA8 as c_int };
            let (mut flip, mut wait) = (0 as c_int, 0 as c_int);
            let mut p = [Param { kind: 3, data: &mut f as *mut _ as *mut c_void }, Param { kind: 4, data: &mut flip as *mut _ as *mut c_void }, Param { kind: 12, data: &mut wait as *mut _ as *mut c_void }, Param { kind: 0, data: null_mut() }];
            (self.lib.r_render)(self.ctx, p.as_mut_ptr());
        }
        Some(self.tex)
    }
    unsafe fn drop_it(&mut self) {
        if self.tex != 0 {
            gl::DeleteFramebuffers(1, &self.fbo);
            gl::DeleteTextures(1, &self.tex);
            (self.tex, self.fbo, self.size) = (0, 0, (0, 0));
        }
    }
}
impl Drop for Video {
    fn drop(&mut self) {
        unsafe {
            self.drop_it();
            (self.lib.r_free)(self.ctx);
            (self.lib.destroy)(self.mpv);
        }
    }
}

/// The first picture of a stream (from another thread; it waits for it).
pub fn still(url: &str, headers: &[String], dir: &std::path::Path) -> Option<Vec<u8>> {
    let lib = Lib::find()?;
    let _ = std::fs::create_dir_all(dir);
    let clean = || std::fs::read_dir(dir).into_iter().flatten().flatten().for_each(|f| drop(std::fs::remove_file(f.path())));
    clean();
    unsafe {
        let mpv = (lib.create)();
        if mpv.is_null() {
            return None;
        }
        for (k, v) in [("vo", "image"), ("vo-image-format", "jpg"), ("vo-image-outdir", &*dir.to_string_lossy()), ("aid", "no"), ("sid", "no"), ("frames", "1"), ("config", "no"), ("idle", "once"), ("load-scripts", "no"), ("ytdl", "no"), ("network-timeout", "10"), ("user-agent", UA), ("http-header-fields", &fields(headers))] {
            (lib.set)(mpv, c(k).as_ptr(), c(v).as_ptr());
        }
        if (lib.initialize)(mpv) >= 0 {
            let f = c(url);
            let a = [c"loadfile".as_ptr(), f.as_ptr(), null()];
            (lib.command)(mpv, 0, a.as_ptr());
            for _ in 0..150 {
                if (*(lib.event)(mpv, 0.1)).id == END {
                    break;
                }
            }
        }
        (lib.destroy)(mpv);
    }
    let b = std::fs::read_dir(dir).ok()?.flatten().find_map(|f| std::fs::read(f.path()).ok().filter(|b| !b.is_empty()));
    clean();
    b
}
/// (A comma would be the next one.)
fn fields(h: &[String]) -> String {
    h.iter().map(|h| h.replace('\\', "\\\\").replace(',', "\\,")).collect::<Vec<_>>().join(",")
}

/// Tests, also where there's no screen: is the library there, and does it play this? 0: it does.
pub fn test(file: &str) -> i32 {
    let Some(lib) = Lib::find() else {
        eprintln!("mpv's library isn't here");
        return 1;
    };
    unsafe {
        let mpv = (lib.create)();
        for (k, v) in [("vo", "null"), ("ao", "null"), ("config", "no"), ("idle", "yes")] {
            (lib.set)(mpv, c(k).as_ptr(), c(v).as_ptr());
        }
        if (lib.initialize)(mpv) < 0 {
            return 2;
        }
        let v = (lib.get)(mpv, c"mpv-version".as_ptr());
        println!("{}", CStr::from_ptr(v).to_string_lossy());
        let f = c(file);
        let a = [c"loadfile".as_ptr(), f.as_ptr(), null()];
        (lib.command)(mpv, 0, a.as_ptr());
        for _ in 0..200 {
            let e = &*(lib.event)(mpv, 0.1);
            if e.id == PLAYING {
                for k in [c"video-codec", c"audio-codec", c"width"] {
                    let v = (lib.get)(mpv, k.as_ptr());
                    println!("{}: {}", k.to_string_lossy(), if v.is_null() { "-".into() } else { CStr::from_ptr(v).to_string_lossy() });
                }
                return 0;
            }
            if e.id == END {
                return 3;
            }
        }
        4
    }
}

/// The screen stays on as long as this is kept.
pub struct Awake(#[cfg(unix)] Option<std::process::Child>);
#[cfg(windows)]
#[link(name = "kernel32")]
extern "system" {
    fn SetThreadExecutionState(flags: u32) -> u32;
}
impl Awake {
    #[cfg(windows)]
    pub fn new() -> Awake {
        // Until told otherwise: the screen and the computer are needed.
        unsafe { SetThreadExecutionState(0x8000_0000 | 1 | 2) };
        Awake()
    }
    #[cfg(unix)]
    pub fn new() -> Awake {
        use std::process::{Command, Stdio};
        // (Gone with this one, however it ends.)
        let run = |p: &str, a: &[&str]| Command::new(p).args(a).args(["tail", "-f", "/dev/null", &format!("--pid={}", std::process::id())]).stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::null()).spawn().ok();
        Awake(run("gnome-session-inhibit", &["--inhibit", "idle"]).or_else(|| run("systemd-inhibit", &["--what=idle", "--who=YousufOS", "--why=TV"])))
    }
}
impl Drop for Awake {
    fn drop(&mut self) {
        #[cfg(windows)]
        unsafe {
            SetThreadExecutionState(0x8000_0000)
        };
        #[cfg(unix)]
        if let Some(c) = &mut self.0 {
            let _ = c.kill();
            let _ = c.wait();
        }
    }
}
