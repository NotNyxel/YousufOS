//! Prayer times: the same astronomy as before (Meeus, as in the Adhan library), to the minute; and the Umm al-Qura calendar.
use crate::store::{Store, Words};
use chrono::{DateTime, Datelike, Days, Local, NaiveDate};
use serde_json::Value;
use std::f64::consts::PI;

const R: f64 = PI / 180.0;
fn unwind(a: f64, m: f64) -> f64 {
    a - m * (a / m).floor()
}
fn turn(a: f64) -> f64 {
    unwind(a, 360.0)
}
struct Sun {
    dec: f64,
    ra: f64,
    sid: f64,
}
fn sun(jd: f64) -> Sun {
    let t = (jd - 2451545.0) / 36525.0;
    let l0 = turn(280.4664567 + 36000.76983 * t + 0.0003032 * t * t);
    let lp = turn(218.3165 + 481267.8813 * t);
    let om = turn(125.04452 - 1934.136261 * t + 0.0020708 * t * t + t * t * t / 450000.0);
    let m = turn(357.52911 + 35999.05029 * t - 0.0001537 * t * t) * R;
    let c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * m.sin() + (0.019993 - 0.000101 * t) * (2.0 * m).sin() + 0.000289 * (3.0 * m).sin();
    let lam = turn(l0 + c - 0.00569 - 0.00478 * ((125.04 - 1934.136 * t) * R).sin()) * R;
    let th = turn(280.46061837 + 360.98564736629 * (jd - 2451545.0) + 0.000387933 * t * t - t * t * t / 38710000.0);
    let dpsi = -17.2 / 3600.0 * (om * R).sin() - 1.32 / 3600.0 * (2.0 * l0 * R).sin() - 0.23 / 3600.0 * (2.0 * lp * R).sin() + 0.21 / 3600.0 * (2.0 * om * R).sin();
    let deps = 9.2 / 3600.0 * (om * R).cos() + 0.57 / 3600.0 * (2.0 * l0 * R).cos() + 0.1 / 3600.0 * (2.0 * lp * R).cos() - 0.09 / 3600.0 * (2.0 * om * R).cos();
    let e0 = 23.439291 - 0.013004167 * t - 0.0000001639 * t * t + 0.0000005036 * t * t * t;
    let e = (e0 + 0.00256 * ((125.04 - 1934.136 * t) * R).cos()) * R;
    Sun { dec: (e.sin() * lam.sin()).asin() / R, ra: turn((e.cos() * lam.sin()).atan2(lam.cos()) / R), sid: th + dpsi * ((e0 + deps) * R).cos() }
}
struct Day {
    s: Sun,
    before: Sun,
    after: Sun,
    m0: f64,
    transit: f64,
    lat: f64,
    lng: f64,
}
impl Day {
    fn new(d: NaiveDate, lat: f64, lng: f64) -> Day {
        let (y, m) = (d.year(), d.month() as i32);
        let (yy, mm) = if m > 2 { (y, m) } else { (y - 1, m + 12) };
        let a = yy / 100;
        let b = 2 - a + a / 4;
        let jd = (365.25 * (yy + 4716) as f64).trunc() + (30.6001 * (mm + 1) as f64).trunc() + d.day() as f64 + b as f64 - 1524.5;
        let (s, before, after) = (sun(jd), sun(jd - 1.0), sun(jd + 1.0));
        let q = unwind((s.ra - lng - s.sid) / 360.0, 1.0);
        let want = unwind((12.0 - lng / 15.0) / 24.0, 1.0);
        let m0 = if q - want > 0.5 { q - 1.0 } else if want - q > 0.5 { q + 1.0 } else { q };
        let mut x = Day { s, before, after, m0, transit: 0.0, lat, lng };
        let mut h = turn(x.s.sid + 360.985647 * m0) + lng - turn(x.ra(m0));
        if !(-180.0..=180.0).contains(&h) {
            h -= 360.0 * (h / 360.0 + 0.5).floor();
        }
        x.transit = (m0 + h / -360.0) * 24.0;
        x
    }
    fn ra(&self, n: f64) -> f64 {
        let (a, b) = (turn(self.s.ra - self.before.ra), turn(self.after.ra - self.s.ra));
        self.s.ra + n / 2.0 * (a + b + n * (b - a))
    }
    fn at(&self, angle: f64, late: bool) -> f64 {
        let (lat, dec) = (self.lat * R, self.s.dec * R);
        let h0 = (((angle * R).sin() - lat.sin() * dec.sin()) / (lat.cos() * dec.cos())).acos() / R;
        let m = if late { self.m0 + h0 / 360.0 } else { self.m0 - h0 / 360.0 };
        let (d1, d2) = (self.s.dec - self.before.dec, self.after.dec - self.s.dec);
        let d = (self.s.dec + m / 2.0 * (d1 + d2 + m * (d2 - d1))) * R;
        let h = (turn(self.s.sid + 360.985647 * m) + self.lng - turn(self.ra(m))) * R;
        let alt = (lat.sin() * d.sin() + lat.cos() * d.cos() * h.cos()).asin() / R;
        (m + (alt - angle) / (360.0 * d.cos() * lat.cos() * h.sin())) * 24.0
    }
    fn asr(&self, shadow: f64) -> f64 {
        self.at((1.0 / (shadow + ((self.lat - self.s.dec).abs() * R).tan())).atan() / R, true)
    }
}
/// fajr°, isha°, isha minutes, maghrib°, then minutes for fajr…isha; up: the next full minute.
struct How {
    f: f64,
    i: f64,
    wait: f64,
    mg: f64,
    adj: [i64; 6],
    up: bool,
}
fn how(m: &str) -> How {
    let noon = [0, 0, 1, 0, 0, 0];
    let h = |f, i, wait, adj| How { f, i, wait, mg: 0.0, adj, up: false };
    match m {
        "ummalqura" => h(18.5, 0.0, 90.0, [0; 6]),
        "mwl" => h(18.0, 17.0, 0.0, noon),
        "egypt" => h(19.5, 17.5, 0.0, noon),
        "karachi" => h(18.0, 18.0, 0.0, noon),
        "isna" => h(15.0, 15.0, 0.0, noon),
        "qatar" => h(18.0, 0.0, 90.0, [0; 6]),
        "kuwait" => h(18.0, 17.5, 0.0, [0; 6]),
        "singapore" => How { up: true, ..h(20.0, 18.0, 0.0, noon) },
        "turkey" => h(18.0, 17.0, 0.0, [0, -7, 5, 4, 7, 0]),
        "tehran" => How { mg: 4.5, ..h(17.7, 14.0, 0.0, [0; 6]) },
        "moonsighting" => h(18.0, 18.0, 0.0, [0, 0, 5, 0, 3, 0]),
        _ => h(18.2, 18.2, 0.0, [0, -3, 3, 3, 3, 0]),
    }
}
fn since(d: NaiveDate, lat: f64) -> i32 {
    let leap = NaiveDate::from_ymd_opt(d.year(), 2, 29).is_some();
    let (n, doy) = (if leap { 366 } else { 365 }, d.ordinal() as i32);
    if lat >= 0.0 {
        let x = doy + 10;
        if x >= n { x - n } else { x }
    } else {
        let x = doy - if leap { 173 } else { 172 };
        if x < 0 { x + n } else { x }
    }
}
fn season(v: [f64; 4], n: i32) -> f64 {
    let [a, b, c, d] = v;
    let n = n as f64;
    if n < 91.0 { a + (b - a) / 91.0 * n } else if n < 137.0 { b + (c - b) / 46.0 * (n - 91.0) } else if n < 183.0 { c + (d - c) / 46.0 * (n - 137.0) } else if n < 229.0 { d + (c - d) / 46.0 * (n - 183.0) } else if n < 275.0 { c + (b - c) / 46.0 * (n - 229.0) } else { b + (a - b) / 91.0 * (n - 275.0) }
}
pub const KEYS: [&str; 6] = ["fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha"];
pub const EN: [&str; 6] = ["Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"];
pub const AR: [&str; 6] = ["الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"];

/// fajr, sunrise, dhuhr, asr, maghrib, isha (milliseconds since 1970).
pub fn of(day: NaiveDate, lat: f64, lng: f64, method: &str, hanafi: bool, extra: &Value) -> [i64; 6] {
    let how = how(method);
    let utc = day.and_hms_opt(0, 0, 0).unwrap().and_utc().timestamp_millis() as f64;
    let time = |h: f64, from: f64| {
        let hh = h.floor();
        let mm = ((h - hh) * 60.0).floor();
        let ss = ((h - (hh + mm / 60.0)) * 3600.0).floor();
        from + (hh * 3600.0 + mm * 60.0 + ss) * 1000.0
    };
    let round = |v: f64| (v + 0.5).floor();
    let a = Day::new(day, lat, lng);
    let b = Day::new(day + Days::new(1), lat, lng);
    let edge = -50.0 / 60.0;
    let (rise, set) = (time(a.at(edge, false), utc), time(a.at(edge, true), utc));
    let night = (time(b.at(edge, false), utc + 86400000.0) - set) / 1000.0;
    let moon = method == "moonsighting";
    let share = if lat > 48.0 { 1.0 / 7.0 } else { 0.5 };
    let (n, al) = (since(day, lat), lat.abs() / 55.0);
    let mut fajr = time(a.at(-how.f, false), utc);
    if moon && lat >= 55.0 {
        fajr = rise - night / 7.0 * 1000.0
    }
    let safe = if moon { rise + round(season([75.0 + 28.65 * al, 75.0 + 19.44 * al, 75.0 + 32.74 * al, 75.0 + 48.1 * al], n) * -60.0) * 1000.0 } else { rise - share * night * 1000.0 };
    if fajr.is_nan() || safe > fajr {
        fajr = safe
    }
    let mut isha = set + how.wait * 60000.0;
    if how.wait == 0.0 {
        isha = time(a.at(-how.i, true), utc);
        if moon && lat >= 55.0 {
            isha = set + night / 7.0 * 1000.0
        }
        let safe = if moon { set + round(season([75.0 + 25.6 * al, 75.0 + 2.05 * al, 75.0 - 9.21 * al, 75.0 + 6.14 * al], n) * 60.0) * 1000.0 } else { set + share * night * 1000.0 };
        if isha.is_nan() || safe < isha {
            isha = safe
        }
    }
    let mut mag = set;
    if how.mg > 0.0 {
        let x = time(a.at(-how.mg, true), utc);
        if set < x && isha > x {
            mag = x
        }
    }
    let all = [fajr, rise, time(a.transit, utc), time(a.asr(if hanafi { 2.0 } else { 1.0 }), utc), mag, isha];
    std::array::from_fn(|i| {
        let t = (all[i] + ((how.adj[i] + extra[KEYS[i]].as_f64().unwrap_or(0.0) as i64) * 60000) as f64).floor() as i64;
        let s = (t.div_euclid(1000)).rem_euclid(60);
        t + (if how.up || s >= 30 { 60 - s } else { -s }) * 1000
    })
}

/// Everything a screen needs to know about now.
#[derive(Clone)]
pub struct Now {
    pub today: [i64; 6],
    pub tomorrow: [i64; 6],
    pub next: usize,
    pub next_at: i64,
    pub is_tomorrow: bool,
    pub current: Option<usize>,
    pub progress: f32,
    pub night: bool,
}
pub fn now(o: &Store, at: DateTime<Local>) -> Now {
    let day = |n: i64| of(at.date_naive() + chrono::TimeDelta::days(n), o.num("location.lat", 25.3463), o.num("location.lng", 55.4209), &o.str("prayer.method"), o.str("prayer.madhab") == "hanafi", o.get("prayer.adjustments"));
    let (today, now) = (day(0), at.timestamp_millis());
    let n = (0..6).find(|&i| i != 1 && today[i] > now);
    let tomorrow = day(1);
    let next_at = n.map_or_else(|| tomorrow[0], |i| today[i]);
    let (mut current, mut last) = (None, day(-1)[5]);
    for (i, t) in today.iter().enumerate() {
        if *t <= now {
            current = (i != 1).then_some(i);
            last = *t;
        }
    }
    if now < today[0] {
        current = Some(5)
    }
    let progress = if next_at > last { ((now - last) as f32 / (next_at - last) as f32).clamp(0.0, 1.0) } else { 0.0 };
    Now { night: now >= today[4] || now < today[1], today, tomorrow, next: n.unwrap_or(0), next_at, is_tomorrow: n.is_none(), current, progress }
}
pub fn left(ms: i64, t: &Words) -> String {
    let n = ((ms as f64 / 60000.0 + 0.5).floor() as i64).max(0);
    let (h, m) = ((n / 60).to_string(), (n % 60).to_string());
    if n < 60 { t.with("{m} min", &[("m", &m)]) } else if n % 60 == 0 { t.with("{h} hr", &[("h", &h)]) } else { t.with("{h} hr {m} min", &[("h", &h), ("m", &m)]) }
}

const HIJRI_EN: [&str; 12] = ["Muharram", "Safar", "Rabi I", "Rabi II", "Jumada I", "Jumada II", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"];
const HIJRI_AR: [&str; 12] = ["محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"];
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Hijri {
    pub day: i64,
    pub month: usize,
    pub year: i64,
}
impl Hijri {
    pub fn name(&self, ar: bool) -> String {
        format!("{} {} {} {}", self.day, if ar { HIJRI_AR } else { HIJRI_EN }[self.month - 1], self.year, if ar { "هـ" } else { "AH" })
    }
}
/// From the table that comes with YousufOS: how long every month is.
pub struct Calendar {
    from: i64,
    starts: Vec<i64>,
}
pub struct Event {
    pub key: &'static str,
    pub en: &'static str,
    pub ar: &'static str,
    month: usize,
    day: i64,
}
const EVENTS: [Event; 6] = [
    Event { key: "ramadan", en: "Ramadan begins", ar: "بداية رمضان", month: 9, day: 1 },
    Event { key: "fitr", en: "Eid al-Fitr", ar: "عيد الفطر", month: 10, day: 1 },
    Event { key: "arafah", en: "Day of Arafah", ar: "يوم عرفة", month: 12, day: 9 },
    Event { key: "adha", en: "Eid al-Adha", ar: "عيد الأضحى", month: 12, day: 10 },
    Event { key: "newyear", en: "Islamic New Year", ar: "رأس السنة الهجرية", month: 1, day: 1 },
    Event { key: "ashura", en: "Day of Ashura", ar: "يوم عاشوراء", month: 1, day: 10 },
];
impl Calendar {
    pub fn new(o: &Store) -> Calendar {
        let q = &o.base["hijri"];
        let mut d = q["day"].as_i64().unwrap_or(0);
        let mut starts = vec![d];
        for c in q["months"].as_str().unwrap_or("").bytes() {
            d += 29 + (c - b'0') as i64;
            starts.push(d);
        }
        Calendar { from: q["from"].as_i64().unwrap_or(1440), starts }
    }
    pub fn of(&self, at: NaiveDate, plus: i64) -> Hijri {
        let d = (at - NaiveDate::from_ymd_opt(1970, 1, 1).unwrap()).num_days() + plus;
        let i = self.starts.partition_point(|x| *x <= d).saturating_sub(1).min(self.starts.len() - 2);
        Hijri { day: d - self.starts[i] + 1, month: i % 12 + 1, year: self.from + i as i64 / 12 }
    }
    /// The next great days: in how many days, and their date.
    pub fn coming(&self, from: DateTime<Local>, plus: i64) -> Vec<(&'static Event, DateTime<Local>, i64, Hijri)> {
        let mut out: Vec<(&'static Event, DateTime<Local>, i64, Hijri)> = vec![];
        for i in 0..400 {
            let d = from + chrono::TimeDelta::days(i);
            let h = self.of(d.date_naive(), plus);
            if let Some(e) = EVENTS.iter().find(|e| e.month == h.month && e.day == h.day && !out.iter().any(|x| x.0.key == e.key)) {
                out.push((e, d, i, h));
            }
            if out.len() == EVENTS.len() {
                break;
            }
        }
        out
    }
}
