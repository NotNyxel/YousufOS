//! Falcon Mode on a computer (Settings -> Experimental): the version without a web engine is a
//! program of its own (desktop/), in front of this one while one of its pages is
//! shown. They talk in lines of JSON; this passes them on to lib/nest.js.
use crate::admin::app_data_dir;
use serde_json::{json, Value};
use std::{
    io::{BufRead, BufReader, Write},
    path::PathBuf,
    process::{Child, ChildStdin, Command, Stdio},
    sync::{atomic::{AtomicBool, Ordering}, Mutex},
    time::Duration,
};
use tauri::{AppHandle, Emitter, Manager};

#[derive(Default)]
pub struct Nest {
    to: Mutex<Option<(Child, ChildStdin)>>,
    /// It's in front, and gets the controller's buttons.
    front: AtomicBool,
    /// The web version listens; what it was asked for before it did.
    ready: AtomicBool,
    later: Mutex<Vec<(String, Value)>>,
}

fn tries(app: &AppHandle) -> PathBuf {
    app_data_dir(app).join("nest-tries")
}
fn tried(app: &AppHandle) -> u32 {
    std::fs::read_to_string(tries(app)).ok().and_then(|s| s.trim().parse().ok()).unwrap_or(0)
}
fn program() -> Option<PathBuf> {
    let p = std::env::current_exe().ok()?.with_file_name(if cfg!(windows) { "yousufos-rust.exe" } else { "yousufos-rust" });
    p.exists().then_some(p)
}

/// It stopped twice by itself: it isn't used until it's switched on again. Also false where it isn't there at all.
#[tauri::command]
pub fn nest_ok(app: AppHandle) -> bool {
    program().is_some() && tried(&app) < 2
}
#[tauri::command]
pub fn nest_there() -> bool {
    program().is_some()
}
/// Falcon Mode was switched on or off: everything starts again, in the version that was chosen.
#[tauri::command]
pub fn nest_restart(app: AppHandle) {
    let _ = std::fs::remove_file(tries(&app));
    stop(&app);
    app.request_restart();
}
/// Home was asked for and it's in front: it stays there, and gets the keys.
pub fn raise(app: &AppHandle) -> bool {
    app.state::<Nest>().front.load(Ordering::Relaxed) && write(app, &json!({ "raise": true }))
}
/// A window instead of the whole screen, or back. False: the web version's window is the one to change.
pub fn window(app: &AppHandle, windowed: bool) -> bool {
    app.state::<Nest>().front.load(Ordering::Relaxed) && write(app, &json!({ "window": windowed }))
}
/// Only one YousufOS window at a time (Alt+Tab, the taskbar): the web version's is only there while it's needed.
fn web(app: &AppHandle, on: bool) {
    if let Some(w) = app.get_webview_window("main") {
        if on {
            crate::fit(&w);
        }
        let _ = if on { w.show() } else { w.hide() };
    }
}
/// Something for it: {show: {page, menu}}, {hide: ms}, {settings}, {photo}.
#[tauri::command]
pub fn nest_send(app: AppHandle, line: Value) {
    if line.get("ready").is_some() {
        let s = app.state::<Nest>();
        s.ready.store(true, Ordering::Relaxed);
        for (k, v) in s.later.lock().unwrap().drain(..) {
            let _ = app.emit(&k, v);
        }
        return;
    }
    let show = line.get("show").is_some();
    if show && !start(&app) {
        return;
    }
    #[cfg(windows)]
    if let (true, Some((c, _))) = (show, app.state::<Nest>().to.lock().unwrap().as_ref()) {
        front_for(c.id());
    }
    if show || line.get("hide").is_some() {
        app.state::<Nest>().front.store(show, Ordering::Relaxed);
    }
    write(&app, &line);
}
fn write(app: &AppHandle, line: &Value) -> bool {
    let s = app.state::<Nest>();
    let mut to = s.to.lock().unwrap();
    to.as_mut().is_some_and(|(_, i)| writeln!(i, "{line}").and_then(|_| i.flush()).is_ok())
}
/// A button of the controller. False: it isn't in front.
pub fn key(app: &AppHandle, name: &str) -> bool {
    app.state::<Nest>().front.load(Ordering::Relaxed) && write(app, &json!({ "key": name }))
}
pub fn stop(app: &AppHandle) {
    if let Some((mut c, i)) = app.state::<Nest>().to.lock().unwrap().take() {
        drop(i);
        let _ = c.kill();
        let _ = c.wait();
        let _ = std::fs::remove_file(tries(app)); // (Closed: it didn't stop by itself.)
    }
}

/// The program, with where it finds its things.
fn ours(app: &AppHandle) -> Option<Command> {
    let mut cmd = Command::new(program()?);
    cmd.arg("--res").arg(app.path().resource_dir().unwrap_or_default().join("nest")).arg("--data").arg(app_data_dir(app).join("nest")).arg("--keep").arg(app.path().app_data_dir().unwrap_or_else(|_| app_data_dir(app))).stdin(Stdio::piped()).stdout(Stdio::piped());
    Some(cmd)
}
/// Only its player, for the web version: mpv's library is in it, so nothing has to be installed.
/// What it changes in the settings (a favourite, the channel watched last) is passed on.
pub fn watch(app: &AppHandle, conf: PathBuf, line: &Value) -> Result<(Child, ChildStdin), String> {
    let mut cmd = ours(app).ok_or("There's no player on this computer.")?;
    let mut c = cmd.arg("--watch").arg("yes").arg("--conf").arg(conf).spawn().map_err(|e| e.to_string())?;
    let (Some(mut i), Some(o)) = (c.stdin.take(), c.stdout.take()) else { return Err("There's no player on this computer.".into()) };
    front_for(c.id());
    writeln!(i, "{line}").and_then(|_| i.flush()).map_err(|e| e.to_string())?;
    let a = app.clone();
    std::thread::spawn(move || {
        for l in BufReader::new(o).lines().map_while(Result::ok) {
            if let Some(v) = serde_json::from_str::<Value>(&l).ok().and_then(|mut v| v.get_mut("nest-set").map(Value::take)) {
                let _ = a.emit("nest-set", v);
            }
        }
    });
    Ok((c, i))
}
/// Only who's in front may put another one there.
fn front_for(_id: u32) {
    #[cfg(windows)]
    {
        #[link(name = "user32")]
        extern "system" {
            fn AllowSetForegroundWindow(id: u32) -> i32;
        }
        unsafe { AllowSetForegroundWindow(_id) };
    }
}

fn start(app: &AppHandle) -> bool {
    let s = app.state::<Nest>();
    let mut to = s.to.lock().unwrap();
    if to.is_some() {
        return true;
    }
    let n = tried(app);
    let Some(mut cmd) = ours(app).filter(|_| n < 2) else { return false };
    let Ok(mut c) = cmd.spawn() else { return false };
    let (Some(i), Some(o)) = (c.stdin.take(), c.stdout.take()) else { return false };
    let _ = std::fs::write(tries(app), (n + 1).to_string());
    *to = Some((c, i));
    drop(to);
    let a = app.clone();
    std::thread::spawn(move || {
        // It got through its first half minute: all is well.
        std::thread::sleep(Duration::from_secs(30));
        if a.state::<Nest>().to.lock().unwrap().is_some() {
            let _ = std::fs::remove_file(tries(&a));
        }
    });
    let a = app.clone();
    std::thread::spawn(move || {
        for l in BufReader::new(o).lines().map_while(Result::ok) {
            let Ok(Value::Object(v)) = serde_json::from_str(&l) else { continue };
            for (k, v) in v {
                match k.as_str() {
                    // It's in front now; it's about to go, and what's behind it has to be there already.
                    "nest-shown" => {
                        if a.state::<Nest>().front.load(Ordering::Relaxed) {
                            web(&a, false);
                        }
                    }
                    "nest-hiding" => web(&a, true),
                    "nest-hidden" => {
                        if let Some(w) = a.get_webview_window("main") {
                            let _ = w.set_focus();
                        }
                    }
                    "nest-close" => {
                        if let Some(w) = a.get_webview_window("main") {
                            let _ = w.close();
                        }
                    }
                    "nest-key" => {
                        let _ = a.emit("gamepad-key", v);
                    }
                    k @ ("nest-go" | "nest-set" | "nest-do" | "nest-section" | "nest-video") if !a.state::<Nest>().ready.load(Ordering::Relaxed) => a.state::<Nest>().later.lock().unwrap().push((k.into(), v)),
                    k => {
                        let _ = a.emit(k, v);
                    }
                }
            }
        }
        // Gone, without being asked: the web version goes on by itself.
        let s = a.state::<Nest>();
        s.front.store(false, Ordering::Relaxed);
        let was = s.to.lock().unwrap().take();
        if let Some((mut c, _)) = was {
            let _ = c.wait();
            web(&a, true);
            let _ = a.emit("nest-gone", ());
        }
    });
    true
}

/// At once when the settings say so: before the web version is even there.
pub fn begin(app: &AppHandle) {
    let Some(q) = crate::read_config_value(app) else { return };
    let layout = q["layout"].as_str().unwrap_or("classic");
    let off = |k: &str| q[k]["active"] != true;
    // (Continue watching from Jellyfin, a pet or the drawn sky on the home screen: still the web version's.)
    let film = matches!(layout, "classic" | "cinema" | "discover") && !q["jellyfin"]["auth"].is_null() && q["jellyfin"]["homeRow"] != false && q["jellyfin"]["native"] != false;
    let more = q["fun"]["sky"] == true || !matches!(q["fun"]["pet"].as_str(), None | Some("" | "off"));
    if (q["experimental"]["falcon"] == true || (q["experimental"]["falcon"].is_null() && q["experimental"]["nest"] == true)) && off("kids") && off("simple") && q["setup"]["done"] != false && !film && !more && start(app) {
        write(app, &json!({ "settings": q }));
        app.state::<Nest>().front.store(true, Ordering::Relaxed);
        write(app, &json!({ "show": { "page": "home", "menu": false } }));
    }
}
