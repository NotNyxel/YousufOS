//! One place for everything: a question for the TV, or an app, a channel, a film, YouTube.
//! (What's found comes from the other version for now: it has the channel lists and Jellyfin.)
use crate::{
    el::{Act, Tree},
    look::Look,
    shell::{logo, tile, App},
    store::text,
    Ui,
};
use serde_json::{json, Value};

#[derive(Default)]
pub struct Seek {
    pub text: String,
    /// Which letters; None: the ones of the language.
    pub arabic: Option<bool>,
    /// What the TV answered to it, or would say or do (looked up while typing).
    said: Value,
    seen: Value,
    channels: Vec<Value>,
    films: Vec<Value>,
    /// The channels were looked through.
    done: bool,
    /// When to look: for channels and films, and what a question means.
    pub due: [Option<f64>; 2],
    busy: Option<f64>,
}
impl Seek {
    pub fn q(&self) -> &str {
        self.text.trim()
    }
}
/// The words changed.
pub fn set(u: &mut Ui, s: String) {
    let (clock, k) = (u.clock, &mut u.app.seek);
    k.text = s;
    (k.said, k.seen, k.done) = (Value::Null, Value::Null, false);
    let n = k.q().chars().count();
    if n < 2 {
        (k.channels, k.films) = (vec![], vec![]);
    }
    k.due = [(n >= 2).then_some(clock + 250.0), (n >= 3).then_some(clock + 350.0)];
    u.dirty = true;
}
pub fn put(u: &mut Ui, s: &str) {
    if s != " " || !u.app.seek.text.is_empty() {
        let t = u.app.seek.text.clone() + s;
        set(u, t)
    }
}
/// False: there's nothing to erase.
pub fn erase(u: &mut Ui) -> bool {
    let mut t = u.app.seek.text.clone();
    t.pop().is_some() && {
        set(u, t);
        true
    }
}
/// Only while the words are still these.
fn still(w: String, f: impl FnOnce(&mut Seek, Value) + 'static) -> impl FnOnce(&mut Ui, Value) {
    move |u, v| {
        if u.app.seek.q() == w {
            f(&mut u.app.seek, v)
        }
    }
}
fn list(v: Value) -> Vec<Value> {
    if let Value::Array(l) = v { l } else { vec![] }
}
pub fn late(u: &mut Ui) {
    let clock = u.clock;
    let mut now = |i: usize| u.app.seek.due[i].take_if(|t| *t <= clock).is_some();
    let (find, means) = (now(0), now(1));
    let w = u.app.seek.q().to_string();
    if find {
        // First the ones at hand, then the internet's lists.
        u.ask("search:quick", json!(w), still(w.clone(), |k, v| k.channels = list(v)));
        u.ask("search:channels", json!(w), still(w.clone(), |k, v| (k.channels, k.done) = (list(v), true)));
        u.ask("search:films", json!(w), still(w.clone(), |k, v| k.films = list(v)));
    }
    if means {
        u.ask("ask:look", json!(w), still(w.clone(), |k, v| k.seen = v));
    }
}
fn ask(u: &mut Ui, words: String) {
    if u.app.seek.busy.is_some_and(|t| t > u.clock) {
        return;
    }
    u.app.seek.busy = Some(u.clock + 20000.0);
    let w = u.app.seek.q().to_string();
    u.ask("ask:run", json!(words), move |u, v| {
        u.app.seek.busy = None;
        if u.app.seek.q() == w && v["say"].as_str().is_some_and(|s| !s.is_empty()) {
            (u.app.seek.said, u.dirty) = (v, true);
            u.into("ask")
        }
    })
}

const EN: [&str; 5] = ["abcdefg", "hijklmn", "opqrstu", "vwxyz12", "3456789"];
const AR: [&str; 5] = ["ابتثجحخ", "دذرزسشص", "ضطظعغفق", "كلمنهوي", "ءآأإةى0"];
const TRY: [&str; 6] = ["When is Maghrib?", "What's the weather tomorrow?", "Remind me in 20 minutes to check the oven", "Add milk and bread to the shopping list", "Turn off the TV in 30 minutes", "What's on the shopping list?"];
const KEY: &str = "flex h-[3.2rem] items-center justify-center rounded-[0.8rem] bg-white/[0.08] text-[1.25rem] font-semibold focus:scale-[1.1] focus:bg-ink focus:text-canvas";
const ROW: &str = "focus-row flex w-full items-center gap-[1.2rem] rounded-[1.1rem] bg-white/[0.07] px-[1.4rem] py-[1rem] text-start";

pub fn build(e: &mut Tree, a: &App, l: &Look) {
    let s = &a.seek;
    let q = s.q();
    let n = q.chars().count();
    let low = q.to_lowercase();
    let apps: Vec<&Value> = if q.is_empty() { vec![] } else { a.apps().into_iter().filter(|p| p["hidden"] != true && (text(p, "name").to_lowercase().contains(&low) || a.t(&text(p, "name")).contains(q))).take(6).collect() };
    let (chans, films): (&[Value], &[Value]) = if n >= 2 { (&s.channels, &s.films) } else { (&[], &[]) };
    let arabic = s.arabic.unwrap_or(a.o.words.lang == "ar");
    e.boxed("flex h-full gap-[3rem] ps-[9rem] pe-[3rem] pt-[3rem]", |e| {
        e.boxed("w-[27rem] shrink-0", |e| {
            e.me().ltr = !arabic;
            e.text(&a.t("Ask or search"), "mb-[1.2rem] text-[2.4rem] font-bold");
            e.boxed("flex h-[3.8rem] items-center gap-[0.8rem] rounded-[1rem] bg-black/35 px-[1.2rem] text-[1.4rem] ring-1 ring-white/10", |e| {
                e.icon("i:search", "h-[1.4rem] w-[1.4rem] shrink-0 text-ink-faint");
                if s.text.is_empty() {
                    e.text(&a.t("A question, a channel, an app…"), "min-w-0 flex-1 truncate text-ink-faint").auto = true;
                } else {
                    e.text(&s.text, "min-w-0 flex-1 truncate").auto = true;
                }
                e.boxed("h-[1.6rem] w-[0.12rem] shrink-0 bg-accent", |_| {});
            });
            // (Arabic letters run from the right, whatever language it is.)
            e.boxed("mt-[1rem] grid grid-cols-7 gap-[0.45rem]", |e| {
                let rows = if arabic { AR } else { EN };
                let first = rows[0].chars().next();
                for (r, row) in rows.iter().enumerate() {
                    let letters: Vec<char> = if arabic && !l.rtl { row.chars().rev().collect() } else { row.chars().collect() };
                    for c in letters {
                        e.button(&format!("k:{c}"), KEY, Act::run(move |u| put(u, &c.to_string())), |e| {
                            e.me().first = r == 0 && Some(c) == first;
                            e.text(&c.to_string(), "");
                        })
                    }
                }
                e.button("k:space", &format!("{KEY} col-span-3 text-[1rem]"), Act::run(|u| put(u, " ")), |e| { e.text(&a.t("Space"), ""); });
                e.button("k:erase", &format!("{KEY} col-span-2"), Act::run(|u| {
                    erase(u);
                }), |e| { e.icon("i:delete", "h-[1.4rem] w-[1.4rem]"); });
                e.button("k:abc", &format!("{KEY} text-[0.95rem]"), Act::run(move |u| (u.app.seek.arabic, u.dirty) = (Some(!arabic), true)), |e| { e.text(if arabic { "EN" } else { "ع" }, ""); });
                e.button("k:clear", &format!("{KEY} text-[0.95rem]"), Act::run(|u| set(u, String::new())), |e| { e.text(&a.t("Clear"), ""); });
            });
            e.text(&a.t("You can also type on a keyboard, or on your phone (Settings → Phone & Remote)."), "mt-[1rem] text-[0.95rem] text-ink-faint");
        });
        e.boxed("min-w-0 flex-1 overflow-y-auto pb-[5rem] pt-[4.2rem]", |e| {
            e.me().key = "found".into();
            answer(e, a, s, q);
            if n == 1 && apps.is_empty() {
                e.text(&a.t("Type at least two letters."), "text-[1.2rem] text-ink-faint");
            }
            if !apps.is_empty() {
                part(e, &a.t("Apps"), |e| e.boxed("flex gap-[1.2rem] pb-[1rem]", |e| for p in &apps {
                    tile(e, a, l, p, "relative w-[13.5rem] shrink-0", false)
                }))
            }
            if n >= 2 && a.apps().iter().any(|p| p["id"] == "youtube") {
                let w = q.to_string();
                part(e, "YouTube", |e| hit(e, "yt", "i:play", None, false, &a.o.words.with("Search YouTube for “{q}”", &[("q", q)]), &a.t("Opens YouTube with the results"), Act::run(move |_| crate::say(json!({ "nest-go": { "app": "youtube", "search": w } })))))
            }
            if !films.is_empty() {
                part(e, "Jellyfin", |e| e.boxed("flex gap-[1.1rem] overflow-x-auto py-[0.5rem]", |e| {
                    (e.me().key, e.me().row) = ("films".into(), true);
                    for f in films {
                        let (id, x) = (text(f, "id"), f.clone());
                        let key = format!("film:{id}");
                        e.button(&key, "w-[11rem] shrink-0 text-start focus:scale-[1.06]", Act::run(move |_| crate::say(json!({ "nest-go": { "film": x["item"] } }))), |e| {
                            e.boxed("relative flex aspect-[2/3] w-full items-center justify-center overflow-hidden rounded-[0.9rem] bg-white/5 ring-1 ring-white/10 group-focus:ring-[0.2rem] group-focus:ring-white", |e| {
                                e.icon("i:film", "h-[2.4rem] w-[2.4rem] text-ink-faint");
                                e.picture(&text(f, "src"), "absolute inset-0 h-full w-full object-cover");
                            });
                            e.text(&text(f, "title"), "mt-[0.5rem] truncate text-[1rem] font-semibold").auto = true;
                            e.text(&text(f, "sub"), "truncate text-[0.85rem] text-ink-faint");
                        })
                    }
                }))
            }
            if !chans.is_empty() {
                part(e, &a.t("Live TV"), |e| e.boxed("grid grid-cols-2 gap-[0.7rem]", |e| for (i, c) in chans.iter().enumerate() {
                    let g = text(c, "group");
                    hit(e, &text(c, "url"), "i:tv", logo(c), c["light"] == true, &text(c, "name"), &if g.is_empty() { g } else { a.t(&g) }, Act::run(move |u| {
                        let l = u.app.seek.channels.iter().map(|c| std::sync::Arc::new(crate::lists::Stream::of(c))).collect();
                        crate::tv::play(u, l, i)
                    }))
                }))
            }
            if n >= 2 && apps.is_empty() && films.is_empty() && chans.is_empty() && s.done {
                e.boxed("mt-[1rem] flex items-center gap-[0.8rem] text-[1.1rem] text-ink-faint", |e| {
                    e.icon("i:film", "h-[1.3rem] w-[1.3rem]");
                    e.text(&a.t("Nothing in your apps, channels or Jellyfin. Try YouTube above."), "");
                })
            }
        });
    });
}
/// What the TV says to it, what OK would do, or a few things to try.
fn answer(e: &mut Tree, a: &App, s: &Seek, q: &str) {
    if s.said.is_null() && s.seen.is_null() && !q.is_empty() {
        return;
    }
    let says = |e: &mut Tree, w: &str| e.boxed("flex items-start gap-[1.2rem] rounded-[1.3rem] bg-accent/20 px-[1.6rem] py-[1.3rem]", |e| {
        e.icon("i:sparkles", "mt-[0.3rem] h-[1.9rem] w-[1.9rem] shrink-0 text-accent");
        e.boxed("min-w-0 flex-1", |e| for l in w.split('\n') {
            e.text(l, "text-[1.6rem] font-semibold leading-snug").auto = true
        });
    });
    let does = &s.seen["do"];
    e.boxed("mb-[2rem]", |e| {
        e.me().enter = "ask".into();
        if !s.said.is_null() {
            says(e, &text(&s.said, "say"));
            e.boxed("mt-[0.7rem] flex flex-col gap-[0.5rem]", |e| for (i, c) in s.said["choices"].as_array().into_iter().flatten().enumerate() {
                let w = text(c, "text");
                e.button(&format!("say:{i}"), &format!("{ROW} text-[1.25rem] font-semibold"), Act::run(move |u| ask(u, w.clone())), |e| {
                    e.me().first = i == 0;
                    e.text(&text(c, "label"), "").auto = true;
                })
            })
        } else if s.seen["say"].as_str().is_some_and(|x| !x.is_empty()) {
            says(e, &text(&s.seen, "say"))
        } else if does.is_object() {
            let (w, wait) = (q.to_string(), does["wait"] == true);
            e.button("ask:do", ROW, Act::run(move |u| if !wait { ask(u, w.clone()) }), |e| {
                e.me().first = true;
                e.icon("i:sparkles", "h-[2rem] w-[2rem] shrink-0 text-accent");
                e.boxed("min-w-0 flex-1", |e| {
                    e.text(&text(does, "title"), "text-[1.4rem] font-bold");
                    e.text(&text(does, "text"), "dim-on-focus text-[1.15rem] text-ink-dim").auto = true;
                })
            })
        } else if q.is_empty() {
            e.text(&a.t("Ask the TV"), "mb-[0.9rem] text-[1.35rem] font-bold");
            e.boxed("flex flex-col gap-[0.5rem]", |e| for (i, x) in TRY.iter().enumerate() {
                let w = a.t(x);
                e.button(&format!("try:{i}"), &format!("{ROW} text-[1.2rem]"), Act::run(move |u| set(u, w.clone())), |e| {
                    e.me().first = i == 0;
                    e.icon("i:message-circle-question", "h-[1.5rem] w-[1.5rem] shrink-0 text-accent");
                    e.text(&a.t(x), "").auto = true;
                })
            })
        }
    })
}
fn part(e: &mut Tree, title: &str, f: impl FnOnce(&mut Tree)) {
    e.boxed("mb-[1.8rem]", |e| {
        e.text(title, "mb-[0.6rem] text-[1.05rem] font-bold uppercase tracking-[0.16em] text-ink-faint");
        f(e)
    })
}
#[allow(clippy::too_many_arguments)]
fn hit(e: &mut Tree, key: &str, icon: &str, logo: Option<&str>, light: bool, title: &str, sub: &str, act: Act) {
    e.button(&format!("hit:{key}"), "focus-row glass flex w-full min-w-0 items-center gap-[1rem] rounded-[1rem] px-[1rem] py-[0.8rem] text-start", act, |e| {
        e.boxed(&format!("flex h-[2.8rem] w-[2.8rem] shrink-0 items-center justify-center overflow-hidden rounded-[0.7rem] {}", if light { "bg-white/85" } else { "bg-black/25" }), |e| match logo {
            Some(p) => { e.picture(p, "max-h-[2.2rem] max-w-[2.4rem]"); },
            None => { e.icon(icon, "h-[1.4rem] w-[1.4rem]"); },
        });
        e.boxed("min-w-0 flex-1", |e| {
            e.text(title, "truncate text-[1.1rem] font-semibold").auto = true;
            if !sub.is_empty() {
                e.text(sub, "dim-on-focus truncate text-[0.9rem] text-ink-faint").auto = true;
            }
        });
    })
}
