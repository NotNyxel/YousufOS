//! Today's weather (Open-Meteo: free, no account); the forecast is kept, so it still shows without internet.
use crate::pics::get;
use chrono::{DateTime, Local};
use serde_json::{json, Value};
use std::path::Path;

pub struct Today {
    pub temp: i64,
    pub code: i64,
    pub day: bool,
    pub hi: i64,
    pub lo: i64,
}
pub fn label(code: i64) -> &'static str {
    match code {
        0 => "Clear sky",
        1 => "Mostly clear",
        2 => "Partly cloudy",
        45 | 48 => "Fog",
        51..=57 => "Drizzle",
        61 | 63 => "Rain",
        65 => "Heavy rain",
        71..=75 => "Snow",
        80 | 81 => "Showers",
        82 => "Heavy showers",
        95.. => "Thunderstorm",
        _ => "Cloudy",
    }
}
pub fn icon(w: &Today) -> &'static str {
    match w.code {
        ..=1 => if w.day { "i:sun" } else { "i:moon" },
        2 => if w.day { "i:cloud-sun" } else { "i:cloud-moon" },
        3 => "i:cloud",
        45 | 48 => "i:cloud-fog",
        51..=57 => "i:cloud-drizzle",
        71..=77 => "i:cloud-snow",
        95.. => "i:cloud-lightning",
        _ => "i:cloud-rain",
    }
}
/// From what was kept, for this hour.
pub fn kept(dir: &Path, lat: f64, lng: f64, at: DateTime<Local>) -> Option<Today> {
    let c: Value = serde_json::from_slice(&std::fs::read(dir.join("weather.json")).ok()?).ok()?;
    if (c["lat"].as_f64()? - lat).abs() > 0.05 || (c["lng"].as_f64()? - lng).abs() > 0.05 {
        return None;
    }
    let (h, d) = (&c["hourly"], &c["daily"]);
    let place = |a: &Value, s: String| a.as_array()?.iter().position(|x| *x == s.as_str());
    let i = place(&h["time"], at.format("%Y-%m-%dT%H:00").to_string())?;
    let j = place(&d["time"], at.format("%Y-%m-%d").to_string())?;
    let n = |v: &Value, i: usize| v[i].as_f64().map(|x| (x + 0.5).floor() as i64);
    Some(Today { temp: n(&h["temperature_2m"], i)?, code: n(&h["weather_code"], i)?, day: h["is_day"][i] == 1, hi: n(&d["temperature_2m_max"], j)?, lo: n(&d["temperature_2m_min"], j)? })
}
/// (Away from the screen's own thread.)
pub fn fetch(dir: &Path, lat: f64, lng: f64) -> Option<()> {
    let d: Value = serde_json::from_slice(&get(&format!("https://api.open-meteo.com/v1/forecast?latitude={lat}&longitude={lng}&hourly=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=16"))?).ok()?;
    std::fs::write(dir.join("weather.json"), json!({ "lat": lat, "lng": lng, "hourly": d["hourly"], "daily": d["daily"] }).to_string()).ok()
}
