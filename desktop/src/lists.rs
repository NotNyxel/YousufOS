//! The internet's channels: every free one iptv-org lists (about 12,000) and the Free-TV
//! project's checked list, by kind, country or language, from the parts of the world chosen in
//! Settings -> Live TV; playlists of one's own; and finding one by its name.
use crate::store::{text, Store};
use serde_json::{json, Value};
use std::{
    collections::{HashMap, HashSet},
    io::Read,
    path::Path,
    sync::{Arc, Mutex},
    time::{Duration, SystemTime},
};
use unicode_normalization::UnicodeNormalization;

/// A channel.
#[derive(Clone, Default, Debug, PartialEq)]
pub struct Stream {
    pub name: String,
    pub url: String,
    pub logo: String,
    pub group: String,
    pub ua: String,
    pub referer: String,
    pub light: bool,
    pub radio: bool,
    pub country: String,
    /// Lines "Name: value".
    pub headers: Vec<String>,
    pub camera: bool,
    id: String,
    geo: bool,
    seldom: bool,
    org: bool,
}
pub type Ch = Arc<Stream>;
impl Stream {
    pub fn of(v: &Value) -> Stream {
        let g = |k: &str| text(v, k);
        Stream { name: g("name"), url: g("url"), logo: g("logo"), group: g("group"), ua: g("ua"), referer: g("ref"), light: v["light"] == true, radio: v["radio"] == true, country: g("country"), ..Default::default() }
    }
    /// As the settings keep it.
    pub fn json(&self) -> Value {
        let mut v = json!({ "name": self.name, "url": self.url, "logo": self.logo });
        for (k, s) in [("group", &self.group), ("ua", &self.ua), ("ref", &self.referer)] {
            if !s.is_empty() {
                v[k] = json!(s)
            }
        }
        if self.light {
            v["light"] = json!(true)
        }
        v
    }
}
#[derive(Clone, Debug)]
pub struct Group {
    pub id: String,
    pub label: String,
    pub list: Vec<Ch>,
}

// ------------------------------------------------------------ from the internet
/// Not older than that many hours, or fetched; an old one when that fails.
fn page(dir: &Path, url: &str, hours: u64) -> Option<String> {
    let f = dir.join("lists").join(format!("{:016x}", url.bytes().fold(0xcbf29ce484222325u64, |h, b| (h ^ b as u64).wrapping_mul(0x100000001b3))));
    let young = std::fs::metadata(&f).and_then(|m| m.modified()).is_ok_and(|t| SystemTime::now().duration_since(t).map_or(true, |d| d < Duration::from_secs(hours * 3600)));
    if young {
        if let Ok(s) = std::fs::read_to_string(&f) {
            return Some(s);
        }
    }
    let get = || {
        let r = ureq::AgentBuilder::new().timeout_connect(Duration::from_secs(10)).timeout(Duration::from_secs(60)).user_agent("Mozilla/5.0 (X11; Linux x86_64) YousufOS").build().get(url).call().ok()?;
        let mut b = vec![];
        r.into_reader().take(40_000_000).read_to_end(&mut b).ok()?;
        Some(String::from_utf8_lossy(&b).into_owned())
    };
    match get() {
        Some(s) => {
            let _ = std::fs::create_dir_all(dir.join("lists"));
            let t = f.with_extension("new");
            if std::fs::write(&t, &s).is_ok() {
                let _ = std::fs::rename(&t, &f);
            }
            Some(s)
        }
        None => std::fs::read_to_string(&f).ok(),
    }
}
/// The words name="value" of a line.
fn attrs(l: &str) -> HashMap<&str, &str> {
    let mut out = HashMap::new();
    let mut rest = l;
    while let Some(i) = rest.find("=\"") {
        let k = rest[..i].rsplit(|c: char| !(c.is_ascii_alphanumeric() || c == '-' || c == '_')).next().unwrap_or("");
        let after = &rest[i + 2..];
        let Some(j) = after.find('"') else { break };
        out.insert(k, &after[..j]);
        rest = &after[j + 1..];
    }
    out
}
/// Without what the lists put after a name: "(720p)", "[Not 24/7]", Ⓖ.
fn bare(t: &str) -> String {
    let mut out = String::new();
    let mut rest = t;
    while let Some(i) = rest.find(['(', '[', 'Ⓢ', 'Ⓨ', 'Ⓖ']) {
        out.push_str(&rest[..i]);
        let c = rest[i..].chars().next().unwrap();
        let after = &rest[i + c.len_utf8()..];
        rest = after;
        match c {
            '(' => match after.find(')') {
                Some(j) if after[..j].strip_suffix(['p', 'P']).is_some_and(|n| !n.is_empty() && n.bytes().all(|b| b.is_ascii_digit())) => rest = &after[j + 1..],
                _ => out.push('('),
            },
            '[' => match after.find(']') {
                Some(j) => rest = &after[j + 1..],
                None => out.push('['),
            },
            _ => {}
        }
        out.push(if out.ends_with(['(', '[']) { '\u{0}' } else { ' ' });
    }
    out.push_str(rest);
    let s = out.replace('\u{0}', "").split_whitespace().collect::<Vec<_>>().join(" ");
    if s.is_empty() { t.into() } else { s }
}
fn parse(all: &str, org: bool) -> Vec<Stream> {
    let mut out = vec![];
    let mut now: Option<(&str, HashMap<&str, &str>)> = None;
    let (mut ua, mut referer) = ("", "");
    for l in all.lines().map(str::trim).filter(|l| !l.is_empty()) {
        if l.starts_with("#EXTINF") {
            now = Some((l.rsplit(',').next().unwrap_or("").trim(), attrs(l)));
            (ua, referer) = ("", "");
        } else if let Some(o) = l.strip_prefix("#EXTVLCOPT:") {
            match o.split_once('=') {
                Some(("http-user-agent", v)) => ua = v,
                Some(("http-referrer", v)) => referer = v,
                _ => {}
            }
        } else if !l.starts_with('#') {
            let Some((t, at)) = now.take() else { continue };
            // Web pages aren't streams.
            if !(l.starts_with("http://") || l.starts_with("https://")) || ["youtube.com", "youtu.be", "twitch.tv", "dailymotion.com/video"].iter().any(|p| l.contains(p)) {
                continue;
            }
            let g = |k: &str| at.get(k).copied().unwrap_or("");
            let id = g("tvg-id").split('@').next().unwrap_or("");
            let end = id.rsplit_once('.').map_or("", |x| x.1);
            let from = if (2..=3).contains(&end.len()) && end.bytes().all(|b| b.is_ascii_alphabetic()) { end } else { "" };
            let low = t.to_lowercase();
            out.push(Stream {
                name: bare(t), url: l.into(), logo: g("tvg-logo").into(), group: g("group-title").split(';').next().unwrap_or("").trim().into(), ua: ua.into(), referer: referer.into(), light: false, radio: false, headers: vec![], camera: false,
                country: if g("tvg-country").is_empty() { from } else { g("tvg-country") }.to_lowercase(), id: id.into(), geo: low.contains("geo-blocked") || t.contains('Ⓖ'), seldom: low.contains("not 24/7"), org,
            });
        }
    }
    out
}

// ------------------------------------------------------------ what kind it is
/// One of these in the (small) name.
fn any(n: &str, l: &[&str]) -> bool {
    l.iter().any(|x| n.contains(x))
}
fn guess(name: &str) -> &'static str {
    let n = &name.to_lowercase();
    const ALL: [(&str, &[&str]); 17] = [
        ("Religious", &["قرآن", "القران", "سنة", "إسلام", "اسلام"]), ("News", &["أخبار", "اخبار", "نيوز"]), ("Kids", &["أطفال", "اطفال", "كرتون"]), ("Sports", &["رياض", "سبورت"]), ("Movies", &["أفلام", "افلام", "سينما"]), ("Series", &["دراما", "مسلسلات", "حكايات"]),
        ("Religious", &["quran", "qur'an", "sunnah", "islam", "iqraa", "azhari", "majd", "huda", "resalah", "noor", "karma", "aghapy", "ctv coptic", "miracle"]),
        ("News", &["news", "akhbar", "ekhbari", "jazeera", "arabiya", "hadath", "asharq", "cnbc", "bloomberg", "france 24", "dw", "trt", "bbc", "cnn", "sky"]),
        ("Kids", &["kid", "cartoon", "spacetoon", "baraem", "jeem", "majid", "toyor", "cbeebies", "nick", "disney junior", "3s", "3 s"]),
        ("Sports", &["sport", "dubai racing", "alkass", "bein", "ssc", "yas"]), ("Music", &["music", "clip", "mazzika", "melody", "wanasah", "mtv", "rotana khalijia", "aghani"]),
        ("Movies", &["movie", "cinema", "film", "aflam", "action", "max", "bollywood", "rotana classic"]), ("Series", &["drama", "series", "musalsal", "hekayat", "masrawy"]),
        ("Documentary", &["docu", "wild", "nat geo", "history", "discovery", "wanasa"]), ("Cooking", &["cook", "food", "fatafeat", "samira"]), ("General", &[""]), ("General", &[""]),
    ];
    ALL.iter().find(|x| any(n, x.1)).map_or("General", |x| x.0)
}
/// Channels of Arab broadcasters that show foreign films and series.
fn foreign(name: &str) -> bool {
    let n = &name.to_lowercase();
    let words: Vec<&str> = n.split(|c: char| !c.is_alphanumeric()).collect();
    any(n, &["mbc max", "mbcmax", "mbc action", "mbc bollywood", "mbc persia", "mbc +", "mbc+", "bollywood", "hollywood", "dubai one", "one tv", "rotana+", "rotana +", "top movies", "netflix", "b4u", "turk", "korea", "ifilm"])
        || words.iter().any(|w| ["mbc2", "fox", "star"].contains(w) || w.starts_with("zee")) || words.windows(2).any(|w| w == ["mbc", "2"])
}
/// "TEST", "Test 5", "HD_TEST1", "قناة تجريبية" … but not "Contest" or "Greatest".
pub fn is_test(name: &str) -> bool {
    let n: String = name.nfkc().collect::<String>().to_lowercase();
    if n.is_ascii() && !n.contains('t') && !n.contains("demo") && !n.contains("bar") {
        return false;
    }
    n.split(|c: char| !c.is_alphabetic()).any(|w| matches!(w, "test" | "tests" | "teste" | "testes" | "tester" | "testing" | "testcard" | "testchannel" | "testch" | "testtv" | "testhd" | "testsd" | "demo" | "barker" | "تجريبي" | "تجريبية" | "التجريبي" | "التجريبية" | "تجربة" | "تجربه" | "اختبار" | "إختبار" | "تست" | "تيست"))
        || n.replace(' ', "").contains("colorbar") || n.replace(' ', "").contains("colourbar")
}

// ------------------------------------------------------------ all of them, sorted
/// What sorting them needs to know (it's done elsewhere: there are many).
pub struct Plan {
    pub by: String,
    keep: HashSet<String>,
    part: HashMap<String, String>,
    order: Vec<String>,
    parts: Vec<String>,
    codes: HashMap<String, String>,
    names: HashMap<String, String>,
}
const ORG: &str = "https://iptv-org.github.io/iptv";
const FREE: &str = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8";
const MOST: usize = 600;
/// One way of sorting at a time: they're large.
type Held = (String, Arc<Vec<Ch>>, Arc<Vec<Ch>>);
static HELD: Mutex<Option<Held>> = Mutex::new(None);

impl Plan {
    pub fn new(o: &Store, by: &str) -> Plan {
        let s = |l: &[Value]| -> Vec<String> { l.iter().filter_map(|x| x.as_str().map(String::from)).collect() };
        let own = s(o.arr("iptv.regions"));
        let lands = o.list("countries");
        let mut codes: HashMap<String, String> = lands.iter().map(|c| (text(c, "name").to_lowercase(), text(c, "code").to_lowercase())).collect();
        for (n, c) in [("united kingdom", "uk"), ("korea", "kr"), ("south korea", "kr"), ("north korea", "kp"), ("russia", "ru"), ("palestine", "ps"), ("turkey", "tr"), ("czech republic", "cz"), ("vietnam", "vn"), ("international", "int")] {
            codes.insert(n.into(), c.into());
        }
        let ar = o.words.lang == "ar";
        Plan {
            by: by.into(), keep: if own.is_empty() { s(o.list("someRegions")) } else { own }.into_iter().collect(), part: o.base["regionOf"].as_object().into_iter().flatten().map(|(k, v)| (k.clone(), v.as_str().unwrap_or("").into())).collect(),
            order: s(o.list("typeOrder")), parts: o.list("regions").iter().map(|r| text(r, "id")).collect(), codes, names: lands.iter().map(|c| (text(c, "code").to_lowercase(), crate::rows::land_name(c, ar))).collect(),
        }
    }
    fn part(&self, c: &str) -> &str {
        self.part.get(c).map_or(if c.is_empty() { "intl" } else { "other" }, |s| s)
    }
    fn arab(&self, c: &str) -> bool {
        ["gulf", "levant", "nafrica"].contains(&self.part(c)) && !["ir", "tr", "il", "cy"].contains(&c)
    }
    fn label(&self, c: &str) -> String {
        if c == "int" { "International".into() } else { self.names.get(if c == "uk" { "gb" } else { c }).cloned().unwrap_or_else(|| c.to_uppercase()) }
    }
    /// None: neither list could be had.
    pub fn load(&self, dir: &Path) -> Option<Vec<Group>> {
        let file = match self.by.as_str() { "country" => "index.country.m3u", "language" => "index.language.m3u", _ => "index.category.m3u" };
        let mut held = HELD.lock().unwrap_or_else(|e| e.into_inner());
        if held.as_ref().is_none_or(|h| h.0 != file) {
            let get = |url: &str, org| Arc::new(page(dir, url, 12).map(|s| parse(&s, org)).unwrap_or_default().into_iter().map(Arc::new).collect::<Vec<_>>());
            let (org, free) = (get(&format!("{ORG}/{file}"), true), get(FREE, false));
            if org.is_empty() && free.is_empty() {
                return None;
            }
            *held = Some((file.into(), org, free));
        }
        let (_, org, free) = held.clone()?;
        drop(held);
        Some(self.sort(&org, &free))
    }
    fn sort(&self, org: &[Ch], free: &[Ch]) -> Vec<Group> {
        let by = self.by.as_str();
        let land = |c: &Stream| -> String { if by == "country" && c.org { self.codes.get(&c.group.to_lowercase()).cloned().unwrap_or_else(|| c.country.clone()) } else { c.country.clone() } };
        // iptv-org's own groups of a channel, for Free-TV's copy of it.
        let mut ids: HashMap<&str, Vec<&str>> = HashMap::new();
        for c in org.iter().filter(|c| !c.id.is_empty()) {
            let g = if c.group == "Undefined" { "General" } else { &c.group };
            let l = ids.entry(&c.id).or_default();
            if !l.contains(&g) {
                l.push(g)
            }
        }
        let mut at: HashMap<String, usize> = HashMap::new();
        let mut out: Vec<Group> = vec![];
        let mut seen: HashSet<(String, &str)> = HashSet::new();
        // Free-TV first: its streams are checked by hand.
        for c in free.iter().chain(org) {
            let l = land(c);
            if !self.keep.contains(self.part(&l)) {
                continue;
            }
            let into: Vec<String> = if by == "country" {
                vec![if l.is_empty() { "int".into() } else { l }]
            } else if c.org {
                vec![if !c.group.is_empty() && c.group != "Undefined" { c.group.clone() } else if by == "type" { "General".into() } else { "Other".into() }]
            } else if let Some(l) = ids.get(c.id.as_str()) {
                l.iter().map(|s| s.to_string()).collect()
            } else {
                vec![if by == "type" { guess(&c.name) } else if self.arab(&c.country) { "Arabic" } else { "Other" }.into()]
            };
            for mut g in into {
                if by == "type" && (g == "Movies" || g == "Series") {
                    g = format!("{} {g}", if self.arab(&c.country) && !foreign(&c.name) { "Arabic" } else { "Foreign" });
                }
                if g.is_empty() || !seen.insert((g.clone(), &c.url)) {
                    continue;
                }
                let i = *at.entry(g.to_lowercase()).or_insert_with(|| {
                    out.push(Group { id: format!("{by}:{}", g.to_lowercase()), label: if by == "country" { self.label(&g) } else { g.clone() }, list: vec![] });
                    out.len() - 1
                });
                if out[i].list.len() < MOST * 3 {
                    out[i].list.push(c.clone())
                }
            }
        }
        // Always on and open to all first; the same channel twice is kept once.
        for g in &mut out {
            g.list.sort_by_key(|c| (c.geo, c.seldom));
            let mut had = HashSet::new();
            g.list.retain(|c| had.insert((c.name.to_lowercase(), c.country.clone())));
            g.list.truncate(MOST);
        }
        out.retain(|g| !g.list.is_empty());
        if by == "language" {
            let (small, mut rest): (Vec<Group>, Vec<Group>) = out.into_iter().partition(|g| g.list.len() < 4 && g.label != "Other");
            if !small.is_empty() {
                let mut other = rest.iter().position(|g| g.label == "Other").map_or(Group { id: "language:other".into(), label: "Other".into(), list: vec![] }, |i| rest.remove(i));
                other.list.extend(small.into_iter().flat_map(|g| g.list));
                other.list.truncate(MOST);
                rest.push(other)
            }
            out = rest;
        }
        let rank = |g: &Group| match by {
            "language" => (match g.label.as_str() { "Arabic" => 0, "English" => 1, _ => 10 }, usize::MAX - g.list.len()),
            "country" => (self.parts.iter().position(|p| p == self.part(&g.id[8..])).unwrap_or(99), 0),
            _ => (self.order.iter().position(|t| *t == g.label).unwrap_or(900), 0),
        };
        out.sort_by_cached_key(|g| (rank(g), plain(&g.label)));
        out
    }
}
/// A playlist of one's own.
pub fn playlist(dir: &Path, url: &str) -> Option<Vec<Ch>> {
    let mut had = HashSet::new();
    let mut l: Vec<Stream> = parse(&page(dir, url, 1)?, false).into_iter().filter(|c| had.insert(c.url.clone())).collect();
    l.sort_by_key(|c| (c.geo, c.seldom));
    l.truncate(400);
    Some(l.into_iter().map(Arc::new).collect())
}

// ------------------------------------------------------------ finding one
/// Without case, accents and the ways Arabic letters are written: "Al-Jazeera" = "al jazeera", "أبو" = "ابو".
pub fn plain(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for c in s.to_lowercase().nfkd() {
        let c = match c {
            '\u{300}'..='\u{36f}' | '\u{64b}'..='\u{65f}' | '\u{670}' | '\u{640}' => continue,
            'أ' | 'إ' | 'آ' | 'ٱ' => 'ا',
            'ة' => 'ه',
            'ى' => 'ي',
            c if c.is_alphanumeric() => c,
            _ => ' ',
        };
        if c != ' ' || !(out.is_empty() || out.ends_with(' ')) {
            out.push(c)
        }
    }
    out.truncate(out.trim_end().len());
    out
}
fn edits(a: &[char], b: &[char], max: usize) -> usize {
    if a.len().abs_diff(b.len()) > max {
        return max + 1;
    }
    let mut was: Vec<usize> = (0..=b.len()).collect();
    for i in 1..=a.len() {
        let mut now = vec![i];
        for j in 1..=b.len() {
            now.push((was[j] + 1).min(now[j - 1] + 1).min(was[j - 1] + (a[i - 1] != b[j - 1]) as usize))
        }
        if now.iter().min().is_some_and(|m| *m > max) {
            return max + 1;
        }
        was = now
    }
    was[b.len()]
}
/// What's looked for, made ready once.
pub struct Find {
    q: String,
    tight: Vec<char>,
    words: Vec<(String, Vec<char>, usize)>,
}
impl Find {
    pub fn new(typed: &str) -> Find {
        let q = plain(typed);
        let words = q.split(' ').filter(|w| !w.is_empty()).map(|w| { let c: Vec<char> = w.chars().collect(); let n = c.len(); (w.into(), c, if n >= 6 { 2 } else { (n >= 3) as usize }) }).collect();
        Find { tight: q.chars().filter(|c| *c != ' ').collect(), q, words }
    }
    /// How well a name fits; 0: not at all.
    pub fn score(&self, name: &str, group: &str) -> i32 {
        if self.q.is_empty() {
            return 1;
        }
        let n = plain(name);
        let tight: String = n.chars().filter(|c| *c != ' ').collect();
        let qt: String = self.tight.iter().collect();
        if n == self.q || tight == qt {
            return 100;
        }
        if tight.starts_with(&qt) {
            return 90;
        }
        if tight.contains(&qt) {
            return 80;
        }
        let all = format!("{n} {}", plain(group));
        let run = all.replace(' ', "");
        let begin: Vec<char> = tight.chars().take(self.tight.len() + 1).collect();
        let mut sum = 0;
        for (k, kc, max) in &self.words {
            let near = |w: &str| {
                let c: Vec<char> = w.chars().collect();
                edits(kc, &c, *max) <= *max || (c.len() > 3 && w.starts_with("al") && edits(kc, &c[2..], *max) <= *max)
            };
            sum += if all.split(' ').any(|w| w.starts_with(k.as_str())) {
                10
            } else if run.contains(k.as_str()) {
                8
            } else if *max > 0 && all.split(' ').any(near) {
                6
            } else if *max > 0 && edits(&self.tight, &begin, *max) <= *max {
                5
            } else if kc.len() >= 2 && { let mut i = 0; for c in tight.chars() { if kc.get(i) == Some(&c) { i += 1 } } i == kc.len() } {
                2
            } else {
                return 0;
            }
        }
        sum
    }
}
pub fn find(l: impl Iterator<Item = Ch>, typed: &str, most: usize) -> Vec<Ch> {
    let f = Find::new(typed);
    let mut had = HashSet::new();
    let mut l: Vec<(i32, Ch)> = l.filter(|c| had.insert(c.url.clone())).map(|c| (f.score(&c.name, &c.group), c)).filter(|x| x.0 > 0).collect();
    l.sort_by_key(|x| -x.0);
    l.into_iter().take(most).map(|x| x.1).collect()
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn names() {
        assert_eq!(bare("MBC 1 (1080p) [Not 24/7] Ⓖ"), "MBC 1");
        assert_eq!(bare("Nour (Kids) TV (720p)"), "Nour (Kids) TV");
        assert!(is_test("HD_TEST1") && is_test("قناة تجريبية") && !is_test("Contest") && !is_test("Greatest Hits"));
        let f = |a, b| Find::new(a).score(b, "");
        assert!(f("aljazera", "Al Jazeera") > 0 && f("mbc 4", "MBC4") == 100 && f("jazeera", "Al Jazeera") == 80 && f("bbc", "MTV") == 0);
        assert_eq!(plain("  أبو-ظبي  "), "ابو ظبي");
        let l = parse("#EXTM3U\n#EXTINF:-1 tvg-id=\"A1.ae@HD\" tvg-logo=\"http://x/y.png\" group-title=\"News;General\",A, One (720p)\n#EXTVLCOPT:http-user-agent=X=1\nhttp://a/b.m3u8\n#EXTINF:-1,Y\nhttps://youtube.com/x\n", true);
        assert_eq!(l.len(), 1);
        assert_eq!((l[0].name.as_str(), l[0].country.as_str(), l[0].group.as_str(), l[0].ua.as_str()), ("One", "ae", "News", "X=1"));
    }
}
