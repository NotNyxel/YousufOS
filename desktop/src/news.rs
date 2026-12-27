//! Headlines: read every ten minutes, the last ones kept for when there's no internet.
use crate::pics::get;
use serde_json::{json, Value};
use std::{collections::BTreeMap, path::Path};

#[derive(Clone)]
pub struct Item {
    pub title: String,
    pub link: String,
    pub at: i64,
}
pub type All = BTreeMap<String, Vec<Item>>;

pub fn kept(dir: &Path) -> All {
    let v: Value = std::fs::read(dir.join("news.json")).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default();
    v.as_object().map_or(All::new(), |o| {
        o.iter().map(|(k, l)| (k.clone(), l.as_array().into_iter().flatten().map(|x| Item { title: x["t"].as_str().unwrap_or("").into(), link: x["l"].as_str().unwrap_or("").into(), at: x["d"].as_i64().unwrap_or(0) }).collect())).collect()
    })
}
/// feeds: (name, address).
pub fn fetch(dir: &Path, feeds: &[(String, String)]) -> All {
    let old = kept(dir);
    let mut some = false;
    let out: All = feeds
        .iter()
        .map(|(n, url)| {
            let l = get(url).and_then(|b| read(&String::from_utf8_lossy(&b), url.contains("news.google."))).unwrap_or_default();
            some |= !l.is_empty();
            (n.clone(), if l.is_empty() { old.get(n).cloned().unwrap_or_default() } else { l })
        })
        .collect();
    if some {
        let j: serde_json::Map<String, Value> = out.iter().map(|(k, l)| (k.clone(), l.iter().map(|x| json!({ "t": x.title, "l": x.link, "d": x.at })).collect())).collect();
        let _ = std::fs::write(dir.join("news.json"), Value::Object(j).to_string());
    }
    out
}
pub fn read(xml: &str, google: bool) -> Option<Vec<Item>> {
    let opt = roxmltree::ParsingOptions { allow_dtd: true, ..Default::default() };
    let doc = roxmltree::Document::parse_with_options(xml.trim_start(), opt).ok()?;
    let mut out = vec![];
    for q in doc.descendants().filter(|n| matches!(n.tag_name().name(), "item" | "entry")).take(20) {
        let t = |k: &[&str]| q.children().find(|n| k.contains(&n.tag_name().name())).map(|n| n.text().unwrap_or("").trim().to_string()).unwrap_or_default();
        let mut title = t(&["title"]);
        if google {
            // "The headline - The paper"
            if let Some(i) = title.rfind(" - ") {
                title.truncate(i)
            }
        }
        let link = q.children().find(|n| n.tag_name().name() == "link").map(|n| n.attribute("href").map(String::from).unwrap_or_else(|| n.text().unwrap_or("").trim().into())).unwrap_or_default();
        let d = t(&["pubDate", "published", "updated"]);
        let at = chrono::DateTime::parse_from_rfc2822(&d).or_else(|_| chrono::DateTime::parse_from_rfc3339(&d)).map_or_else(|_| chrono::Utc::now().timestamp_millis(), |x| x.timestamp_millis());
        if !title.is_empty() {
            out.push(Item { title, link, at })
        }
    }
    Some(out)
}
