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
const MOST: usize = 8;

const PAGE: &str = include_str!("../play/index.html");
const JS: &str = include_str!("../play/play.js");
const CSS: &str = include_str!("../play/play.css");
const ICON: &[u8] = include_bytes!("../icons/128x128@2x.png");

type Emit = Arc<dyn Fn(Value) + Send + Sync>;

struct Player {
    id: String,
    key: String,
    name: String,
    face: String,
    color: usize,
    seen: Instant,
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
}

struct Open {
    server: Arc<tiny_http::Server>,
    game: Arc<(Mutex<Game>, Condvar)>,
}

fn open() -> &'static Mutex<Option<Open>> {
    static O: OnceLock<Mutex<Option<Open>>> = OnceLock::new();
    O.get_or_init(|| Mutex::new(None))
}

fn new_code() -> String {
    let n = u32::from_str_radix(&crate::admin::random_hex(4), 16).unwrap_or(4321);
    format!("{}", 1000 + n % 9000)
}

fn start(port: u16, emit: Emit) -> Result<Open, String> {
    let server = Arc::new(tiny_http::Server::http(("0.0.0.0", port)).map_err(|e| format!("port {port}: {e}"))?);
    let game = Arc::new((Mutex::new(Game { code: new_code(), players: Vec::new(), version: 1, shared: json!({ "view": "lobby" }), each: HashMap::new(), wrong: Vec::new() }), Condvar::new()));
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
#[tauri::command]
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
    g.players.iter().map(|p| json!({ "id": p.id, "name": p.name, "face": p.face, "color": p.color, "here": p.waiting > 0 || p.seen.elapsed() < Duration::from_secs(5) })).collect()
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
            // Full: someone who left makes room.
            if g.players.len() >= MOST {
                match g.players.iter().position(|p| p.waiting == 0 && p.seen.elapsed() > Duration::from_secs(20)) {
                    Some(i) => { g.players.remove(i); }
                    None => return reply(req, 409, json!({ "error": "full" })),
                }
            }
            let color = (0..MOST).find(|c| !g.players.iter().any(|p| p.color == *c)).unwrap_or(0);
            let (id, key) = (crate::admin::random_hex(4), crate::admin::random_hex(16));
            g.players.push(Player { id: id.clone(), key: key.clone(), name, face, color, seen: Instant::now(), waiting: 0, left: 30.0, filled: Instant::now() });
            drop(g);
            emit(json!({ "id": id, "type": "join" }));
            reply(req, 200, json!({ "id": id, "key": key, "color": color }))
        }
        // Waits up to 20 seconds for something newer than what the phone shows.
        "/game/state" => {
            let from: u64 = query.strip_prefix("v=").and_then(|v| v.parse().ok()).unwrap_or(0);
            let mut g = game.0.lock().unwrap();
            let Some(p) = g.players.iter_mut().find(|p| p.key == key) else {
                return reply(req, 401, json!({ "error": "gone" }));
            };
            let id = p.id.clone();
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
            let out = json!({ "v": g.version, "s": g.shared, "me": g.each.get(&id) });
            if let Some(p) = g.players.iter_mut().find(|p| p.key == key) {
                p.waiting = p.waiting.saturating_sub(1);
                p.seen = Instant::now();
            }
            drop(g);
            reply(req, 200, out)
        }
        "/game/input" if post => {
            let mut g = game.0.lock().unwrap();
            let Some(i) = g.players.iter().position(|p| p.key == key) else {
                return reply(req, 401, json!({ "error": "gone" }));
            };
            let p = &mut g.players[i];
            p.seen = Instant::now();
            p.left = (p.left + p.filled.elapsed().as_secs_f32() * 20.0).min(30.0);
            p.filled = Instant::now();
            if p.left < 1.0 {
                return reply(req, 429, json!({ "error": "wait" }));
            }
            p.left -= 1.0;
            let id = p.id.clone();
            let kind = tidy(args["type"].as_str().unwrap_or(""), 12);
            if kind == "leave" {
                g.players.remove(i);
            }
            drop(g);
            if kind != "join" {
                emit(json!({ "id": id, "type": kind, "data": args["data"] }));
            }
            reply(req, 200, json!({ "ok": true }))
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
        assert_eq!(ask(18687, "POST", "/game/input", Some(&key), r#"{"type":"tap","data":3}"#).0, 200);
        let flood = (0..60).filter(|_| ask(18687, "POST", "/game/input", Some(&key), r#"{"type":"tap"}"#).0 == 429).count();
        assert!(flood > 5, "{flood}");
        for n in 0..7 {
            assert_eq!(join(&code, &format!("P{n}")).0, 200);
        }
        assert_eq!(join(&code, "Late").0, 409);
        thread::sleep(Duration::from_millis(200));
        assert_eq!(ask(18687, "POST", "/game/input", Some(&key), r#"{"type":"leave"}"#).0, 200);
        assert_eq!(join(&code, "Late").0, 200);
        let l = heard.lock().unwrap();
        assert_eq!((l[0]["type"].as_str(), l[1]["data"].as_i64()), (Some("join"), Some(3)));
        o.server.unblock();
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
                "/players" => players(&o.game.0.lock().unwrap()),
                "/heard" => json!(std::mem::take(&mut *heard.lock().unwrap())),
                _ => break,
            };
            reply(r, 200, out);
        }
    }
}
