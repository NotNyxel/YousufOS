//! The family's settings: the same file the web version keeps, on top of the first settings; and the words of their language.
use chrono::{DateTime, Datelike, Local, Timelike};
use serde_json::{Map, Value};
use std::path::PathBuf;

pub struct Store {
    /// What comes with YousufOS (native/data.json).
    pub base: Value,
    pub all: Value,
    pub words: Words,
    /// Where it comes from, and where this keeps things.
    pub res: PathBuf,
    pub dir: PathBuf,
}

fn merge(a: &mut Value, b: Value) {
    match (a, b) {
        (Value::Object(a), Value::Object(b)) => {
            for (k, v) in b {
                merge(a.entry(k).or_insert(Value::Null), v);
            }
        }
        (a, b) => *a = b,
    }
}

impl Store {
    pub fn new(res: PathBuf, dir: PathBuf, own: Value) -> std::io::Result<Store> {
        let base: Value = serde_json::from_slice(&std::fs::read(res.join("native/data.json"))?)?;
        let mut o = Store { base, all: Value::Null, words: Words::default(), res, dir };
        o.put(own);
        Ok(o)
    }
    /// Changed settings.
    pub fn put(&mut self, own: Value) {
        self.all = self.base["defaults"].clone();
        self.all["effects"] = "balanced".into();
        merge(&mut self.all, own);
        let lang = self.str("language");
        if self.words.lang != lang {
            self.words = Words::new(self, &lang);
        }
    }
    /// One of them, changed here.
    pub fn set(&mut self, path: &str, v: Value) {
        let mut o = &mut self.all;
        for k in path.split('.') {
            if !o.is_object() {
                *o = Value::Object(Map::new())
            }
            o = &mut o[k];
        }
        *o = v;
        let lang = self.str("language");
        if self.words.lang != lang {
            self.words = Words::new(self, &lang);
        }
    }
    pub fn get(&self, path: &str) -> &Value {
        path.split('.').fold(&self.all, |o, k| &o[k])
    }
    pub fn str(&self, path: &str) -> String {
        self.get(path).as_str().unwrap_or("").to_string()
    }
    pub fn num(&self, path: &str, or: f64) -> f64 {
        self.get(path).as_f64().unwrap_or(or)
    }
    pub fn int(&self, path: &str, or: i64) -> i64 {
        self.get(path).as_f64().map_or(or, |x| x as i64)
    }
    pub fn on(&self, path: &str, or: bool) -> bool {
        self.get(path).as_bool().unwrap_or(or)
    }
    pub fn arr(&self, path: &str) -> &[Value] {
        self.get(path).as_array().map_or(&[], |a| a)
    }
    pub fn list(&self, name: &str) -> &[Value] {
        self.base[name].as_array().map_or(&[], |a| a)
    }
}
pub fn text(v: &Value, k: &str) -> String {
    v[k].as_str().unwrap_or("").to_string()
}

/// The English text is the key.
#[derive(Default)]
pub struct Words {
    pub lang: String,
    pub rtl: bool,
    dict: Map<String, Value>,
    dates: Value,
}
impl Words {
    fn new(o: &Store, code: &str) -> Words {
        let l = o.list("languages");
        let info = l.iter().find(|x| x["code"] == code).unwrap_or(&l[0]);
        let lang = text(info, "code");
        let dict = std::fs::read(o.res.join(format!("native/words/{lang}.json"))).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default();
        Words { rtl: info["dir"] == "rtl", dates: o.base["dates"][&lang].clone(), dict, lang }
    }
    pub fn say(&self, s: &str) -> String {
        self.dict.get(s).and_then(|x| x.as_str()).filter(|x| !x.is_empty()).unwrap_or(s).to_string()
    }
    /// With something filled in: "in {time}".
    pub fn with(&self, s: &str, v: &[(&str, &str)]) -> String {
        v.iter().fold(self.say(s), |o, (k, x)| o.replace(&format!("{{{k}}}"), x))
    }
    /// Month names of the Islamic calendar in Arabic letters.
    pub fn arabic(&self) -> bool {
        matches!(self.lang.as_str(), "ar" | "ur" | "fa")
    }
    pub fn date(&self, d: &DateTime<Local>, how: &str) -> String {
        let q = &self.dates[how];
        let g = |v: &Value, i: u32| v[i as usize].as_str().unwrap_or("").to_string();
        text(q, "p")
            .replace("{w}", &g(&q["w"], d.weekday().num_days_from_sunday()))
            .replace("{m}", &g(&q["m"], d.month0()))
            .replace("{d}", &d.day().to_string())
            .replace("{y}", &d.year().to_string())
    }
    pub fn time(&self, d: &DateTime<Local>, h24: bool) -> String {
        if h24 {
            return format!("{:02}:{:02}", d.hour(), d.minute());
        }
        let (pm, h) = d.hour12();
        text(&self.dates, "time").replace("{h}", &h.to_string()).replace("{mm}", &format!("{:02}", d.minute())).replace("{a}", self.dates["half"][pm as usize].as_str().unwrap_or(""))
    }
}
