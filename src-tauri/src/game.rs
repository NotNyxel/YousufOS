//! Games on the TV with phones as the controllers. While a game is open on the
//! TV, a second small web server (port 8687) serves one page to the phones on
//! the home network. It knows nothing but the game: no settings, no remote, no
//! files, so visitors can play without being paired with the TV.
//!
//! A phone joins with the four numbers on the TV (they're in the QR code) and
//! gets a key. The launcher runs the game; this only passes on what the TV
//! shows on each phone and what the players press.

use std::{
    collections::HashMap,
    io::Read,
    sync::{Arc, Condvar, Mutex, OnceLock},
    thread,
    time::{Duration, Instant},
};

use serde_json::{json, Value};

pub const PORT: u16 = 8687;
/// Everyone who comes can join; this is only so a program can't fill the TV's memory.
const MOST: usize = 120;
const COLORS: usize = 16;

const PAGE: &str = include_str!("../play/index.html");
const JS: &str = concat!(include_str!("../play/ink.js"), "\n", include_str!("../play/live.js"), "\n", include_str!("../play/screen.js"), "\n", include_str!("../play/play.js"));
const CSS: &str = concat!(include_str!("../../src/party/dice.css"), "\n", include_str!("../play/play.css"));
const LATIN: &[u8] = include_bytes!("../gen/android/app/src/main/assets/fonts/manrope.ttf");
const ARABIC: &[u8] = include_bytes!("../gen/android/app/src/main/assets/fonts/kufi.ttf");
const ICON: &[u8] = include_bytes!("../icons/128x128@2x.png");

type Emit = Arc<dyn Fn(Value) + Send + Sync>;

struct Player {
    id: String,
    key: String,
    name: String,
    face: String,
    color: usize,
    seen: Instant,
    /// The phone itself (a number it keeps), so joining again is never a second player.
    device: String,
    /// Only looking on.
    watch: bool,
    /// When it last asked for the TV's picture.
    looks: Option<Instant>,
    /// The last press taken from it: what arrives twice counts once.
    last: u64,
    /// How many of its requests are waiting for news right now.
    waiting: usize,
    /// Presses allowed at this moment (refills with time).
    left: f32,
    filled: Instant,
}

struct Game {
    code: String,
    players: Vec<Player>,
    version: u64,
    shared: Value,
    each: HashMap<String, Value>,
    wrong: Vec<Instant>,
    /// What the TV shows, for phones that show it too: a version, the page, its styles.
    screen: (u64, String),
    css: String,
    /// Phones that were sent away.
    away: Vec<(String, Instant)>,
}

struct Open {
    server: Arc<tiny_http::Server>,
    game: Arc<(Mutex<Game>, Condvar)>,
}

fn open() -> &'static Mutex<Option<Open>> {
    static O: OnceLock<Mutex<Option<Open>>> = OnceLock::new();
    O.get_or_init(|| Mutex::new(None))
}

/// The same numbers all evening: closing the games and opening them again
/// doesn't send everyone back to the QR code.
fn code_now() -> String {
    static C: Mutex<Option<(String, Instant)>> = Mutex::new(None);
    let mut c = C.lock().unwrap();
    match c.as_mut() {
        Some((code, at)) if at.elapsed() < Duration::from_secs(4 * 3600) => {
            *at = Instant::now();
            code.clone()
        }
        _ => {
            let code = new_code();
            *c = Some((code.clone(), Instant::now()));
            code
        }
    }
}

/// The TV's clock, for the phones to set theirs by.
fn clock() -> u64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(0)
}

fn new_code() -> String {
    let n = u32::from_str_radix(&crate::admin::random_hex(4), 16).unwrap_or(4321);
    format!("{}", 1000 + n % 9000)
}

/// Small answers leave at once instead of waiting to be sent together (that costs
/// up to 40 ms each): connections take this over from the door they come in by.
fn listen(port: u16) -> Result<tiny_http::Server, String> {
    use socket2::{Domain, Protocol, Socket, Type};
    let s = Socket::new(Domain::IPV4, Type::STREAM, Some(Protocol::TCP)).map_err(|e| e.to_string())?;
    let _ = s.set_tcp_nodelay(true);
    #[cfg(not(windows))]
    let _ = s.set_reuse_address(true);
    let at: std::net::SocketAddr = ([0, 0, 0, 0], port).into();
    s.bind(&at.into()).and_then(|_| s.listen(128)).map_err(|e| e.to_string())?;
    let l: std::net::TcpListener = s.into();
    tiny_http::Server::from_listener(l, None).map_err(|e| e.to_string())
}

/// What moves right now (where everyone is on the pitch, the lines being drawn):
/// sent to every phone the moment the TV says it, over a connection that stays open.
#[derive(Default)]
struct Live {
    /// A new game or round: what came before doesn't count any more.
    round: u64,
    /// Only the newest one matters.
    frame: (u64, String),
    /// All of these, in order.
    log: Vec<String>,
    open: usize,
}
fn live() -> &'static (Mutex<Live>, Condvar) {
    static L: OnceLock<(Mutex<Live>, Condvar)> = OnceLock::new();
    L.get_or_init(Default::default)
}
#[tauri::command]
pub fn game_live(frame: Option<String>, log: Option<String>, reset: Option<bool>) {
    let mut l = live().0.lock().unwrap();
    if reset.unwrap_or(false) {
        l.round += 1;
        l.log.clear();
        l.frame = (l.frame.0 + 1, String::new());
    }
    if let Some(f) = frame {
        l.frame = (l.frame.0 + 1, f);
    }
    if let Some(x) = log {
        if l.log.len() < 20_000 {
            l.log.push(x);
        }
    }
    live().1.notify_all();
}
/// Keeps writing to one phone until it's gone.
fn stream(req: tiny_http::Request, key: String, game: &(Mutex<Game>, Condvar)) {
    use std::io::Write;
    {
        let mut l = live().0.lock().unwrap();
        if l.open >= MOST + 20 {
            return reply(req, 429, json!({ "error": "wait" }));
        }
        l.open += 1;
    }
    let mut w = req.into_writer();
    // Some browsers hold back the first bit of an answer: something to fill it.
    let mut out = format!("HTTP/1.1 200 OK\r\nContent-Type: application/x-ndjson\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n{}\n", " ".repeat(2048));
    let (mut round, mut frame, mut at) = (0u64, 0u64, 0usize);
    let mut first = true;
    while w.write_all(out.as_bytes()).and_then(|_| w.flush()).is_ok() {
        out.clear();
        let mut l = live().0.lock().unwrap();
        if !first && l.round == round && l.frame.0 == frame && l.log.len() == at {
            l = live().1.wait_timeout(l, Duration::from_secs(4)).unwrap().0;
        }
        if first || l.round != round {
            (round, at, first) = (l.round, 0, false);
            out.push_str("N\n");
        }
        for x in &l.log[at..] {
            out.push('L');
            out.push_str(x);
            out.push('\n');
        }
        at = l.log.len();
        if l.frame.0 != frame {
            frame = l.frame.0;
            if !l.frame.1.is_empty() {
                out.push('F');
                out.push_str(&l.frame.1);
                out.push('\n');
            }
        }
        drop(l);
        if out.is_empty() {
            // Quiet: is it still there, and still one of ours?
            out.push('\n');
            if !game.0.lock().unwrap().players.iter().any(|p| p.key == key) {
                break;
            }
        }
    }
    live().0.lock().unwrap().open -= 1;
}

fn start(port: u16, emit: Emit) -> Result<Open, String> {
    // Opened again right after closing, the port can still be on its way out.
    let mut tries = 0;
    let server = loop {
        match listen(port) {
            Ok(s) => break Arc::new(s),
            Err(e) if tries >= 15 => return Err(format!("port {port}: {e}")),
            Err(_) => thread::sleep(Duration::from_millis(150)),
        }
        tries += 1;
    };
    let game = Arc::new((Mutex::new(Game { code: code_now(), players: Vec::new(), version: 1, shared: json!({ "view": "lobby" }), each: HashMap::new(), wrong: Vec::new(), screen: (1, String::new()), css: String::new(), away: Vec::new() }), Condvar::new()));
    let (s, g) = (server.clone(), game.clone());
    thread::spawn(move || {
        for req in s.incoming_requests() {
            let (g, emit) = (g.clone(), emit.clone());
            thread::spawn(move || handle(req, &g, &emit));
        }
    });
    Ok(Open { server, game })
}

// ------------------------------------------------------------- commands

/// Opens the door for phones (or gives the code again when it's open).
#[tauri::command(async)]
pub fn game_open(app: tauri::AppHandle) -> Result<Value, String> {
    use tauri::Emitter;
    let mut o = open().lock().unwrap();
    if o.is_none() {
        *o = Some(start(PORT, Arc::new(move |v| { let _ = app.emit("game-input", v); }))?);
    }
    let code = o.as_ref().map(|o| o.game.0.lock().unwrap().code.clone());
    Ok(json!({ "code": code, "port": PORT, "addresses": crate::admin::local_addresses() }))
}

/// What the phones show: the same for everyone, with something different for some.
#[tauri::command]
pub fn game_push(shared: Value, each: HashMap<String, Value>) {
    if let Some(o) = open().lock().unwrap().as_ref() {
        push(&o.game, shared, each);
    }
}
fn push(game: &(Mutex<Game>, Condvar), shared: Value, each: HashMap<String, Value>) {
    let mut g = game.0.lock().unwrap();
    g.shared = shared;
    g.each = each;
    g.version += 1;
    game.1.notify_all();
}

#[tauri::command]
pub fn game_players() -> Value {
    match open().lock().unwrap().as_ref() {
        Some(o) => players(&o.game.0.lock().unwrap()),
        None => json!([]),
    }
}
fn players(g: &Game) -> Value {
    g.players.iter().map(|p| json!({ "id": p.id, "name": p.name, "face": p.face, "color": p.color, "watch": p.watch, "looks": p.looks.is_some_and(|t| t.elapsed() < Duration::from_secs(24)), "here": p.waiting > 0 || p.seen.elapsed() < Duration::from_secs(5) })).collect()
}

/// Something done with a player while the games are open.
fn with(f: impl FnOnce(&mut Game)) {
    if let Some(o) = open().lock().unwrap().as_ref() {
        let mut g = o.game.0.lock().unwrap();
        f(&mut g);
        g.version += 1;
        o.game.1.notify_all();
    }
}
#[tauri::command]
pub fn game_role(id: String, watch: bool) {
    with(|g| role(g, &id, watch));
}
fn role(g: &mut Game, id: &str, watch: bool) {
    if let Some(p) = g.players.iter_mut().find(|p| p.id == id) {
        p.watch = watch;
    }
}
/// Someone looking on takes a player's place: the seat, colour and points stay, the person changes.
#[tauri::command]
pub fn game_swap(player: String, watcher: String) {
    with(|g| swap(g, &player, &watcher));
}
fn swap(g: &mut Game, player: &str, watcher: &str) {
    let at = |g: &Game, id: &str, w: bool| g.players.iter().position(|p| p.id == id && p.watch == w);
    let (Some(a), Some(b)) = (at(g, player, false), at(g, watcher, true)) else { return };
    let (seat, color) = (g.players[a].id.clone(), g.players[a].color);
    g.players[a].id = std::mem::replace(&mut g.players[b].id, seat);
    g.players[a].color = std::mem::replace(&mut g.players[b].color, color);
    g.players[a].watch = true;
    g.players[b].watch = false;
    // The place in the row as well: the first one is the host.
    g.players.swap(a, b);
}
#[tauri::command]
pub fn game_remove(id: String) {
    with(|g| remove(g, &id));
}
fn remove(g: &mut Game, id: &str) {
    if let Some(i) = g.players.iter().position(|p| p.id == id) {
        let p = g.players.remove(i);
        g.away.push((p.device, Instant::now()));
    }
}
/// The TV's screen, for the phones showing it.
#[tauri::command]
pub fn game_screen(html: String, css: Option<String>) {
    if let Some(o) = open().lock().unwrap().as_ref() {
        let mut g = o.game.0.lock().unwrap();
        g.screen = (g.screen.0 + 1, html);
        if let Some(c) = css {
            g.css = c;
        }
        o.game.1.notify_all();
    }
}

#[tauri::command]
pub fn game_close() {
    if let Some(o) = open().lock().unwrap().take() {
        push(&o.game, json!({ "view": "closed" }), HashMap::new());
        // A moment for the phones to hear that it's over.
        thread::spawn(move || {
            thread::sleep(Duration::from_millis(700));
            o.server.unblock();
        });
    }
}

// ------------------------------------------------------------- phones

fn respond(req: tiny_http::Request, status: u16, ctype: &str, body: Vec<u8>) {
    let mut res = tiny_http::Response::from_data(body).with_status_code(status);
    for (k, v) in [("Content-Type", ctype), ("Cache-Control", "no-store"), ("X-Content-Type-Options", "nosniff"), ("Referrer-Policy", "no-referrer"), ("X-Frame-Options", "DENY")] {
        if let Ok(h) = tiny_http::Header::from_bytes(k.as_bytes(), v.as_bytes()) {
            res.add_header(h);
        }
    }
    let _ = req.respond(res);
}
fn reply(req: tiny_http::Request, status: u16, v: Value) {
    respond(req, status, "application/json", v.to_string().into_bytes());
}

/// A name as it may appear on the TV: short, one line.
fn tidy(s: &str, most: usize) -> String {
    s.chars().filter(|c| !c.is_control()).collect::<String>().split_whitespace().collect::<Vec<_>>().join(" ").chars().take(most).collect()
}

fn handle(mut req: tiny_http::Request, game: &(Mutex<Game>, Condvar), emit: &Emit) {
    let url = req.url().to_string();
    let (path, query) = url.split_once('?').unwrap_or((&url, ""));
    match path {
        "/" => return respond(req, 200, "text/html; charset=utf-8", PAGE.as_bytes().to_vec()),
        "/play.js" => return respond(req, 200, "text/javascript; charset=utf-8", JS.as_bytes().to_vec()),
        "/play.css" => return respond(req, 200, "text/css; charset=utf-8", CSS.as_bytes().to_vec()),
        "/latin.ttf" => return respond(req, 200, "font/ttf", LATIN.to_vec()),
        "/arabic.ttf" => return respond(req, 200, "font/ttf", ARABIC.to_vec()),
        "/icon.png" => return respond(req, 200, "image/png", ICON.to_vec()),
        _ => {}
    }
    // A header other websites can't send: only our own page gets further.
    let Some(key) = req.headers().iter().find(|h| h.field.equiv("X-Key")).map(|h| h.value.as_str().to_string()) else {
        return respond(req, 404, "text/plain", b"Not found".to_vec());
    };
    let post = req.method() == &tiny_http::Method::Post;
    let mut body = Vec::new();
    let _ = req.as_reader().take(32 * 1024).read_to_end(&mut body);
    let args: Value = serde_json::from_slice(&body).unwrap_or(Value::Null);

    match path {
        "/game/time" => reply(req, 200, json!({ "now": clock() })),
        "/game/join" if post => {
            let mut g = game.0.lock().unwrap();
            g.wrong.retain(|t| t.elapsed() < Duration::from_secs(60));
            if g.wrong.len() >= 12 {
                return reply(req, 429, json!({ "error": "wait" }));
            }
            if args["code"].as_str().unwrap_or("").trim() != g.code {
                g.wrong.push(Instant::now());
                drop(g);
                thread::sleep(Duration::from_millis(500));
                return reply(req, 403, json!({ "error": "code" }));
            }
            let name = tidy(args["name"].as_str().unwrap_or(""), 14);
            let face = tidy(args["face"].as_str().unwrap_or(""), 4);
            if name.is_empty() {
                return reply(req, 400, json!({ "error": "name" }));
            }
            let device = tidy(args["device"].as_str().unwrap_or(""), 40);
            let watch = args["watch"].as_bool().unwrap_or(false);
            g.away.retain(|(_, t)| t.elapsed() < Duration::from_secs(180));
            if !device.is_empty() && g.away.iter().any(|(d, _)| *d == device) {
                return reply(req, 403, json!({ "error": "away" }));
            }
            // The same phone again (Join tapped twice, the answer lost on the way): the
            // same player. Not by name: two guests can both be called Mohammed.
            if let Some(p) = g.players.iter_mut().find(|p| !device.is_empty() && p.device == device) {
                p.name = name;
                p.face = face;
                p.seen = Instant::now();
                let out = json!({ "id": p.id, "key": p.key, "color": p.color, "watch": p.watch, "last": p.last, "now": clock() });
                let id = p.id.clone();
                drop(g);
                emit(json!({ "id": id, "type": "back" }));
                return reply(req, 200, out);
            }
            // Full: someone who left makes room.
            if g.players.len() >= MOST {
                match g.players.iter().position(|p| p.waiting == 0 && p.seen.elapsed() > Duration::from_secs(20)) {
                    Some(i) => { g.players.remove(i); }
                    None => return reply(req, 409, json!({ "error": "full" })),
                }
            }
            let color = (0..COLORS).find(|c| !g.players.iter().any(|p| p.color == *c)).unwrap_or(g.players.len() % COLORS);
            let (id, key) = (crate::admin::random_hex(4), crate::admin::random_hex(16));
            g.players.push(Player { id: id.clone(), key: key.clone(), name, face, color, seen: Instant::now(), device, watch, looks: None, last: 0, waiting: 0, left: 40.0, filled: Instant::now() });
            drop(g);
            emit(json!({ "id": id, "type": "join" }));
            reply(req, 200, json!({ "id": id, "key": key, "color": color, "watch": watch, "last": 0, "now": clock() }))
        }
        "/game/live" => {
            if !game.0.lock().unwrap().players.iter().any(|p| p.key == key) {
                return reply(req, 401, json!({ "error": "gone" }));
            }
            let key = key.to_string();
            stream(req, key, game)
        }
        "/game/screen.css" => {
            let g = game.0.lock().unwrap();
            if !g.players.iter().any(|p| p.key == key) {
                return reply(req, 401, json!({ "error": "gone" }));
            }
            let css = g.css.clone();
            drop(g);
            respond(req, 200, "text/css; charset=utf-8", css.into_bytes())
        }
        // The TV's picture, whenever there's a newer one.
        "/game/screen" => {
            let from: u64 = query.strip_prefix("v=").and_then(|v| v.parse().ok()).unwrap_or(0);
            let mut g = game.0.lock().unwrap();
            let until = Instant::now() + Duration::from_secs(20);
            loop {
                let Some(p) = g.players.iter_mut().find(|p| p.key == key) else {
                    return reply(req, 401, json!({ "error": "gone" }));
                };
                p.looks = Some(Instant::now());
                p.seen = Instant::now();
                let left = until.saturating_duration_since(Instant::now());
                if g.screen.0 != from || left.is_zero() {
                    break;
                }
                g = game.1.wait_timeout(g, left).unwrap().0;
            }
            let out = json!({ "v": g.screen.0, "html": g.screen.1 });
            drop(g);
            reply(req, 200, out)
        }
        // Waits up to 20 seconds for something newer than what the phone shows.
        "/game/state" => {
            let from: u64 = query.strip_prefix("v=").and_then(|v| v.parse().ok()).unwrap_or(0);
            let mut g = game.0.lock().unwrap();
            let Some(p) = g.players.iter_mut().find(|p| p.key == key) else {
                return reply(req, 401, json!({ "error": "gone" }));
            };
            if p.waiting > 3 {
                return reply(req, 429, json!({ "error": "wait" }));
            }
            p.waiting += 1;
            let until = Instant::now() + Duration::from_secs(20);
            while g.version == from {
                let left = until.saturating_duration_since(Instant::now());
                if left.is_zero() {
                    break;
                }
                g = game.1.wait_timeout(g, left).unwrap().0;
            }
            let out = json!({ "v": g.version, "s": g.shared, "now": clock() });
            let mut out = out;
            // Who this phone is can change: it may have taken someone's place.
            if let Some(p) = g.players.iter().find(|p| p.key == key) {
                out["last"] = json!(p.last);
                out["you"] = json!({ "id": p.id, "color": p.color, "watch": p.watch });
                out["me"] = json!(g.each.get(&p.id));
            }
            if let Some(p) = g.players.iter_mut().find(|p| p.key == key) {
                p.waiting = p.waiting.saturating_sub(1);
                p.seen = Instant::now();
            }
            drop(g);
            reply(req, 200, out)
        }
        // Presses in a numbered row: {n: number of the first, list: [{type, data}]}.
        // The phone sends them again until they're confirmed, so none is lost on
        // the way, and the numbers make sure none counts twice.
        "/game/input" if post => {
            let mut g = game.0.lock().unwrap();
            let Some(i) = g.players.iter().position(|p| p.key == key) else {
                return reply(req, 401, json!({ "error": "gone" }));
            };
            let p = &mut g.players[i];
            p.seen = Instant::now();
            p.left = (p.left + p.filled.elapsed().as_secs_f32() * 25.0).min(40.0);
            p.filled = Instant::now();
            let first = args["n"].as_u64().unwrap_or(0);
            let id = p.id.clone();
            let mut out = Vec::new();
            let mut left_game = false;
            for (k, e) in args["list"].as_array().map(|l| l.as_slice()).unwrap_or(&[]).iter().take(60).enumerate() {
                let n = first + k as u64;
                if n <= p.last {
                    continue;
                }
                if p.left < 1.0 {
                    break; // the rest when there's room: it's told how far it got
                }
                p.left -= 1.0;
                p.last = n;
                let kind = tidy(e["type"].as_str().unwrap_or(""), 12);
                left_game |= kind == "leave";
                // Those looking on can't play: only raise a hand or send a little picture.
                if p.watch && !["leave", "hand", "wow"].contains(&kind.as_str()) {
                    continue;
                }
                if !kind.is_empty() && kind != "join" && kind != "back" {
                    out.push(json!({ "id": id, "type": kind, "data": e["data"] }));
                }
            }
            let last = p.last;
            if left_game {
                g.players.remove(i);
            }
            // Told to the launcher while the door is held, so two requests can't swap places.
            for m in out {
                emit(m);
            }
            drop(g);
            reply(req, 200, json!({ "last": last, "now": clock() }))
        }
        _ => respond(req, 404, "text/plain", b"Not found".to_vec()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    fn ask(port: u16, method: &str, path: &str, key: Option<&str>, body: &str) -> (u16, Value) {
        let mut s = std::net::TcpStream::connect(("127.0.0.1", port)).unwrap();
        let key = key.map(|k| format!("X-Key: {k}\r\n")).unwrap_or_default();
        write!(s, "{method} {path} HTTP/1.1\r\nHost: x\r\n{key}Connection: close\r\nContent-Length: {}\r\n\r\n{body}", body.len()).unwrap();
        let mut out = String::new();
        s.read_to_string(&mut out).unwrap();
        (out[9..12].parse().unwrap(), out.split("\r\n\r\n").nth(1).and_then(|b| serde_json::from_str(b).ok()).unwrap_or(Value::Null))
    }

    #[test]
    fn joins_plays_and_leaves() {
        let heard = Arc::new(Mutex::new(Vec::new()));
        let h = heard.clone();
        let o = start(18687, Arc::new(move |v| h.lock().unwrap().push(v))).unwrap();
        let code = o.game.0.lock().unwrap().code.clone();
        let join = |c: &str, n: &str| ask(18687, "POST", "/game/join", Some("-"), &json!({ "code": c, "name": n, "face": "x" }).to_string());
        assert_eq!(ask(18687, "POST", "/game/join", None, "{}").0, 404, "other websites get nothing");
        assert_eq!(join("0", "A").0, 403);
        assert_eq!(join(&code, "  ").0, 400);
        let (s, a) = join(&code, " Aya\n the  very long name ");
        assert_eq!(s, 200);
        let (key, id) = (a["key"].as_str().unwrap().to_string(), a["id"].as_str().unwrap().to_string());
        assert_eq!(players(&o.game.0.lock().unwrap())[0]["name"], "Aya the very l");
        // Hears about a change at once, and only sees its own part.
        let g = o.game.clone();
        let i2 = id.clone();
        thread::spawn(move || {
            thread::sleep(Duration::from_millis(200));
            push(&g, json!({ "view": "a" }), HashMap::from([(i2, json!(1)), ("other".into(), json!("secret"))]));
        });
        let t = Instant::now();
        let (_, st) = ask(18687, "GET", "/game/state?v=1", Some(&key), "");
        assert!(t.elapsed() < Duration::from_secs(2));
        assert_eq!((st["s"]["view"].as_str(), st["me"].as_i64()), (Some("a"), Some(1)));
        assert!(!st.to_string().contains("secret"));
        assert_eq!(ask(18687, "GET", "/game/state?v=1", Some("wrong"), "").0, 401);
        // Sent twice (the answer got lost): counts once. In order, and all of it.
        let press = r#"{"n":1,"list":[{"type":"tap","data":3},{"type":"tap","data":4}]}"#;
        for _ in 0..3 {
            assert_eq!(ask(18687, "POST", "/game/input", Some(&key), press).1["last"], 2);
        }
        assert_eq!(ask(18687, "POST", "/game/input", Some(&key), r#"{"n":2,"list":[{"type":"tap","data":4},{"type":"tap","data":5}]}"#).1["last"], 3);
        let many: Vec<Value> = (0..60).map(|_| json!({ "type": "x" })).collect();
        let got = ask(18687, "POST", "/game/input", Some(&key), &json!({ "n": 4, "list": many }).to_string()).1["last"].as_u64().unwrap();
        assert!(got > 20 && got < 63, "a flood is slowed down: {got}");
        // The same phone tapping Join four times is one player.
        let tap = |d: &str, n: &str| ask(18687, "POST", "/game/join", Some("-"), &json!({ "code": code, "name": n, "face": "x", "device": d }).to_string()).1;
        let one = tap("phone-1", "Omar");
        for _ in 0..3 {
            assert_eq!(tap("phone-1", "Omar")["key"], one["key"]);
        }
        assert_eq!(players(&o.game.0.lock().unwrap()).as_array().unwrap().len(), 2);
        for n in 0..MOST - 2 {
            assert_eq!(join(&code, &format!("P{n}")).0, 200);
        }
        assert_eq!(join(&code, "Late").0, 409);
        // Someone looking on takes Omar's place: his seat and colour, not his key.
        {
            let mut g = o.game.0.lock().unwrap();
            let w = g.players.last_mut().unwrap();
            w.watch = true;
            let (wid, wkey, wcolor) = (w.id.clone(), w.key.clone(), w.color);
            let seat = one["id"].as_str().unwrap().to_string();
            let at = g.players.iter().position(|p| p.id == seat).unwrap();
            swap(&mut g, &seat, &wid);
            assert_eq!((g.players[at].id.clone(), g.players[at].key.clone(), g.players[at].watch), (seat.clone(), wkey, false));
            let out = g.players.iter().find(|p| p.id == wid).unwrap();
            assert_eq!((out.name.as_str(), out.watch, out.color), ("Omar", true, wcolor));
            // Sent away: that phone can't walk straight back in.
            let gone = g.players.iter().position(|p| p.name == "Omar").map(|i| g.players[i].id.clone()).unwrap();
            remove(&mut g, &gone);
        }
        assert_eq!(tap("phone-1", "Omar")["error"], "away");
        assert_eq!(join(&code, "Last").0, 200);
        thread::sleep(Duration::from_millis(200));
        assert_eq!(ask(18687, "POST", "/game/input", Some(&key), r#"{"n":900,"list":[{"type":"leave"}]}"#).0, 200);
        assert_eq!(join(&code, "Late").0, 200);
        let l = heard.lock().unwrap();
        let taps: Vec<_> = l.iter().filter(|m| m["type"] == "tap").map(|m| m["data"].as_i64().unwrap()).collect();
        assert_eq!((l[0]["type"].as_str(), taps), (Some("join"), vec![3, 4, 5]));
        o.server.unblock();
    }

    fn poke(g: &(Mutex<Game>, Condvar)) {
        g.0.lock().unwrap().version += 1;
        g.1.notify_all();
    }

    /// For trying it in browsers: the real server, with the launcher's side over HTTP too.
    #[test]
    #[ignore]
    fn serve_for_browsers() {
        let heard = Arc::new(Mutex::new(Vec::<Value>::new()));
        let h = heard.clone();
        let o = start(PORT, Arc::new(move |v| h.lock().unwrap().push(v))).unwrap();
        let s = tiny_http::Server::http("127.0.0.1:8688").unwrap();
        for mut r in s.incoming_requests() {
            let mut b = String::new();
            let _ = r.as_reader().read_to_string(&mut b);
            let v: Value = serde_json::from_str(&b).unwrap_or(Value::Null);
            let out = match r.url() {
                "/open" => json!({ "code": o.game.0.lock().unwrap().code, "port": PORT, "addresses": ["127.0.0.1"] }),
                "/push" => {
                    push(&o.game, v["shared"].clone(), serde_json::from_value(v["each"].clone()).unwrap());
                    Value::Null
                }
                "/role" => { role(&mut o.game.0.lock().unwrap(), v["id"].as_str().unwrap(), v["watch"].as_bool().unwrap()); poke(&o.game); Value::Null }
                "/swap" => { swap(&mut o.game.0.lock().unwrap(), v["player"].as_str().unwrap(), v["watcher"].as_str().unwrap()); poke(&o.game); Value::Null }
                "/remove" => { remove(&mut o.game.0.lock().unwrap(), v["id"].as_str().unwrap()); poke(&o.game); Value::Null }
                "/screen" => {
                    let mut g = o.game.0.lock().unwrap();
                    g.screen = (g.screen.0 + 1, v["html"].as_str().unwrap().into());
                    if let Some(c) = v["css"].as_str() { g.css = c.into(); }
                    o.game.1.notify_all();
                    Value::Null
                }
                "/live" => { game_live(v["frame"].as_str().map(Into::into), v["log"].as_str().map(Into::into), v["reset"].as_bool()); Value::Null }
                "/players" => players(&o.game.0.lock().unwrap()),
                "/heard" => json!(std::mem::take(&mut *heard.lock().unwrap())),
                _ => break,
            };
            reply(r, 200, out);
        }
    }
}
