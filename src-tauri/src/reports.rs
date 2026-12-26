//! Bug reports: kept on the TV (the last ten) for the phone panel, and sent
//! with their clip to the family's own Discord.
use std::{fs, path::{Path, PathBuf}, time::Duration};

use serde_json::{json, Value};
use tauri::AppHandle;

const KEEP: usize = 10;

fn dir(app: &AppHandle) -> PathBuf {
    crate::admin::app_data_dir(app).join("reports")
}
fn good_id(id: &str) -> bool {
    id.len() == 16 && id.chars().all(|c| c.is_ascii_hexdigit())
}

/// Saves a report. clip: the video the TV just made (only from the reports folder).
fn add(dir: &Path, mut report: Value, clip: Option<&str>) -> Result<String, String> {
    fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    let id = crate::admin::random_hex(8);
    let moved = clip.map(Path::new).filter(|p| p.parent().and_then(|p| p.canonicalize().ok()) == dir.canonicalize().ok()).is_some_and(|p| fs::rename(p, dir.join(format!("{id}.mp4"))).is_ok());
    report["id"] = json!(id);
    report["clip"] = json!(moved);
    fs::write(dir.join(format!("{id}.json")), report.to_string()).map_err(|e| e.to_string())?;
    for old in list(dir).iter().skip(KEEP) {
        remove(dir, old["id"].as_str().unwrap_or(""));
    }
    Ok(id)
}

/// Newest first.
fn list(dir: &Path) -> Vec<Value> {
    let mut l: Vec<Value> = fs::read_dir(dir)
        .map(|d| d.flatten().filter(|e| e.path().extension().is_some_and(|x| x == "json")).filter_map(|e| serde_json::from_str(&fs::read_to_string(e.path()).ok()?).ok()).collect())
        .unwrap_or_default();
    l.sort_by_key(|r| std::cmp::Reverse(r["at"].as_u64().unwrap_or(0)));
    l
}
fn remove(dir: &Path, id: &str) {
    if good_id(id) {
        let _ = fs::remove_file(dir.join(format!("{id}.json")));
        let _ = fs::remove_file(dir.join(format!("{id}.mp4")));
    }
}

pub fn all(app: &AppHandle) -> Value {
    json!({ "reports": list(&dir(app)) })
}
pub fn delete(app: &AppHandle, id: &str) {
    remove(&dir(app), id)
}
pub fn clip(app: &AppHandle, id: &str) -> Option<Vec<u8>> {
    good_id(id).then(|| fs::read(dir(app).join(format!("{id}.mp4"))).ok()).flatten()
}

#[tauri::command]
pub fn report_add(app: AppHandle, report: Value, clip: Option<String>) -> Result<String, String> {
    add(&dir(&app), report, clip.as_deref())
}

/// A message with its clip to Discord (`id`: the saved report). Nowhere else: a clip never goes to another site.
#[tauri::command]
pub async fn report_send(app: AppHandle, id: String, url: String, headers: Vec<(String, String)>, message: String) -> Result<(u16, String), String> {
    if !(url.starts_with("https://discord.com/api/") || url.starts_with("https://discordapp.com/api/") || url.starts_with("https://ptb.discord.com/api/") || url.starts_with("https://canary.discord.com/api/")) {
        return Err("only to Discord".into());
    }
    let bytes = clip(&app, &id).ok_or("no clip")?;
    let edge = format!("yousufos{}", crate::admin::random_hex(12));
    let body = multipart(&edge, &message, &bytes);
    let mut r = crate::http().post(&url).timeout(Duration::from_secs(90)).header("Content-Type", format!("multipart/form-data; boundary={edge}"));
    for (k, v) in &headers {
        if !k.eq_ignore_ascii_case("content-type") {
            r = r.header(k.as_str(), v.as_str());
        }
    }
    match r.body(body).send().await {
        Ok(res) => {
            let s = res.status().as_u16();
            Ok((s, res.text().await.unwrap_or_default()))
        }
        Err(e) => Ok((0, e.to_string())),
    }
}

fn multipart(edge: &str, message: &str, clip: &[u8]) -> Vec<u8> {
    let mut b = Vec::with_capacity(clip.len() + message.len() + 400);
    b.extend_from_slice(format!("--{edge}\r\nContent-Disposition: form-data; name=\"payload_json\"\r\nContent-Type: application/json\r\n\r\n{message}\r\n--{edge}\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\"bug.mp4\"\r\nContent-Type: video/mp4\r\n\r\n").as_bytes());
    b.extend_from_slice(clip);
    b.extend_from_slice(format!("\r\n--{edge}--\r\n").as_bytes());
    b
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn keeps_the_last_ten() {
        let d = std::env::temp_dir().join(format!("yos-reports-{}", crate::admin::random_hex(4)));
        fs::create_dir_all(&d).unwrap();
        let clip = d.join("clip-new.mp4");
        fs::write(&clip, b"video").unwrap();
        let first = add(&d, json!({ "at": 1 }), clip.to_str()).unwrap();
        assert!(d.join(format!("{first}.mp4")).exists() && !clip.exists());
        // Not from the reports folder: left where it is.
        let other = std::env::temp_dir().join("yos-other.txt");
        fs::write(&other, b"x").unwrap();
        let id = add(&d, json!({ "at": 2 }), other.to_str()).unwrap();
        assert!(other.exists() && !d.join(format!("{id}.mp4")).exists());
        for i in 3..13 {
            add(&d, json!({ "at": i }), None).unwrap();
        }
        let l = list(&d);
        assert_eq!((l.len(), l[0]["at"].as_u64()), (KEEP, Some(12)));
        assert!(!d.join(format!("{first}.mp4")).exists());
        assert!(!good_id("../../etc/passwd"));
        let _ = fs::remove_dir_all(&d);
        let _ = fs::remove_file(other);
    }
}
