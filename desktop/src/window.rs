//! The window: full screen over the other version, drawn by the graphics chip, and gone when it isn't needed.
use crate::{arg, news, say, wall, weather, Ui};
use chrono::Local;
use glutin::{
    config::{ConfigTemplateBuilder, GlConfig},
    context::{ContextApi, ContextAttributesBuilder, PossiblyCurrentContext},
    display::{GetGlDisplay, GlDisplay},
    prelude::*,
    surface::{Surface, SwapInterval, WindowSurface},
};
use glutin_winit::{DisplayBuilder, GlWindow};
use raw_window_handle::HasWindowHandle;
use serde_json::{json, Value};
use skia_safe::gpu::{self, backend_render_targets, gl::FramebufferInfo, surfaces, DirectContext, SurfaceOrigin};
use std::{
    io::BufRead,
    num::NonZeroU32,
    time::{Duration, Instant, SystemTime},
};
use winit::{
    application::ApplicationHandler,
    dpi::PhysicalPosition,
    event::{ElementState, MouseButton, StartCause, WindowEvent},
    event_loop::{ActiveEventLoop, ControlFlow, EventLoop, EventLoopProxy},
    keyboard::{Key, NamedKey},
    window::{Fullscreen, Window, WindowId, WindowLevel},
};

pub enum Msg {
    /// A line from the other version.
    Line(Value),
    /// It's gone.
    Alone,
    /// A picture has come.
    Wake,
    News(news::All),
    Weather(Option<weather::Today>),
    Wall(String, wall::Photo),
    Recite(crate::sound::State),
    /// Something about the moving picture; lists of channels.
    Film,
    Lists(crate::tv::News),
    Shot(String, Result<skia_safe::Image, String>),
}
/// How anything else says something to the window.
pub type Tell = Box<dyn Fn(Msg) + Send + Sync>;
struct Gl {
    // (In this order: what's drawn with goes before what it needs.)
    skia: DirectContext,
    surface: Surface<WindowSurface>,
    context: PossiblyCurrentContext,
    window: Window,
    info: FramebufferInfo,
    samples: usize,
    stencil: usize,
}
struct Host {
    ui: Ui,
    /// The player; None twice: there isn't one on this computer.
    film: Option<Option<crate::video::Video>>,
    awake: Option<crate::video::Awake>,
    gl: Option<Gl>,
    tell: EventLoopProxy<Msg>,
    begun: Instant,
    minute: i64,
    turn: f64,
    fetched: f64,
    hide: Option<f64>,
    pointer: PhysicalPosition<f64>,
    moving: bool,
    /// Something happened since the last time it was drawn.
    changed: bool,
    slides: bool,
    /// It's kept above everything only while it opens.
    above: Option<f64>,
    rest: Option<skia_safe::Image>,
    ctrl: bool,
    /// A window instead of the whole screen (F11).
    window: bool,
}

pub fn run(mut ui: Ui, say_to: &std::sync::OnceLock<Tell>) {
    let ev = match EventLoop::<Msg>::with_user_event().build() {
        Ok(e) => e,
        Err(e) => {
            eprintln!("no screen: {e}");
            std::process::exit(3);
        }
    };
    let tell = ev.create_proxy();
    let t = std::sync::Mutex::new(tell.clone());
    let _ = say_to.set(Box::new(move |m| drop(t.lock().unwrap().send_event(m))));
    let t = tell.clone();
    ui.reciter = Some(crate::quran::begin(&ui.app.o, move |s| drop(t.send_event(Msg::Recite(s)))));
    let t = tell.clone();
    ui.pics.on_wake(Box::new(move || {
        let t = t.clone();
        Box::new(move || {
            let _ = t.send_event(Msg::Wake);
        })
    }));
    let t = tell.clone();
    std::thread::spawn(move || {
        for l in std::io::stdin().lock().lines().map_while(Result::ok) {
            if let Ok(v) = serde_json::from_str(&l) {
                let _ = t.send_event(Msg::Line(v));
            }
        }
        let _ = t.send_event(Msg::Alone);
    });
    ui.app.tv.none = !crate::video::there();
    let mut h = Host { ui, film: None, awake: None, gl: None, tell, begun: Instant::now(), minute: 0, turn: 0.0, fetched: f64::MIN, hide: None, pointer: Default::default(), moving: false, changed: true, slides: false, above: None, rest: None, ctrl: false, window: false };
    let _ = ev.run_app(&mut h);
}

fn open(ev: &ActiveEventLoop) -> Result<Gl, Box<dyn std::error::Error>> {
    let mut look = Window::default_attributes().with_title("YousufOS").with_visible(false).with_window_level(WindowLevel::AlwaysOnTop).with_decorations(false);
    if arg("--window").is_none() {
        look = look.with_fullscreen(Some(Fullscreen::Borderless(None)));
        // (Where nothing manages windows it has to be that large by itself.)
        if let Some(m) = ev.primary_monitor().or_else(|| ev.available_monitors().next()) {
            look = look.with_inner_size(m.size()).with_position(m.position());
        }
    } else {
        look = look.with_inner_size(winit::dpi::PhysicalSize::new(1920, 1080));
    }
    let (window, config) = DisplayBuilder::new().with_window_attributes(Some(look)).build(ev, ConfigTemplateBuilder::new().with_alpha_size(8), |all| {
        // The simplest one that will do: Skia smooths edges itself.
        all.reduce(|a, b| if b.num_samples() < a.num_samples() { b } else { a }).expect("a way to draw")
    })?;
    let window = window.ok_or("no window")?;
    let handle = window.window_handle()?.as_raw();
    let display = config.display();
    let how = ContextAttributesBuilder::new().build(Some(handle));
    let es = ContextAttributesBuilder::new().with_context_api(ContextApi::Gles(None)).build(Some(handle));
    let context = unsafe { display.create_context(&config, &how).or_else(|_| display.create_context(&config, &es))? };
    let attrs = window.build_surface_attributes(Default::default())?;
    let surface = unsafe { display.create_window_surface(&config, &attrs)? };
    let context = context.make_current(&surface)?;
    let _ = surface.set_swap_interval(&context, SwapInterval::Wait(NonZeroU32::MIN));
    gl::load_with(|s| display.get_proc_address(&std::ffi::CString::new(s).unwrap()));
    let interface = gpu::gl::Interface::new_load_with(|s| if s == "eglGetCurrentDisplay" { std::ptr::null() } else { display.get_proc_address(&std::ffi::CString::new(s).unwrap()) }).ok_or("no OpenGL")?;
    let skia = gpu::direct_contexts::make_gl(interface, None).ok_or("no Skia on it")?;
    let mut id = 0;
    unsafe { gl::GetIntegerv(gl::FRAMEBUFFER_BINDING, &mut id) };
    let info = FramebufferInfo { fboid: id as u32, format: gpu::gl::Format::RGBA8.into(), ..Default::default() };
    Ok(Gl { samples: config.num_samples() as usize, stencil: config.stencil_size() as usize, skia, surface, context, window, info })
}

impl Host {
    /// Plays what should be playing now; fetches the lists that are wanted.
    fn film(&mut self) {
        for f in std::mem::take(&mut self.ui.app.tv.want) {
            let (dir, t) = (self.ui.app.o.dir.clone(), self.tell.clone());
            std::thread::spawn(move || drop(t.send_event(Msg::Lists(f.go(&dir)))));
        }
        let (on, t) = (self.ui.shown && self.ui.app.page == "cameras" && self.ui.app.tv.play.is_none(), self.tell.clone());
        let (o, dir) = (&self.ui.app.o, self.ui.app.o.dir.clone());
        self.ui.app.cams.go(on, || crate::cams::all(o), &dir, move |id, r| drop(t.send_event(Msg::Shot(id, r))));
        let want = self.ui.film();
        let watching = want.is_some() && self.ui.app.tv.play.is_some();
        if watching != self.awake.is_some() {
            self.awake = watching.then(crate::video::Awake::new)
        }
        if want.is_none() && self.film.is_none() {
            return;
        }
        let Some(g) = &self.gl else { return };
        if self.film.is_none() {
            let (d, t) = (g.context.display(), std::sync::Mutex::new(self.tell.clone()));
            self.film = Some(crate::video::Video::new(Box::new(move |n| d.get_proc_address(n)), Box::new(move || drop(t.lock().unwrap().send_event(Msg::Film)))));
        }
        let Some(Some(v)) = &mut self.film else {
            // The other version plays it.
            self.ui.app.tv.none = true;
            if let Some(p) = self.ui.app.tv.play.take() {
                crate::tv::play(&mut self.ui, p.list, p.i)
            }
            self.ui.dirty = true;
            return;
        };
        match want {
            None => v.stop(),
            Some(s) if s.url == v.now.url && v.how != crate::video::How::Failed || s == v.now => {
                if s.silent != v.now.silent {
                    v.set("mute", if s.silent { "yes" } else { "no" });
                    v.now.silent = s.silent;
                }
                if self.ui.app.tv.how != v.how {
                    (self.ui.app.tv.how, self.ui.dirty) = (v.how, true)
                }
            }
            Some(s) => v.play(s),
        }
    }
    fn clock(&self) -> f64 {
        self.begun.elapsed().as_secs_f64() * 1000.0
    }
    fn size(&self) {
        let Some(g) = &self.gl else { return };
        if self.window {
            g.window.set_fullscreen(None);
            g.window.set_decorations(true);
            let _ = g.window.request_inner_size(winit::dpi::LogicalSize::new(1280.0, 720.0));
        } else {
            g.window.set_decorations(false);
            g.window.set_fullscreen(Some(Fullscreen::Borderless(None)));
            // (Where nothing manages windows it has to be that large by itself.)
            #[cfg(target_os = "linux")]
            if let Some(m) = g.window.current_monitor() {
                let _ = g.window.request_inner_size(m.size());
                g.window.set_outer_position(m.position());
            }
        }
    }
    /// In front, or out of the way.
    fn front(&mut self, on: bool) {
        self.ui.shown = on;
        let Some(g) = &self.gl else { return };
        if on {
            // (Drawn before it's seen.)
            self.draw();
            self.above = Some(self.clock() + 900.0);
            let g = self.gl.as_ref().unwrap();
            g.window.set_window_level(WindowLevel::AlwaysOnTop);
            g.window.set_visible(true);
            g.window.set_cursor_visible(false);
            g.window.focus_window();
            g.window.request_redraw();
            say(json!({ "nest-shown": true }));
        } else {
            g.window.set_visible(false);
            say(json!({ "nest-hidden": true }));
        }
    }
    fn heard(&mut self, v: Value) {
        let n = v["n"].as_i64();
        for (k, v) in v.as_object().into_iter().flatten() {
            match k.as_str() {
                "show" => {
                    self.hide = None;
                    let page = v["page"].as_str().unwrap_or("home");
                    let section = v["section"].as_str().unwrap_or("");
                    let same = self.ui.shown && self.ui.app.page == page && section.is_empty() && self.ui.app.menu == (v["menu"] == true);
                    self.tick(true);
                    if !same {
                        self.ui.show(page, section, v["menu"] == true);
                    }
                    self.front(true);
                }
                // Home was pressed while it's here.
                "raise" => {
                    if let Some(g) = self.gl.as_ref().filter(|_| self.ui.shown) {
                        g.window.set_minimized(false);
                        g.window.focus_window();
                    }
                }
                "hide" => {
                    // The other one opens behind it first.
                    if let Some(g) = self.gl.as_ref().filter(|_| self.ui.shown) {
                        g.window.set_window_level(WindowLevel::AlwaysOnTop);
                    }
                    self.above = None;
                    say(json!({ "nest-hiding": true }));
                    if self.ui.shown {
                        self.ui.shown = false;
                        self.hide = Some(self.clock() + v.as_f64().unwrap_or(0.0));
                    }
                }
                "settings" => {
                    self.ui.settings(v.clone(), n);
                    self.fetch();
                    self.photo();
                }
                "family" => {
                    self.ui.app.family = v.as_array().cloned().unwrap_or_default();
                    self.ui.dirty = true;
                }
                // What it knows that shows in the settings; a word along the bottom.
                "info" => {
                    for (k, v) in v.as_object().into_iter().flatten() {
                        self.ui.app.info[k] = v.clone();
                    }
                    self.ui.dirty = true;
                }
                "toast" => self.ui.toast(v.as_str().unwrap_or("").into()),
                "type" => {
                    for c in v.as_str().unwrap_or("").chars() {
                        crate::rows::typed(&mut self.ui, &c.to_string());
                    }
                }
                "pause" => {
                    if let Some(Some(f)) = &self.film {
                        if v == "cycle" { f.command(&["cycle", "pause"]) } else { f.set("pause", v.as_str().unwrap_or("no")) }
                    }
                }
                // Only the player, for the other version.
                "watch" => {
                    let l = v["list"].as_array().into_iter().flatten().map(|c| std::sync::Arc::new(crate::lists::Stream::of(c))).collect();
                    self.tick(true);
                    crate::tv::play(&mut self.ui, l, v["i"].as_u64().unwrap_or(0) as usize);
                    self.front(true);
                }
                "answer" => self.ui.answer(v),
                "window" => {
                    self.window = v == true;
                    self.size();
                }
                // Something of the Qur'an to open here, or to recite.
                "quran" => {
                    if std::mem::take(&mut self.ui.left) || self.ui.app.page != "quran" {
                        self.ui.show("quran", "", false);
                    }
                    self.ui.read(v["index"].as_u64().unwrap_or(0) as usize, v["play"] == true);
                }
                "recite" => self.ui.far(v),
                "left" => self.ui.left |= v == true,
                "photo" => {
                    self.ui.wall.photo(v);
                    self.photo();
                }
                "key" => self.key(v.as_str().unwrap_or("")),
                "quit" => std::process::exit(0),
                _ => {}
            }
        }
        self.again();
    }
    fn again(&mut self) {
        self.changed = true;
        self.next();
    }
    fn next(&self) {
        if let Some(g) = self.gl.as_ref().filter(|_| self.ui.shown) {
            g.window.request_redraw();
        }
    }
    fn key(&mut self, k: &str) {
        if !self.ui.shown {
            return;
        }
        self.ui.here();
        if !self.ui.key(k) {
            say(json!({ "nest-key": k }))
        }
        self.again();
    }
    fn photo(&mut self) {
        if let Some(src) = self.ui.wall.wants() {
            let (res, keep, t) = (self.ui.app.o.res.clone(), self.ui.app.o.dir.join("pics"), self.tell.clone());
            std::thread::spawn(move || {
                if let Some(p) = wall::load(&src, &res, &keep) {
                    let _ = t.send_event(Msg::Wall(src, p));
                }
            });
        }
    }
    /// Weather and news: from what was kept, then new ones when those are old.
    fn fetch(&mut self) {
        self.fetched = self.clock();
        let o = &self.ui.app.o;
        let (dir, t) = (o.dir.clone(), self.tell.clone());
        let (lat, lng) = (o.num("location.lat", 25.3463), o.num("location.lng", 55.4209));
        let feeds: Vec<(String, String)> = if o.on("news.enabled", true) { o.arr("news.feeds").iter().map(|f| (crate::store::text(f, "name"), crate::store::text(f, "url"))).collect() } else { vec![] };
        self.ui.app.news_loading = self.ui.app.news.is_empty() && !feeds.is_empty();
        std::thread::spawn(move || {
            let old = |f: &str, min: u64| std::fs::metadata(dir.join(f)).and_then(|m| m.modified()).map_or(true, |t| SystemTime::now().duration_since(t).is_ok_and(|d| d > Duration::from_secs(min * 60)));
            let send = |m| {
                let _ = t.send_event(m);
            };
            send(Msg::Weather(weather::kept(&dir, lat, lng, Local::now())));
            let n = news::kept(&dir);
            if !n.is_empty() {
                send(Msg::News(n))
            }
            if (old("weather.json", 30) || weather::kept(&dir, lat, lng, Local::now()).is_none()) && weather::fetch(&dir, lat, lng).is_some() {
                send(Msg::Weather(weather::kept(&dir, lat, lng, Local::now())))
            }
            if !feeds.is_empty() && old("news.json", 10) {
                send(Msg::News(news::fetch(&dir, &feeds)))
            }
        });
    }
    /// The clock, and what comes with it.
    fn tick(&mut self, now: bool) {
        let t = Local::now();
        let m = t.timestamp() / 60;
        if m != self.minute || now {
            self.minute = m;
            let night = self.ui.app.times.night;
            self.ui.app.tick(t);
            if self.ui.app.times.night != night || now {
                self.ui.wall.choose(&self.ui.app.o, self.ui.app.times.night);
            }
            self.ui.dirty = true;
        }
        let c = self.clock();
        if c - self.fetched > 5.0 * 60000.0 {
            self.fetch()
        }
        if c >= self.turn {
            if self.turn > 0.0 {
                self.ui.wall.turn()
            }
            self.turn = c + self.ui.wall.every.max(10000.0);
        }
        self.photo();
    }
    fn draw(&mut self) {
        let clock = self.clock();
        let Some(g) = &mut self.gl else { return };
        let size = g.window.inner_size();
        let (Some(w), Some(h)) = (NonZeroU32::new(size.width), NonZeroU32::new(size.height)) else { return };
        if (g.surface.width(), g.surface.height()) != (Some(size.width), Some(size.height)) {
            g.surface.resize(&g.context, w, h);
        }
        if (self.ui.look.wide, self.ui.look.high) != (size.width as f32, size.height as f32) {
            self.ui.resize(size.width as f32, size.height as f32, g.window.scale_factor() as f32);
        }
        self.ui.ready();
        // The moving picture first; Skia is told that something else has used OpenGL.
        let film = self.film.as_mut().and_then(|f| f.as_mut()).zip(self.ui.nest.film()).and_then(|(v, (w, h))| Some((v.picture(w, h)?, w, h)));
        let film = film.and_then(|(id, w, h)| {
            g.skia.reset(None);
            let info = gpu::gl::TextureInfo { target: gl::TEXTURE_2D, id, format: gpu::gl::Format::RGBA8.into(), ..Default::default() };
            let t = unsafe { gpu::backend_textures::make_gl((w, h), gpu::Mipmapped::No, info, "") };
            gpu::images::borrow_texture_from(&mut g.skia, &t, SurfaceOrigin::TopLeft, skia_safe::ColorType::RGBA8888, skia_safe::AlphaType::Opaque, None)
        });
        crate::video::FRAME.set(film);
        let t = backend_render_targets::make_gl((size.width as i32, size.height as i32), g.samples, g.stencil, g.info);
        let Some(mut s) = surfaces::wrap_backend_render_target(&mut g.skia, &t, SurfaceOrigin::BottomLeft, skia_safe::ColorType::RGBA8888, None, None) else { return };
        // Only the news along the bottom going by: over a picture of everything else.
        let same = self.rest.take().filter(|_| !self.moving && !self.changed && !self.ui.dirty && !self.ui.pics.take());
        if let Some(i) = same {
            s.canvas().draw_image(&i, (0, 0), None);
            self.rest = Some(i);
        } else {
            self.moving = self.ui.draw(s.canvas(), clock);
            self.changed = false;
            if !self.moving && self.ui.nest.late.is_some() {
                self.rest = Some(s.image_snapshot());
            }
        }
        self.slides = self.ui.draw_late(s.canvas(), clock);
        let _ = g.skia.flush_and_submit();
        let _ = g.surface.swap_buffers(&g.context);
    }
}

impl ApplicationHandler<Msg> for Host {
    fn resumed(&mut self, ev: &ActiveEventLoop) {
        if self.gl.is_some() {
            return;
        }
        match open(ev) {
            Ok(g) => {
                self.gl = Some(g);
                self.tick(true);
                say(json!({ "nest-ready": true }));
                // What this can do.
                if !self.ui.app.tv.none {
                    say(json!({ "nest-video": true }))
                }
            }
            Err(e) => {
                // The other version goes on without it.
                eprintln!("no window: {e}");
                std::process::exit(4);
            }
        }
    }
    fn user_event(&mut self, _: &ActiveEventLoop, m: Msg) {
        match m {
            Msg::Line(v) => return self.heard(v),
            Msg::Alone => std::process::exit(0),
            Msg::Wake => {}
            Msg::News(n) => {
                (self.ui.app.news, self.ui.app.news_loading) = (n, false);
            }
            Msg::Weather(w) => self.ui.app.weather = w,
            Msg::Recite(s) => self.ui.recited(s),
            Msg::Lists(n) => crate::tv::came(&mut self.ui, n),
            Msg::Shot(id, r) => {
                let why = r.map(|i| self.ui.pics.put(format!("cam:{id}"), i)).err();
                // (One that worked a moment ago stays.)
                if why.is_none() || !self.ui.app.cams.have.get(&id).is_some_and(|x| x.is_none()) {
                    self.ui.app.cams.have.insert(id, why);
                }
            }
            Msg::Film => {
                let Some(Some(v)) = &mut self.film else { return };
                let new = v.look();
                if v.how != self.ui.app.tv.how && v.how != crate::video::How::Nothing {
                    (self.ui.app.tv.how, self.ui.app.tv.why, self.ui.dirty) = (v.how, v.why.clone(), true);
                } else if !new {
                    return;
                }
                return self.again();
            }
            Msg::Wall(src, p) => {
                let c = self.clock();
                self.ui.wall.came(&src, p, c);
            }
        }
        self.ui.dirty = true;
        self.again();
    }
    fn window_event(&mut self, _: &ActiveEventLoop, _: WindowId, e: WindowEvent) {
        match e {
            WindowEvent::RedrawRequested => {
                self.draw();
                if self.moving || self.slides {
                    self.next()
                }
            }
            WindowEvent::Resized(_) | WindowEvent::ScaleFactorChanged { .. } => self.again(),
            WindowEvent::CloseRequested => say(json!({ "nest-close": true })),
            WindowEvent::KeyboardInput { event, .. } if event.state == ElementState::Pressed => {
                if let Some(g) = &self.gl {
                    g.window.set_cursor_visible(false)
                }
                let typed = match &event.logical_key {
                    Key::Named(NamedKey::Space) => " ",
                    Key::Named(NamedKey::Backspace) => "Backspace",
                    Key::Named(NamedKey::Enter) => "Enter",
                    Key::Character(c) => c.as_str(),
                    _ => "",
                };
                if !typed.is_empty() && self.ui.shown && !self.ctrl && crate::rows::typed(&mut self.ui, typed) {
                    self.ui.here();
                    return self.again();
                }
                let k = match &event.logical_key {
                    Key::Named(NamedKey::Space) => "Enter".into(),
                    Key::Named(NamedKey::Backspace | NamedKey::BrowserBack | NamedKey::GoBack) => "Escape".into(),
                    Key::Named(n) => format!("{n:?}"),
                    Key::Character(c) => c.to_string(),
                    _ => return,
                };
                if self.ctrl && self.ui.shown {
                    self.ui.here();
                    return say(json!({ "nest-key": format!("Ctrl+{k}") }));
                }
                // Held: arrows go on, the rest is one press.
                if !event.repeat || k.starts_with("Arrow") {
                    self.key(&k)
                }
            }
            WindowEvent::ModifiersChanged(m) => self.ctrl = m.state().control_key() || m.state().super_key(),
            WindowEvent::CursorMoved { position, .. } => {
                if (position.x - self.pointer.x).abs() + (position.y - self.pointer.y).abs() > 2.0 {
                    self.pointer = position;
                    self.ui.here();
                    if let Some(g) = &self.gl {
                        g.window.set_cursor_visible(true)
                    }
                    if self.ui.point(position.x as f32, position.y as f32) {
                        self.again()
                    }
                }
            }
            WindowEvent::MouseWheel { delta, .. } => {
                let y = match delta {
                    winit::event::MouseScrollDelta::LineDelta(_, y) => y as f64,
                    winit::event::MouseScrollDelta::PixelDelta(p) => p.y / 40.0,
                };
                if y.abs() >= 0.5 {
                    self.key(if y > 0.0 { "ArrowUp" } else { "ArrowDown" })
                }
            }
            WindowEvent::MouseInput { state: ElementState::Released, button: MouseButton::Left, .. } => {
                if self.ui.shown && self.ui.point(self.pointer.x as f32, self.pointer.y as f32) {
                    self.ui.press();
                    self.again()
                }
            }
            WindowEvent::MouseInput { state: ElementState::Released, button: MouseButton::Right | MouseButton::Back, .. } => self.key("Escape"),
            _ => {}
        }
    }
    fn new_events(&mut self, _: &ActiveEventLoop, c: StartCause) {
        if matches!(c, StartCause::ResumeTimeReached { .. }) && self.gl.is_some() {
            let clock = self.clock();
            if self.hide.is_some_and(|t| t <= clock) {
                self.hide = None;
                self.front(false);
            }
            if self.above.is_some_and(|t| t <= clock) {
                self.above = None;
                if let Some(g) = &self.gl {
                    g.window.set_window_level(WindowLevel::Normal);
                }
            }
            self.ui.late(clock);
            if self.ui.shown {
                self.tick(false);
                if self.ui.dirty {
                    self.again()
                }
            }
        }
    }
    fn about_to_wait(&mut self, ev: &ActiveEventLoop) {
        let clock = self.clock();
        let soon = self.ui.late(clock).into_iter().chain(self.hide).chain(self.above).fold(if self.ui.shown { clock + 1000.0 } else { clock + 60000.0 }, f64::min);
        self.film();
        // It was closed (or this computer can't).
        if self.ui.app.tv.alone && self.ui.shown && self.ui.app.tv.play.is_none() {
            std::process::exit(if self.ui.app.tv.none { 5 } else { 0 })
        }
        if self.ui.dirty && self.ui.shown {
            self.again()
        }
        ev.set_control_flow(ControlFlow::WaitUntil(Instant::now() + Duration::from_secs_f64(((soon - clock) / 1000.0).max(0.001))));
    }
}
