//! Live TV: the categories, the channels, what the highlight rests on with a small picture of it;
//! and a channel on the whole screen.
use crate::{
    el::{Act, Tree},
    lists::{self, Ch, Group, Plan, Stream},
    rows::{Item, Sheet},
    shell::App,
    sound,
    store::text,
    video::{How, Source},
    Ui,
};
use serde_json::{json, Value};
use std::{collections::HashMap, rc::Rc, sync::Arc};

#[derive(Default, Clone, Copy, PartialEq, Debug)]
pub enum Got {
    #[default]
    Not,
    Coming,
    Here,
    Lost,
}
/// What was fetched elsewhere.
pub enum News {
    Groups(String, Option<Vec<Group>>),
    Types(String, Option<Vec<Group>>),
    Playlist(String, Option<Vec<Ch>>),
}
/// A channel on the whole screen.
pub struct Play {
    pub list: Vec<Ch>,
    pub i: usize,
    /// Its name and the buttons show until then.
    pub info: f64,
    /// The channels beside the picture, and which one the highlight is on.
    pub side: Option<usize>,
    /// The button the highlight goes back to.
    from: String,
}
#[derive(Default)]
pub struct Tv {
    /// For which settings the groups are; how far they are.
    key: String,
    got: Got,
    groups: Vec<Group>,
    types: Vec<Group>,
    types_for: String,
    lists: HashMap<String, (Got, Vec<Ch>)>,
    /// What to fetch (the window does it).
    pub want: Vec<Fetch>,
    choose: Option<(String, f64)>,
    query: String,
    found: Vec<Ch>,
    /// The channels that show, and the one with the highlight.
    pub shown: Vec<Ch>,
    pub at: usize,
    /// Since when it rests there.
    since: f64,
    notice: Option<(String, f64)>,
    sure: (String, f64),
    pub play: Option<Play>,
    /// How the picture is doing, and why it isn't; None: this computer has no player for it here.
    pub how: How,
    pub why: String,
    pub none: bool,
    /// Only this is here, for the other version: no pages behind it.
    pub alone: bool,
    /// Whether the other version was told that something plays.
    told: bool,
}
pub enum Fetch {
    Groups(String, Plan),
    Types(String, Plan),
    Playlist(String),
}
impl Fetch {
    pub fn go(self, dir: &std::path::Path) -> News {
        match self {
            Fetch::Groups(k, p) => News::Groups(k, p.load(dir)),
            Fetch::Types(k, p) => News::Types(k, p.load(dir)),
            Fetch::Playlist(u) => {
                let l = lists::playlist(dir, &u);
                News::Playlist(u, l)
            }
        }
    }
}
/// A category as it's shown on the left.
struct Src {
    id: String,
    label: String,
    icon: &'static str,
}
const ROW: f32 = 4.1;
const DOZEN: usize = 12;

fn urls(l: &[Value]) -> std::collections::HashSet<&str> {
    l.iter().filter_map(|c| c["url"].as_str()).collect()
}
/// What takes a category out of the list.
fn hides(id: &str) -> Option<&str> {
    ["type:", "country:", "language:"].iter().find_map(|p| id.strip_prefix(p))
}
fn sources(a: &App) -> Vec<Src> {
    let o = &a.o;
    let mut out = vec![Src { id: "fav".into(), label: a.t("Favourites"), icon: "i:heart" }, Src { id: "recent".into(), label: a.t("Recent"), icon: "i:history" }];
    out.extend(o.arr("iptv.custom").iter().map(|c| Src { id: format!("my:{}", text(c, "id")), label: text(c, "name"), icon: "i:folder-heart" }));
    out.push(Src { id: "official".into(), label: a.t("Official channels"), icon: "i:radio" });
    let hidden: Vec<&str> = o.arr("iptv.hidden").iter().filter_map(|x| x.as_str()).collect();
    out.extend(a.tv.groups.iter().filter(|g| hides(&g.id).is_none_or(|k| !hidden.contains(&k))).map(|g| Src { id: g.id.clone(), label: a.t(&g.label), icon: "" }));
    out.extend(o.arr("iptv.playlists").iter().map(|p| Src { id: Some(text(p, "id")).filter(|s| !s.is_empty()).unwrap_or(text(p, "url")), label: Some(text(p, "label")).filter(|s| !s.is_empty()).unwrap_or(text(p, "name")), icon: "" }));
    out
}
/// The category it's on.
fn source(a: &App) -> String {
    let s = a.o.str("iptv.source");
    if s.is_empty() || a.o.get("iptv.v13") != true { "official".into() } else { s }
}
fn official(a: &App) -> Vec<Ch> {
    a.o.list("official").iter().map(|c| Arc::new(Stream::of(c))).collect()
}
fn kept(l: &[Value]) -> Vec<Ch> {
    l.iter().filter(|c| c["web"] != true && c["url"].as_str().is_some_and(|u| !u.is_empty() && !u.starts_with("tv:"))).map(|c| Arc::new(Stream::of(c))).collect()
}
/// One of the family's own categories: chosen one by one, and what fits its kinds and countries.
fn own(a: &App, id: &str) -> Vec<Ch> {
    let l = a.o.arr("iptv.custom");
    let Some(c) = l.iter().find(|c| c["id"].as_str() == Some(id)) else { return vec![] };
    let list = |k: &str| c[k].as_array().cloned().unwrap_or_default();
    let code = |c: &str| { let c = c.to_lowercase(); if c == "gb" { "uk".into() } else { c } };
    let mut out = kept(&list("channels").into_iter().map(|x| x["ch"].clone()).collect::<Vec<_>>());
    let types: Vec<String> = list("types").iter().filter_map(|x| x.as_str().map(String::from)).collect();
    let lands: Vec<String> = list("countries").iter().filter_map(|x| x.as_str().map(code)).collect();
    if !types.is_empty() || !lands.is_empty() {
        out.extend(a.tv.types.iter().filter(|g| types.is_empty() || types.contains(&g.label)).flat_map(|g| g.list.iter()).filter(|c| lands.is_empty() || lands.contains(&code(&c.country))).cloned());
    }
    let mut had = std::collections::HashSet::new();
    out.retain(|c| had.insert(c.url.clone()));
    out
}
/// The channels of a category as they came, and how far that is.
fn of(a: &App, id: &str) -> (Got, Vec<Ch>) {
    match id {
        "fav" => (Got::Here, kept(a.o.arr("iptv.favorites"))),
        "recent" => (Got::Here, kept(a.o.arr("iptv.recent"))),
        "official" => (Got::Here, official(a)),
        _ => {
            if let Some(x) = id.strip_prefix("my:") {
                let l = own(a, x);
                return (if l.is_empty() && a.tv.types.is_empty() && !a.tv.types_for.is_empty() { Got::Coming } else { Got::Here }, l);
            }
            if let Some(g) = a.tv.groups.iter().find(|g| g.id == id) {
                return (Got::Here, g.list.clone());
            }
            if let Some(p) = a.o.arr("iptv.playlists").iter().find(|p| p["id"].as_str() == Some(id) || p["url"].as_str() == Some(id)) {
                if p["channels"].is_array() {
                    return (Got::Here, kept(p["channels"].as_array().unwrap()));
                }
                return a.tv.lists.get(p["url"].as_str().unwrap_or("")).cloned().unwrap_or((Got::Coming, vec![]));
            }
            (if a.tv.got == Got::Here || a.tv.got == Got::Lost { a.tv.got } else { Got::Coming }, vec![])
        }
    }
}
/// Without the hidden ones and tests.
fn tidy(a: &App, l: Vec<Ch>) -> Vec<Ch> {
    let hidden: std::collections::HashSet<&str> = a.o.arr("iptv.hiddenChannels").iter().filter_map(|h| h["key"].as_str()).collect();
    let tests = a.o.on("iptv.noTest", true);
    l.into_iter().filter(|c| !hidden.contains(c.url.as_str()) && !(tests && lists::is_test(&c.name))).collect()
}
/// Before the page is made: what it needs, and what shows.
pub fn ready(a: &mut App) {
    let o = &a.o;
    let by = Some(o.str("iptv.groupBy")).filter(|s| !s.is_empty()).unwrap_or("type".into());
    let key = format!("{by}|{}|{}", o.get("iptv.regions"), o.words.lang);
    if a.tv.key != key || a.tv.got == Got::Not {
        let p = Plan::new(o, &by);
        a.tv.want.push(Fetch::Groups(key.clone(), p));
        (a.tv.key, a.tv.got) = (key, Got::Coming);
    }
    let types = format!("{}|{}", a.o.get("iptv.regions"), a.o.words.lang);
    if a.o.arr("iptv.custom").iter().any(|c| ["types", "countries"].iter().any(|k| c[k].as_array().is_some_and(|l| !l.is_empty()))) && a.tv.types_for != types {
        let p = Plan::new(&a.o, "type");
        a.tv.want.push(Fetch::Types(types.clone(), p));
        a.tv.types_for = types;
    }
    let s = source(a);
    if let Some(u) = a.o.arr("iptv.playlists").iter().find(|p| (p["id"].as_str() == Some(&s) || p["url"].as_str() == Some(&s)) && !p["channels"].is_array()).map(|p| text(p, "url")) {
        if !a.tv.lists.contains_key(&u) {
            a.tv.lists.insert(u.clone(), (Got::Coming, vec![]));
            a.tv.want.push(Fetch::Playlist(u));
        }
    }
    let l = if a.tv.query.is_empty() { of(a, &s).1 } else { a.tv.found.clone() };
    a.tv.shown = tidy(a, l);
    a.tv.at = a.tv.at.min(a.tv.shown.len().saturating_sub(1));
}
pub fn came(u: &mut Ui, n: News) {
    let t = &mut u.app.tv;
    match n {
        News::Groups(k, g) if k == t.key => (t.got, t.groups) = (if g.is_some() { Got::Here } else { Got::Lost }, g.unwrap_or_default()),
        News::Types(k, g) if k == t.types_for => t.types = g.unwrap_or_default(),
        News::Playlist(k, l) => drop(t.lists.insert(k, (if l.is_some() { Got::Here } else { Got::Lost }, l.unwrap_or_default()))),
        _ => return,
    }
    if !u.app.tv.query.is_empty() {
        look(u)
    }
    u.dirty = true;
}
/// Looks for a channel: here, among the official ones and favourites, in everything else.
fn look(u: &mut Ui) {
    let a = &u.app;
    let here = of(a, &source(a)).1;
    let all = here.into_iter().chain(kept(a.o.arr("iptv.favorites"))).chain(official(a)).chain(a.tv.groups.iter().flat_map(|g| g.list.iter().cloned())).chain(a.tv.lists.values().flat_map(|l| l.1.iter().cloned()));
    let l = lists::find(all, &a.tv.query, 120);
    u.app.tv.found = l;
}

// ------------------------------------------------------------ the page
fn note(e: &mut Tree, s: &str) {
    e.text(s, "px-[1.7rem] text-[1.2rem] leading-relaxed text-ink-dim");
}
/// Rows of channels: only those around the highlight are there, however long the list is.
fn list(e: &mut Tree, a: &App, l: &[Ch], at: usize, key: &str, id: &str, side: bool) {
    let favs = urls(a.o.arr("iptv.favorites"));
    let from = (at / DOZEN).saturating_sub(1) * DOZEN;
    let to = l.len().min(from + DOZEN * 4);
    e.boxed("relative min-h-0 flex-1 overflow-y-auto px-[0.4rem]", |e| {
        (e.me().key, e.me().snap) = (key.into(), false);
        let gap = |e: &mut Tree, n: usize| if n > 0 { e.boxed(&format!("shrink-0 h-[{:.1}rem]", n as f32 * ROW), |_| {}) };
        gap(e, from);
        for (i, c) in l.iter().enumerate().take(to).skip(from) {
            e.button(&format!("{id}:{i}"), "focus-row mb-[0.3rem] flex h-[3.8rem] w-full shrink-0 items-center gap-[1.2rem] rounded-[0.9rem] px-[1.3rem] text-start", Act::run(move |u| open(u, i)), |e| {
                e.me().first = i == at;
                e.text(&(i + 1).to_string(), &format!("tabular shrink-0 text-end text-[1.2rem] opacity-55 {}", if side { "w-[2.8rem]" } else { "w-[3.4rem]" }));
                if !c.logo.is_empty() {
                    e.boxed(&format!("flex h-[2.6rem] w-[3.8rem] shrink-0 items-center justify-center rounded-[0.4rem] {}", if c.light { "bg-white/85" } else { "" }), |e| {
                        e.picture(&small(&c.logo), "h-[2.5rem] w-[3.7rem]");
                    })
                }
                e.text(&c.name, "min-w-0 truncate text-[1.4rem] font-semibold").auto = true;
                if favs.contains(c.url.as_str()) {
                    e.icon("i:heart", "h-[1.1rem] w-[1.1rem] shrink-0 fill-red-400 text-red-400");
                }
                e.boxed("min-w-0 flex-1", |_| {});
                if c.radio {
                    e.text(&a.t("Radio"), "shrink-0 text-[1.15rem] opacity-60");
                }
            })
        }
        gap(e, l.len() - to);
    })
}
/// A logo, not larger than it's needed.
pub fn small(l: &str) -> String {
    if l.starts_with("http") { format!("small:{l}") } else { l.into() }
}
pub fn build(e: &mut Tree, a: &App) {
    const CAT: &str = "focus-row flex w-full items-center gap-[0.8rem] rounded-[0.9rem] px-[1.1rem] py-[0.72rem] text-start text-[1.25rem] font-semibold";
    let t = &a.tv;
    let (now, l) = (source(a), &t.shown);
    let all = sources(a);
    let menu = a.o.str("iptv.holdOk") == "menu";
    let label = all.iter().find(|s| s.id == now).map_or(String::new(), |s| s.label.clone());
    e.boxed("flex h-full gap-[2.4rem] pb-[2.4rem] ps-[9rem] pe-[3.4rem] pt-[3.5rem]", |e| {
        e.boxed("flex h-full w-[18.5rem] shrink-0 flex-col", |e| {
            (e.me().trap, e.me().enter) = ("cats".into(), "tv:cats".into());
            e.text(&a.t("Live TV"), "h-[3.4rem] shrink-0 px-[1.1rem] text-[2.4rem] font-bold leading-[3.2rem] tracking-tight");
            e.boxed("mt-[0.6rem] min-h-0 flex-1 overflow-y-auto", |e| {
                e.me().key = "tvcats".into();
                let look = |on: bool| if on { "bg-accent/20 text-accent" } else { "text-ink-dim" };
                e.button("src:", &format!("mb-[0.15rem] {CAT} {}", look(!t.query.is_empty())), Act::run(seek), |e| {
                    e.icon("i:search", "h-[1.3rem] w-[1.3rem] shrink-0");
                    e.text(&if t.query.is_empty() { a.t("Search") } else { t.query.clone() }, "truncate").auto = true;
                });
                if !t.query.is_empty() {
                    e.button("src:clear", &format!("mb-[0.15rem] {CAT} text-ink-dim"), Act::run(|u| {
                        clear(u);
                        u.into("tv:cats")
                    }), |e| {
                        e.icon("i:x", "h-[1.3rem] w-[1.3rem] shrink-0");
                        e.text(&a.t("Clear search"), "truncate");
                    })
                }
                for s in &all {
                    let (id, on) = (s.id.clone(), s.id == now && t.query.is_empty());
                    e.button(&format!("src:{id}"), &format!("mb-[0.15rem] {CAT} {}", look(on)), Act::run(move |u| {
                        choose(u, &id);
                        u.into("tv:list")
                    }), |e| {
                        e.me().first = on;
                        if !s.icon.is_empty() {
                            e.icon(s.icon, "h-[1.3rem] w-[1.3rem] shrink-0");
                        }
                        e.text(&s.label, "truncate").auto = true;
                    })
                }
                if t.got != Got::Here {
                    e.text(&a.t(if t.got == Got::Lost { "Couldn't load the channel lists. Check the internet connection." } else { "Loading channel lists…" }), "px-[1.1rem] py-[0.6rem] text-[1rem] text-ink-faint");
                }
            })
        });
        e.boxed("flex h-full min-w-0 flex-1 flex-col", |e| {
            (e.me().trap, e.me().enter) = ("list".into(), "tv:list".into());
            e.boxed("flex h-[3.4rem] shrink-0 items-center justify-between gap-[1.4rem] px-[1.7rem] text-[1.15rem] text-ink-dim", |e| {
                match &t.notice {
                    Some((n, _)) => e.text(n, "truncate font-semibold text-accent").auto = true,
                    None => e.text(&if t.query.is_empty() { label.clone() } else { format!("“{}”", t.query) }, "truncate").auto = true,
                }
                if !l.is_empty() {
                    e.text(&l.len().to_string(), "tabular shrink-0");
                }
            });
            e.boxed("mt-[0.6rem] flex min-h-0 flex-1 flex-col", |e| {
                if !l.is_empty() {
                    return list(e, a, l, t.at, &format!("tvlist:{now}|{}", t.query), "ch", false);
                }
                let got = if t.query.is_empty() { of(a, &now).0 } else { Got::Here };
                note(e, &match got {
                    Got::Coming | Got::Not => a.t("Loading channels…"),
                    Got::Lost => a.t("Couldn't load channels. Check the internet connection."),
                    Got::Here if !t.query.is_empty() => a.o.words.with("No channels match “{q}”.", &[("q", &t.query)]),
                    Got::Here if now == "fav" => a.o.words.with("No favourites yet. {key} on a channel adds it (or choose “Add to favourites” while watching).", &[("key", "Y")]),
                    Got::Here if now == "recent" => a.t("The channels you watch show up here."),
                    Got::Here => a.t("No channels found."),
                })
            })
        });
        e.boxed("flex h-full w-[31rem] shrink-0 flex-col ps-[2.4rem] pt-[0.4rem]", |e| {
            let Some(c) = l.get(t.at) else { return };
            e.boxed("flex items-start gap-[1.2rem]", |e| {
                e.boxed("min-w-0 flex-1", |e| {
                    e.text(&a.t("Internet"), "text-[1.4rem] font-semibold text-accent");
                    e.boxed("flex", |e| e.text(&c.name, "mt-[0.1rem] min-w-0 pb-[0.3rem] text-[2.2rem] font-bold leading-[1.3] tracking-tight").auto = true);
                });
                if !c.logo.is_empty() {
                    e.boxed(&format!("flex h-[5rem] w-[7rem] shrink-0 items-center justify-center rounded-[0.8rem] {}", if c.light { "bg-white/85" } else { "" }), |e| {
                        e.picture(&small(&c.logo), "h-[4.6rem] w-[6.6rem]");
                    })
                }
            });
            if !c.group.is_empty() {
                e.text(&a.t(&c.group), "mt-[0.8rem] text-[1.2rem] text-ink-dim");
            }
            e.boxed("flex-1", |_| {});
            if previews(a) {
                let wait = t.play.is_none() && t.how != How::Playing;
                e.boxed("relative flex aspect-video w-full shrink-0 items-center justify-center overflow-hidden bg-black ring-1 ring-white/12", |e| {
                    e.me().film = !wait;
                    if wait {
                        e.icon("i:tv-minimal", "h-[3.4rem] w-[3.4rem] text-white/25");
                    }
                })
            }
            e.boxed("mt-[1rem] flex justify-between text-[1.05rem] text-ink-dim", |e| {
                e.text(&format!("OK: {}", a.t("Watch")), "");
                e.text(&format!("Y: {}", a.t(if menu { "Options" } else { "Favourite" })), "");
            })
        })
    })
}
/// The small picture: not switched off, and there's something to play it with.
fn previews(a: &App) -> bool {
    !a.tv.none && a.o.str("iptv.preview") != "off"
}

// ------------------------------------------------------------ what can be done
fn seek(u: &mut Ui) {
    let s = crate::rows::typing(&u.app, u.app.t("Search channels"), u.app.t("Any part of the name works, even with a typo"), &u.app.tv.query.clone(), |u, v| {
        u.app.tv.query = v.trim().into();
        u.app.tv.at = 0;
        look(u);
        u.dirty = true;
        u.into("tv:list")
    });
    u.open(s.button("Search"))
}
fn clear(u: &mut Ui) {
    u.app.tv.query.clear();
    (u.app.tv.at, u.dirty) = (0, true);
}
fn choose(u: &mut Ui, id: &str) {
    u.app.tv.choose = None;
    if source(&u.app) != id || !u.app.tv.query.is_empty() {
        clear(u);
        u.save("iptv.v13", json!(true));
        u.save("iptv.source", json!(id));
        u.nest.forget("tvlist");
        // (One that couldn't be had: once more.)
        u.app.tv.lists.retain(|_, l| l.0 != Got::Lost);
        if u.app.tv.got == Got::Lost {
            u.app.tv.got = Got::Not
        }
    }
    u.dirty = true;
}
fn tell(u: &mut Ui, s: String) {
    if u.app.page == "livetv" && u.app.tv.play.is_none() {
        (u.app.tv.notice, u.dirty) = (Some((s, u.clock + 9000.0)), true)
    } else {
        u.toast(s)
    }
}
fn favourite(u: &mut Ui, c: &Ch) {
    let mut l = u.app.o.arr("iptv.favorites").to_vec();
    let had = l.iter().any(|x| x["url"] == c.url);
    if had { l.retain(|x| x["url"] != c.url) } else { l.push(c.json()) }
    u.save("iptv.favorites", json!(l));
    let s = u.app.o.words.with(if had { "{name} removed from favourites" } else { "{name} added to favourites" }, &[("name", &c.name)]);
    tell(u, s)
}
fn hide(u: &mut Ui, c: &Ch, sure: bool) {
    if !sure && (u.app.tv.sure.0 != c.url || u.app.tv.sure.1 < u.clock) {
        u.app.tv.sure = (c.url.clone(), u.clock + 5000.0);
        let s = u.app.o.words.with("Press again to hide {name}", &[("name", &c.name)]);
        return tell(u, s);
    }
    let mut l = u.app.o.arr("iptv.hiddenChannels").to_vec();
    l.retain(|h| h["key"] != c.url);
    l.push(json!({ "key": c.url, "name": c.name }));
    u.save("iptv.hiddenChannels", json!(l));
    let s = u.app.o.words.with("“{name}” is hidden. Bring it back in Settings → Live TV.", &[("name", &c.name)]);
    tell(u, s);
    let k = format!("ch:{}", u.app.tv.at.min(u.app.tv.shown.len().saturating_sub(2)));
    u.highlight(&k)
}
fn record(u: &mut Ui, c: &Ch, minutes: i64) {
    let ok = u.app.o.words.with("Recording {name} for {n} minutes. Find it in the Videos folder (YousufOS → Recordings) or on the phone remote's page.", &[("name", &c.name), ("n", &minutes.to_string())]);
    u.ask("record", json!({ "url": c.url, "name": c.name, "minutes": minutes, "userAgent": if c.ua.is_empty() { Value::Null } else { json!(c.ua) } }), move |u, v| {
        let s = v.as_str().map_or(ok, String::from);
        tell(u, s)
    })
}
fn pip(u: &mut Ui, c: &Ch) {
    let ok = u.app.o.words.with("{name} in a small window. {key} on it again closes it.", &[("name", &c.name), ("key", "X")]);
    u.ask("pip", json!({ "url": c.url, "name": c.name, "ua": c.ua }), move |u, v| {
        let s = match v.as_str() { Some("closed") => u.app.t("Small window closed"), Some(e) => e.into(), None => ok };
        tell(u, s)
    })
}
fn belongs(a: &App, cat: &Value, c: &Ch) -> bool {
    let _ = a;
    cat["channels"].as_array().is_some_and(|l| l.iter().any(|x| x["key"] == c.url))
}
fn options(u: &mut Ui, c: Ch) {
    let title = c.name.clone();
    u.open(Sheet::Menu { title, items: Rc::new(move |a| {
        let fav = urls(a.o.arr("iptv.favorites")).contains(c.url.as_str());
        let item = |icon: &'static str, s: String, f: fn(&mut Ui, &Ch)| { let c = c.clone(); Item::new(icon, s, move |u| { u.shut(); f(u, &c) }) };
        let mut l = vec![];
        if a.tv.play.is_none() {
            l.push(item("i:play", a.t("Play"), |u, c| {
                let i = u.app.tv.shown.iter().position(|x| x.url == c.url).unwrap_or(0);
                open(u, i)
            }))
        }
        l.push(item("i:heart", a.t(if fav { "Remove from favourites" } else { "Add to favourites" }), favourite));
        if !a.o.arr("iptv.custom").is_empty() {
            l.push(item("i:folder-heart", a.t("Add to one of my categories"), |u, c| {
                let (title, c) = (u.app.t("Add to one of my categories"), c.clone());
                u.open(Sheet::Menu { title, items: Rc::new(move |a| a.o.arr("iptv.custom").iter().enumerate().map(|(i, cat)| {
                    let (on, c) = (belongs(a, cat, &c), c.clone());
                    Item::new(if on { "i:circle-check" } else { "i:circle" }, text(cat, "name"), move |u| {
                        u.shut();
                        let mut l = u.app.o.arr("iptv.custom").to_vec();
                        let mut own = l[i]["channels"].as_array().cloned().unwrap_or_default();
                        own.retain(|x| x["key"] != c.url);
                        if !on {
                            own.push(json!({ "key": c.url, "ch": c.json() }))
                        }
                        l[i]["channels"] = json!(own);
                        let name = text(&l[i], "name");
                        u.save("iptv.custom", json!(l));
                        let s = u.app.o.words.with(if on { "{name} was taken out of “{cat}”" } else { "{name} is in “{cat}” now" }, &[("name", &c.name), ("cat", &name)]);
                        tell(u, s)
                    })
                }).collect()) })
            }))
        }
        if a.tv.alone {
            return l;
        }
        l.push(item("i:circle-dot", a.t("Record"), |u, c| {
            let (title, c) = (u.app.t("Record"), c.clone());
            u.open(Sheet::Menu { title, items: Rc::new(move |a| [30i64, 60, 120, 180].iter().map(|&m| {
                let c = c.clone();
                Item::new("i:circle-dot", a.o.words.with(if m < 60 { "{n} min" } else { "{n} h" }, &[("n", &if m < 60 { m } else { m / 60 }.to_string())]), move |u| {
                    u.shut();
                    record(u, &c, m)
                })
            }).collect()) })
        }));
        l.push(item("i:picture-in-picture-2", a.t("Small window"), |u, c| {
            stop(u);
            pip(u, c)
        }));
        if a.tv.play.is_none() {
            l.push(item("i:eye-off", a.t("Hide this channel"), |u, c| hide(u, c, true)))
        }
        l
    }) })
}

// ------------------------------------------------------------ on the whole screen
/// OK on a channel: of the page, or of the list beside the picture.
fn open(u: &mut Ui, i: usize) {
    match &mut u.app.tv.play {
        Some(p) => {
            p.side = None;
            if p.i != i {
                (p.i, p.info) = (i, 0.0);
                turned(u)
            }
            hint(u)
        }
        None => {
            let l = u.app.tv.shown.clone();
            play(u, l, i)
        }
    }
}
pub fn play(u: &mut Ui, list: Vec<Ch>, i: usize) {
    if list.is_empty() {
        return;
    }
    let i = i.min(list.len() - 1);
    if u.app.tv.none {
        // The other version has a player.
        return crate::say(json!({ "nest-go": { "watch": list[i].json(), "list": list.iter().map(|c| c.json()).collect::<Vec<_>>() } }));
    }
    let from = u.nest.at.clone();
    u.app.tv.play = Some(Play { list, i, info: 0.0, side: None, from });
    if u.app.recite.playing {
        u.recite(sound::Do::Pause)
    }
    turned(u);
    hint(u)
}
/// Another channel: it's one of those watched lately.
fn turned(u: &mut Ui) {
    let Some(c) = u.app.tv.play.as_ref().map(|p| p.list[p.i].clone()) else { return };
    (u.app.tv.how, u.dirty) = (How::Coming, true);
    if c.camera {
        return;
    }
    let mut v = json!({ "url": c.url, "name": c.name });
    if !c.ua.is_empty() {
        v["ua"] = json!(c.ua)
    }
    u.save("iptv.lastWatched", v);
    let mut l = vec![c.json()];
    l.extend(u.app.o.arr("iptv.recent").iter().filter(|x| x["url"] != c.url).cloned());
    l.truncate(8);
    u.save("iptv.recent", json!(l));
}
/// Its name and the buttons, for a while.
fn hint(u: &mut Ui) {
    let clock = u.clock;
    if let Some(p) = &mut u.app.tv.play {
        let was = p.info > clock;
        (p.info, u.dirty) = (clock + 5000.0, true);
        if !was {
            u.make();
            u.highlight("tv:all")
        }
    }
}
pub fn stop(u: &mut Ui) {
    if let Some(p) = u.app.tv.play.take() {
        // On the page: the highlight on what was watched last.
        let i = u.app.tv.shown.iter().position(|c| c.url == p.list[p.i].url).filter(|_| p.from.starts_with("ch:"));
        if let Some(i) = i {
            u.app.tv.at = i
        }
        (u.dirty, u.app.tv.how, u.app.tv.since) = (true, How::Nothing, u.clock);
        u.make();
        u.highlight(&i.map_or(p.from, |i| format!("ch:{i}")))
    }
}
fn zap(u: &mut Ui, by: i64) {
    if let Some(p) = &mut u.app.tv.play {
        let n = p.list.len() as i64;
        if n > 1 {
            p.i = (p.i as i64 + by).rem_euclid(n) as usize;
            turned(u)
        }
    }
    hint(u)
}
/// Keys while a channel is on the whole screen, or for the channel with the highlight. True: they were for this.
pub fn key(u: &mut Ui, k: &str) -> bool {
    let clock = u.clock;
    let Some(p) = &u.app.tv.play else {
        if u.app.page != "livetv" || u.app.menu || !u.app.sheets.is_empty() {
            return false;
        }
        let Some(i) = u.nest.at.strip_prefix("ch:").and_then(|x| x.parse::<usize>().ok()) else {
            // Hold OK on a category: out of the list with it.
            if let (true, Some(h)) = (k.eq_ignore_ascii_case("y"), u.nest.at.strip_prefix("src:").and_then(hides).map(String::from)) {
                let label = sources(&u.app).into_iter().find(|s| Some(s.id.as_str()) == u.nest.at.strip_prefix("src:")).map_or(h.clone(), |s| s.label);
                let mut l = u.app.o.arr("iptv.hidden").to_vec();
                l.push(json!(h));
                u.app.tv.choose = None;
                u.save("iptv.hidden", json!(l));
                let s = u.app.o.words.with("“{name}” is hidden. Bring it back in Settings → Live TV.", &[("name", &label)]);
                tell(u, s);
                u.into("tv:cats");
                return true;
            }
            return false;
        };
        let Some(c) = u.app.tv.shown.get(i).cloned() else { return false };
        match k {
            "PageUp" | "PageDown" | "ChannelUp" | "ChannelDown" => {
                let to = if k.ends_with("Down") { (i + 9).min(u.app.tv.shown.len() - 1) } else { i.saturating_sub(9) };
                (u.app.tv.at, u.app.tv.since, u.dirty) = (to, clock, true);
                u.make();
                u.highlight(&format!("ch:{to}"))
            }
            "y" | "Y" if u.app.o.str("iptv.holdOk") == "menu" => options(u, c),
            "y" | "Y" | "ColorRed" => favourite(u, &c),
            "x" | "X" => pip(u, &c),
            "ColorGreen" => seek(u),
            "ColorYellow" | "ContextMenu" => options(u, c),
            "ColorBlue" => hide(u, &c, false),
            _ => return false,
        }
        return true;
    };
    if !u.app.sheets.is_empty() {
        return false;
    }
    let (side, info) = (p.side, p.info > clock);
    match k {
        "Escape" | "GoBack" => match side {
            Some(_) => {
                u.app.tv.play.as_mut().unwrap().side = None;
                hint(u)
            }
            None => stop(u),
        },
        _ if side.is_some() => return false,
        "ArrowUp" | "PageUp" | "ChannelUp" => zap(u, -1),
        "ArrowDown" | "PageDown" | "ChannelDown" => zap(u, 1),
        "ArrowLeft" | "ArrowRight" | "Enter" if !info => hint(u),
        "y" | "Y" | "ColorYellow" | "ContextMenu" if !p.list[p.i].camera => {
            let c = p.list[p.i].clone();
            options(u, c)
        }
        "ArrowLeft" | "ArrowRight" | "Enter" => {
            u.app.tv.play.as_mut().unwrap().info = clock + 5000.0;
            return false;
        }
        _ => return false,
    }
    true
}
pub fn over(e: &mut Tree, a: &App) {
    let Some(p) = &a.tv.play else { return };
    let c = &p.list[p.i];
    let info = p.info > 0.0;
    e.boxed("absolute inset-0 bg-black text-white", |e| {
        (e.me().modal, e.me().ltr) = (a.sheets.is_empty(), false);
        e.boxed("absolute inset-0", |e| e.me().film = a.tv.how == How::Playing);
        if a.tv.how != How::Playing {
            e.boxed("absolute inset-0 flex flex-col items-center justify-center gap-[1rem] text-center", |e| {
                if a.tv.how != How::Failed {
                    e.icon("i:tv-minimal", "h-[3.5rem] w-[3.5rem] text-white/50");
                    e.text(&a.t("Loading…"), "text-[1.4rem] text-white/70");
                } else {
                    e.icon("i:tv-minimal", "h-[3.5rem] w-[3.5rem] text-white/50");
                    e.text(&if c.camera { a.o.words.with("No picture: {error}", &[("error", &c.name)]) } else { a.t("This channel isn't available right now") }, "text-[1.8rem] font-semibold");
                    if !c.camera {
                        e.text(&a.t("Press ▲ or ▼ to try another channel"), "text-[1.15rem] text-white/60");
                    }
                }
            })
        }
        if let Some(at) = p.side {
            return e.boxed("absolute inset-y-0 start-0 flex w-[36rem] flex-col bg-black/80 px-[1rem] py-[2rem]", |e| {
                (e.me().trap, e.me().enter) = ("side".into(), "side".into());
                list(e, a, &p.list, at, "tvside", "on", true)
            });
        }
        if !info {
            return;
        }
        if c.camera {
            return e.boxed("absolute inset-x-0 top-0 bg-gradient-to-b from-black/80 to-transparent px-[3rem] pb-[4rem] pt-[2.2rem]", |e| { e.text(&c.name, "truncate text-[2.2rem] font-bold").auto = true; });
        }
        e.boxed("absolute inset-x-0 top-0 flex items-center gap-[1.4rem] bg-gradient-to-b from-black/80 to-transparent px-[3rem] pb-[4rem] pt-[2.2rem]", |e| {
            e.boxed(&format!("flex h-[5rem] w-[8rem] shrink-0 items-center justify-center rounded-[1rem] p-[0.6rem] {}", if c.light { "bg-white/85" } else { "bg-white/10" }), |e| {
                if c.logo.is_empty() { e.icon("i:tv-minimal", "h-[2.4rem] w-[2.4rem] text-white/60"); } else { e.picture(&small(&c.logo), "h-full w-full"); }
            });
            e.boxed("min-w-0 flex-1", |e| {
                let g = if c.group.is_empty() { String::new() } else { format!(" · {}", a.t(&c.group)) };
                e.text(&format!("{} / {}{g}", p.i + 1, p.list.len()), "tabular text-[1rem] font-semibold text-white/60");
                e.text(&c.name, "truncate text-[2.2rem] font-bold").auto = true;
            });
            e.boxed("flex shrink-0 items-center gap-[0.6rem] text-[1rem] text-white/60", |e| {
                e.icon("i:chevron-up", "h-[1.3rem] w-[1.3rem]");
                e.icon("i:chevron-down", "h-[1.3rem] w-[1.3rem]");
                e.text(&a.t("Change channel"), "");
            })
        });
        let fav = urls(a.o.arr("iptv.favorites")).contains(c.url.as_str());
        e.boxed("absolute inset-x-0 bottom-0 flex justify-center gap-[1rem] bg-gradient-to-t from-black/80 to-transparent pb-[2.5rem] pt-[4rem]", |e| {
            let mut b = |key: &str, icon: &str, more: &str, label: &str, first: bool, act: Act| e.button(key, "focus-row flex items-center gap-[0.6rem] rounded-full border border-white/20 bg-white/10 px-[1.8rem] py-[0.9rem] text-[1.15rem] font-semibold", act, |e| {
                e.me().first = first;
                e.icon(icon, &format!("h-[1.3rem] w-[1.3rem] {more}"));
                e.text(&a.t(label), "whitespace-nowrap");
            });
            b("tv:all", "i:list", "", "All channels", true, Act::run(|u| {
                if let Some(p) = &mut u.app.tv.play {
                    p.side = Some(p.i);
                    u.dirty = true;
                    u.into("side")
                }
            }));
            let (x, y) = (c.clone(), c.clone());
            b("tv:fav", "i:heart", if fav { "fill-red-400 text-red-400" } else { "" }, if fav { "Remove from favourites" } else { "Add to favourites" }, false, Act::run(move |u| {
                favourite(u, &x);
                hint(u)
            }));
            b("tv:more", "i:ellipsis", "", "Options", false, Act::run(move |u| options(u, y.clone())));
        })
    })
}

// ------------------------------------------------------------ what follows from it
impl Ui {
    /// The highlight went somewhere.
    pub fn tv_moved(&mut self) {
        if let Some(i) = self.nest.at.strip_prefix("on:").and_then(|x| x.parse().ok()) {
            if let Some(p) = self.app.tv.play.as_mut().filter(|p| p.side.is_some()) {
                self.dirty |= p.side.unwrap() / DOZEN != i / DOZEN;
                p.side = Some(i)
            }
        }
        if self.app.page != "livetv" || self.app.menu || !self.app.sheets.is_empty() {
            self.app.tv.choose = None;
            return;
        }
        if let Some(i) = self.nest.at.strip_prefix("ch:").and_then(|x| x.parse().ok()) {
            if i != self.app.tv.at || self.app.tv.since == 0.0 {
                (self.app.tv.at, self.app.tv.since, self.dirty) = (i, self.clock, true);
                self.app.tv.how = How::Nothing;
            }
            self.app.tv.choose = None;
        } else {
            let id = self.nest.at.strip_prefix("src:").filter(|x| !x.is_empty() && *x != "clear" && self.app.tv.query.is_empty() && *x != source(&self.app)).map(String::from);
            self.app.tv.choose = id.map(|x| (x, self.clock + 250.0));
        }
    }
    /// Gives when to look again.
    pub fn tv_late(&mut self) -> Option<f64> {
        let clock = self.clock;
        if let Some((id, _)) = self.app.tv.choose.clone().filter(|x| x.1 <= clock) {
            choose(self, &id)
        }
        if self.app.tv.notice.as_ref().is_some_and(|x| x.1 <= clock) {
            (self.app.tv.notice, self.dirty) = (None, true)
        }
        let sheets = !self.app.sheets.is_empty();
        if let Some(p) = &mut self.app.tv.play {
            if p.info > 0.0 && p.info <= clock && !sheets {
                (p.info, self.dirty) = (0.0, true)
            }
        }
        let on = self.app.tv.play.is_some();
        if on != self.app.tv.told {
            self.app.tv.told = on;
            crate::say(json!({ "nest-tv": on }))
        }
        let t = &self.app.tv;
        [t.choose.as_ref().map(|x| x.1), t.notice.as_ref().map(|x| x.1), t.play.as_ref().map(|p| p.info).filter(|x| *x > 0.0 && !sheets), (t.since + REST > clock).then_some(t.since + REST)].into_iter().flatten().reduce(f64::min)
    }
    /// What should be playing now.
    pub fn film(&self) -> Option<Source> {
        let (a, t) = (&self.app, &self.app.tv);
        if t.none || !self.shown {
            return None;
        }
        let of = |c: &Ch, silent| Source { url: c.url.clone(), ua: c.ua.clone(), referer: c.referer.clone(), proxy: text(&a.info, "proxy"), silent, live: true, headers: c.headers.clone(), ..Default::default() };
        if let Some(p) = &t.play {
            return Some(of(&p.list[p.i], false));
        }
        let small = a.page == "livetv" && !a.menu && a.sheets.is_empty() && previews(a) && !a.recite.playing;
        let c = t.shown.get(t.at).filter(|c| small && !c.radio && t.since + REST <= self.clock)?;
        Some(of(c, a.o.str("iptv.preview") != "sound"))
    }
}
/// How long on a channel before its picture starts.
const REST: f64 = 900.0;
