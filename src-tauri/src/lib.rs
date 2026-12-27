//! YousufOS native layer: launches streaming apps in a kiosk browser,
//! persists config, fetches news feeds (no CORS), handles Adhan
//! interruptions, power actions and the "back to launcher" shortcuts.

use std::{
    fs,
    path::PathBuf,
    process::{Child, Command, Stdio},
    sync::{Mutex, OnceLock},
    thread,
    time::{Duration, Instant},
};
use serde::Deserialize;
use tauri::{AppHandle, Emitter, Manager};

mod admin;
mod cameras;
mod monitor;
mod cdp;
#[cfg_attr(mobile, path = "mobile/embed.rs")]
mod embed;
mod game;
#[cfg_attr(mobile, path = "mobile/gamepad.rs")]
mod gamepad;
mod media;
#[cfg(desktop)]
mod nest;
mod player;
mod quran;
mod reports;
mod share;

/// The streaming app (Chrome process) currently on screen.
#[derive(Default)]
pub(crate) struct Running(Mutex<Option<Child>>);

/// The DevTools connection to that Chrome window.
#[derive(Default)]
pub(crate) struct ChromeLink(Mutex<Option<cdp::Handle>>);

/// What the open app is (embedded view or Chrome).
#[derive(Default)]
pub(crate) struct Current(Mutex<Option<LaunchOpts>>);

#[derive(Deserialize, Clone, Default, Debug)]
#[serde(rename_all = "camelCase", default)]
pub(crate) struct LaunchOpts {
    pub url: String,
    pub user_agent: Option<String>,
    pub browser: Option<String>,
    /// Open inside YousufOS instead of Chrome.
    pub embed: bool,
    /// A remote-friendly TV interface (YouTube TV): keys, not a pointer.
    pub tv: bool,
    /// Short message shown when the app opens ("Xbox button = Home").
    pub hint: Option<String>,
    /// Controller help rows [button, action] shown with the Menu button.
    pub help: Option<Vec<(String, String)>>,
    /// Make the page's video fill the screen (YouTube live channels).
    pub video_full: bool,
    /// Up / Down change channel (Live TV opened in the app view).
    pub channel_keys: bool,
    /// On-screen keyboard when the controller lands on a text box.
    pub osk: bool,
    /// Interface language (keyboard layout, labels).
    pub lang: Option<String>,
    /// The YousufOS browser: Menu shows a toolbar.
    pub web_browser: bool,
    /// Translated toolbar labels.
    pub bar_labels: Option<serde_json::Value>,
    /// D-pad moves between the page's buttons and links (not in TV apps).
    #[serde(default = "yes")]
    pub dpad: bool,
}

fn yes() -> bool {
    true
}

const INJECT: &str = include_str!("inject.js");

pub(crate) fn inject_script(opts: &LaunchOpts, embedded: bool) -> String {
    let o = serde_json::json!({
        "cookies": true,
        "embedded": embedded,
        "hint": opts.hint,
        "help": opts.help,
        "videoFull": opts.video_full,
        "channelKeys": opts.channel_keys,
        "osk": opts.osk,
        "lang": opts.lang,
        "browser": opts.web_browser,
        "barLabels": opts.bar_labels,
        "tv": opts.tv,
        "dpad": opts.dpad && !opts.tv,
    });
    INJECT.replace("__OPTS__", &o.to_string())
}

/// Commands sent from inside an app page (`yousufos://home`, `drm?u=..`, ...).
pub(crate) fn handle_page_cmd(app: &AppHandle, cmd: &str) {
    let cmd = cmd.trim_start_matches("yousufos://").trim_start_matches("yousufos:");
    let (name, query) = cmd.split_once('?').unwrap_or((cmd, ""));
    let param = |key: &str| {
        query.split('&').find_map(|kv| {
            let (k, v) = kv.split_once('=')?;
            (k == key).then(|| percent_encoding::percent_decode_str(v).decode_utf8_lossy().into_owned())
        })
    };
    match name.trim_end_matches('/') {
        "home" => go_home(app),
        // Browser toolbar: back to the YousufOS start page.
        "start" => embed::open_start_page(app),
        "drm" => {
            // Protected video: reopen this page in Chrome (has Widevine).
            let current = app.state::<Current>().0.lock().unwrap().clone();
            if let Some(mut opts) = current.filter(|o| o.embed) {
                if let Some(u) = param("u") {
                    opts.url = u;
                }
                opts.embed = false;
                embed::close(app);
                let _ = app.emit("app-moved-to-chrome", ());
                if let Err(e) = start_chrome(app, opts) {
                    let _ = app.emit("app-error", e);
                    go_home(app);
                }
            }
        }
        "key" => {
            // A real key press for the page (e.g. YouTube's "f" for fullscreen).
            let key: Option<&'static str> = match param("k").as_deref() {
                Some("f") => Some("f"),
                Some("Enter") => Some("Enter"),
                Some("Escape") => Some("Escape"),
                Some(" ") => Some(" "),
                _ => None,
            };
            if let Some(k) = key {
                if embed::is_open(app) {
                    embed::key(app, k);
                } else if let Some(h) = app.state::<ChromeLink>().0.lock().unwrap().as_ref() {
                    h.send(cdp::Cmd::Key(k));
                }
            }
        }
        "channel" => {
            let d: i32 = param("d").and_then(|v| v.parse().ok()).unwrap_or(1);
            let _ = app.emit("web-channel", d);
        }
        _ => {}
    }
}

// ---------------------------------------------------------------- helpers

fn home_dir(app: &AppHandle) -> PathBuf {
    app.path().home_dir().unwrap_or_else(|_| PathBuf::from("."))
}

fn expand(app: &AppHandle, p: &str) -> PathBuf {
    match p.strip_prefix('~') {
        Some(rest) => home_dir(app).join(rest.trim_start_matches(['/', '\\'])),
        None => PathBuf::from(p),
    }
}

fn config_path(app: &AppHandle) -> Result<PathBuf, String> {
    let dir = app.path().app_config_dir().map_err(|e| e.to_string())?;
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    Ok(dir.join("config.json"))
}

/// The person chose a window instead of full screen (F11): kept until F11 again.
static WINDOWED: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

pub(crate) fn show_launcher(app: &AppHandle) {
    #[cfg(desktop)]
    if nest::raise(app) {
        return;
    }
    #[cfg(desktop)]
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.unminimize();
        let _ = w.show();
        let _ = w.set_fullscreen(!WINDOWED.load(std::sync::atomic::Ordering::Relaxed));
        let _ = w.set_focus();
    }
    // Android: the interface asks the TV to bring YousufOS to the front.
    #[cfg(mobile)]
    let _ = app.emit("bring-to-front", ());
}

/// Ask the browser to quit cleanly (so cookies/logins are saved), then force it.
fn stop_child(mut child: Child) {
    #[cfg(unix)]
    {
        let _ = Command::new("kill").arg("-TERM").arg(child.id().to_string()).status();
        let deadline = Instant::now() + Duration::from_secs(4);
        while Instant::now() < deadline {
            if let Ok(Some(_)) = child.try_wait() {
                return;
            }
            thread::sleep(Duration::from_millis(100));
        }
    }
    let _ = child.kill();
    let _ = child.wait();
}

pub(crate) fn stop_running(state: &Running) -> bool {
    let child = state.0.lock().unwrap().take();
    match child {
        Some(c) => {
            stop_child(c);
            true
        }
        None => false,
    }
}

/// Closes whatever app is open (Chrome or the embedded view).
pub(crate) fn close_apps(app: &AppHandle) -> bool {
    app.state::<ChromeLink>().0.lock().unwrap().take();
    let chrome = stop_running(&app.state::<Running>());
    let embedded = embed::close(app);
    app.state::<Current>().0.lock().unwrap().take();
    chrome || embedded
}

pub(crate) fn go_home(app: &AppHandle) {
    if close_apps(app) {
        let _ = app.emit("app-closed", ());
    }
    if player::stop(app) {
        let _ = app.emit("player-closed", serde_json::json!({ "error": false }));
    }
    show_launcher(app);
    let _ = app.emit("go-home", ());
}

fn browser_candidates(preferred: Option<String>) -> Vec<String> {
    let mut list: Vec<String> = Vec::new();
    if let Some(p) = preferred.filter(|s| !s.trim().is_empty()) {
        list.push(p);
    }
    #[cfg(target_os = "windows")]
    let defaults = [
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
    ];
    #[cfg(not(target_os = "windows"))]
    let defaults = [
        "google-chrome-stable",
        "google-chrome",
        "chromium",
        "chromium-browser",
        "microsoft-edge-stable",
        "microsoft-edge",
        "brave-browser",
    ];
    for d in defaults {
        if !list.iter().any(|x| x == d) {
            list.push(d.to_string());
        }
    }
    list
}

// --------------------------------------------------------------- commands

/// Opens an app: inside YousufOS (embedded view) when `embed` is set,
/// otherwise fullscreen in a chromeless Chrome window (needed for Netflix and
/// other services whose video needs Widevine DRM).
#[tauri::command]
async fn launch_app(app: AppHandle, opts: LaunchOpts) -> Result<(), String> {
    close_apps(&app);
    player::stop(&app);
    if opts.embed {
        *app.state::<Current>().0.lock().unwrap() = Some(opts.clone());
        return embed::open(&app, &opts);
    }
    start_chrome(&app, opts)
}

pub(crate) fn start_chrome(app: &AppHandle, opts: LaunchOpts) -> Result<(), String> {
    let state = app.state::<Running>();
    stop_running(&state);

    let profile = app
        .path()
        .app_data_dir()
        .map_err(|e| e.to_string())?
        .join("browser-profile");
    fs::create_dir_all(&profile).map_err(|e| e.to_string())?;
    // Chrome writes the DevTools port here once it is up.
    let _ = fs::remove_file(profile.join("DevToolsActivePort"));

    let mut args = vec![
        format!("--app={}", opts.url),
        "--kiosk".into(),
        "--start-fullscreen".into(),
        format!("--user-data-dir={}", profile.display()),
        "--no-first-run".into(),
        "--no-default-browser-check".into(),
        "--noerrdialogs".into(),
        "--disable-infobars".into(),
        "--disable-session-crashed-bubble".into(),
        "--hide-crash-restore-bubble".into(),
        "--disable-features=Translate,MediaRouter,IsolateOrigins,site-per-process,PrivacySandboxSettings4".into(),
        "--disable-popup-blocking".into(),
        "--autoplay-policy=no-user-gesture-required".into(),
        "--password-store=basic".into(),
        "--enable-features=VaapiVideoDecodeLinuxGL,VaapiVideoDecoder".into(),
        // Lets YousufOS accept cookie banners, keep pop-ups in the same
        // window and drive the page with the controller.
        "--remote-debugging-port=0".into(),
        "--remote-allow-origins=*".into(),
    ];
    if let Some(ua) = opts.user_agent.as_ref().filter(|s| !s.is_empty()) {
        args.push(format!("--user-agent={ua}"));
    }

    let mut last_err = None;
    for bin in browser_candidates(opts.browser.clone()) {
        match Command::new(&bin)
            .args(&args)
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .spawn()
        {
            Ok(child) => {
                let pid = child.id();
                *state.0.lock().unwrap() = Some(child);
                let script = inject_script(&opts, false);
                *app.state::<ChromeLink>().0.lock().unwrap() = Some(cdp::start(app.clone(), profile.clone(), script));
                *app.state::<Current>().0.lock().unwrap() = Some(opts);
                watch_child(app.clone(), pid);
                return Ok(());
            }
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => continue,
            Err(e) => last_err = Some(format!("{bin}: {e}")),
        }
    }
    Err(last_err.unwrap_or_else(|| {
        "No supported browser found. Install Google Chrome (needed for Netflix & Prime Video).".into()
    }))
}

/// When the user quits the app (Alt+F4, the site's own exit, a crash),
/// bring the launcher back.
fn watch_child(app: AppHandle, pid: u32) {
    thread::spawn(move || loop {
        thread::sleep(Duration::from_millis(500));
        let state = app.state::<Running>();
        let mut guard = state.0.lock().unwrap();
        let exited = match guard.as_mut() {
            Some(c) if c.id() == pid => matches!(c.try_wait(), Ok(Some(_)) | Err(_)),
            _ => return, // replaced or closed by us; whoever did that emits
        };
        if exited {
            guard.take();
            drop(guard);
            app.state::<ChromeLink>().0.lock().unwrap().take();
            app.state::<Current>().0.lock().unwrap().take();
            show_launcher(&app);
            let _ = app.emit("app-closed", ());
            return;
        }
    });
}

#[tauri::command]
fn close_app(app: AppHandle) {
    go_home(&app);
}

// Live TV through a proxy (a Tailscale address of a computer in another
// country, see docs/live-tv-proxy.md). The interface sets it when the TV is in
// one of the chosen countries; None = direct.
pub fn stream_proxy() -> Option<String> {
    STREAM_PROXY.lock().ok().and_then(|p| p.clone())
}
static STREAM_PROXY: Mutex<Option<String>> = Mutex::new(None);
static PROXY_CLIENT: Mutex<Option<(String, reqwest::Client)>> = Mutex::new(None);

#[tauri::command]
fn set_stream_proxy(url: Option<String>) -> Result<(), String> {
    let url = url.map(|u| u.trim().to_string()).filter(|u| !u.is_empty());
    if let Some(u) = &url {
        reqwest::Proxy::all(u.as_str()).map_err(|e| format!("Not a proxy address: {e}"))?;
    }
    *STREAM_PROXY.lock().map_err(|e| e.to_string())? = url;
    Ok(())
}

/// The client for Live TV streams: through the proxy when one is set.
pub(crate) fn stream_http() -> reqwest::Client {
    let Some(p) = stream_proxy() else { return http().clone() };
    let mut cached = PROXY_CLIENT.lock().unwrap();
    if let Some((u, c)) = cached.as_ref() {
        if *u == p {
            return c.clone();
        }
    }
    let client = reqwest::Proxy::all(p.as_str())
        .ok()
        .and_then(|proxy| {
            reqwest::Client::builder()
                .user_agent("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Safari/537.36 YousufOS/1.9")
                .timeout(Duration::from_secs(25))
                .proxy(proxy)
                .build()
                .ok()
        })
        .unwrap_or_else(|| http().clone());
    *cached = Some((p, client.clone()));
    client
}

pub(crate) fn http() -> &'static reqwest::Client {
    static CLIENT: OnceLock<reqwest::Client> = OnceLock::new();
    CLIENT.get_or_init(|| {
        reqwest::Client::builder()
            .user_agent("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Safari/537.36 YousufOS/1.9")
            .timeout(Duration::from_secs(25))
            .build()
            .expect("http client")
    })
}

#[tauri::command]
async fn fetch_text(url: String) -> Result<String, String> {
    let res = http().get(&url).send().await.map_err(|e| e.to_string())?;
    if !res.status().is_success() {
        return Err(format!("HTTP {}", res.status()));
    }
    res.text().await.map_err(|e| e.to_string())
}

/// API calls for the built-in Jellyfin app (any method, headers and JSON body;
/// a plain-http server at home works without CORS or mixed-content limits).
/// Returns (status, body); status 0 = no connection.
#[tauri::command]
async fn http_request(
    method: String,
    url: String,
    headers: Vec<(String, String)>,
    body: Option<String>,
    timeout_ms: Option<u64>,
) -> Result<(u16, String), String> {
    if !(url.starts_with("http://") || url.starts_with("https://")) {
        return Err("only http(s) addresses".into());
    }
    let m = reqwest::Method::from_bytes(method.to_uppercase().as_bytes()).map_err(|e| e.to_string())?;
    let mut req = http().request(m, &url).timeout(Duration::from_millis(timeout_ms.unwrap_or(15000)));
    for (k, v) in &headers {
        req = req.header(k.as_str(), v.as_str());
    }
    if let Some(b) = body {
        req = req.body(b);
    }
    match req.send().await {
        Ok(res) => {
            let status = res.status().as_u16();
            Ok((status, res.text().await.unwrap_or_default()))
        }
        Err(e) => Ok((0, e.to_string())),
    }
}


#[tauri::command]
fn load_config(app: AppHandle) -> Result<Option<String>, String> {
    let path = config_path(&app)?;
    match fs::read_to_string(&path) {
        Ok(s) => Ok(Some(s)),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(None),
        Err(e) => Err(e.to_string()),
    }
}

#[tauri::command]
fn save_config(app: AppHandle, contents: String) -> Result<(), String> {
    serde_json::from_str::<serde_json::Value>(&contents).map_err(|e| e.to_string())?;
    let path = config_path(&app)?;
    let tmp = path.with_extension("json.tmp");
    fs::write(&tmp, contents).map_err(|e| e.to_string())?;
    fs::rename(&tmp, &path).map_err(|e| e.to_string())
}

/// Lists wallpaper images in a folder (created if it doesn't exist yet).
#[tauri::command]
fn list_images(app: AppHandle, dir: String) -> Result<Vec<String>, String> {
    let dir = expand(&app, &dir);
    if !dir.exists() {
        let _ = fs::create_dir_all(&dir);
        return Ok(vec![]);
    }
    let mut out: Vec<String> = fs::read_dir(&dir)
        .map_err(|e| e.to_string())?
        .filter_map(|e| e.ok().map(|e| e.path()))
        .filter(|p| {
            p.extension()
                .and_then(|x| x.to_str())
                .map(|x| matches!(x.to_ascii_lowercase().as_str(), "jpg" | "jpeg" | "png" | "webp" | "avif"))
                .unwrap_or(false)
        })
        .map(|p| p.to_string_lossy().into_owned())
        .collect();
    out.sort();
    Ok(out)
}

/// Returns a local audio file's bytes. WebKitGTK's media player can't read
/// the asset:// protocol, so the Adhan is played from an in-memory Blob.
#[tauri::command]
fn read_media(app: AppHandle, path: String) -> Result<tauri::ipc::Response, String> {
    let p = expand(&app, &path);
    let bytes = fs::read(&p).map_err(|e| format!("{}: {e}", p.display()))?;
    Ok(tauri::ipc::Response::new(bytes))
}

#[tauri::command]
fn expand_path(app: AppHandle, path: String) -> String {
    expand(&app, &path).to_string_lossy().into_owned()
}

/// Prayer time: pause whatever is playing and put the launcher on top.
#[tauri::command]
fn adhan_begin(app: AppHandle, mute_media: bool) {
    let mut held = AdhanHeld::default();
    if mute_media {
        #[cfg(target_os = "linux")]
        {
            // Remember which players were playing, to carry on with them afterwards.
            if let Ok(o) = Command::new("playerctl").args(["--all-players", "-f", "{{playerName}}|{{status}}", "metadata"]).output() {
                held.playerctl = String::from_utf8_lossy(&o.stdout)
                    .lines()
                    .filter_map(|l| l.split_once('|'))
                    .filter(|(_, s)| s.trim() == "Playing")
                    .map(|(n, _)| n.trim().to_string())
                    .collect();
            }
            let _ = Command::new("playerctl").args(["--all-players", "pause"]).status();
        }
    }
    // The embedded app sits on top of the launcher: pause and hide it.
    held.embed = embed::is_open(&app);
    embed::pause_and_hide(&app);
    // Chrome (Netflix, Shahid...): pause its videos; it stays open behind the Adhan.
    if let Some(h) = app.state::<ChromeLink>().0.lock().unwrap().as_ref() {
        held.chrome = h.send(cdp::Cmd::Eval(PAUSE_JS.to_string()));
    }
    // mpv (Live TV, films): paused, not closed.
    if player::is_running(&app) {
        player::command(&app, &["set_property", "pause", "yes"]);
        held.player = true;
    }
    *app.state::<AdhanHolder>().0.lock().unwrap() = Some(held);
    #[cfg(desktop)]
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.set_always_on_top(true);
    }
    show_launcher(&app);
}

/// Pauses every playing video / sound on a page (Chrome or the embedded app), marking them so they can carry on later.
pub(crate) const PAUSE_JS: &str = "document.querySelectorAll('video,audio').forEach(m=>{if(!m.paused){m.dataset.yosAdhan='1';m.pause()}})";
/// Carries on with what PAUSE_JS paused.
pub(crate) const PLAY_JS: &str = "document.querySelectorAll('video,audio').forEach(m=>{if(m.dataset.yosAdhan){delete m.dataset.yosAdhan;m.play().catch(()=>{})}})";

/// What the Adhan paused, to carry on with it afterwards.
#[derive(Default)]
pub(crate) struct AdhanHeld {
    #[allow(dead_code)]
    playerctl: Vec<String>,
    embed: bool,
    chrome: bool,
    player: bool,
}
#[derive(Default)]
pub(crate) struct AdhanHolder(Mutex<Option<AdhanHeld>>);

/// Adhan (and its dua) finished. resume: carry on with what was playing
/// (the same video, from where it paused); otherwise close it as before.
#[tauri::command]
fn adhan_end(app: AppHandle, resume: Option<bool>) {
    let held = app.state::<AdhanHolder>().0.lock().unwrap().take().unwrap_or_default();
    #[cfg(desktop)]
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.set_always_on_top(false);
    }
    if !resume.unwrap_or(true) {
        if close_apps(&app) {
            let _ = app.emit("app-closed", ());
        }
        if held.player && player::stop(&app) {
            let _ = app.emit("player-closed", serde_json::json!({ "error": false }));
        }
        show_launcher(&app);
        return;
    }
    #[cfg(target_os = "linux")]
    for name in &held.playerctl {
        let _ = Command::new("playerctl").args(["-p", name, "play"]).status();
    }
    if held.embed && embed::resume_shown(&app) {
        return;
    }
    let chrome_open = held.chrome && app.state::<Running>().0.lock().unwrap().is_some();
    let player_open = held.player && player::is_running(&app);
    if player_open {
        player::command(&app, &["set_property", "pause", "no"]);
    }
    if chrome_open {
        if let Some(h) = app.state::<ChromeLink>().0.lock().unwrap().as_ref() {
            h.send(cdp::Cmd::Eval(PLAY_JS.to_string()));
            h.send(cdp::Cmd::Front);
        }
    }
    if player_open || chrome_open {
        // Step aside so the video is in front again (the launcher comes back when it closes).
        #[cfg(desktop)]
        if let Some(w) = app.get_webview_window("main") {
            let _ = w.set_fullscreen(false);
            let _ = w.minimize();
        }
        return;
    }
    show_launcher(&app);
}

/// The web version's window as F11 left it: full screen or a window (Falcon Mode can be in front while that changes).
#[cfg(desktop)]
pub(crate) fn fit(w: &tauri::WebviewWindow) {
    static NOW: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
    let windowed = WINDOWED.load(std::sync::atomic::Ordering::Relaxed);
    if NOW.swap(windowed, std::sync::atomic::Ordering::Relaxed) == windowed {
        return;
    }
    let _ = w.set_fullscreen(!windowed);
    let _ = w.set_decorations(windowed);
    if windowed {
        let _ = w.set_size(tauri::LogicalSize::new(1280.0, 720.0));
        let _ = w.center();
    }
}

#[tauri::command]
fn system_action(app: AppHandle, action: String) -> Result<(), String> {
    do_system_action(app, action)
}

pub(crate) fn do_system_action(app: AppHandle, action: String) -> Result<(), String> {
    #[cfg(not(target_os = "windows"))]
    let cmd: Option<(&str, Vec<&str>)> = match action.as_str() {
        "suspend" => Some(("systemctl", vec!["suspend"])),
        "reboot" => Some(("systemctl", vec!["reboot"])),
        "poweroff" => Some(("systemctl", vec!["poweroff"])),
        _ => None,
    };
    #[cfg(target_os = "windows")]
    let cmd: Option<(&str, Vec<&str>)> = match action.as_str() {
        "suspend" => Some(("rundll32.exe", vec!["powrprof.dll,SetSuspendState", "0,1,0"])),
        "reboot" => Some(("shutdown", vec!["/r", "/t", "0"])),
        "poweroff" => Some(("shutdown", vec!["/s", "/t", "0"])),
        _ => None,
    };
    match (action.as_str(), cmd) {
        // Sleep timer: switch the display off (X11; elsewhere YousufOS just shows black).
        ("screen-off", _) | ("screen-on", _) => {
            let mode = if action == "screen-off" { "off" } else { "on" };
            let _ = Command::new("xset").args(["dpms", "force", mode]).spawn();
            Ok(())
        }
        // F11: a normal window, or full screen again.
        ("window", _) => {
            #[cfg(desktop)]
            if let Some(w) = app.get_webview_window("main") {
                let windowed = !WINDOWED.load(std::sync::atomic::Ordering::Relaxed);
                WINDOWED.store(windowed, std::sync::atomic::Ordering::Relaxed);
                if !nest::window(&app, windowed) {
                    fit(&w);
                    let _ = w.set_focus();
                }
            }
            Ok(())
        }
        ("exit", _) => {
            close_apps(&app);
            player::stop(&app);
            app.exit(0);
            Ok(())
        }
        (_, Some((bin, args))) => Command::new(bin).args(args).spawn().map(|_| ()).map_err(|e| e.to_string()),
        _ => Err(format!("unknown action {action}")),
    }
}

// ---------------------------------------------------------- Live TV relay

/// `iptv://localhost/<url-encoded stream url>?ua=..&ref=..`
/// Fetches a playlist/segment for the in-app player. Many free streams
/// don't send CORS headers, so the browser engine can't load them directly.
fn iptv_relay(uri: tauri::http::Uri, range: Option<String>, responder: tauri::UriSchemeResponder) {
    use percent_encoding::percent_decode_str;
    let decode = |s: &str| percent_decode_str(s).decode_utf8_lossy().into_owned();
    let path = uri.path().trim_start_matches('/');
    let (mut ua, mut referer) = (None, None);
    let mut extra: Vec<(String, String)> = Vec::new();
    // Current form: /<hex options or ->/<scheme>/<host>/<path>?<query>.
    // It mirrors the real address, so playlists that list their pieces with
    // relative links ("seg1.ts", "../video/seg.ts") resolve correctly.
    let target = match path.splitn(4, '/').collect::<Vec<_>>()[..] {
        [opts, scheme @ ("http" | "https"), host, rest] => {
            if opts != "-" {
                let bytes: Option<Vec<u8>> = (0..opts.len())
                    .step_by(2)
                    .map(|i| opts.get(i..i + 2).and_then(|h| u8::from_str_radix(h, 16).ok()))
                    .collect();
                if let Some(v) = bytes.and_then(|b| serde_json::from_slice::<serde_json::Value>(&b).ok()) {
                    ua = v["ua"].as_str().map(String::from);
                    referer = v["ref"].as_str().map(String::from);
                    if let Some(h) = v["h"].as_object() {
                        extra = h.iter().filter_map(|(k, v)| v.as_str().map(|v| (k.clone(), v.to_string()))).collect();
                    }
                }
            }
            let mut t = format!("{scheme}://{host}/{rest}");
            if let Some(q) = uri.query() {
                t.push('?');
                t.push_str(q);
            }
            t
        }
        // Older form: the whole address percent-encoded, options in the query.
        _ => {
            if let Some(q) = uri.query() {
                for kv in q.split('&') {
                    if let Some((k, v)) = kv.split_once('=') {
                        match k {
                            "ua" => ua = Some(decode(v)),
                            "ref" => referer = Some(decode(v)),
                            _ => {}
                        }
                    }
                }
            }
            decode(path)
        }
    };
    tauri::async_runtime::spawn(async move {
        let mut req = stream_http().get(&target);
        if let Some(ua) = ua {
            req = req.header("User-Agent", ua);
        }
        if let Some(r) = referer {
            req = req.header("Referer", r);
        }
        for (k, v) in &extra {
            req = req.header(k.as_str(), v.as_str());
        }
        // Seeking in music / video served by the relay.
        if let Some(r) = &range {
            req = req.header("Range", r.as_str());
        }
        let mut builder = tauri::http::Response::builder().header("Access-Control-Allow-Origin", "*").header("Accept-Ranges", "bytes");
        let debug = std::env::var("YOUSUFOS_DEBUG").is_ok();
        let response = match req.send().await {
            Ok(res) => {
                let status = res.status().as_u16();
                if debug {
                    eprintln!("[relay] {status} {target}");
                }
                let ct = res
                    .headers()
                    .get("content-type")
                    .and_then(|v| v.to_str().ok())
                    .unwrap_or("application/octet-stream")
                    .to_string();
                if let Some(cr) = res.headers().get("content-range").and_then(|v| v.to_str().ok()) {
                    builder = builder.header("Content-Range", cr);
                }
                match res.bytes().await {
                    Ok(b) => builder.status(status).header("Content-Type", ct).body(b.to_vec()),
                    Err(e) => builder.status(502).body(e.to_string().into_bytes()),
                }
            }
            Err(e) => {
                if debug {
                    eprintln!("[relay] ERR {target}: {e}");
                }
                builder.status(502).body(e.to_string().into_bytes())
            }
        };
        responder.respond(response.unwrap_or_else(|_| tauri::http::Response::new(Vec::new())));
    });
}

// ------------------------------------------------------------------ volume

/// Changes the system volume by `step` percent; returns the new level.
pub(crate) fn volume_step(step: i32) -> Option<u32> {
    #[cfg(target_os = "linux")]
    {
        let arg = format!("{}{}%", if step >= 0 { "+" } else { "-" }, step.abs());
        let pactl = Command::new("pactl")
            .args(["set-sink-volume", "@DEFAULT_SINK@", &arg])
            .status()
            .map(|s| s.success())
            .unwrap_or(false);
        if pactl {
            let read = || -> Option<u32> {
                let out = Command::new("pactl").args(["get-sink-volume", "@DEFAULT_SINK@"]).output().ok()?;
                let s = String::from_utf8_lossy(&out.stdout).to_string();
                let pct = s.split('/').nth(1)?.trim().trim_end_matches('%').trim().parse().ok()?;
                Some(pct)
            };
            let mut level = read()?;
            if level > 100 {
                let _ = Command::new("pactl").args(["set-sink-volume", "@DEFAULT_SINK@", "100%"]).status();
                level = 100;
            }
            return Some(level);
        }
        let arg = format!("{}%{}", step.abs(), if step >= 0 { "+" } else { "-" });
        Command::new("wpctl")
            .args(["set-volume", "-l", "1.0", "@DEFAULT_AUDIO_SINK@", &arg])
            .status()
            .ok()?;
        let out = Command::new("wpctl").args(["get-volume", "@DEFAULT_AUDIO_SINK@"]).output().ok()?;
        let s = String::from_utf8_lossy(&out.stdout).to_string();
        let v: f32 = s.split_whitespace().nth(1)?.parse().ok()?;
        Some((v * 100.0).round() as u32)
    }
    #[cfg(not(target_os = "linux"))]
    {
        let _ = step;
        None
    }
}

#[tauri::command]
fn change_volume(step: i32) -> Option<u32> {
    volume_step(step)
}

// ------------------------------------------------------------------- setup

pub(crate) fn read_config_value(app: &AppHandle) -> Option<serde_json::Value> {
    config_path(app)
        .ok()
        .and_then(|p| fs::read_to_string(p).ok())
        .and_then(|s| serde_json::from_str::<serde_json::Value>(&s).ok())
}

/// Big TVs mean many more pixels to draw. WebKitGTK often falls back to
/// software rendering; force GPU compositing unless `"gpu": false` is set in
/// config.json (for drivers that misbehave).
#[cfg(target_os = "linux")]
fn enable_gpu(app: &AppHandle) {
    let gpu = read_config_value(app)
        .and_then(|v| v.get("gpu").and_then(|g| g.as_bool()))
        .unwrap_or(true);
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.with_webview(move |wv| {
            use webkit2gtk::{HardwareAccelerationPolicy, SettingsExt, WebViewExt};
            if let Some(settings) = wv.inner().settings() {
                if gpu {
                    settings.set_hardware_acceleration_policy(HardwareAccelerationPolicy::Always);
                }
                settings.set_enable_smooth_scrolling(true);
                // The Adhan, takbir and ambient sound start on their own.
                settings.set_media_playback_requires_user_gesture(false);
            }
        });
    }
}

fn home_shortcuts(app: &AppHandle) -> Vec<String> {
    let from_config = read_config_value(app)
        .and_then(|v| v.get("homeShortcuts").cloned())
        .and_then(|v| serde_json::from_value::<Vec<String>>(v).ok());
    from_config.unwrap_or_else(|| vec!["F12".into(), "Ctrl+Alt+Home".into()])
}


// ---------------------------------------------------------- event log
// The last few hundred things that happened (for the admin panel).

fn log_buf() -> &'static Mutex<std::collections::VecDeque<String>> {
    static L: OnceLock<Mutex<std::collections::VecDeque<String>>> = OnceLock::new();
    L.get_or_init(|| Mutex::new(std::collections::VecDeque::new()))
}
pub(crate) fn log_line(line: &str) {
    let t = std::process::Command::new("date").arg("+%H:%M:%S").output().ok().map(|o| String::from_utf8_lossy(&o.stdout).trim().to_string()).unwrap_or_default();
    let mut b = log_buf().lock().unwrap();
    b.push_back(format!("{t}  {}", line.chars().take(400).collect::<String>()));
    while b.len() > 400 {
        b.pop_front();
    }
}
pub(crate) fn log_lines() -> Vec<String> {
    log_buf().lock().unwrap().iter().cloned().collect()
}
#[tauri::command]
fn app_log(line: String) {
    log_line(&line);
}

pub(crate) fn volume_get() -> Option<u32> {
    #[cfg(target_os = "linux")]
    {
        if let Ok(out) = Command::new("pactl").args(["get-sink-volume", "@DEFAULT_SINK@"]).output() {
            let s = String::from_utf8_lossy(&out.stdout).to_string();
            if let Some(v) = s.split('/').nth(1).and_then(|x| x.trim().trim_end_matches('%').trim().parse().ok()) {
                return Some(v);
            }
        }
        let out = Command::new("wpctl").args(["get-volume", "@DEFAULT_AUDIO_SINK@"]).output().ok()?;
        let v: f32 = String::from_utf8_lossy(&out.stdout).split_whitespace().nth(1)?.parse().ok()?;
        return Some((v * 100.0).round() as u32);
    }
    #[allow(unreachable_code)]
    None
}

// ---------------------------------------------------------- Wake-on-LAN

/// Wakes a sleeping computer (the Jellyfin PC) with a "magic packet".
#[tauri::command]
fn wake_on_lan(mac: String, host: Option<String>) -> Result<(), String> {
    let bytes: Vec<u8> = mac.split(|c| c == ':' || c == '-').filter_map(|h| u8::from_str_radix(h, 16).ok()).collect();
    if bytes.len() != 6 {
        return Err("That doesn't look like a network (MAC) address.".into());
    }
    let mut packet = vec![0xffu8; 6];
    for _ in 0..16 {
        packet.extend_from_slice(&bytes);
    }
    let sock = std::net::UdpSocket::bind("0.0.0.0:0").map_err(|e| e.to_string())?;
    sock.set_broadcast(true).map_err(|e| e.to_string())?;
    let mut targets = vec!["255.255.255.255".to_string()];
    // The PC's own subnet broadcast (x.y.z.255) too, for routers that drop the global one.
    if let Some(h) = host.as_deref() {
        if let Ok(ip) = h.parse::<std::net::Ipv4Addr>() {
            let o = ip.octets();
            targets.push(format!("{}.{}.{}.255", o[0], o[1], o[2]));
        }
    }
    for t in &targets {
        for port in [9, 7] {
            let _ = sock.send_to(&packet, (t.as_str(), port));
        }
    }
    log_line(&format!("Wake-on-LAN sent to {mac}"));
    Ok(())
}

/// The network (MAC) address of a computer on the home network, learnt
/// while it's awake, so it can be woken later.
#[tauri::command]
fn mac_for_host(host: String) -> Option<String> {
    use std::net::ToSocketAddrs;
    let ip = format!("{host}:80").to_socket_addrs().ok()?.find(|a| a.is_ipv4())?.ip().to_string();
    let arp = std::fs::read_to_string("/proc/net/arp").ok()?;
    arp.lines().skip(1).find_map(|l| {
        let f: Vec<&str> = l.split_whitespace().collect();
        (f.first() == Some(&ip.as_str()) && f.get(3).map(|m| *m != "00:00:00:00:00:00").unwrap_or(false)).then(|| f[3].to_string())
    })
}

// ---------------------------------------------------------- backups

/// Where backups can go: a folder in your home, and any USB drive plugged in.
#[tauri::command]
fn backup_targets() -> Vec<serde_json::Value> {
    let home = std::env::var("HOME").unwrap_or_default();
    let user = std::env::var("USER").unwrap_or_default();
    let mut out = vec![serde_json::json!({ "label": "Home folder", "path": format!("{home}/YousufOS-Backups"), "usb": false })];
    for root in [format!("/media/{user}"), format!("/run/media/{user}")] {
        if let Ok(rd) = std::fs::read_dir(&root) {
            for e in rd.flatten() {
                if e.path().is_dir() {
                    out.push(serde_json::json!({ "label": e.file_name().to_string_lossy(), "path": e.path().join("YousufOS-Backups").display().to_string(), "usb": true }));
                }
            }
        }
    }
    out
}
fn backup_dir_ok(path: &std::path::Path) -> bool {
    let p = path.display().to_string();
    backup_targets().iter().any(|t| t["path"].as_str().map(|b| p.starts_with(b)).unwrap_or(false))
}
#[tauri::command]
fn backup_write(dir: String, name: String, contents: String) -> Result<String, String> {
    let d = std::path::PathBuf::from(&dir);
    if !backup_dir_ok(&d) {
        return Err("Not a backup folder.".into());
    }
    std::fs::create_dir_all(&d).map_err(|e| e.to_string())?;
    let p = d.join(media::safe_name(&name));
    std::fs::write(&p, contents).map_err(|e| e.to_string())?;
    log_line(&format!("Backup saved: {}", p.display()));
    Ok(p.display().to_string())
}
#[tauri::command]
fn backup_list() -> Vec<serde_json::Value> {
    let mut out = Vec::new();
    for t in backup_targets() {
        let dir = t["path"].as_str().unwrap_or("").to_string();
        if let Ok(rd) = std::fs::read_dir(&dir) {
            for e in rd.flatten() {
                let n = e.file_name().to_string_lossy().to_string();
                if !n.ends_with(".json") {
                    continue;
                }
                let modified = e.metadata().ok().and_then(|m| m.modified().ok()).and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok()).map(|d| d.as_secs()).unwrap_or(0);
                out.push(serde_json::json!({ "name": n, "path": e.path().display().to_string(), "where": t["label"], "modified": modified }));
            }
        }
    }
    out.sort_by_key(|v| std::cmp::Reverse(v["modified"].as_u64().unwrap_or(0)));
    out
}
#[tauri::command]
fn backup_read(path: String) -> Result<String, String> {
    let p = std::path::PathBuf::from(&path);
    let uploads = admin::app_data_dir_static().join("uploads");
    if !(backup_dir_ok(&p) || p.starts_with(&uploads)) || !path.ends_with(".json") && !p.starts_with(&uploads) {
        return Err("Not a backup file.".into());
    }
    std::fs::read_to_string(&p).map_err(|e| e.to_string())
}

// ---------------------------------------------------------- updates
// New versions are GitHub releases (a private repository: a read-only token
// lets the TV see them). The .deb is checked against the release's
// SHA256SUMS before it's installed; installing asks for the password.

fn gh(token: &str, url: &str, accept: &str) -> reqwest::RequestBuilder {
    let mut r = http().get(url).header("Accept", accept).header("X-GitHub-Api-Version", "2022-11-28");
    if !token.is_empty() {
        r = r.header("Authorization", format!("Bearer {token}"));
    }
    r
}

#[tauri::command]
async fn update_check(repo: String, token: String) -> Result<serde_json::Value, String> {
    if !repo.contains('/') {
        return Err("Set the GitHub repository (owner/name) first.".into());
    }
    let url = format!("https://api.github.com/repos/{repo}/releases/latest");
    let res = gh(&token, &url, "application/vnd.github+json")
        .send()
        .await
        .map_err(|_| "Couldn't reach GitHub. Check the internet connection.".to_string())?;
    match res.status().as_u16() {
        200 => {}
        401 => return Err("GitHub says the token is wrong or expired. Make a new one and save it again.".into()),
        403 => return Err(format!("GitHub refused the token for {repo}. It needs Contents: Read-only on that repository.")),
        404 if token.is_empty() => return Err(format!("{repo} is private: save a GitHub token to check for updates.")),
        404 => return Err(format!("The token can't see {repo}. When making it, choose that repository under Repository access and give it Contents: Read-only.")),
        s => return Err(format!("GitHub answered {s}")),
    }
    let v: serde_json::Value = res.json().await.map_err(|e| e.to_string())?;
    let assets = v["assets"].as_array().cloned().unwrap_or_default();
    let pick = |pred: &dyn Fn(&str) -> bool| assets.iter().find(|a| pred(a["name"].as_str().unwrap_or(""))).cloned();
    let deb = pick(&|n| n.ends_with("_amd64.deb"));
    let apk = pick(&|n| n.to_ascii_lowercase().ends_with(".apk"));
    let exe = pick(&|n| n.to_ascii_lowercase().ends_with("-setup.exe"));
    let sums = pick(&|n| n.eq_ignore_ascii_case("SHA256SUMS") || n.ends_with(".sha256"));
    Ok(serde_json::json!({
        "version": v["tag_name"].as_str().unwrap_or("").trim_start_matches('v'),
        "name": v["name"], "notes": v["body"], "published": v["published_at"],
        "deb": deb.as_ref().map(|a| serde_json::json!({ "url": a["url"], "name": a["name"], "size": a["size"] })),
        "apk": apk.as_ref().map(|a| serde_json::json!({ "url": a["url"], "name": a["name"], "size": a["size"] })),
        "exe": exe.as_ref().map(|a| serde_json::json!({ "url": a["url"], "name": a["name"], "size": a["size"] })),
        "sums": sums.as_ref().map(|a| a["url"].clone()),
    }))
}

/// Downloads a big file to `part`, however long it takes: there's no limit on
/// the whole download, only on silence (30 s). When the connection drops it
/// carries on from where it stopped, also after YousufOS was closed.
async fn download_file(token: &str, url: &str, part: &std::path::Path, progress: impl Fn(u64, u64)) -> Result<(), String> {
    use std::io::Write;
    let client = reqwest::Client::builder()
        .user_agent("YousufOS")
        .connect_timeout(Duration::from_secs(20))
        .read_timeout(Duration::from_secs(30))
        .build()
        .map_err(|e| e.to_string())?;
    let mut fails = 0;
    let mut error = String::new();
    // Gives up after 8 tries in a row that brought nothing.
    while fails < 8 {
        if fails > 0 {
            let wait = Duration::from_secs((2 * fails).min(15));
            let _ = tauri::async_runtime::spawn_blocking(move || std::thread::sleep(wait)).await;
        }
        let have = std::fs::metadata(part).map(|m| m.len()).unwrap_or(0);
        let mut req = client.get(url).header("Accept", "application/octet-stream").header("Accept-Encoding", "identity");
        if !token.is_empty() {
            req = req.header("Authorization", format!("Bearer {token}"));
        }
        if have > 0 {
            req = req.header("Range", format!("bytes={have}-"));
        }
        let mut res = match req.send().await {
            Ok(r) => r,
            Err(e) => {
                error = e.to_string();
                fails += 1;
                continue;
            }
        };
        let status = res.status().as_u16();
        if status == 416 {
            // Nothing left after what's here: complete if the size matches, else start over.
            let size = res.headers().get("content-range").and_then(|v| v.to_str().ok()).and_then(|v| v.rsplit('/').next()).and_then(|v| v.parse::<u64>().ok());
            if size == Some(have) {
                return Ok(());
            }
            let _ = std::fs::remove_file(part);
            fails += 1;
            continue;
        }
        if !res.status().is_success() {
            error = format!("HTTP {status}");
            if status < 500 && status != 429 && status != 408 {
                break;
            }
            fails += 1;
            continue;
        }
        let resumed = status == 206;
        let mut done = if resumed { have } else { 0 };
        let total = res.content_length().map(|l| l + done).unwrap_or(0);
        let mut file = std::fs::OpenOptions::new().create(true).write(true).append(resumed).truncate(!resumed).open(part).map_err(|e| e.to_string())?;
        let start = done;
        let mut last = std::time::Instant::now();
        progress(done, total);
        loop {
            match res.chunk().await {
                Ok(Some(chunk)) => {
                    file.write_all(&chunk).map_err(|e| format!("Couldn't save the update: {e}"))?;
                    done += chunk.len() as u64;
                    if last.elapsed() > Duration::from_millis(500) {
                        last = std::time::Instant::now();
                        progress(done, total);
                    }
                }
                Ok(None) => {
                    if total == 0 || done >= total {
                        progress(done, total);
                        return Ok(());
                    }
                    error = "the connection closed early".into();
                    break;
                }
                Err(e) => {
                    error = e.to_string();
                    break;
                }
            }
        }
        fails = if done > start { 1 } else { fails + 1 };
    }
    Err(format!("The download didn't finish ({error}). Try again: it carries on from where it stopped."))
}

#[tauri::command]
async fn update_download(app: AppHandle, token: String, deb_url: String, deb_name: String, sums_url: Option<String>) -> Result<String, String> {
    let dir = admin::app_data_dir(&app).join("updates");
    std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let path = dir.join(media::safe_name(&deb_name));
    // One download at a time (the automatic update and the Settings button).
    static BUSY: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
    struct Free;
    impl Drop for Free {
        fn drop(&mut self) {
            BUSY.store(false, std::sync::atomic::Ordering::SeqCst);
        }
    }
    if BUSY.swap(true, std::sync::atomic::Ordering::SeqCst) {
        return Err("The update is already downloading.".into());
    }
    let _free = Free;
    let want = match sums_url {
        Some(su) => {
            let sums = gh(&token, &su, "application/octet-stream").send().await.map_err(|e| e.to_string())?.text().await.map_err(|e| e.to_string())?;
            let line = sums.lines().find(|l| l.trim_end().ends_with(&deb_name)).and_then(|l| l.split_whitespace().next().map(str::to_lowercase));
            Some(line.ok_or("The release has no checksum for this file.")?)
        }
        None => None,
    };
    let part = dir.join(format!("{}.part", media::safe_name(&deb_name)));
    // Old updates only take up space (a half-finished download of this one is continued).
    if let Ok(rd) = std::fs::read_dir(&dir) {
        for f in rd.flatten() {
            if f.path() != part {
                let _ = std::fs::remove_file(f.path());
            }
        }
    }
    download_file(&token, &deb_url, &part, |done, total| {
        let _ = app.emit("update-progress", serde_json::json!({ "done": done, "total": total }));
    })
    .await?;
    if let Some(want) = want {
        let p = part.clone();
        let got = tauri::async_runtime::spawn_blocking(move || sha256_file(&p)).await.map_err(|e| e.to_string())?.map_err(|e| e.to_string())?;
        if got != want {
            let _ = std::fs::remove_file(&part);
            return Err("The download is damaged (checksum doesn't match). Nothing was installed.".into());
        }
    }
    std::fs::rename(&part, &path).map_err(|e| e.to_string())?;
    log_line(&format!("Update downloaded: {deb_name}"));
    Ok(path.display().to_string())
}

/// Installs a downloaded / uploaded YousufOS package (asks for the password
/// on the TV), then restarts the launcher.
#[tauri::command]
async fn update_install(app: AppHandle, path: String) -> Result<(), String> {
    let p = std::path::PathBuf::from(&path);
    let allowed = admin::app_data_dir(&app);
    // Windows: the YousufOS installer, silently, then YousufOS opens again.
    #[cfg(target_os = "windows")]
    {
        let name = p.file_name().map(|n| n.to_string_lossy().to_ascii_lowercase()).unwrap_or_default();
        if !p.starts_with(&allowed) || !name.starts_with("yousufos") || !name.ends_with("-setup.exe") {
            return Err("Only a YousufOS installer YousufOS downloaded can be installed.".into());
        }
        let me = std::env::current_exe().map_err(|e| e.to_string())?;
        log_line("Installing update…");
        use std::os::windows::process::CommandExt;
        // cmd's own quoting (Rust's argument quoting is for programs, not cmd).
        Command::new("cmd")
            .raw_arg(format!("/C start \"\" /wait \"{}\" /S && start \"\" \"{}\"", p.display(), me.display()))
            .creation_flags(0x0800_0000) // no console window
            .spawn()
            .map_err(|e| e.to_string())?;
        app.exit(0);
        return Ok(());
    }
    if !p.starts_with(&allowed) || !path.ends_with(".deb") {
        return Err("Only a package YousufOS downloaded or received can be installed.".into());
    }
    // It must be YousufOS itself.
    let pkg = Command::new("dpkg-deb").args(["-f", &path, "Package"]).output().map_err(|e| e.to_string())?;
    let name = String::from_utf8_lossy(&pkg.stdout).trim().to_string();
    if name != "yousuf-os" {
        return Err(format!("This package is \"{name}\", not YousufOS."));
    }
    log_line("Installing update…");
    let st = Command::new("pkexec")
        .args(["apt-get", "install", "-y", "--allow-downgrades", &path])
        .status()
        .map_err(|e| e.to_string())?;
    if !st.success() {
        return Err("The update wasn't installed (password not given, or apt failed).".into());
    }
    log_line("Update installed; restarting");
    app.restart();
}

// Small SHA-256 (no extra crate).
#[cfg(test)]
fn sha256_hex(data: &[u8]) -> String {
    sha256_read(data).unwrap()
}
fn sha256_file(path: &std::path::Path) -> std::io::Result<String> {
    sha256_read(std::io::BufReader::with_capacity(1 << 16, std::fs::File::open(path)?))
}
fn sha256_read(mut data: impl std::io::Read) -> std::io::Result<String> {
    const K: [u32; 64] = [
        0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5, 0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208,
        0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
    ];
    let mut h: [u32; 8] = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];
    let mut len = 0u64;
    let mut tail: Vec<u8> = Vec::new(); // the padded end, once the data runs out
    let mut ended = false;
    loop {
        let mut chunk = [0u8; 64];
        if !ended {
            let mut n = 0;
            while n < 64 {
                match data.read(&mut chunk[n..])? {
                    0 => break,
                    k => n += k,
                }
            }
            len += n as u64;
            if n < 64 {
                ended = true;
                tail = chunk[..n].to_vec();
                tail.push(0x80);
                while tail.len() % 64 != 56 {
                    tail.push(0);
                }
                tail.extend_from_slice(&len.wrapping_mul(8).to_be_bytes());
            }
        }
        if ended {
            if tail.is_empty() {
                break;
            }
            chunk.copy_from_slice(&tail[..64]);
            tail.drain(..64);
        }
        let mut w = [0u32; 64];
        for i in 0..16 {
            w[i] = u32::from_be_bytes([chunk[i * 4], chunk[i * 4 + 1], chunk[i * 4 + 2], chunk[i * 4 + 3]]);
        }
        for i in 16..64 {
            let s0 = w[i - 15].rotate_right(7) ^ w[i - 15].rotate_right(18) ^ (w[i - 15] >> 3);
            let s1 = w[i - 2].rotate_right(17) ^ w[i - 2].rotate_right(19) ^ (w[i - 2] >> 10);
            w[i] = w[i - 16].wrapping_add(s0).wrapping_add(w[i - 7]).wrapping_add(s1);
        }
        let mut v = h;
        for i in 0..64 {
            let s1 = v[4].rotate_right(6) ^ v[4].rotate_right(11) ^ v[4].rotate_right(25);
            let ch = (v[4] & v[5]) ^ (!v[4] & v[6]);
            let t1 = v[7].wrapping_add(s1).wrapping_add(ch).wrapping_add(K[i]).wrapping_add(w[i]);
            let s0 = v[0].rotate_right(2) ^ v[0].rotate_right(13) ^ v[0].rotate_right(22);
            let maj = (v[0] & v[1]) ^ (v[0] & v[2]) ^ (v[1] & v[2]);
            let t2 = s0.wrapping_add(maj);
            v = [t1.wrapping_add(t2), v[0], v[1], v[2], v[3].wrapping_add(t1), v[4], v[5], v[6]];
        }
        for i in 0..8 {
            h[i] = h[i].wrapping_add(v[i]);
        }
    }
    Ok(h.iter().map(|x| format!("{x:08x}")).collect())
}

#[cfg(test)]
mod tests {
    #[test]
    fn sha256_known() {
        assert_eq!(super::sha256_hex(b"abc"), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assert_eq!(super::sha256_hex(b""), "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        // Around the block size, where padding goes wrong.
        assert_eq!(super::sha256_hex(&[b'a'; 64]), "ffe054fe7ae0cb6dc65c3af9b61d5209f439851db43d0ba5997337df154668eb");
    }

    // A server that hangs up every 300 kB: the download must resume and end up whole.
    #[test]
    fn download_resumes() {
        use std::io::{Read, Write};
        let data: Vec<u8> = (0..1_000_000u32).map(|i| (i * 7 % 251) as u8).collect();
        let srv = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let url = format!("http://{}/f", srv.local_addr().unwrap());
        let d = data.clone();
        std::thread::spawn(move || {
            for c in srv.incoming() {
                let mut c = c.unwrap();
                let mut b = [0u8; 4096];
                let n = c.read(&mut b).unwrap();
                let req = String::from_utf8_lossy(&b[..n]).to_lowercase();
                let from: usize = req.split("bytes=").nth(1).and_then(|x| x.split('-').next()).and_then(|x| x.parse().ok()).unwrap_or(0);
                let code = if from > 0 { "206 Partial Content" } else { "200 OK" };
                let _ = write!(c, "HTTP/1.1 {code}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n", d.len() - from);
                let _ = c.write_all(&d[from..(from + 300_000).min(d.len())]);
            }
        });
        let part = std::env::temp_dir().join(format!("yos-dl-{}.part", std::process::id()));
        let _ = std::fs::remove_file(&part);
        tauri::async_runtime::block_on(super::download_file("", &url, &part, |_, _| {})).unwrap();
        assert!(std::fs::read(&part).unwrap() == data);
        let _ = std::fs::remove_file(&part);
    }

    // The real thing, on request: YOS_URL=… YOS_SHA=… cargo test real_download -- --ignored
    #[test]
    #[ignore]
    fn real_download() {
        let part = std::env::temp_dir().join("yos-real.part");
        tauri::async_runtime::block_on(super::download_file("", &std::env::var("YOS_URL").unwrap(), &part, |_, _| {})).unwrap();
        assert_eq!(super::sha256_file(&part).unwrap(), std::env::var("YOS_SHA").unwrap());
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    // Its window can be away for hours while Falcon Mode is in front: the Adhan's clock mustn't fall asleep with it.
    #[cfg(windows)]
    std::env::set_var("WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS", "--disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows");
    let builder = tauri::Builder::default();
    // Running `yousufos` again (e.g. bound to the remote's Home key in
    // GNOME Settings > Keyboard) brings you back to the launcher.
    #[cfg(desktop)]
    let builder = builder
        .plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| go_home(app)))
        .plugin(tauri_plugin_autostart::init(
            tauri_plugin_autostart::MacosLauncher::LaunchAgent,
            None,
        ));
    let builder = builder
        .manage(Running::default())
        .manage(ChromeLink::default())
        .manage(AdhanHolder::default())
        .manage(Current::default())
        .manage(player::Player::default());
    #[cfg(desktop)]
    let builder = builder.manage(nest::Nest::default());
    builder
        .register_asynchronous_uri_scheme_protocol("iptv", |_ctx, request, responder| {
            let range = request.headers().get("range").and_then(|v| v.to_str().ok()).map(String::from);
            iptv_relay(request.uri().clone(), range, responder)
        })
        .setup(|app| {
            share::clean(&admin::app_data_dir(app.handle()));
            // Falcon Mode on a TV is all Kotlin (nest/Host.kt): no web view then.
            #[cfg(target_os = "android")]
            if !config_path(app.handle())?.with_file_name("falcon.on").exists() {
                tauri::WebviewWindowBuilder::from_config(app.handle(), &app.config().app.windows[0])?.build()?;
            }
            #[cfg(target_os = "linux")]
            enable_gpu(app.handle());
            #[cfg(desktop)]
            nest::begin(app.handle());
            gamepad::spawn(app.handle().clone());
            gamepad::self_test(app.handle().clone());
            #[cfg(desktop)]
            {
                use tauri_plugin_global_shortcut::{Builder, ShortcutState};
                let shortcuts = home_shortcuts(app.handle());
                app.handle().plugin(
                    Builder::new()
                        .with_handler(|app, _shortcut, event| {
                            if event.state() == ShortcutState::Pressed {
                                go_home(app);
                            }
                        })
                        .build(),
                )?;
                use tauri_plugin_global_shortcut::GlobalShortcutExt;
                for s in shortcuts {
                    // Global shortcuts need X11; on Wayland use the
                    // single-instance route described above instead.
                    if let Err(e) = app.global_shortcut().register(s.as_str()) {
                        eprintln!("[yousufos] could not register shortcut {s}: {e}");
                    }
                }
            }
            Ok(())
        })
        .on_window_event(|window, event| {
            if let tauri::WindowEvent::Destroyed = event {
                if window.label() == "main" {
                    stop_running(&window.app_handle().state::<Running>());
                    player::stop(window.app_handle());
                    #[cfg(desktop)]
                    nest::stop(window.app_handle());
                }
            }
        })
        .invoke_handler(tauri::generate_handler![
            set_stream_proxy,
            launch_app,
            close_app,
            fetch_text,
            http_request,
            load_config,
            save_config,
            list_images,
            expand_path,
            read_media,
            adhan_begin,
            adhan_end,
            system_action,
            change_volume,
            player::play_external,
            player::player_command,
            player::play_media,
            app_log,
            wake_on_lan,
            mac_for_host,
            backup_targets,
            backup_write,
            backup_list,
            backup_read,
            update_check,
            update_download,
            update_install,
            admin::admin_configure,
            admin::admin_reply,
            admin::admin_info,
            #[cfg(desktop)]
            nest::nest_ok,
            #[cfg(desktop)]
            nest::nest_there,
            #[cfg(desktop)]
            nest::nest_restart,
            #[cfg(desktop)]
            nest::nest_send,
            game::game_open,
            game::game_push,
            game::game_players,
            game::game_role, game::game_swap, game::game_remove, game::game_screen, game::game_live, game::game_close,
            share::share_info,
            share::share_stop,
            reports::report_add,
            reports::report_send,
            media::media_jobs,
            media::record_start,
            media::job_stop,
            media::jobs_clear,
            media::download_start,
            media::media_files,
            media::media_delete,
            media::media_write_json,
            media::media_read_json,
            media::pip_start,
            media::pip_stop,
            media::pip_running,
            media::jf_socket_open,
            media::jf_socket_send,
            media::jf_socket_close,
            cameras::camera_snapshot,
            quran::quran_dir,
            quran::quran_text_save,
            quran::quran_text_read,
            quran::quran_text_delete,
            quran::quran_status,
            quran::quran_audio_have,
            quran::quran_audio_get,
            quran::quran_audio_cancel,
            quran::quran_audio_delete,
        ])
        .run(tauri::generate_context!())
        .expect("error while running YousufOS");
}
