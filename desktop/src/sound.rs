//! Reciting: verse after verse, so that the reader can light up the one being recited. It has a
//! thread of its own, and goes on when the Qur'an page is left.
use rodio::{Decoder, OutputStream, OutputStreamHandle, Sink};
use serde_json::{json, Value};
use std::{
    collections::VecDeque,
    io::Cursor,
    path::{Path, PathBuf},
    sync::mpsc::{channel, RecvTimeoutError, Sender},
    time::Duration,
};

const CDN: &str = "https://cdn.islamic.network/quran/audio";

/// Who recites; stream: how good while there's internet, save: smaller files for keeping.
#[derive(Clone, Default, Debug, PartialEq)]
pub struct Reciter {
    pub id: String,
    pub stream: i64,
    pub save: i64,
}
impl Reciter {
    pub fn of(v: &Value) -> Reciter {
        Reciter { id: crate::store::text(v, "id"), stream: v["stream"].as_i64().unwrap_or(64), save: v["save"].as_i64().unwrap_or(64) }
    }
    pub fn dir(&self, all: &Path) -> PathBuf {
        all.join("audio").join(&self.id)
    }
    pub fn small(&self, n: usize) -> String {
        format!("{CDN}/{}/{}/{n}.mp3", self.save, self.id)
    }
}
#[derive(Clone, Debug)]
pub struct Want {
    pub from: usize,
    pub to: usize,
    pub at: usize,
    pub who: Reciter,
    pub times: usize,
    pub round: bool,
}
#[derive(Clone, Copy, Debug, PartialEq)]
struct Step {
    i: usize,
    basmala: bool,
    times: usize,
}
pub enum Do {
    Play(Want),
    Toggle,
    Pause,
    By(i64),
    Stop,
    /// A verse has come, for the how-manieth start; or it's: no internet (true), something else.
    Came(u64, Vec<u8>),
    Bad(u64, bool),
}
/// How it is now. error: "", "offline" or "failed".
#[derive(Clone, Default, Debug, PartialEq)]
pub struct State {
    pub active: bool,
    pub playing: bool,
    pub loading: bool,
    pub index: usize,
    pub from: usize,
    pub to: usize,
    pub who: String,
    pub basmala: bool,
    pub error: &'static str,
    pub times: usize,
}
impl State {
    /// As the other version keeps it.
    pub fn json(&self) -> Value {
        json!({ "active": self.active, "playing": self.playing, "loading": self.loading, "index": if self.active { self.index as i64 } else { -1 }, "from": self.from, "to": self.to, "reciter": self.who, "basmala": self.basmala, "error": self.error, "repeat": self.times.max(1) })
    }
}

fn bytes(url: &str) -> Result<Vec<u8>, bool> {
    let mut out = vec![];
    let r = ureq::get(url).timeout(Duration::from_secs(60)).call().map_err(|e| matches!(e, ureq::Error::Transport(_)))?;
    std::io::Read::read_to_end(&mut r.into_reader(), &mut out).map_err(|_| true)?;
    Ok(out)
}

struct Host {
    s: State,
    want: Want,
    out: Option<(OutputStream, OutputStreamHandle, Sink)>,
    /// What's in the player: the first one is heard now.
    line: VecDeque<Step>,
    /// Being fetched; or it couldn't be.
    next: Option<Step>,
    bad: Option<(Step, &'static str)>,
    start: u64,
    me: Sender<Do>,
    dir: PathBuf,
    /// The surahs' first verses that have the basmala before them.
    begins: fn(usize) -> bool,
}
impl Host {
    /// The basmala is recited before the first verse of a surah (it's verse 1 of Al-Fatihah; At-Tawbah has none).
    fn first(&self, i: usize) -> Step {
        Step { i, basmala: (self.begins)(i), times: 0 }
    }
    fn after(&self, s: Step) -> Option<Step> {
        if s.basmala {
            Some(Step { basmala: false, ..s })
        } else if s.times + 1 < self.want.times {
            Some(Step { times: s.times + 1, ..s })
        } else if s.i < self.want.to {
            Some(self.first(s.i + 1))
        } else if self.want.round {
            Some(self.first(self.want.from))
        } else {
            None
        }
    }
    fn fetch(&mut self, s: Step) {
        self.next = Some(s);
        let n = if s.basmala { 1 } else { s.i + 1 };
        let file = self.want.who.dir(&self.dir).join(format!("{n}.mp3"));
        let url = format!("{CDN}/{}/{}/{n}.mp3", self.want.who.stream, self.want.who.id);
        let (me, k) = (self.me.clone(), self.start);
        std::thread::spawn(move || {
            let r = std::fs::read(file).ok().filter(|b| !b.is_empty()).map_or_else(|| bytes(&url), Ok);
            let _ = me.send(match r {
                Ok(b) => Do::Came(k, b),
                Err(off) => Do::Bad(k, off),
            });
        });
    }
    fn at(&mut self, i: usize) {
        self.start += 1;
        self.line.clear();
        self.bad = None;
        // (Each time anew: the sound may go somewhere else by now.)
        self.out = None;
        let s = self.first(i.clamp(self.want.from, self.want.to));
        (self.s.active, self.s.playing, self.s.loading, self.s.error) = (true, false, true, "");
        (self.s.index, self.s.basmala) = (s.i, s.basmala);
        match OutputStream::try_default().ok().and_then(|(o, h)| Sink::try_new(&h).ok().map(|k| (o, h, k))) {
            Some(o) => {
                self.out = Some(o);
                self.fetch(s)
            }
            None => (self.s.loading, self.s.error) = (false, "failed"),
        }
    }
    fn stop(&mut self) {
        self.start += 1;
        self.line.clear();
        (self.out, self.next, self.bad, self.s) = (None, None, None, State::default());
    }
    fn went(&mut self, d: Do) {
        match d {
            Do::Play(w) => {
                (self.s.from, self.s.to, self.s.who, self.s.times) = (w.from, w.to, w.who.id.clone(), w.times);
                let i = w.at;
                self.want = w;
                self.at(i)
            }
            Do::Toggle if self.s.active && !self.s.error.is_empty() => self.at(self.s.index),
            Do::Toggle if self.s.active => {
                if let Some((_, _, k)) = &self.out {
                    if k.is_paused() { k.play() } else { k.pause() }
                }
            }
            Do::Pause => {
                if let Some((_, _, k)) = &self.out {
                    k.pause()
                }
            }
            Do::By(d) if self.s.active => self.at((self.s.index as i64 + d).max(0) as usize),
            Do::Stop => self.stop(),
            Do::Came(k, b) if k == self.start => {
                let Some(s) = self.next.take() else { return };
                match (Decoder::new_mp3(Cursor::new(b)), &self.out) {
                    (Ok(d), Some((_, _, k))) => {
                        k.append(d);
                        self.line.push_back(s)
                    }
                    _ => self.bad = Some((s, "failed")),
                }
            }
            Do::Bad(k, off) if k == self.start => self.bad = self.next.take().map(|s| (s, if off { "offline" } else { "failed" })),
            _ => {}
        }
    }
    /// What has been heard meanwhile.
    fn look(&mut self) {
        let Some((_, _, k)) = &self.out else { return };
        if !self.s.active || !self.s.error.is_empty() {
            return;
        }
        while self.line.len() > k.len() {
            let was = self.line.pop_front();
            if self.line.is_empty() && self.next.is_none() && self.bad.is_none() && was.and_then(|s| self.after(s)).is_none() {
                return self.stop();
            }
        }
        let (now, paused) = (self.line.front().copied(), k.is_paused());
        if let Some(s) = now.or(self.next) {
            (self.s.index, self.s.basmala) = (s.i, s.basmala);
        }
        (self.s.playing, self.s.loading) = (now.is_some() && !paused, now.is_none());
        if let (None, Some((s, e))) = (now, self.bad) {
            (self.s.index, self.s.basmala, self.s.playing, self.s.loading, self.s.error) = (s.i, s.basmala, false, false, e);
            return;
        }
        // The next one ahead of its time: then they follow without a gap.
        if self.line.len() == 1 && self.next.is_none() && self.bad.is_none() {
            if let Some(s) = self.line.back().and_then(|s| self.after(*s)) {
                self.fetch(s)
            }
        }
    }
}

/// tell: hears how it is whenever that changes.
pub fn begin(dir: PathBuf, begins: fn(usize) -> bool, tell: impl Fn(State) + Send + 'static) -> Sender<Do> {
    let (me, all) = channel();
    let out = me.clone();
    std::thread::spawn(move || {
        let want = Want { from: 0, to: 0, at: 0, who: Reciter::default(), times: 1, round: false };
        let mut h = Host { s: State::default(), want, out: None, line: VecDeque::new(), next: None, bad: None, start: 0, me, dir, begins };
        let mut said = State::default();
        loop {
            match all.recv_timeout(Duration::from_millis(if h.s.active { 30 } else { 3_600_000 })) {
                Ok(d) => h.went(d),
                Err(RecvTimeoutError::Timeout) => {}
                Err(_) => return,
            }
            h.look();
            if h.s != said {
                said = h.s.clone();
                tell(said.clone());
            }
        }
    });
    out
}
