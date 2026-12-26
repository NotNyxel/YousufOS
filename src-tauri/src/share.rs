//! Between phones and the TV:
//!
//! - **Files from a phone.** The phone sends a file in pieces and the TV can
//!   play it straight away: the player reads it from this server, which waits
//!   for a missing piece and asks the phone for that one next. So a film
//!   starts in a moment and seeking works before all of it has arrived.
//! - **Live TV on a phone.** The TV fetches the channel and passes it on
//!   (most streams don't allow web pages to load them). A phone only ever gets
//!   links the TV made for it: this is not an open proxy.

use std::{
    collections::HashMap,
    fs::{self, File, OpenOptions},
    io::{Read, Seek, SeekFrom, Write},
    path::{Path, PathBuf},
    sync::{Arc, Condvar, Mutex, OnceLock},
    time::{Duration, Instant},
};

use serde_json::{json, Value};
use tauri::{AppHandle, Emitter};

pub const CHUNK: u64 = 1024 * 1024;
/// Left free on the TV after a file has been sent.
const SPARE: u64 = 400 * 1024 * 1024;

// ---------------------------------------------------------------- pieces

#[derive(Default)]
struct Pieces {
    have: Vec<bool>,
    given: Vec<Option<Instant>>,
    left: usize,
    want: usize,
    gone: bool,
    seen: Option<Instant>,
}

impl Pieces {
    fn new(n: usize) -> Self {
        Pieces { have: vec![false; n], given: vec![None; n], left: n, want: 0, gone: false, seen: Some(Instant::now()) }
    }
    /// The next piece the phone should send: from where the player reads, then the rest.
    fn next(&mut self) -> Option<usize> {
        let n = self.have.len();
        let again = Duration::from_secs(20); // handed out but never came
        let pick = (0..n).map(|k| (self.want + k) % n).find(|&i| !self.have[i] && self.given[i].is_none_or(|t| t.elapsed() > again))?;
        self.given[pick] = Some(Instant::now());
        Some(pick)
    }
    fn got(&mut self, i: usize) {
        if !self.have[i] {
            self.have[i] = true;
            self.left -= 1;
        }
    }
}

struct Transfer {
    path: PathBuf,
    name: String,
    size: u64,
    batch: String,
    pieces: Mutex<Pieces>,
    news: Condvar,
}

fn transfers() -> &'static Mutex<HashMap<String, Arc<Transfer>>> {
    static T: OnceLock<Mutex<HashMap<String, Arc<Transfer>>>> = OnceLock::new();
    T.get_or_init(|| Mutex::new(HashMap::new()))
}
fn transfer(id: &str) -> Option<Arc<Transfer>> {
    transfers().lock().unwrap().get(id).cloned()
}

/// Room left where the files go (None: the system won't say).
fn free_space(dir: &Path) -> Option<u64> {
    let o = std::process::Command::new("df").arg("-k").arg(dir).output().ok()?;
    parse_df(&String::from_utf8_lossy(&o.stdout))
}
fn parse_df(s: &str) -> Option<u64> {
    // "Filesystem 1K-blocks Used Available Use% Mounted on"; long names can wrap the line.
    let words: Vec<&str> = s.lines().skip(1).flat_map(str::split_whitespace).collect();
    let pct = words.iter().position(|w| w.ends_with('%'))?;
    words.get(pct.checked_sub(1)?)?.parse::<u64>().ok().map(|k| k * 1024)
}

/// Files from phones are only for watching now: gone when YousufOS starts again.
pub fn clean(dir: &Path) {
    let _ = fs::remove_dir_all(dir.join("shared"));
}

fn drop_batch(keep: &str) {
    transfers().lock().unwrap().retain(|_, t| {
        if t.batch == keep {
            return true;
        }
        t.pieces.lock().unwrap().gone = true;
        t.news.notify_all();
        let _ = fs::remove_file(&t.path);
        false
    });
}

/// {name, size, batch}: files sent together share a batch; a new batch replaces the last.
pub fn start(dir: &Path, name: &str, size: u64, batch: &str) -> Result<Value, String> {
    if size == 0 {
        return Err("That file is empty.".into());
    }
    if size > 200 * 1024 * 1024 * 1024 {
        return Err("That file is too big.".into());
    }
    let dir = dir.join("shared");
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    drop_batch(batch);
    if let Some(free) = free_space(&dir) {
        if free < size + SPARE.min(free / 2) {
            return Err(format!("The TV doesn't have room: it's {} MB and {} MB are free.", size / 1_048_576, free / 1_048_576));
        }
    }
    let id = crate::admin::random_hex(16);
    let name = crate::media::safe_name(name);
    let path = dir.join(format!("{}-{name}", &id[..8]));
    File::create(&path).and_then(|f| f.set_len(size)).map_err(|e| e.to_string())?;
    let mut p = Pieces::new(size.div_ceil(CHUNK) as usize);
    let next = p.next();
    let t = Transfer { path: path.clone(), name, size, batch: batch.into(), pieces: Mutex::new(p), news: Condvar::new() };
    transfers().lock().unwrap().insert(id.clone(), Arc::new(t));
    Ok(json!({ "id": id, "chunk": CHUNK, "next": next }))
}

/// Another piece to send at the same time (the phone sends a few at once).
pub fn next(id: &str) -> Result<Value, String> {
    let t = transfer(id).ok_or("stopped")?;
    let mut p = t.pieces.lock().unwrap();
    p.seen = Some(Instant::now());
    Ok(json!({ "next": p.next(), "left": p.left }))
}

/// A piece arrives; the answer says which one to send next.
pub fn piece(app: &AppHandle, id: &str, i: usize, bytes: &[u8]) -> Result<Value, String> {
    let t = transfer(id).ok_or("stopped")?;
    let r = store(&t, i, bytes)?;
    if r["left"] == 0 && r["last"] == true {
        let _ = app.emit("share-done", json!({ "id": id }));
    }
    Ok(r)
}

fn store(t: &Transfer, i: usize, bytes: &[u8]) -> Result<Value, String> {
    let at = (i as u64).checked_mul(CHUNK).ok_or("wrong piece")?;
    if at >= t.size || bytes.len() as u64 != CHUNK.min(t.size - at) {
        return Err("wrong piece".into());
    }
    let mut f = OpenOptions::new().write(true).open(&t.path).map_err(|e| e.to_string())?;
    f.seek(SeekFrom::Start(at)).and_then(|_| f.write_all(bytes)).map_err(|e| format!("The TV couldn't save it: {e}"))?;
    let mut p = t.pieces.lock().unwrap();
    let before = p.left;
    p.got(i);
    p.seen = Some(Instant::now());
    t.news.notify_all();
    Ok(json!({ "next": p.next(), "left": p.left, "last": before == 1 && p.left == 0 }))
}

pub fn stop(id: &str) {
    if let Some(t) = transfers().lock().unwrap().remove(id) {
        t.pieces.lock().unwrap().gone = true;
        t.news.notify_all();
        let _ = fs::remove_file(&t.path);
    }
}

/// For the launcher: where a file is, and the link its player can start on.
pub fn info(id: &str) -> Option<Value> {
    let t = transfer(id)?;
    let left = t.pieces.lock().unwrap().left;
    Some(json!({ "id": id, "name": t.name, "size": t.size, "path": t.path, "left": left, "url": format!("http://127.0.0.1:{}/share/{id}/{}", crate::admin::PORT, percent_encoding::utf8_percent_encode(&t.name, percent_encoding::NON_ALPHANUMERIC)) }))
}

#[tauri::command]
pub fn share_info(id: String) -> Option<Value> {
    info(&id)
}
#[tauri::command]
pub fn share_stop(id: String) {
    stop(&id)
}

/// Reads a file that may still be arriving.
struct Arriving {
    t: Arc<Transfer>,
    f: File,
    at: u64,
    end: u64,
}
impl Read for Arriving {
    fn read(&mut self, buf: &mut [u8]) -> std::io::Result<usize> {
        if self.at >= self.end || buf.is_empty() {
            return Ok(0);
        }
        let i = (self.at / CHUNK) as usize;
        {
            let mut p = self.t.pieces.lock().unwrap();
            if !p.have[i] {
                p.want = i;
            }
            while !p.have[i] {
                // The phone left (page closed, Wi-Fi gone).
                if p.gone || p.seen.is_some_and(|s| s.elapsed() > Duration::from_secs(45)) {
                    return Err(std::io::Error::new(std::io::ErrorKind::TimedOut, "the phone stopped sending"));
                }
                p = self.t.news.wait_timeout(p, Duration::from_secs(5)).unwrap().0;
            }
        }
        let n = (buf.len() as u64).min(self.end - self.at).min((i as u64 + 1) * CHUNK - self.at) as usize;
        self.f.seek(SeekFrom::Start(self.at))?;
        let n = self.f.read(&mut buf[..n])?;
        self.at += n as u64;
        Ok(n)
    }
}

/// "bytes=5-" -> (5, end). None: not a range this file has.
fn range(h: Option<&str>, size: u64) -> Option<(u64, u64, bool)> {
    let Some(r) = h.and_then(|h| h.strip_prefix("bytes=")) else { return Some((0, size, false)) };
    let (a, b) = r.split(',').next()?.split_once('-')?;
    let (from, to) = match (a.trim().parse::<u64>().ok(), b.trim().parse::<u64>().ok()) {
        (Some(a), Some(b)) => (a, (b + 1).min(size)),
        (Some(a), None) => (a, size),
        (None, Some(last)) => (size.saturating_sub(last), size),
        _ => return None,
    };
    (from < to).then_some((from, to, true))
}

fn hdr(k: &str, v: &str) -> tiny_http::Header {
    tiny_http::Header::from_bytes(k.as_bytes(), v.as_bytes()).unwrap_or_else(|_| tiny_http::Header::from_bytes(&b"X-Skipped"[..], &b"1"[..]).unwrap())
}

/// GET /share/<id>/<name>: only the TV's own player gets it.
pub fn serve(req: tiny_http::Request, id: &str) {
    let local = req.remote_addr().is_some_and(|a| a.ip().is_loopback());
    let plain = |req: tiny_http::Request, code: u16| drop(req.respond(tiny_http::Response::empty(code)));
    let Some(t) = transfer(id).filter(|_| local) else { return plain(req, 404) };
    let asked = req.headers().iter().find(|h| h.field.equiv("Range")).map(|h| h.value.as_str().to_string());
    let Some((from, to, part)) = range(asked.as_deref(), t.size) else { return plain(req, 416) };
    let Ok(f) = File::open(&t.path) else { return plain(req, 404) };
    let mut headers = vec![hdr("Accept-Ranges", "bytes"), hdr("Content-Type", mime(&t.name)), hdr("Cache-Control", "no-store")];
    if part {
        headers.push(hdr("Content-Range", &format!("bytes {from}-{}/{}", to - 1, t.size)));
    }
    let body = Arriving { t, f, at: from, end: to };
    let _ = req.respond(tiny_http::Response::new(tiny_http::StatusCode(if part { 206 } else { 200 }), headers, body, Some((to - from) as usize), None));
}

fn mime(name: &str) -> &'static str {
    match name.rsplit('.').next().unwrap_or("").to_ascii_lowercase().as_str() {
        "mp4" | "m4v" => "video/mp4",
        "mov" => "video/quicktime",
        "mkv" => "video/x-matroska",
        "webm" => "video/webm",
        "mp3" => "audio/mpeg",
        "m4a" => "audio/mp4",
        _ => "application/octet-stream",
    }
}

// ---------------------------------------------------------------- live TV on a phone

struct Live {
    who: String,
    name: String,
    headers: Vec<(String, String)>,
    /// Every link this phone may open: the channel, then what its playlists list.
    links: HashMap<u64, String>,
    ids: HashMap<String, u64>,
    last: u64,
    used: Instant,
}
impl Live {
    fn link(&mut self, url: String) -> u64 {
        if let Some(&n) = self.ids.get(&url) {
            return n;
        }
        self.last += 1;
        self.ids.insert(url.clone(), self.last);
        self.links.insert(self.last, url);
        // A channel left on all day: the oldest pieces are long gone (0 is the channel itself;
        // the first few are its qualities).
        if self.links.len() > 6000 {
            let old = self.last - 3000;
            self.links.retain(|&k, _| k < 100 || k > old);
            self.ids.retain(|_, k| *k < 100 || *k > old);
        }
        self.last
    }
}

fn lives() -> &'static Mutex<HashMap<String, Live>> {
    static L: OnceLock<Mutex<HashMap<String, Live>>> = OnceLock::new();
    L.get_or_init(|| Mutex::new(HashMap::new()))
}
const IDLE: Duration = Duration::from_secs(60);

/// A phone starts watching: the start of its private links.
pub fn live_start(who: &str, name: &str, url: &str, headers: Vec<(String, String)>) -> Result<String, String> {
    if !(url.starts_with("http://") || url.starts_with("https://")) {
        return Err("This channel can't be played on a phone.".into());
    }
    let mut l = lives().lock().unwrap();
    l.retain(|_, x| x.used.elapsed() < IDLE && x.who != who); // one channel a phone
    if l.len() >= 8 {
        return Err("Eight phones are watching already.".into());
    }
    let key = crate::admin::random_hex(16);
    l.insert(key.clone(), Live { who: who.into(), name: name.into(), headers, links: HashMap::from([(0, url.to_string())]), ids: HashMap::from([(url.to_string(), 0)]), last: 0, used: Instant::now() });
    Ok(format!("/live/{key}/0/live.m3u8"))
}
pub fn live_stop(who: &str) {
    lives().lock().unwrap().retain(|_, x| x.who != who);
}
/// Who is watching what on their phone: [{id, name}].
pub fn live_now() -> Vec<Value> {
    lives().lock().unwrap().values().filter(|x| x.used.elapsed() < IDLE).map(|x| json!({ "id": x.who, "name": x.name })).collect()
}

/// A playlist with every link replaced by one of ours.
fn rewrite(text: &str, base: &reqwest::Url, mut link: impl FnMut(String, bool) -> String) -> String {
    let abs = |u: &str| base.join(u.trim()).map(|u| u.to_string()).unwrap_or_default();
    let mut out = String::with_capacity(text.len());
    let mut list_next = false;
    for line in text.lines() {
        let l = line.trim();
        if l.is_empty() {
            continue;
        }
        if let Some(tag) = l.strip_prefix('#') {
            list_next = tag.starts_with("EXT-X-STREAM-INF");
            let is_list = tag.starts_with("EXT-X-MEDIA:") || tag.starts_with("EXT-X-I-FRAME");
            match l.find("URI=\"").and_then(|a| l[a + 5..].find('"').map(|b| (a + 5, a + 5 + b))) {
                Some((a, b)) if !l[a..b].starts_with("data:") && !l[a..b].starts_with("skd:") => {
                    out.push_str(&l[..a]);
                    out.push_str(&link(abs(&l[a..b]), is_list));
                    out.push_str(&l[b..]);
                }
                _ => out.push_str(l),
            }
        } else {
            out.push_str(&link(abs(l), list_next));
            list_next = false;
        }
        out.push('\n');
    }
    out
}

/// GET /live/<key>/<n>/<any name>
pub fn live_serve(req: tiny_http::Request, path: &str) {
    let mut it = path.trim_start_matches("/live/").split('/');
    let (key, n) = (it.next().unwrap_or("").to_string(), it.next().and_then(|n| n.parse::<u64>().ok()));
    let found = n.and_then(|n| {
        let mut l = lives().lock().unwrap();
        let x = l.get_mut(&key)?;
        x.used = Instant::now();
        Some((x.links.get(&n)?.clone(), x.headers.clone()))
    });
    let Some((url, headers)) = found else {
        let _ = req.respond(tiny_http::Response::empty(404));
        return;
    };
    let asked = req.headers().iter().find(|h| h.field.equiv("Range")).map(|h| h.value.as_str().to_string());
    match tauri::async_runtime::block_on(fetch(&url, &headers, asked)) {
        Ok((status, ctype, cr, at, body)) => {
            let list = body.starts_with(b"#EXTM3U") || body.starts_with(b"\xef\xbb\xbf#EXTM3U");
            let (ctype, body) = match reqwest::Url::parse(&at) {
                Ok(base) if list => {
                    let mut l = lives().lock().unwrap();
                    let Some(x) = l.get_mut(&key) else { return drop(req.respond(tiny_http::Response::empty(404))) };
                    let text = rewrite(String::from_utf8_lossy(&body).trim_start_matches('\u{feff}'), &base, |u, is_list| {
                        let ext = if is_list { "m3u8".into() } else { ext_of(&u) };
                        format!("/live/{key}/{}/x.{ext}", x.link(u))
                    });
                    ("application/vnd.apple.mpegurl".to_string(), text.into_bytes())
                }
                _ => (ctype, body),
            };
            let mut res = tiny_http::Response::from_data(body).with_status_code(status);
            res.add_header(hdr("Content-Type", &ctype));
            res.add_header(hdr("Cache-Control", "no-store"));
            if let Some(cr) = cr {
                res.add_header(hdr("Content-Range", &cr));
            }
            let _ = req.respond(res);
        }
        Err(_) => drop(req.respond(tiny_http::Response::empty(502))),
    }
}

fn ext_of(url: &str) -> String {
    let p = url.split(['?', '#']).next().unwrap_or("");
    let e = p.rsplit('/').next().unwrap_or("").rsplit_once('.').map(|x| x.1).unwrap_or("");
    if (2..=4).contains(&e.len()) && e.chars().all(|c| c.is_ascii_alphanumeric()) { e.to_ascii_lowercase() } else { "ts".into() }
}

type Fetched = (u16, String, Option<String>, String, Vec<u8>);
async fn fetch(url: &str, headers: &[(String, String)], range: Option<String>) -> Result<Fetched, String> {
    let mut r = crate::stream_http().get(url);
    for (k, v) in headers {
        r = r.header(k.as_str(), v.as_str());
    }
    if let Some(x) = range {
        r = r.header("Range", x);
    }
    let mut res = r.send().await.map_err(|e| e.to_string())?;
    let get = |k: &str| res.headers().get(k).and_then(|v| v.to_str().ok()).map(String::from);
    let (status, ctype, cr, at) = (res.status().as_u16(), get("content-type").unwrap_or_else(|| "application/octet-stream".into()), get("content-range"), res.url().to_string());
    let mut body = Vec::new();
    while let Some(c) = res.chunk().await.map_err(|e| e.to_string())? {
        body.extend_from_slice(&c);
        // An endless stream, not a playlist with pieces: a phone's browser can't play it.
        if body.len() > 48 * 1024 * 1024 {
            return Err("too long".into());
        }
    }
    Ok((status, ctype, cr, at, body))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_file_plays_while_it_arrives() {
        let dir = std::env::temp_dir().join(format!("yos-share-{}", crate::admin::random_hex(4)));
        let data: Vec<u8> = (0..(CHUNK * 3 + 77)).map(|i| (i * 31 % 251) as u8).collect();
        let r = start(&dir, "film.mp4", data.len() as u64, "a").unwrap();
        let id = r["id"].as_str().unwrap().to_string();
        assert_eq!(r["next"], 0);
        let t = transfer(&id).unwrap();
        // The player jumps to the end first; that piece is asked for next.
        let (t2, whole) = (t.clone(), data.clone());
        let reader = std::thread::spawn(move || {
            let mut a = Arriving { f: File::open(&t2.path).unwrap(), t: t2, at: CHUNK * 3 + 5, end: CHUNK * 3 + 77 };
            let mut v = Vec::new();
            a.read_to_end(&mut v).unwrap();
            assert_eq!(v, &whole[(CHUNK * 3 + 5) as usize..]);
            a.at = 0;
            a.end = CHUNK * 3 + 77;
            v.clear();
            a.read_to_end(&mut v).unwrap();
            assert!(v == whole);
        });
        while t.pieces.lock().unwrap().want != 3 {
            std::thread::sleep(Duration::from_millis(5));
        }
        let mut i = 0usize;
        let mut order = vec![];
        loop {
            order.push(i);
            let a = i as u64 * CHUNK;
            let r = store(&t, i, &data[a as usize..(a + CHUNK).min(data.len() as u64) as usize]).unwrap();
            match r["next"].as_u64() {
                Some(n) => i = n as usize,
                None => break,
            }
        }
        reader.join().unwrap();
        assert_eq!(&order[..2], &[0, 3]);
        assert_eq!(info(&id).unwrap()["left"], 0);
        assert!(store(&t, 1, b"short").is_err());
        start(&dir, "next.jpg", 5, "b").unwrap(); // a new batch replaces the last
        assert!(transfer(&id).is_none() && !t.path.exists());
        clean(&dir);
    }

    #[test]
    fn ranges() {
        assert_eq!(range(None, 10), Some((0, 10, false)));
        assert_eq!(range(Some("bytes=2-4"), 10), Some((2, 5, true)));
        assert_eq!(range(Some("bytes=8-"), 10), Some((8, 10, true)));
        assert_eq!(range(Some("bytes=-3"), 10), Some((7, 10, true)));
        assert_eq!(range(Some("bytes=10-"), 10), None);
        assert_eq!(parse_df("Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/block/dm-9\n  5000 1000 4000 20% /data"), Some(4000 * 1024));
    }

    #[test]
    fn playlists() {
        let base = reqwest::Url::parse("https://a.example/tv/live.m3u8?k=1").unwrap();
        let mut seen = vec![];
        let t = rewrite("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\",IV=0x1\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow/index\n#EXTINF:4,\n../seg1.ts?x=2\n", &base, |u, l| {
            seen.push((u, l));
            format!("L{}", seen.len())
        });
        assert_eq!(t, "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"L1\",IV=0x1\n#EXT-X-STREAM-INF:BANDWIDTH=1\nL2\n#EXTINF:4,\nL3\n");
        assert_eq!(seen, vec![("https://a.example/tv/key.bin".into(), false), ("https://a.example/tv/low/index".into(), true), ("https://a.example/seg1.ts?x=2".into(), false)]);
        assert_eq!(ext_of("https://a/b/seg.m4s?x=.php"), "m4s");
        assert!(live_start("w", "n", "file:///etc/passwd", vec![]).is_err());
    }

    /// A channel through the relay, as a phone's browser would ask for it.
    #[test]
    fn a_channel_reaches_a_phone() {
        let origin = tiny_http::Server::http("127.0.0.1:0").unwrap();
        let port = origin.server_addr().to_ip().unwrap().port();
        std::thread::spawn(move || {
            for r in origin.incoming_requests() {
                let ua = r.headers().iter().any(|h| h.field.equiv("User-Agent") && h.value.as_str() == "TV/1");
                let body = match r.url() {
                    _ if !ua => "blocked",
                    "/a/live.m3u8" => "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9\nsub/one.m3u8\n",
                    "/a/sub/one.m3u8" => "#EXTM3U\n#EXTINF:4,\nseg.ts?t=1\n",
                    "/a/sub/seg.ts?t=1" => "PICTURES",
                    _ => "?",
                };
                let _ = r.respond(tiny_http::Response::from_string(body));
            }
        });
        let relay = tiny_http::Server::http("127.0.0.1:0").unwrap();
        let to = relay.server_addr().to_ip().unwrap();
        std::thread::spawn(move || {
            for r in relay.incoming_requests() {
                let p = r.url().to_string();
                live_serve(r, &p);
            }
        });
        let get = |p: &str| tauri::async_runtime::block_on(async { reqwest::get(format!("http://{to}{p}")).await.unwrap().text().await.unwrap() });
        let link = live_start("phone1", "Test", &format!("http://127.0.0.1:{port}/a/live.m3u8"), vec![("User-Agent".into(), "TV/1".into())]).unwrap();
        let last = |t: String| t.lines().last().unwrap_or("").to_string();
        let one = last(get(&link));
        assert!(one.starts_with("/live/") && one.ends_with(".m3u8"), "{one}");
        let seg = last(get(&one));
        assert!(seg.ends_with(".ts"), "{seg}");
        assert_eq!(get(&seg), "PICTURES");
        assert_eq!(live_now(), vec![json!({ "id": "phone1", "name": "Test" })]);
        live_stop("phone1");
        assert_eq!(get(&seg), "");
    }
}
