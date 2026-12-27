// YousufOS admin panel / phone remote. Plain JavaScript, no build step.
// Everything from the TV is shown with textContent (never as HTML).
(() => {
  "use strict";
  const $app = document.getElementById("app");
  const store = {
    get: (k) => {
      try {
        return localStorage.getItem("yousufos." + k);
      } catch {
        return null;
      }
    },
    set: (k, v) => {
      try {
        if (v == null) localStorage.removeItem("yousufos." + k);
        else localStorage.setItem("yousufos." + k, v);
      } catch {}
    },
  };
  let token = store.get("token");
  let tab = store.get("tab") || "remote";
  let sub = null; // a screen inside More
  let home = null; // what the TV said about itself (panel.home)

  // ------------------------------------------------------------- helpers
  const ICONS = {
    up: '<path d="m18 15-6-6-6 6"/>', down: '<path d="m6 9 6 6 6-6"/>', left: '<path d="m15 18-6-6 6-6"/>', right: '<path d="m9 18 6-6-6-6"/>',
    back: '<path d="M9 14 4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11"/>',
    home: '<path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
    menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
    play: '<path d="M7 4v16l13-8z"/><path d="M3 4v16" opacity=".0"/>',
    playpause: '<path d="M5 4v16l9-8z"/><path d="M16 5v14M20 5v14"/>',
    volup: '<path d="M11 5 6 9H3v6h3l5 4z"/><path d="M16 9a4 4 0 0 1 0 6M19 6a8 8 0 0 1 0 12"/>',
    voldown: '<path d="M11 5 6 9H3v6h3l5 4z"/><path d="M16 12h5"/>',
    prev: '<path d="m11 17-5-5 5-5M18 17l-5-5 5-5"/>', next: '<path d="m13 17 5-5-5-5M6 17l5-5-5-5"/>',
    y: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M7 15h4M13 15h4M7 11h10"/>',
    remote: '<rect x="7" y="2" width="10" height="20" rx="4"/><circle cx="12" cy="8" r="2"/><path d="M10 14h.01M14 14h.01M10 17h.01M14 17h.01"/>',
    tv: '<rect x="2" y="5" width="20" height="13" rx="2"/><path d="m8 21 4-3 4 3M7 2l5 3 5-3"/>',
    files: '<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    system: '<rect x="4" y="4" width="16" height="16" rx="2"/><path d="M9 9h6v6H9zM9 1v3M15 1v3M9 20v3M15 20v3M20 9h3M20 14h3M1 9h3M1 14h3"/>',
    kb: '<rect x="2" y="6" width="20" height="12" rx="2"/><path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7 14h10"/>',
    pause: '<path d="M8 5v14M16 5v14"/>',
    bug: '<rect x="7" y="8" width="10" height="12" rx="5"/><path d="M9 8a3 3 0 0 1 6 0M12 12v8M7 13H3M21 13h-4M7 17l-3 2M17 17l3 2M7 10 4 8M17 10l3-2"/>',
    phone: '<rect x="6" y="2" width="12" height="20" rx="3"/><path d="M11 18h2"/>',
    heart: '<path d="M12 20.5S3.5 15.5 3.5 9A4.5 4.5 0 0 1 12 6.8 4.5 4.5 0 0 1 20.5 9c0 6.5-8.5 11.5-8.5 11.5z"/>',
    people: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.6-3.6 3.2-5.5 6.5-5.5s5.9 1.9 6.5 5.5M16 4.8a3.5 3.5 0 0 1 0 6.400M18.5 15c1.700.8 2.700 2.500 3 5"/>',
    x: '<path d="M6 6l12 12M18 6 6 18"/>',
    photo: '<rect x="3" y="4" width="18" height="16" rx="3"/><circle cx="8.5" cy="9.5" r="1.5"/><path d="m4 18 5.5-5 3.5 3 3-2.5 4 3.5"/>',
    doc: '<path d="M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z"/><path d="M14 2v5h5M9 13h6M9 17h6"/>',
    star: '<path d="m12 3 2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3 6.4 20.2l1.1-6.2L3 9.6l6.2-.9z"/>',
    dots: '<path d="M5 12h.01M12 12h.01M19 12h.01"/>',
    mute: '<path d="M11 5 6 9H3v6h3l5 4z"/><path d="m16 9 6 6M22 9l-6 6"/>',
    eye: '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
    sofa: '<path d="M5 11V7a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v4"/><path d="M3 12a2 2 0 0 1 4 0v2h10v-2a2 2 0 1 1 4 0v5H3zM6 17v2M18 17v2"/>',
    server: '<rect x="3" y="3" width="18" height="7" rx="2"/><rect x="3" y="14" width="18" height="7" rx="2"/><path d="M7 6.5h.01M7 17.5h.01"/>',
  };
  const icon = (name) => {
    const s = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    s.setAttribute("viewBox", "0 0 24 24");
    s.setAttribute("fill", "none");
    s.setAttribute("stroke", "currentColor");
    s.setAttribute("stroke-width", "2");
    s.setAttribute("stroke-linecap", "round");
    s.setAttribute("stroke-linejoin", "round");
    s.innerHTML = ICONS[name] || ""; // constant markup above, never TV data
    return s;
  };
  // ------------------------------------------------------------- languages
  // English is written here; ar.js has the Arabic, sentence for sentence.
  // T("Saved"), or T`Opening ${name}` (its key: "Opening {}").
  let LANG = "en";
  const DICT = window.YOS_AR || {};
  function T(s, ...v) {
    if (!s?.raw) return (LANG === "ar" && Object.hasOwn(DICT, s) && DICT[s]) || s;
    let i = 0;
    return T(s.join("{}")).replace(/\{(\d?)\}/g, (_, n) => String(v[n ? n - 1 : i++]));
  }
  function setLang(l) {
    LANG = l === "ar" ? "ar" : "en";
    document.documentElement.lang = LANG;
    document.documentElement.dir = LANG === "ar" ? "rtl" : "ltr";
  }
  setLang(store.get("lang") || (/^ar\b/i.test(navigator.language) ? "ar" : "en"));

  // Words from this file are translated as they're drawn (what people typed isn't in the dictionary).
  const SPOKEN = new Set(["placeholder", "aria-label", "alt"]);
  function h(tag, props, ...kids) {
    const el = document.createElement(tag);
    for (const [k, v] of Object.entries(props || {})) {
      if (v == null || v === false) continue;
      if (k === "class") el.className = v;
      else if (k === "style") el.style.cssText = v;
      else if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
      else if (k === "value") el.value = v;
      else el.setAttribute(k, v === true ? "" : SPOKEN.has(k) ? T(v) : v);
    }
    for (const c of kids.flat()) {
      if (c == null || c === false) continue;
      el.append(c instanceof Node ? c : document.createTextNode(T(String(c))));
    }
    return el;
  }
  let toastTimer;
  function toast(text, err = false) {
    document.querySelector(".toast")?.remove();
    const t = h("div", { class: "toast" + (err ? " err" : "") }, text);
    document.body.append(t);
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.remove(), 3200);
  }
  const buzz = () => navigator.vibrate && navigator.vibrate(12);
  const fmtBytes = (n) => {
    if (n == null) return "–";
    const u = ["B", "KB", "MB", "GB", "TB"];
    let i = 0;
    while (n >= 1024 && i < u.length - 1) {
      n /= 1024;
      i++;
    }
    return `${n.toFixed(n < 10 && i ? 1 : 0)} ${u[i]}`;
  };
  const fmtTime = (s) => {
    if (s == null) return "–";
    const d = Math.floor(s / 86400);
    const hh = Math.floor((s % 86400) / 3600);
    const mm = Math.floor((s % 3600) / 60);
    return d ? `${d}d ${hh}h` : hh ? `${hh}h ${mm}m` : `${mm}m`;
  };
  const fmtDate = (secs) => (secs ? new Date(secs * 1000).toLocaleString(LANG === "ar" ? "ar-AE-u-nu-latn" : [], { dateStyle: "medium", timeStyle: "short" }) : "");

  async function api(path, opts = {}) {
    const res = await fetch(path, {
      method: opts.method || (opts.raw || opts.body !== undefined ? "POST" : "GET"),
      headers: { "Content-Type": opts.raw ? "application/octet-stream" : "application/json", "X-Token": token || "" },
      body: opts.raw ? opts.raw : opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
    });
    if (res.status === 401) {
      token = null;
      store.set("token", null);
      render();
      throw new Error("Not paired");
    }
    const data = await res.json().catch(() => ({}));
    if (!res.ok || data?.error) throw new Error(data?.error || `HTTP ${res.status}`);
    return data;
  }
  const call = (action, args) => api("/api/call", { body: { action, args: { ...args, lang: LANG } } });
  const key = (k) => {
    buzz();
    api("/api/key", { body: { key: k } }).catch((e) => toast(e.message, true));
  };
  const safe = (fn) => async (...a) => {
    try {
      await fn(...a);
    } catch (e) {
      if (e.message !== "Not paired") toast(e.message, true);
    }
  };

  // ------------------------------------------------------------- pairing
  function pairView() {
    const digits = Array.from({ length: 6 }, (_, i) =>
      h("input", {
        type: "text", inputmode: "numeric", maxlength: "1", autocomplete: "one-time-code", "aria-label": T`Digit ${i + 1}`,
        oninput: (e) => {
          e.target.value = e.target.value.replace(/\D/g, "").slice(-1);
          if (e.target.value && e.target.nextElementSibling) e.target.nextElementSibling.focus();
          if (digits.every((d) => d.value)) go();
        },
        onkeydown: (e) => {
          if (e.key === "Backspace" && !e.target.value && e.target.previousElementSibling) e.target.previousElementSibling.focus();
        },
        onpaste: (e) => {
          const t = (e.clipboardData?.getData("text") || "").replace(/\D/g, "").slice(0, 6);
          if (t.length === 6) {
            e.preventDefault();
            t.split("").forEach((c, i) => (digits[i].value = c));
            go();
          }
        },
      }),
    );
    const name = h("input", { type: "text", placeholder: "Name for this device", value: /iPhone|iPad/.test(navigator.userAgent) ? "iPhone" : /Android/.test(navigator.userAgent) ? "Android phone" : "Computer" });
    const go = safe(async () => {
      const pin = digits.map((d) => d.value).join("");
      if (pin.length < 6) return;
      try {
        const r = await fetch("/api/pair", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ pin, name: name.value }) });
        const data = await r.json();
        if (!r.ok) throw new Error(data.error || "Couldn't pair");
        token = data.token;
        store.set("token", token);
        toast("Paired");
        start();
      } catch (e) {
        digits.forEach((d) => (d.value = ""));
        digits[0].focus();
        throw e;
      }
    });
    setTimeout(() => digits[0].focus(), 50);
    return h("div", { class: "wrap center", style: "padding-top:12vh" },
      h("img", { src: "/icon.png", alt: "", width: "72", height: "72", style: "border-radius:18px" }),
      h("h1", { style: "margin-top:16px" }, "YousufOS"),
      h("p", { class: "sub" }, "Enter the PIN shown on the TV under Settings → Phone & Remote."),
      h("div", { class: "pin" }, digits),
      h("div", { style: "max-width:340px;margin:0 auto" }, name),
      h("p", { class: "muted", style: "margin-top:28px" }, "Tip: Share → Add to Home Screen to open this like an app."),
    );
  }

  // ------------------------------------------------------------- what the TV is doing
  // One question every few seconds feeds the little TV, the bar at the bottom
  // and the sleep / Kids lines.
  let state = {};
  const watchers = new Set();
  let asking = false;
  async function refresh() {
    if (!token || asking || document.hidden) return;
    asking = true;
    try {
      state = { ...(await call("status")), ok: true };
    } catch (e) {
      if (e.message !== "Not paired") state = { ...state, ok: false };
    }
    asking = false;
    for (const w of [...watchers]) w.el.isConnected ? w.fn(state) : watchers.delete(w);
  }
  setInterval(refresh, 4000);
  document.addEventListener("visibilitychange", refresh);
  function follow(el, fn) {
    fn(state);
    watchers.add({ el, fn });
    return el;
  }
  const soon = () => setTimeout(refresh, 700);

  async function loadHome() {
    home = await call("panel.home");
    const css = document.documentElement.style;
    if (/^#[0-9a-f]{6}$/i.test(home.accent)) {
      css.setProperty("--accent", home.accent);
      const [r, g, b] = [1, 3, 5].map((i) => parseInt(home.accent.slice(i, i + 2), 16));
      css.setProperty("--on-accent", 0.299 * r + 0.587 * g + 0.114 * b > 140 ? "#14120c" : "#ffffff");
    }
    if (/^#[0-9a-f]{6}$/i.test(home.canvas)) css.setProperty("--canvas", home.canvas);
    return home;
  }

  const seg = (options, value, pick) => {
    const el = h("div", { class: "seg", role: "tablist" });
    const draw = (v) =>
      el.replaceChildren(...options.map(([id, label]) => h("button", { role: "tab", "aria-selected": String(id === v), class: id === v ? "on" : "", onclick: () => { draw(id); pick(id); } }, label)));
    draw(value);
    return el;
  };
  const toggle = (on, label, act) => {
    const b = h("button", { class: "toggle" + (on ? " on" : ""), dir: "ltr", role: "switch", "aria-checked": String(!!on), "aria-label": label });
    b.onclick = async () => {
      const v = !b.classList.contains("on");
      const show = (x) => {
        b.classList.toggle("on", x);
        b.setAttribute("aria-checked", String(x));
      };
      show(v);
      try {
        await act(v);
      } catch (e) {
        show(!v); // it didn't happen
        toast(e.message, true);
      }
    };
    return b;
  };
  const line = (title, detail, ...right) =>
    h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t wraps", dir: "auto" }, title), detail ? h("div", { class: "d wraps", dir: "auto" }, detail) : null), ...right);

  // ------------------------------------------------------------- remote
  /** A button that repeats while it's held. */
  function held(el, name) {
    let wait, again;
    const stop = () => {
      clearTimeout(wait);
      clearInterval(again);
    };
    el.addEventListener("pointerdown", (e) => {
      if (e.button) return;
      stop();
      wait = setTimeout(() => {
        el.dataset.held = "1";
        key(name);
        again = setInterval(() => (el.isConnected ? key(name) : stop()), 180);
      }, 420);
    });
    for (const ev of ["pointerup", "pointercancel", "pointerleave"]) el.addEventListener(ev, stop);
    el.addEventListener("contextmenu", (e) => e.preventDefault());
    el.addEventListener("click", () => {
      if (el.dataset.held) delete el.dataset.held;
      else key(name);
    });
    return el;
  }

  function littleTv() {
    const shot = h("img", { alt: "The TV's screen", hidden: true });
    const words = h("div", { class: "tv-words" });
    const look = h("button", { class: "tv-look", onclick: safe(async () => {
      look.disabled = true;
      try {
        const r = await call("panel.screen");
        shot.src = `data:image/jpeg;base64,${r.image}`;
        shot.hidden = false;
        look.lastChild.textContent = T("Look again");
      } finally {
        look.disabled = false;
      }
    }) }, icon("eye"), h("span", {}, "See the screen"));
    const el = h("div", { class: "tv" }, h("div", { class: "tv-screen" }, words, shot), h("div", { class: "tv-stand" }));
    const here = h("button", { class: "tv-look", hidden: true, onclick: () => state.channel && watchHere(state.channel) }, icon("phone"), "Watch here");
    follow(here, (x) => (here.hidden = !x.channel));
    let last = "";
    follow(el, (s) => {
      const title = s.ok === false ? "The TV isn't answering" : s.title || "…";
      if (title !== last) shot.hidden = true; // that picture is old now
      last = title;
      words.replaceChildren(h("div", { class: "tv-title", dir: "auto" }, title), h("div", { class: "tv-detail", dir: "auto" }, s.ok === false ? "Is it on, and on the same Wi-Fi?" : s.detail || ""));
    });
    return h("div", { class: "tv-box" }, el, h("div", { class: "btns" }, home?.canSee ? look : null, here));
  }

  // Ask the TV: a sentence in either language. The keyboard's microphone works too.
  function askBar() {
    const box = h("input", { type: "text", maxlength: "300", placeholder: "Ask the TV: a channel, a reminder, a question…", "aria-label": "Ask the TV", autocomplete: "off", enterkeyhint: "send", dir: "auto" });
    const out = h("div", { class: "said", role: "status" });
    const ask = async (text) => {
      if (!text.trim()) return;
      out.replaceChildren(h("p", { class: "muted" }, "…"));
      try {
        const r = await call("panel.ask", { text });
        out.replaceChildren(...(r.say ? [h("p", { dir: "auto" }, r.say)] : []), ...(r.choices || []).map((c) => h("button", { class: "btn small", dir: "auto", onclick: () => ask(c.text) }, c.label)));
        if (r.done) box.value = "";
        soon();
      } catch (e) {
        out.replaceChildren(h("p", { dir: "auto" }, e.message));
      }
    };
    const TRY = ["When is Maghrib?", "Remind me in 20 minutes to check the oven", "Add milk to the shopping list", "Turn off the TV in 30 minutes"];
    box.addEventListener("focus", () => !out.children.length && out.replaceChildren(...TRY.map((x) => h("button", { class: "btn small", onclick: () => { box.value = T(x); box.focus(); } }, x))));
    return h("form", { class: "ask", onsubmit: (e) => { e.preventDefault(); box.blur(); ask(box.value); } }, h("div", { class: "field" }, box, h("button", { class: "btn primary" }, "Ask")), out);
  }

  function remoteView() {
    const b = (cls, name, label, kid) => held(h("button", { class: cls, "aria-label": label }, kid), name);
    const pad = h("div", { class: "pad" },
      b("u", "up", "Up", icon("up")), b("d", "down", "Down", icon("down")), b("l", "left", "Left", icon("left")), b("r", "right", "Right", icon("right")),
      h("button", { class: "ok", onclick: () => key("ok") }, "OK"),
    );
    // Swipes on the pad work too.
    let start = null;
    pad.addEventListener("pointerdown", (e) => (start = { x: e.clientX, y: e.clientY }));
    pad.addEventListener("pointerup", (e) => {
      if (!start) return;
      const dx = e.clientX - start.x;
      const dy = e.clientY - start.y;
      start = null;
      if (Math.max(Math.abs(dx), Math.abs(dy)) < 40) return;
      key(Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? "right" : "left") : dy > 0 ? "down" : "up");
    });
    const rocker = (label, up, upLabel, down, downLabel) => h("div", { class: "rocker" }, b("", up, upLabel, icon("up")), h("span", {}, label), b("", down, downLabel, icon("down")));
    const k = (name, label, ic) => h("button", { class: "key", onclick: () => { key(name); soon(); } }, icon(ic || name), label);

    const drawer = h("div", { class: "drawer" });
    const panes = { numbers, type: typing, sleep: sleepPane };
    const list = [...(home?.android ? [["numbers", "Numbers"]] : []), ["type", "Typing"], ["sleep", "Sleep timer"]];
    const open = (id) => drawer.replaceChildren(panes[id]());
    const first = list.some(([id]) => id === store.get("drawer")) ? store.get("drawer") : list[0][0];
    open(first);
    const elsewhere = h("p", { class: "muted center" });
    follow(elsewhere, (s) => {
      elsewhere.hidden = s.front !== "other" || s.pressable;
      elsewhere.textContent = T("To use the arrows in other apps, turn on the button service on the TV: Settings → System → Remote buttons.");
    });
    return h("div", { class: "wrap remote" },
      littleTv(),
      askBar(),
      elsewhere,
      h("div", { class: "cluster", dir: "ltr" }, rocker("Vol", "volup", "Volume up", "voldown", "Volume down"), pad, rocker("Ch", "prev", "Channel up", "next", "Channel down")),
      h("div", { class: "keys" }, k("back", "Back"), k("home", "Home"), k("menu", "Menu"), k("playpause", "Play"), home?.android ? k("mute", "Mute") : null),
      h("div", { class: "reacts", "aria-label": "Reactions" }, ...["😂", "❤️", "👏", "😮", "🔥", "⚽", "🤲", "😴"].map((emoji) => h("button", { "aria-label": emoji, onclick: safe(async (e) => {
        buzz();
        const b = e.currentTarget;
        b.classList.remove("sent");
        void b.offsetWidth;
        b.classList.add("sent");
        await call("panel.react", { emoji });
      }) }, emoji))),
      seg(list, first, (id) => { store.set("drawer", id); open(id); }),
      drawer,
    );
  }

  function numbers() {
    const n = (d) => h("button", { class: "num", onclick: () => key(String(d)) }, String(d));
    const c = (name, does) => h("button", { class: "colour " + name, onclick: () => key(name) }, h("i"), does);
    return h("div", {},
      h("div", { class: "nums", dir: "ltr" }, ...[1, 2, 3, 4, 5, 6, 7, 8, 9].map(n), h("span"), n(0), h("span")),
      h("div", { class: "colours" }, c("red", "Favourite"), c("green", "Subtitles"), c("yellow", "Sound"), c("blue", "Hide")),
      h("p", { class: "muted center" }, "The colour names are what they do while a channel plays."),
    );
  }

  function typing() {
    const text = h("input", { type: "text", placeholder: "Type here", enterkeyhint: "send", dir: "auto", "aria-label": "Text for the TV" });
    const send = safe(async () => {
      if (!text.value) return;
      await api("/api/text", { body: { text: text.value } });
      text.value = "";
      toast("Typed on the TV");
    });
    text.addEventListener("keydown", (e) => e.key === "Enter" && send());
    return h("div", {}, h("div", { class: "field" }, text, h("button", { class: "btn primary", onclick: send }, "Type it")), h("p", { class: "muted" }, "It goes into the box that's selected on the TV, like search."));
  }

  function sleepPane() {
    const note = h("p", { class: "sub" });
    follow(note, (s) => (note.textContent = T(s.sleep == null ? "The sleep timer is off." : s.sleep === "end" ? "The TV sleeps when this video ends." : T`The TV sleeps in about ${Math.max(1, s.sleep)} min.`)));
    const set = (minutes) => safe(async () => {
      await call("sleep.set", { minutes });
      refresh();
    });
    return h("div", {}, note, h("div", { class: "btns" },
      ...[15, 30, 45, 60, 90].map((m) => h("button", { class: "btn small", onclick: set(m) }, T`${m} min`)),
      h("button", { class: "btn small", onclick: set("end") }, "End of video"),
      h("button", { class: "btn small", onclick: set("off") }, "Turn off"),
    ));
  }

  // ------------------------------------------------------------- watch
  function watchView() {
    const root = h("div", { class: "wrap" }, header("Watch"));
    const chans = h("div", { class: "list" }, h("div", { class: "row" }, h("div", { class: "grow d" }, "Loading channels…")));
    const count = h("p", { class: "muted" });
    const q = h("input", { type: "search", placeholder: home?.satellite ? "Channel name or number" : "Channel name", enterkeyhint: "search", "aria-label": "Find a channel" });
    let from = store.get("from") || (home?.satellite ? "sat" : "fav");
    if (from === "sat" && !home?.satellite) from = "fav";

    const row = (c) => {
      const mark = h("span", { class: "mark", hidden: !c.fav }, icon("star"));
      const star = h("button", { class: "btn small", onclick: safe(async () => {
        await call("panel.fav", { id: c.id });
        c.fav = !c.fav;
        mark.hidden = !c.fav;
        star.textContent = T(c.fav ? "Remove from my channels" : "Add to my channels");
      }) }, c.fav ? "Remove from my channels" : "Add to my channels");
      const el = h("div", { class: "row ch" },
        h("button", { class: "ch-main", onclick: safe(async () => { await call("panel.watch", { id: c.id }); toast(T`Opening ${c.name}`); soon(); }) },
          c.number ? h("span", { class: "ch-no" }, c.number) : null,
          h("span", { class: "grow" },
            h("span", { class: "t", dir: "auto" }, c.name, mark),
            c.now ? h("span", { class: "d", dir: "auto" }, c.now) : c.group ? h("span", { class: "d", dir: "auto" }, c.group) : null,
            c.part != null ? h("span", { class: "bar" }, h("i", { style: `width:${+c.part}%` })) : null,
          ),
        ),
        h("button", { class: "ico", "aria-label": T`Watch ${c.name} on this phone`, onclick: () => watchHere(c.id) }, icon("phone")),
        h("button", { class: "ico", "aria-label": T`More for ${c.name}`, "aria-expanded": "false", onclick: (e) => {
          const was = el.nextElementSibling?.classList.contains("ch-more") && el.nextElementSibling;
          e.currentTarget.setAttribute("aria-expanded", String(!was));
          if (was) return was.remove();
          el.after(h("div", { class: "row ch-more" },
            c.next ? h("div", { class: "sub", dir: "auto" }, T`Next: ${c.next}`) : null,
            h("div", { class: "btns" },
              star,
              home?.basic ? null : h("button", { class: "btn small", onclick: safe(async (e) => { await call("panel.tvFav", { id: c.id }); c.tvFav = !c.tvFav; e.target.textContent = T(c.tvFav ? "Remove from the TV's favourites" : "Add to the TV's favourites"); }) }, c.tvFav ? "Remove from the TV's favourites" : "Add to the TV's favourites"),
              c.dish ? null : h("button", { class: "btn small", onclick: safe(async () => { await call("pip", { id: c.id }); toast("Small window on the TV"); soon(); }) }, "Small window"),
              c.dish || (home?.android && !home?.records) || home?.basic ? null : h("button", { class: "btn small", onclick: () => recordDialog(c, el.nextElementSibling) }, "Record"),
              home?.basic ? null : h("button", { class: "btn small", onclick: safe(async () => { await call("panel.hide", { id: c.id }); toast(T`${c.name} is hidden. Bring it back in Settings.`); load(); }) }, "Hide this channel"),
            ),
          ));
        } }, icon("dots")),
      );
      return el;
    };
    let turn = 0;
    const load = safe(async () => {
      const mine = ++turn;
      const r = await call("panel.channels", { q: q.value, from });
      if (mine !== turn) return; // something newer was asked for
      const none = q.value ? "No channel by that name here." : from === "fav" ? "No channels yet. Find one, press its three dots, then Add to my channels." : "No channels here.";
      chans.replaceChildren(...(r.channels.length ? r.channels.map(row) : [h("div", { class: "row" }, h("div", { class: "grow d" }, none))]));
      count.textContent = T(!q.value && r.total > r.channels.length ? T`The first ${r.channels.length} of ${r.total}. Search to find the others.` : "");
    });
    let t;
    q.addEventListener("input", () => {
      clearTimeout(t);
      t = setTimeout(load, 300);
    });

    const apps = h("div", { class: "apps" });
    const camHead = h("h2", { hidden: true }, "Cameras");
    const cams = h("div", { class: "cams" });
    root.append(
      sendCard(),
      h("h2", {}, "Channels"),
      seg([["fav", "My channels"], ...(home?.satellite ? [["sat", "Satellite"]] : []), ["net", "Internet"]], from, (id) => { from = id; store.set("from", id); load(); }),
      h("div", { class: "gap" }, q), chans, count,
      h("p", { class: "muted" }, "Press a channel to open it on the TV, or the phone beside it to watch it here."),
      h("h2", {}, "Apps"), apps,
      camHead, cams,
    );
    load();
    safe(async () => {
      const ap = await call("apps");
      apps.replaceChildren(...(ap.apps || []).map((a) => h("button", { class: "app", style: `background:${/^(#[0-9a-f]{3,8}|linear-gradient\([#0-9a-z%,.\s]+\))$/i.test(a.bg || "") ? a.bg : "#23262f"}`, onclick: safe(async () => { await call("openApp", { id: a.id }); toast(T`Opening ${a.name}`); soon(); }) }, a.name)));
      if (!home?.basic && (await call("cameras.list")).cameras?.length) {
        camHead.hidden = false;
        loadCameras(cams);
      }
    })();
    return root;
  }

  // ------------------------------------------------------------- files to the TV
  // The TV plays a video while it's still arriving: it asks for the piece it
  // needs next, and this page sends that one.
  let sending = null; // {name, left, total, stop}
  const DOCS = ".pdf,.pptx,.ppsx,.docx,.xlsx,.csv,.txt,.md";
  const isVideo = (f) => f.type.startsWith("video/") || /\.(mp4|m4v|mov|mkv|webm|avi|ts)$/i.test(f.name);
  const isPhoto = (f) => f.type.startsWith("image/") || /\.(jpe?g|png|webp|gif|heic|heif|bmp)$/i.test(f.name);
  const isAudio = (f) => f.type.startsWith("audio/") || /\.(mp3|m4a|aac|ogg|opus|flac|wav)$/i.test(f.name);

  /** Photos: no bigger than the TV can show, and in a form it can open (iPhones' HEIC). */
  async function readyPhoto(f) {
    if (/^image\/(jpeg|png|webp|gif)$/.test(f.type) && f.size < 3e6) return f;
    const url = URL.createObjectURL(f);
    try {
      const img = new Image();
      img.src = url;
      await img.decode();
      const k = Math.min(1, 3840 / Math.max(img.naturalWidth, img.naturalHeight));
      const c = h("canvas", { width: Math.round(img.naturalWidth * k), height: Math.round(img.naturalHeight * k) });
      c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
      const b = await new Promise((r) => c.toBlob(r, "image/jpeg", 0.9));
      return b ? new File([b], f.name.replace(/\.\w+$/, "") + ".jpg", { type: "image/jpeg" }) : f;
    } catch {
      return f; // as it is: the TV may still manage
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  async function sendPieces(file, id, first, chunk, job) {
    let failed = 0;
    const worker = async (i) => {
      while (!job.stopped) {
        if (i == null) return;
        try {
          const r = await api(`/api/share/piece?id=${id}&i=${i}`, { raw: file.slice(i * chunk, (i + 1) * chunk) });
          failed = 0;
          job.sent += Math.min(chunk, file.size - i * chunk);
          job.draw();
          i = r.next;
        } catch (e) {
          if (e.message === "stopped") return void (job.stopped = true); // closed on the TV
          if (/room|save/.test(e.message) || ++failed > 12) throw e;
          await new Promise((r) => setTimeout(r, 700 * Math.min(failed, 5))); // the Wi-Fi blinked
        }
      }
    };
    const more = async () => worker((await api("/api/share/next", { body: { id } })).next);
    await Promise.all([worker(first), ...(file.size > 4 * chunk ? [more(), more()] : [])]);
  }

  const sendFiles = safe(async (picked) => {
    let files = [...picked];
    if (!files.length) return;
    if (sending) return toast("Something is still being sent", true);
    const kind = files.every(isPhoto) ? "photos" : files.every(isVideo) ? "video" : files.every(isAudio) ? "audio" : files.length === 1 ? "doc" : "";
    if (!kind) return toast("Send photos, videos and documents separately", true);
    if (kind === "doc" && !DOCS.split(",").some((x) => files[0].name.toLowerCase().endsWith(x))) return toast(/\.(ppt|doc|xls|key|pages|numbers|odp|odt|ods)$/i.test(files[0].name) ? "The TV can't open this kind. Save it as a PDF first" : "The TV can't open this kind of file", true);
    const job = (sending = { sent: 0, total: files.reduce((n, f) => n + f.size, 0), name: files.length > 1 ? `${files.length} ${kind === "photos" ? "photos" : "files"}` : files[0].name, stopped: false, draw: () => drawJob(), ids: [] });
    drawJob();
    const leaving = (e) => e.preventDefault();
    window.addEventListener("beforeunload", leaving);
    try {
      const batch = Math.random().toString(36).slice(2);
      const out = [];
      if (kind === "photos") {
        const ready = [];
        for (const f of files) ready.push(await readyPhoto(f));
        files = ready;
        job.total = files.reduce((n, f) => n + f.size, 0);
      }
      for (const f of files) {
        const r = await api("/api/share/start", { body: { name: f.name, size: f.size, batch } });
        out.push({ f, r });
        job.ids.push(r.id);
      }
      await call("panel.share", { kind, items: out.map(({ f, r }) => ({ id: r.id, name: f.name })) });
      refresh();
      for (const { f, r } of out) if (!job.stopped) await sendPieces(f, r.id, r.next, r.chunk, job);
      if (!job.stopped) toast(kind === "doc" || kind === "photos" ? "It's on the TV" : "All sent. You can close this page now");
    } finally {
      window.removeEventListener("beforeunload", leaving);
      sending = null;
      drawJob();
      soon();
    }
  });

  function sendCard() {
    const url = h("input", { type: "url", placeholder: "Or paste a YouTube or web link", enterkeyhint: "go", "aria-label": "Link" });
    const cast = safe(async () => {
      if (!url.value.trim()) return;
      await call("cast", { url: url.value.trim() });
      url.value = "";
      toast("Opening on the TV");
      soon();
    });
    url.addEventListener("keydown", (e) => e.key === "Enter" && cast());
    const pick = (label, ic, accept) => {
      const input = h("input", { type: "file", accept, multiple: true, hidden: true });
      input.addEventListener("change", () => {
        const l = [...input.files];
        input.value = "";
        sendFiles(l);
      });
      return h("label", { class: "pick", tabindex: "0" }, icon(ic), label, input);
    };
    const card = h("div", { class: "card" },
      h("div", { class: "t" }, "Show something on the TV"),
      h("div", { class: "picks" }, pick("Photos", "photo", "image/*"), pick("Video", "play", "video/*,.mkv"), pick("Document", "doc", DOCS + ",audio/*")),
      h("div", { class: "field" }, url, h("button", { class: "btn primary", onclick: cast }, "Open")),
      h("button", { class: "linkish", onclick: () => shareHelp(card) }, "Send links from any app"),
    );
    return card;
  }

  // ------------------------------------------------------------- watching on this phone
  let hls = null;
  const loadHls = () => window.Hls ? Promise.resolve() : new Promise((ok, no) => document.head.append(h("script", { src: "/hls.js", onload: ok, onerror: no })));
  function stopHere(tell = true) {
    hls?.destroy();
    hls = null;
    const box = document.querySelector(".here");
    if (!box) return;
    const v = box.querySelector("video");
    v.pause();
    v.removeAttribute("src");
    v.load();
    box.remove();
    document.body.classList.remove("watching");
    if (tell) api("/api/here", { method: "DELETE" }).catch(() => {});
  }
  const watchHere = safe(async (id) => {
    stopHere(false);
    const note = h("div", { class: "here-note" }, "Finding the channel…");
    const video = h("video", { playsinline: true, controls: true, autoplay: true });
    const name = h("span", { class: "grow t", dir: "auto" }, "");
    const box = h("div", { class: "here" }, h("div", { class: "here-pic" }, video, note),
      h("div", { class: "here-bar" }, name,
        h("button", { class: "btn small", onclick: safe(async () => { await call("panel.watch", { id }); stopHere(); toast("It's on the TV"); soon(); }) }, "Move to the TV"),
        h("button", { class: "ico", "aria-label": "Stop watching", onclick: () => stopHere() }, icon("x"))));
    document.body.prepend(box);
    document.body.classList.add("watching");
    window.scrollTo({ top: 0 });
    const fail = (text) => {
      note.textContent = T(text);
      note.hidden = false;
    };
    video.addEventListener("playing", () => (note.hidden = true));
    try {
      const r = await api("/api/here", { body: { id } });
      if (!box.isConnected) return;
      name.textContent = T(r.name);
      if (r.swapped) toast("This is the internet version of that channel");
      note.textContent = T("Opening…");
      await loadHls().catch(() => {});
      if (!box.isConnected) return;
      if (window.Hls?.isSupported()) {
        hls = new window.Hls({ liveSyncDurationCount: 3, manifestLoadingTimeOut: 15000 });
        let again = 0;
        hls.on(window.Hls.Events.ERROR, (_, d) => {
          if (!d.fatal) return;
          if (again++ < 3 && d.type === "mediaError") return hls.recoverMediaError();
          if (again < 4 && d.type === "networkError" && d.details !== "manifestLoadError" && d.details !== "manifestParsingError") return hls.startLoad();
          fail("This channel isn't working right now. Try another.");
        });
        hls.loadSource(r.link);
        hls.attachMedia(video);
      } else {
        video.src = r.link;
        video.addEventListener("error", () => fail("This channel isn't working right now. Try another."));
      }
      video.play().catch(() => {}); // the controls are there if the browser wants a press
    } catch (e) {
      fail(e.message);
    }
  });

  // ------------------------------------------------------------- family: notes, shopping, birthdays, football
  const DATES = () => (LANG === "ar" ? "ar-AE-u-nu-latn" : undefined);
  const inDays = (n) => (n === 0 ? T("Today") : n === 1 ? T("Tomorrow") : T`In ${n} days`);
  function familyView() {
    const root = h("div", { class: "wrap" }, header("Family"));
    const board = h("div");
    const games = h("div");
    root.append(board, games);
    const act = (action, args, then = load) => safe(async () => {
      await call(action, args);
      await then();
    });
    const entry = (placeholder, button, action, area) => {
      const box = h("input", { type: "text", maxlength: "200", placeholder, dir: "auto", enterkeyhint: "done", "aria-label": placeholder });
      const add = safe(async () => {
        if (!box.value.trim()) return box.focus();
        await call(action, { text: box.value });
        await load();
        document.querySelector(`[data-entry="${area}"] input`)?.focus(); // the next one
      });
      box.addEventListener("keydown", (e) => e.key === "Enter" && add());
      return h("div", { class: "field", "data-entry": area }, box, h("button", { class: "btn primary", onclick: add }, button));
    };
    async function load() {
      const b = await call("board.get");
      const typed = board.querySelector("input:focus")?.value;
      if (typed) return; // someone is writing: not under their fingers
      const open = b.shopping.filter((x) => !x.done);
      const got = b.shopping.filter((x) => x.done);
      const item = (x) => h("button", { class: "row tick" + (x.done ? " done" : ""), "aria-pressed": String(x.done), onclick: act("board.itemDone", { id: x.id, done: !x.done }) }, h("i"), h("span", { class: "grow" }, h("span", { class: "t", dir: "auto" }, x.text), x.by ? h("span", { class: "d", dir: "auto" }, x.by) : null));
      board.replaceChildren(
        h("p", { class: "sub" }, "Everyone sees this on the TV's home screen."),
        h("h2", {}, "Shopping list"),
        entry("Milk, eggs, bread", "Add", "board.item", "shop"),
        b.shopping.length ? h("div", { class: "list gap" }, ...open.map(item), ...got.map(item)) : h("p", { class: "muted" }, "Nothing to buy."),
        got.length ? h("div", { class: "btns gap" }, h("button", { class: "btn small", onclick: act("board.clear") }, "Remove what's bought")) : "",
        h("h2", {}, "Notes"),
        entry("Lunch is in the fridge", "Add", "board.note", "note"),
        b.notes.length
          ? h("div", { class: "list gap" }, ...b.notes.map((n) => h("div", { class: "row" }, n.by ? face({ id: n.by, name: n.by, color: n.color }) : null,
              h("div", { class: "grow" }, h("div", { class: "t wraps", dir: "auto" }, n.text), h("div", { class: "d", dir: "auto" }, [n.by, new Date(n.at).toLocaleDateString(DATES(), { weekday: "short", day: "numeric", month: "short" })].filter(Boolean).join(", "))),
              h("button", { class: "ico", "aria-label": T`Take down ${n.text}`, onclick: act("board.noteDelete", { id: n.id }) }, icon("x")))))
          : h("p", { class: "muted" }, "No notes."),
        h("h2", {}, "Birthdays"),
        birthdayForm(load),
        b.birthdays.length
          ? h("div", { class: "list gap" }, ...b.birthdays.map((x) => line(x.name, `${new Date(2024, x.month - 1, x.day).toLocaleDateString(DATES(), { day: "numeric", month: "long" })}, ${inDays(x.in)}`, h("button", { class: "ico", "aria-label": T`Remove ${x.name}`, onclick: () => confirm(T`Remove ${x.name}?`) && act("board.birthdayDelete", { id: x.id })() }, icon("x")))))
          : "",
      );
    }
    safe(load)();
    safe(() => matchesInto(games))();
    const timer = setInterval(() => (tab === "family" ? safe(load)() : clearInterval(timer)), 8000);
    return root;
  }

  function birthdayForm(done) {
    const name = h("input", { type: "text", maxlength: "40", placeholder: "Name", dir: "auto", "aria-label": "Name" });
    const day = h("select", { "aria-label": "Day" }, ...Array.from({ length: 31 }, (_, i) => h("option", { value: i + 1 }, String(i + 1))));
    const month = h("select", { "aria-label": "Month" }, ...Array.from({ length: 12 }, (_, i) => h("option", { value: i + 1 }, new Date(2024, i, 1).toLocaleDateString(DATES(), { month: "long" }))));
    const box = h("details", { class: "group" }, h("summary", {}, "Add a birthday"), h("div", { class: "form" }, name, h("div", { class: "field" }, day, month, h("button", { class: "btn primary", onclick: safe(async () => {
      if (!name.value.trim()) return name.focus();
      await call("board.birthday", { name: name.value, day: +day.value, month: +month.value });
      name.value = "";
      name.blur();
      toast("Saved");
      await done();
    }) }, "Add"))));
    return box;
  }

  async function matchesInto(el) {
    const m = await call("match.get");
    const again = () => matchesInto(el);
    const logo = (u) => (/^https:\/\/(a\.espncdn\.com|r2\.thesportsdb\.com)\//.test(u) ? h("img", { class: "crest", src: u, alt: "", loading: "lazy" }) : h("span", { class: "crest" }));
    const follow = (x, on) => call("match.follow", { team: { id: x.id, name: x.name, logo: x.logo }, on });
    const at = (g) => new Date(g.at).toLocaleString(DATES(), g.noTime ? { weekday: "short", day: "numeric", month: "short" } : { weekday: "short", day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });

    const league = h("select", { "aria-label": "Competition" }, ...m.leagues.map((l) => h("option", { value: l.id }, l.name)));
    const teams = h("div", { class: "teams" });
    const showTeams = safe(async () => {
      teams.replaceChildren(h("p", { class: "muted" }, "Loading…"));
      const want = league.value;
      const r = await call("match.teams", { league: want });
      if (want !== league.value) return;
      teams.replaceChildren(...r.teams.map((x) => {
        const b = h("button", { class: "team" + (x.on ? " on" : ""), "aria-pressed": String(x.on), onclick: safe(async () => {
          await follow(x, !x.on);
          x.on = !x.on;
          b.classList.toggle("on", x.on);
          b.setAttribute("aria-pressed", String(x.on));
        }) }, logo(x.logo), h("span", { dir: "auto" }, x.label));
        return b;
      }));
    });
    league.onchange = showTeams;
    const pick = h("details", { class: "group" }, h("summary", {}, "Choose teams"), h("div", { class: "form" }, league, teams, h("button", { class: "btn", onclick: safe(async () => { pick.open = false; await again(); setTimeout(() => safe(again)(), 3500); }) }, "Done")));
    pick.addEventListener("toggle", () => pick.open && !teams.children.length && showTeams());

    const before = h("select", { class: "short", "aria-label": "Tell us" }, ...[[0, T("Don't")], [5, T`${5} min before`], [15, T`${15} min before`], [30, T`${30} min before`], [60, T("An hour before")]].map(([v, l]) => h("option", { value: v }, l)));
    before.value = String(m.before);
    before.onchange = safe(async () => { await call("match.set", { before: +before.value }); toast("Saved"); });

    el.replaceChildren(
      h("h2", {}, "Football"),
      m.teams.length ? h("div", { class: "btns" }, ...m.teams.map((x) => h("span", { class: "chosen" }, logo(x.logo), h("span", { dir: "auto" }, x.name), h("button", { class: "ico", "aria-label": T`Stop following ${x.name}`, onclick: safe(async () => { await follow(x, false); await again(); }) }, icon("x"))))) : h("p", { class: "sub" }, "Follow your teams, and the TV tells you when they're about to play."),
      h("div", { class: "gap" }, pick),
      m.next.length ? h("div", { class: "list gap" }, ...m.next.map((g) => line(g.name, `${at(g)}, ${g.league}`))) : m.teams.length ? h("p", { class: "muted" }, "No matches found yet. New teams take a moment.") : "",
      m.teams.length ? h("div", { class: "list gap" },
        line("Tell us on the TV", "", before),
        line("Tell the phones too", m.ntfy ? "" : "Needs phone notifications: Settings, Phone notifications", toggle(m.phones, "Tell the phones too", (phones) => call("match.set", { phones })))) : "",
      ...(m.channels.length ? [
        h("h2", {}, "Which channel?"),
        h("p", { class: "sub" }, "Choose where you watch each competition, and the TV offers to open it. beIN and other paid channels need your own subscription."),
        h("div", { class: "list" }, ...m.channels.map((c) => {
          const row = line(c.name, c.channel || (c.usual ? T`Usually on ${c.usual}` : T("Not chosen")), h("button", { class: "btn small", onclick: () => (row.nextElementSibling?.classList.contains("edit") ? row.nextElementSibling.remove() : row.after(channelPicker(c, again))) }, c.channel ? "Change" : "Choose"));
          return row;
        })),
      ] : []),
    );
  }

  function channelPicker(c, done) {
    const q = h("input", { type: "search", placeholder: "Channel name", dir: "auto", "aria-label": "Channel name" });
    const out = h("div");
    const set = (id) => safe(async () => { await call("match.channel", { league: c.league, id }); toast("Saved"); await done(); });
    let t;
    const find = safe(async () => {
      if (!q.value.trim()) return out.replaceChildren();
      const lists = await Promise.all((home?.satellite ? ["sat", "net"] : ["net"]).map((from) => call("panel.channels", { q: q.value, from })));
      const all = lists.flatMap((r) => r.channels.slice(0, 8));
      out.replaceChildren(...(all.length ? all.map((x) => h("button", { class: "row", onclick: set(x.id) }, h("span", { class: "grow t", dir: "auto" }, x.name), h("span", { class: "d" }, x.dish ? "Satellite" : "Internet"))) : [h("p", { class: "muted" }, "No channel by that name here.")]));
    });
    q.addEventListener("input", () => {
      clearTimeout(t);
      t = setTimeout(find, 350);
    });
    setTimeout(() => q.focus(), 50);
    return h("div", { class: "row edit" }, q, out, c.channel ? h("button", { class: "btn small danger", onclick: set(null) }, "No channel") : null);
  }

  // ------------------------------------------------------------- the TV itself
  const DAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
  const daysOf = (d) => (d.length === 7 ? T("Every day") : d.map((x) => T(DAYS[x])).join(LANG === "ar" ? "، " : ", "));
  function drawing(l) {
    const parts = (l.draw || []).map(([x, y, w, hh, c, r]) => h("i", { style: `left:${+x}%;top:${+y}%;width:${+w}%;height:${+hh}%;border-radius:${r === 9 ? 99 : +r / 2}px;background:${/^(#[0-9a-f]{6}|var\(--accent\)|rgb\(var\(--ink-rgb\) \/ [\d.]+\))$/i.test(c) ? c : "#555"}` }));
    return h("span", { class: "draw" }, ...parts);
  }

  function tvView() {
    const root = h("div", { class: "wrap" }, header("The TV"));
    const body = h("div");
    root.append(body);
    const load = safe(async () => {
      await loadHome();
      body.replaceChildren(...build());
    });
    const act = (action, args, done) => safe(async () => {
      await call(action, args);
      if (done) toast(done);
      setTimeout(load, 250);
    });
    const pages = () => [
      h("h2", {}, "Open on the TV"),
      h("div", { class: "btns" }, ...([["home", "Home"], ["livetv", "Live TV"], ["quran", "Qur'an"], ["prayer", "Prayer times"], ["news", "News"]].concat(home.basic ? [] : [["settings", "Settings"]])).map(([page, l]) => h("button", { class: "btn small", onclick: safe(async () => { await call("panel.go", { page }); soon(); }) }, l))),
      h("div", { class: "btns gap" }, ...[["badges", "Badges"], ["story", "Your family's year"]].map(([what, l]) => h("button", { class: "btn small", onclick: safe(async () => { await call("panel.fun", { what }); toast("Look at the TV"); }) }, l))),
    ];
    const build = () => home.basic ? [messageCard(), ...pages()] : [
      messageCard(),
      ...pages(),
      h("h2", {}, "Layout"),
      h("div", { class: "shelf" }, ...home.layouts.map((l) => h("button", { class: "look" + (l.id === home.layout ? " on" : ""), "aria-pressed": String(l.id === home.layout), onclick: act("settings.set", { key: "layout", value: l.id }, T`${l.name} is on`) }, drawing(l), h("b", {}, l.name), h("span", { class: "d" }, l.hint)))),
      h("h2", {}, "Theme"),
      h("div", { class: "shelf" }, ...home.themes.map((x) => h("button", { class: "swatch" + (x.id === home.theme ? " on" : ""), "aria-pressed": String(x.id === home.theme), onclick: act("settings.set", { key: "theme", value: x.id }) }, h("i", { style: `background:linear-gradient(135deg, ${/^#[0-9a-f]{6}$/i.test(x.canvas) ? x.canvas : "#000"} 58%, ${/^#[0-9a-f]{6}$/i.test(x.accent) ? x.accent : "#888"} 58%)` }), x.name))),
      ...reminders(act),
      ...simple(act),
      ...kids(),
    ];
    if (home) body.replaceChildren(...build());
    load();
    return root;
  }

  function messageCard() {
    const text = h("input", { type: "text", maxlength: "200", placeholder: "Dinner is ready", enterkeyhint: "send", dir: "auto", "aria-label": "Message" });
    const send = safe(async () => {
      if (!text.value.trim()) return text.focus();
      await call("panel.message", { text: text.value });
      text.value = "";
      toast("It's on the TV until someone presses OK");
    });
    text.addEventListener("keydown", (e) => e.key === "Enter" && send());
    return h("div", { class: "card" }, h("div", { class: "t" }, "Put a message on the TV"), h("div", { class: "field gap" }, text, h("button", { class: "btn primary", onclick: send }, "Show it")));
  }

  function reminders(act) {
    const edit = (n) => {
      const text = h("input", { type: "text", maxlength: "200", value: n?.text || "", placeholder: "Time for your medicine", dir: "auto", "aria-label": "What it says" });
      const time = h("input", { type: "time", value: n?.time || "08:00", "aria-label": "Time" });
      const days = new Set(n?.days || [0, 1, 2, 3, 4, 5, 6]);
      return h("div", { class: "row edit" },
        text,
        n?.date ? null : h("div", { class: "days" }, ...DAYS.map((d, i) => h("button", { class: days.has(i) ? "on" : "", "aria-pressed": String(days.has(i)), onclick: (e) => {
          days.has(i) ? days.delete(i) : days.add(i);
          e.currentTarget.classList.toggle("on", days.has(i));
          e.currentTarget.setAttribute("aria-pressed", String(days.has(i)));
        } }, d))),
        h("div", { class: "field" }, time, h("button", { class: "btn primary", onclick: () => act("panel.noteSave", { id: n?.id, text: text.value, time: time.value, days: [...days] }, "Reminder saved")() }, "Save")),
        n ? h("button", { class: "btn small danger", onclick: act("panel.noteDelete", { id: n.id }, "Reminder deleted") }, "Delete this reminder") : null,
      );
    };
    const list = h("div", { class: "list" }, ...home.notes.map((n) => {
      const el = h("div", { class: "row" },
        h("button", { class: "ch-main", "aria-label": T`Edit ${n.text}`, onclick: () => (el.nextElementSibling?.classList.contains("edit") ? el.nextElementSibling.remove() : el.after(edit(n))) },
          h("span", { class: "grow" }, h("span", { class: "t", dir: "auto" }, n.text), h("span", { class: "d" }, `${n.time}, ${n.date ? new Date(`${n.date}T12:00`).toLocaleDateString(LANG === "ar" ? "ar-AE" : "en-GB", { weekday: "long", day: "numeric", month: "long" }) : daysOf(n.days)}`))),
        toggle(n.on, n.text, (on) => call("panel.noteOn", { id: n.id, on })),
      );
      return el;
    }), home.notes.length ? null : line("No reminders yet", "They show over whatever is on, and ring until someone presses OK."));
    return [h("h2", {}, "Reminders"), list, h("div", { class: "btns gap" }, h("button", { class: "btn small", onclick: () => !list.querySelector(".edit") && list.append(edit()) }, "Add a reminder"))];
  }

  function simple(act) {
    const { on, tiles, choices } = home.simple;
    return [
      h("h2", {}, "Simple mode"),
      h("div", { class: "list" },
        line("Simple mode", "A few big buttons instead of the whole home screen", toggle(on, "Simple mode", (v) => call("panel.simple", { on: v }))),
        ...tiles.map((v, i) => {
          const sel = h("select", { "aria-label": T`Big button ${i + 1}` }, ...choices.map(([id, l]) => h("option", { value: id }, l)));
          sel.value = v;
          sel.onchange = act("panel.tile", { i, get value() { return sel.value; } });
          return h("div", { class: "row" }, h("div", { class: "d" }, T`Button ${i + 1}`), h("div", { class: "grow" }, sel));
        }),
      ),
    ];
  }

  function kids() {
    const note = h("div", { class: "d" });
    const set = (on) => async () => {
      await call("kids.set", { on });
      refresh();
    };
    const sw = toggle(!!state.kids, "Kids profile", (on) => set(on)());
    const row = h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t" }, "Kids profile"), note), h("button", { class: "btn small", onclick: safe(async () => { await call("kids.more", { minutes: 30 }); toast("30 more minutes"); refresh(); }) }, "+30 min"), sw);
    follow(row, (s) => {
      note.textContent = T(s.kids ? (s.kidsLocked ? (s.kidsLocked === "bedtime" ? "Locked for bedtime" : "Locked: today's time is used up") : "On") : "Off");
      sw.classList.toggle("on", !!s.kids);
      sw.setAttribute("aria-checked", String(!!s.kids));
    });
    return [h("h2", {}, "Kids"), h("div", { class: "list" }, row)];
  }

  // Camera pictures come through the TV (fetched with the token, shown as blobs).
  const shotUrls = {};
  async function cameraPicture(id) {
    const res = await fetch(`/api/snapshot?id=${encodeURIComponent(id)}&t=${Date.now()}`, { headers: { "X-Token": token || "" } });
    if (!res.ok) return null;
    if (shotUrls[id]) URL.revokeObjectURL(shotUrls[id]);
    shotUrls[id] = URL.createObjectURL(await res.blob());
    return shotUrls[id];
  }
  const loadCameras = safe(async (box) => {
    const r = await call("cameras.list");
    if (!(r.cameras || []).length) {
      box.replaceChildren(h("p", { class: "muted" }, "Add cameras on the TV: Settings → Cameras."));
      return;
    }
    box.replaceChildren(
      ...r.cameras.map((c) => {
        const img = h("img", { alt: "", class: "cam" });
        const card = h("div", { class: "card" },
          img,
          h("div", { class: "row", style: "border:0;padding:8px 0 0" },
            h("div", { class: "grow t" }, c.name, c.id === r.doorbell ? " 🔔" : ""),
            h("button", { class: "btn small", onclick: safe(async () => { await call("camera.snapshot", { id: c.id }); img.src = (await cameraPicture(c.id)) || ""; }) }, "Refresh"),
            h("button", { class: "btn small primary", onclick: safe(async () => { await call("camera.show", { id: c.id }); toast("On the TV"); }) }, "Show on TV"),
          ),
        );
        call("camera.snapshot", { id: c.id }).then(async () => (img.src = (await cameraPicture(c.id)) || ""), () => {});
        return card;
      }),
      h("div", { class: "btns" }, h("button", { class: "btn small", onclick: safe(async () => { await call("doorbell.test"); toast("Ringing on the TV"); }) }, "Test the doorbell")),
    );
  });

  function recordDialog(c, at) {
    const mins = h("input", { type: "number", min: "5", max: "600", value: "60" });
    const when = h("input", { type: "time" });
    const box = h("div", { class: "card", style: "margin:10px 0" },
      h("div", { class: "t", style: "font-weight:700" }, T`Record ${c.name}`),
      h("div", { class: "sub", style: "margin:6px 0 8px" }, "Minutes"), mins,
      h("div", { class: "sub", style: "margin:12px 0 8px" }, "Start at (leave empty for now)"), when,
      h("div", { class: "btns", style: "margin-top:12px" },
        h("button", { class: "btn primary", onclick: safe(async () => {
          await call("record", { id: c.id, minutes: +mins.value || 60, at: when.value || null });
          toast(when.value ? T`Recording set for ${when.value}` : "Recording");
          box.remove();
        }) }, "Record"),
        h("button", { class: "btn", onclick: () => box.remove() }, "Cancel"),
      ),
    );
    (at || document.querySelector(".wrap")).after(box);
    mins.focus();
  }

  function shareHelp(root) {
    const ip = location.host;
    const box = h("div", { class: "card", style: "margin-top:10px" },
      h("div", { class: "t", style: "font-weight:700" }, "Send links from any app"),
      h("p", { class: "sub" }, "iPhone / iPad: open the Shortcuts app → + → add “Get Contents of URL”. Set:"),
      h("ul", { class: "sub" },
        h("li", {}, `URL: http://${ip}/api/call`),
        h("li", {}, "Method: POST, Request Body: JSON"),
        h("li", {}, "Field action = cast, and field args (Dictionary) with url = Shortcut Input"),
        h("li", {}, "Header X-Token = the code below"),
      ),
      h("p", { class: "sub" }, "Turn on “Show in Share Sheet” (accepting URLs). Android: the free “HTTP Shortcuts” app does the same."),
      h("div", { class: "field" }, h("input", { type: "text", readonly: true, value: token }), h("button", { class: "btn", onclick: () => navigator.clipboard?.writeText(token).then(() => toast("Copied")) }, "Copy")),
      h("p", { class: "muted" }, "This code is this phone's key to the TV; keep it private. More, People can cancel it."),
    );
    root.after(box);
  }

  // ------------------------------------------------------------- files
  function filesView() {
    const root = h("div", { class: "wrap" }, back("Files"));
    const jobs = h("div", { class: "list" });
    const sched = h("div", { class: "list" });
    const recs = h("div", { class: "list" });
    const dls = h("div", { class: "list" });
    root.append(h("h2", {}, "In progress"), jobs, h("h2", {}, "Scheduled recordings"), sched, h("h2", {}, "Recordings"), recs, h("h2", {}, "Downloaded from Jellyfin"), dls);
    const fileRows = (target, files, empty) =>
      target.replaceChildren(
        ...(files.length
          ? files.map((f) =>
              h("div", { class: "row" },
                h("div", { class: "grow" }, h("div", { class: "t" }, f.rel || f.name), h("div", { class: "d" }, `${fmtBytes(f.size)} · ${fmtDate(f.modified)}`)),
                h("button", { class: "btn small primary", onclick: safe(async () => { await call("playFile", { path: f.path }); toast("Playing on the TV"); }) }, "Play"),
                h("button", { class: "btn small danger", onclick: safe(async () => {
                  if (!confirm(T`Delete “${f.name}”? This can't be undone.`)) return;
                  await api("/api/files/delete", { body: { path: f.path } });
                  toast("Deleted");
                  load();
                }) }, "Delete"),
              ),
            )
          : [h("div", { class: "row" }, h("div", { class: "grow d" }, empty))]),
      );
    const load = safe(async () => {
      const [j, s, r, d] = await Promise.all([call("jobs"), call("schedule"), api("/api/files?kind=recordings"), api("/api/files?kind=downloads")]);
      const list = (j.jobs || []).filter((x) => x.state === "running" || Date.now() / 1000 - x.started < 3600);
      jobs.replaceChildren(
        ...(list.length
          ? list.map((x) =>
              h("div", { class: "row" },
                h("div", { class: "grow" },
                  h("div", { class: "t" }, x.name),
                  h("div", { class: "d" }, x.kind === "record" ? T`Recording · ${fmtBytes(x.done)}` : T`Download · ${fmtBytes(x.done)} of ${fmtBytes(x.total)}`, " · ", x.state),
                  x.kind === "download" && x.total ? h("div", { class: "bar" }, h("i", { style: `width:${Math.min(100, (100 * x.done) / x.total)}%` })) : null,
                ),
                x.state === "running" ? h("button", { class: "btn small", onclick: safe(async () => { await call("jobStop", { id: x.id }); load(); }) }, "Stop") : null,
              ),
            )
          : [h("div", { class: "row" }, h("div", { class: "grow d" }, "Nothing right now"))]),
      );
      sched.replaceChildren(
        ...((s.items || []).length
          ? s.items.map((x) =>
              h("div", { class: "row" },
                h("div", { class: "grow" }, h("div", { class: "t" }, x.name), h("div", { class: "d" }, `${new Date(x.at).toLocaleString(LANG === "ar" ? "ar-AE-u-nu-latn" : [], { dateStyle: "medium", timeStyle: "short" })} · ${x.minutes} min`)),
                h("button", { class: "btn small danger", onclick: safe(async () => { await call("unschedule", { id: x.id }); load(); }) }, "Cancel"),
              ),
            )
          : [h("div", { class: "row" }, h("div", { class: "grow d" }, "None. Set one from Watch: the three dots beside a channel."))]),
      );
      fileRows(recs, (r.files || []).filter((f) => /\.(ts|mkv|mp4)$/i.test(f.name)), "No recordings yet");
      fileRows(dls, (d.files || []).filter((f) => !/\.(jpg|json)$/i.test(f.name)), "Nothing downloaded. In the Jellyfin app, a film or episode's Download button saves it on the TV.");
    });
    load();
    const timer = setInterval(() => (sub === "files" ? load() : clearInterval(timer)), 4000);
    return root;
  }

  // ------------------------------------------------------------- settings
  function settingsView() {
    const root = h("div", { class: "wrap" }, back("Settings"));
    const find = h("input", { type: "search", placeholder: "Find a setting", "aria-label": "Find a setting" });
    const box = h("div", {});
    root.append(find, box);
    const control = (s) => {
      if (s.type === "toggle") return toggle(s.value, s.label, (value) => call("settings.set", { key: s.key, value }));
      if (s.type === "select") {
        const sel = h("select", { class: "short", "aria-label": s.label }, ...s.options.map(([v, l]) => h("option", { value: v }, l)));
        sel.value = String(s.value);
        sel.onchange = safe(async () => {
          const o = s.options.find(([v]) => String(v) === sel.value);
          await call("settings.set", { key: s.key, value: o ? o[0] : sel.value });
          toast("Saved");
        });
        return sel;
      }
      const inp = h("input", { class: "short", type: s.type === "number" ? "number" : s.type === "time" ? "time" : "text", value: s.value ?? "", "aria-label": s.label });
      inp.onchange = safe(async () => {
        await call("settings.set", { key: s.key, value: s.type === "number" ? +inp.value : inp.value });
        toast("Saved");
      });
      return inp;
    };
    const group = (title, ...kids) => h("details", { class: "group" }, h("summary", {}, title), ...kids);
    const load = safe(async () => {
      const [r] = await Promise.all([call("settings.get"), loadHome()]);
      const lists = (r.groups || []).filter((g) => g.id !== "call").map((g) => group(g.title, h("div", { class: "list" }, ...g.items.map((s) => line(s.label, s.hint, control(s))))));
      const lazy = (title, make) => {
        const d = group(title);
        d.addEventListener("toggle", () => d.open && d.children.length === 1 && d.append(...make().filter((x) => x.tagName !== "H2")));
        return d;
      };
      box.replaceChildren(
        h("h2", {}, "Family"),
        lazy("Bug reports and Discord", () => [callBlock()]),
        lazy("Settings lock", () => [lockBlock()]),
        h("h2", {}, "The TV"),
        ...lists,
        home.hidden.length ? lazy("Hidden channels", () => [hiddenBlock()]) : "",
        h("h2", {}, "This YousufOS"),
        lazy("Install an update", updatesBlock), lazy("Backup", backupBlock),
      );
    });
    find.addEventListener("input", () => {
      const q = find.value.trim().toLowerCase();
      for (const x of box.querySelectorAll("h2")) x.hidden = !!q;
      for (const g of box.querySelectorAll(".group")) {
        const all = g.querySelector("summary").textContent.toLowerCase().includes(q);
        let any = false;
        for (const row of g.querySelectorAll(":scope > .list > .row")) {
          const hit = !q || all || row.textContent.toLowerCase().includes(q);
          row.hidden = !hit;
          any ||= hit;
        }
        g.hidden = !!q && !all && !any;
        g.open = !!q && !g.hidden;
      }
    });
    load();
    return root;
  }

  function callBlock() {
    const el = h("div");
    const c = home.call;
    const name = h("input", { class: "short", type: "text", maxlength: "40", value: c.name, placeholder: "Living room", dir: "auto", "aria-label": "This TV's name" });
    name.onchange = safe(async () => { await call("settings.set", { key: "help.name", value: name.value.trim() }); toast("Saved"); });
    const hook = h("input", { type: "url", placeholder: c.webhook ? "Saved. Paste a new one to replace it" : "https://discord.com/api/webhooks/…", "aria-label": "Discord webhook" });
    const dm = h("div");
    const sw = toggle(c.on, "Bug reports", (value) => call("settings.set", { key: "help.call", value }));
    el.append(
      h("div", { class: "list" },
        line("Report a bug", "On the TV and on every phone (More, Report a bug). You get what went wrong and the details to fix it.", sw),
        home.android ? line("The last 30 seconds of the screen", "Only YousufOS, never other apps, and nothing while a PIN or password is typed. Thrown away unless someone sends a report.", toggle(c.clips, "The last 30 seconds of the screen", (value) => call("settings.set", { key: "help.clips", value }))) : null,
        line("This TV's name", "Shown in the report", name),
      ),
      h("div", { class: "btns gap" }, h("button", { class: "btn small", onclick: safe(async () => { await call("panel.reportTest"); toast("Look at the TV"); }) }, "Try it on the TV")),
      dm,
      h("details", { class: "small-group" }, h("summary", {}, "Post in a Discord server instead"),
        h("p", { class: "sub" }, "In Discord: the channel's settings, Integrations, Webhooks, Copy URL."),
        h("div", { class: "field" }, hook, h("button", { class: "btn", onclick: safe(async () => { if (!hook.value.trim()) return; await call("settings.set", { key: "help.discord", value: hook.value }); hook.value = ""; toast("Saved"); }) }, "Save"))),
      c.topic ? h("p", { class: "muted" }, T`Or without Discord: install the ntfy app and subscribe to ${c.topic}`) : "",
    );
    const draw = safe(async () => {
      const d = await call("discord.get");
      const test = h("button", { class: "btn primary", onclick: safe(async () => {
        test.disabled = true;
        try {
          await call("discord.test");
          toast("Sent. Look at your Discord messages");
        } finally {
          test.disabled = false;
        }
        draw();
      }) }, "Send me a test");
      const off = h("button", { class: "btn small danger", onclick: safe(async () => { if (confirm(T("Remove the bot from the TV?"))) { await call("discord.off"); draw(); } }) }, "Remove the bot");
      if (d.on && d.works) return dm.replaceChildren(h("div", { class: "card gap" }, h("div", { class: "t" }, T`${d.name} messages ${d.to || "you"} on Discord`), h("p", { class: "sub" }, "Write back in that chat and your answer shows on the TV."), h("div", { class: "btns" }, test, off)));
      const token = h("input", { type: "password", autocomplete: "off", placeholder: "Bot token", "aria-label": "Bot token" });
      const save = safe(async () => {
        if (!token.value.trim()) return token.focus();
        const r = await call("discord.set", { token: token.value });
        token.value = "";
        toast(T`Found ${r.name}`);
        sw.classList.add("on"); // the TV turned the button on too
        sw.setAttribute("aria-checked", "true");
        draw();
      });
      dm.replaceChildren(h("div", { class: "card gap" },
        h("div", { class: "t" }, "Get a direct message on Discord"),
        h("ol", { class: "steps" },
          h("li", { class: d.on ? "done" : "" }, h("a", { href: "https://discord.com/developers/applications", target: "_blank", rel: "noopener noreferrer" }, "Open Discord's bot page"), " and press New Application. Name it anything, like YousufOS."),
          h("li", { class: d.on ? "done" : "" }, "Open Bot, press Reset Token, copy it, and paste it here. Keep it to yourself: it's the bot's password.",
            d.on ? h("div", { class: "sub" }, T`Found ${d.name}. It will message ${d.to || "you"}.`) : h("div", { class: "field gap" }, token, h("button", { class: "btn primary", onclick: save }, "Save"))),
          h("li", {}, "Add it to a server you're in. Discord only delivers a bot's messages to people it shares a server with, so make an empty one with only you in it. You never have to open it.",
            d.on ? h("div", { class: "btns gap" }, h("a", { class: "btn small", href: /^https:\/\/discord\.com\//.test(d.invite) ? d.invite : "#", target: "_blank", rel: "noopener noreferrer" }, "Add the bot")) : null),
          h("li", {}, "Try it.", d.on ? h("div", { class: "btns gap" }, test, off) : null),
        )));
    });
    draw();
    return el;
  }

  function lockBlock() {
    const el = h("div");
    const draw = () => {
      const k = home.lock;
      const pin = h("input", { class: "short", type: "text", inputmode: "numeric", maxlength: "4", value: k.pin, placeholder: "1234", "aria-label": "PIN" });
      const set = async (args) => {
        await call("panel.lock", args);
        Object.assign(k, args);
      };
      pin.onchange = safe(async () => { await set({ pin: pin.value.trim() }); toast("PIN saved"); });
      el.replaceChildren(h("div", { class: "list" },
        line("PIN", "4 numbers. This phone always shows it, in case it's forgotten.", pin),
        line("Lock the settings", "Optional. The TV asks for the PIN before its settings open.", toggle(k.on, "Lock the settings", (on) => set({ on }))),
        line("Also to leave Simple mode", "", toggle(k.simple, "Also to leave Simple mode", (simple) => set({ simple }))),
      ));
    };
    draw();
    return el;
  }

  function hiddenBlock() {
    const list = h("div", { class: "list" });
    list.append(...home.hidden.map((c) => {
      const row = line(c.name, c.dead ? "Didn't play, so it's skipped" : "Hidden by hand", h("button", { class: "btn small", onclick: safe(async () => { await call("panel.unhide", { key: c.key }); row.remove(); }) }, "Show again"));
      return row;
    }));
    return list;
  }

  function updatesBlock() {
    const out = h("div", { class: "card" }, h("div", { class: "sub" }, "Checking…"));
    const deb = h("input", { type: "file", accept: ".deb,.apk", style: "display:none" });
    deb.addEventListener("change", safe(async () => {
      const f = deb.files?.[0];
      if (!f) return;
      toast("Uploading…");
      await api(`/api/upload?kind=update&name=${encodeURIComponent(f.name)}`, { raw: f });
      toast("Installing: confirm with the password on the TV");
    }));
    const show = safe(async () => {
      const r = await call("update.check");
      out.replaceChildren(
        h("div", { class: "t", style: "font-weight:700" }, T`This TV: ${r.current}`),
        h("div", { class: "sub" }, r.problem ? r.problem : r.available ? T`Version ${r.latest} is available.` : T("Up to date.")),
        r.notes ? h("p", { class: "sub", style: "white-space:pre-wrap" }, r.notes.slice(0, 600)) : null,
        h("div", { class: "btns", style: "margin-top:10px" },
          r.available ? h("button", { class: "btn primary", onclick: safe(async () => { await call("update.install"); toast("Downloading: the TV will ask for the password"); }) }, "Install update") : null,
          h("button", { class: "btn", onclick: show }, "Check again"),
          h("button", { class: "btn", onclick: () => deb.click() }, "Install a file (.deb / .apk)"),
          deb,
        ),
      );
    });
    show();
    return [h("h2", {}, "Updates"), out];
  }

  function backupBlock() {
    const file = h("input", { type: "file", accept: ".json,application/json", style: "display:none" });
    file.addEventListener("change", safe(async () => {
      const f = file.files?.[0];
      if (!f) return;
      if (!confirm(T("Replace the TV's settings with this backup?"))) return;
      await api(`/api/upload?kind=backup&name=${encodeURIComponent(f.name)}`, { raw: f });
      toast("Restored");
    }));
    return [
      h("h2", {}, "Backup"),
      h("div", { class: "card" },
        h("div", { class: "sub" }, "Everything you set up: apps, channels, playlists, location, prayer settings, sign-ins."),
        h("div", { class: "btns", style: "margin-top:10px" },
          h("button", { class: "btn primary", onclick: safe(async () => {
            const r = await call("backup.export");
            const blob = new Blob([JSON.stringify(r.backup, null, 2)], { type: "application/json" });
            const a = h("a", { href: URL.createObjectURL(blob), download: r.name || "yousufos-backup.json" });
            document.body.append(a);
            a.click();
            a.remove();
          }) }, "Download a backup"),
          h("button", { class: "btn", onclick: safe(async () => { const r = await call("backup.save"); toast(T`Saved on the TV: ${r.where}`); }) }, "Save on the TV / USB"),
          h("button", { class: "btn", onclick: () => file.click() }, "Restore from file"),
          file,
        ),
      ),
    ];
  }

  // ------------------------------------------------------------- system
  function systemView() {
    const root = h("div", { class: "wrap" }, back("System"));
    const stats = h("div", { class: "stats" });
    const log = h("div", { class: "card log" });
    const stat = (label, value, pct) => h("div", { class: "card stat" }, h("div", { class: "l" }, label), h("div", { class: "v" }, value), pct != null ? h("div", { class: "bar" }, h("i", { style: `width:${Math.max(2, Math.min(100, pct))}%` })) : null);
    const power = (action, label, cls, ask) =>
      h("button", { class: "btn " + (cls || ""), onclick: safe(async () => {
        if (ask && !confirm(T(ask))) return;
        await api("/api/power", { body: { action } });
        toast(T(label));
      }) }, label);
    root.append(
      stats,
      ...(home?.android ? [] : [
      h("h2", {}, "Power"),
      h("div", { class: "btns" },
        power("restart-app", "Restart YousufOS", "", "Restart the launcher?"),
        power("suspend", "Sleep", "", "Put the TV to sleep?"),
        power("reboot", "Restart", "", "Restart the TV laptop?"),
        power("poweroff", "Shut down", "danger", "Shut the TV laptop down? You'll need to turn it on by hand."),
      ),
      ]),
      h("h2", {}, "Jellyfin PC"),
      h("div", { class: "btns" }, h("button", { class: "btn", onclick: safe(async () => { const r = await call("jellyfin.wake"); toast(r.message || "Wake-up sent"); }) }, "Wake up the Jellyfin PC")),
      h("h2", {}, "Phone notifications"),
      h("div", { class: "btns" }, h("button", { class: "btn", onclick: safe(async () => { await call("notify.test"); toast("Test sent"); }) }, "Send a test notification")),
      h("h2", {}, "Recent events"),
      log,
    );
    const load = safe(async () => {
      const [s, l] = await Promise.all([api("/api/status"), api("/api/log")]);
      const mem = s.memory?.total ? 100 * (1 - s.memory.available / s.memory.total) : null;
      const disk = s.disk?.total ? 100 * (1 - s.disk.free / s.disk.total) : null;
      stats.replaceChildren(...[
        stat("Version", s.version || "–"),
        stat("Address", (s.addresses || [])[0] || "–"),
        stat("Processor", s.cpu != null ? `${Math.round(s.cpu)}%` : "–", s.cpu),
        stat("Memory", mem != null ? `${Math.round(mem)}%` : "–", mem),
        stat("Temperature", s.temperature != null ? `${Math.round(s.temperature)}°C` : "–", s.temperature),
        stat("Storage free", s.disk ? fmtBytes(s.disk.free) : "–", disk),
        stat("Up for", fmtTime(s.uptime)),
        stat("Volume", s.volume != null ? `${s.volume}%` : "–", s.volume),
        s.battery ? stat("Battery", `${s.battery.percent}% · ${s.battery.status}`, s.battery.percent) : null,
        stat("On screen", s.launcher?.title || s.screen || "–"),
      ].filter(Boolean));
      log.textContent = (l.lines || []).slice(-120).reverse().join("\n") || "Nothing yet.";
    });
    load();
    const timer = setInterval(() => (sub === "system" ? load() : clearInterval(timer)), 5000);
    return root;
  }

  // ------------------------------------------------------------- server monitor
  function serverView() {
    const root = h("div", { class: "wrap" }, back("Server"));
    const body = h("div", {}, h("p", { class: "muted" }, "Loading…"));
    root.append(body);
    const bar = (pct) => h("div", { class: "bar" }, h("i", { style: `width:${Math.max(2, Math.min(100, pct || 0))}%` }));
    const rate = (b) => `${fmtBytes(b)}/s`;
    const pill = (text, good) => h("span", { class: "pill " + (good ? "ok" : "bad") }, text);
    const load = safe(async () => {
      const m = await api("/api/monitor");
      const memPct = m.memory?.total ? (100 * m.memory.used) / m.memory.total : 0;
      const sections = [
        h("div", { class: "stats" },
          h("div", { class: "card stat" }, h("div", { class: "l" }, "Processor"), h("div", { class: "v" }, `${Math.round(m.cpu)}%`), bar(m.cpu)),
          h("div", { class: "card stat" }, h("div", { class: "l" }, "Memory"), h("div", { class: "v" }, T`${fmtBytes(m.memory?.used)} of ${fmtBytes(m.memory?.total)}`), bar(memPct)),
          h("div", { class: "card stat" }, h("div", { class: "l" }, "Load"), h("div", { class: "v" }, (m.load || []).map((x) => x.toFixed(2)).join("  "))),
          h("div", { class: "card stat" }, h("div", { class: "l" }, "Up for"), h("div", { class: "v" }, fmtTime(m.uptime))),
        ),
        h("p", { class: "muted" }, `${m.host || ""} · ${m.model || ""}`),
        h("h2", {}, "Cores"),
        h("div", { class: "cores" }, ...(m.cores || []).map((c, i) => h("div", { class: "core" }, h("div", { class: "d" }, `${i + 1}`), bar(c), h("div", { class: "d" }, `${Math.round(c)}%`)))),
        h("h2", {}, "Storage"),
        h("div", { class: "list" }, ...(m.disks || []).map((d) => h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t" }, d.mount), h("div", { class: "d" }, `${fmtBytes(d.used)} used · ${fmtBytes(d.free)} free · ${d.fs}`), bar((100 * d.used) / d.size))))),
        h("h2", {}, "Network"),
        h("div", { class: "list" }, ...(m.net || []).map((n) => h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t" }, n.name), h("div", { class: "d" }, `↓ ${rate(n.rx)}   ↑ ${rate(n.tx)}   · total ↓ ${fmtBytes(n.rxTotal)} ↑ ${fmtBytes(n.txTotal)}`))))),
        (m.temps || []).length ? h("h2", {}, "Temperatures") : null,
        (m.temps || []).length ? h("div", { class: "list" }, ...m.temps.map((tp) => h("div", { class: "row" }, h("div", { class: "grow t" }, tp.name), h("div", { class: tp.c >= 85 ? "t hot" : "t" }, `${tp.c}°C`)))) : null,
        h("h2", {}, "Docker"),
        m.docker?.available
          ? h("div", { class: "list" }, ...((m.docker.containers || []).length ? m.docker.containers : [{ none: true }]).map((c) =>
              c.none
                ? h("div", { class: "row" }, h("div", { class: "grow d" }, "No containers"))
                : h("div", { class: "row" },
                    h("div", { class: "grow" }, h("div", { class: "t" }, c.name, " ", pill(c.state, c.state === "running")), h("div", { class: "d" }, `${c.image} · ${c.status}`)),
                    ...(c.state === "running" ? ["restart", "stop"] : ["start"]).map((a) =>
                      h("button", { class: "btn small" + (a === "stop" ? " danger" : ""), onclick: safe(async () => {
                        if (a === "stop" && !confirm(`Stop ${c.name}?`)) return;
                        await api("/api/docker", { body: { name: c.name, action: a } });
                        toast(`${a[0].toUpperCase() + a.slice(1)}ed ${c.name}`.replace("Stoped", "Stopped"));
                        load();
                      }) }, a[0].toUpperCase() + a.slice(1)),
                    ),
                  ),
            ))
          : h("p", { class: "muted" }, m.docker?.reason || "Docker isn't available"),
        h("h2", {}, "Services"),
        (m.services || []).length
          ? h("div", { class: "list" }, ...m.services.map((sv) => h("div", { class: "row" }, h("div", { class: "grow t" }, sv.name), pill(sv.state, sv.state === "active"))))
          : h("p", { class: "muted" }, "No services to show."),
        h("h2", {}, "Tailscale"),
        m.tailscale?.available
          ? h("div", { class: "list" },
              h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t" }, m.tailscale.name || "This TV"), h("div", { class: "d" }, (m.tailscale.ips || []).join(" · "))), pill(m.tailscale.state || "", m.tailscale.state === "Running")),
              ...(m.tailscale.peers || []).map((p) => h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t" }, p.name), h("div", { class: "d" }, p.os || "")), pill(p.online ? "online" : "offline", p.online))),
            )
          : h("p", { class: "muted" }, "Tailscale isn't running on the TV."),
        h("h2", {}, "Busiest programs"),
        h("div", { class: "list" }, ...(m.processes || []).map((p) => h("div", { class: "row" }, h("div", { class: "grow" }, h("div", { class: "t" }, p.name), h("div", { class: "d" }, `PID ${p.pid}`)), h("div", { class: "d" }, `${p.cpu}% CPU · ${p.mem}% RAM`)))),
      ];
      body.replaceChildren(...sections.filter(Boolean));
    });
    load();
    const timer = setInterval(() => (sub === "server" ? load() : clearInterval(timer)), 5000);
    return root;
  }

  // ------------------------------------------------------------- people
  const COLOURS = ["#e2574c", "#e08a3c", "#c9a227", "#4aa564", "#2f9e9e", "#3f7fd6", "#8a63d2", "#c9558f"];
  const colourOf = (p) => (/^#[0-9a-f]{6}$/i.test(p.color) ? p.color : COLOURS[[...String(p.id)].reduce((n, c) => n + c.charCodeAt(0), 0) % COLOURS.length]);
  const face = (p, cls = "") => h("span", { class: "face " + cls, style: `background:${colourOf(p)}` }, [...(p.name || "?")][0].toUpperCase());
  function peopleView() {
    const root = h("div", { class: "wrap" }, back("People"));
    const body = h("div");
    root.append(body);
    const load = safe(async () => {
      const r = await api("/api/people");
      if (document.activeElement?.closest?.(".me")) return; // typing a name
      const on = new Map((r.watching || []).map((w) => [w.id, w.name]));
      const name = h("input", { type: "text", maxlength: "40", value: r.me.name, "aria-label": "Your name", dir: "auto" });
      const save = safe(async () => { name.blur(); await call("people.me", { name: name.value }); toast("Saved"); await loadHome(); load(); });
      name.addEventListener("keydown", (e) => e.key === "Enter" && save());
      body.replaceChildren(
        h("div", { class: "card me" },
          h("div", { class: "field" }, face(r.me, "big"), name, h("button", { class: "btn primary", onclick: save }, "Save")),
          h("div", { class: "dots" }, ...COLOURS.map((c) => h("button", { "aria-label": "Use this colour", class: colourOf(r.me) === c ? "on" : "", onclick: safe(async () => { await call("people.me", { color: c }); await loadHome(); load(); }) }, h("i", { style: `background:${c}` })))),
          h("p", { class: "muted" }, "Your name and colour, and My channels, are only for this phone."),
        ),
        h("h2", {}, "Everyone"),
        h("div", { class: "list" }, ...r.people.map((p) =>
          h("div", { class: "row wrapup" }, face(p),
            h("div", { class: "grow" }, h("div", { class: "t", dir: "auto" }, p.name + (p.id === r.me.id ? " (you)" : "")),
              h("div", { class: "d", dir: "auto" }, on.has(p.id) ? T`Watching ${on.get(p.id)} here` : p.basic ? "Watches and uses the remote" : "Full control")),
            r.me.basic || p.id === r.me.id ? null : h("div", { class: "btns" },
              h("button", { class: "btn small", onclick: safe(async () => { await call("people.role", { id: p.id, basic: !p.basic }); load(); }) }, p.basic ? "Give full control" : "Only watching"),
              h("button", { class: "btn small danger", onclick: safe(async () => { if (confirm(T`Remove “${p.name}”? They will need the PIN again.`)) { await call("admin.forget", { id: p.id }); load(); } }) }, "Remove"))))),
        h("p", { class: "muted" }, r.me.basic ? "Someone with full control can let you change the TV's settings." : "To add someone, open this address on their phone and type the PIN from the TV. They can watch and use the remote until you give them full control."),
      );
    });
    load();
    const timer = setInterval(() => (sub === "people" ? load() : clearInterval(timer)), 6000);
    return root;
  }

  // ------------------------------------------------------------- bug reports
  function reportView() {
    const text = h("textarea", { maxlength: "300", placeholder: "The picture froze when I changed the channel", dir: "auto", "aria-label": "What happened" });
    const clip = toggle(true, "Send the last 30 seconds of the TV's screen", async () => {});
    const send = h("button", { class: "btn primary", onclick: safe(async () => {
      if (!text.value.trim()) return text.focus();
      send.disabled = true;
      try {
        const r = await call("panel.report", { text: text.value, clip: clip.classList.contains("on") });
        text.value = "";
        toast(r.seconds && clip.classList.contains("on") ? T`Sent, with the last ${r.seconds} seconds` : "Sent");
      } finally {
        send.disabled = false;
      }
    }) }, "Send the report");
    return h("div", { class: "wrap" }, back("Report a bug"),
      h("div", { class: "card" }, h("div", { class: "t" }, "What happened on the TV?"), h("div", { class: "gap" }, text),
        home?.android ? h("div", { class: "field gap", style: "align-items:center" }, h("div", { class: "grow sub" }, "Send the last 30 seconds of the TV's screen"), clip) : null,
        h("div", { class: "btns gap" }, send)),
      h("p", { class: "muted" }, "Send it soon after it happens, so the clip shows it."));
  }
  function reportsView() {
    const root = h("div", { class: "wrap" }, back("Bug reports"));
    const body = h("div");
    root.append(body);
    const load = safe(async () => {
      const { reports } = await api("/api/reports");
      body.replaceChildren(...(reports.length ? reports.map((r) => {
        const film = h("div");
        const show = h("button", { class: "btn small primary", onclick: safe(async () => {
          show.disabled = true;
          const res = await fetch(`/api/reports/clip?id=${encodeURIComponent(r.id)}`, { headers: { "X-Token": token } });
          if (!res.ok) throw new Error("The clip is gone");
          film.replaceChildren(h("video", { class: "cam gap", controls: true, playsinline: true, autoplay: true, src: URL.createObjectURL(await res.blob()) }));
          show.remove();
        }) }, "Watch the clip");
        return h("div", { class: "card report" },
          h("div", { class: "t wraps", dir: "auto" }, r.problem),
          h("div", { class: "sub" }, [r.by, new Date(r.at).toLocaleString(LANG === "ar" ? "ar-AE-u-nu-latn" : [], { dateStyle: "medium", timeStyle: "short" })].filter(Boolean).join(", ")),
          film,
          h("div", { class: "btns gap" }, r.clip ? show : null, h("button", { class: "btn small danger", onclick: safe(async () => { await api("/api/reports/delete", { body: { id: r.id } }); load(); }) }, "Delete")),
          h("details", {}, h("summary", {}, "Details"), ...(r.info || []).map(([k, v]) => h("div", { class: "info" }, h("div", { class: "d" }, k), h("div", { class: "pre", dir: "auto" }, v)))));
      }) : [h("p", { class: "sub" }, "No reports yet. They come from Report a bug, on the TV or on a phone.")]));
    });
    load();
    return root;
  }

  // ------------------------------------------------------------- more
  const SUBS = {
    settings: ["Settings", "The TV, bug reports, the lock, updates, backups", "settings", settingsView],
    people: ["People", "Names, who can change the TV, who is watching what", "people", peopleView],
    report: ["Report a bug", "Something's not working? Say what happened", "bug", reportView],
    reports: ["Bug reports", "The last ten, with their clips", "doc", reportsView],
    files: ["Files", "Recordings and downloads", "files", filesView],
    system: ["System", "Memory, storage, temperature, recent events", "system", systemView],
    server: ["Server", "Docker, services, network", "server", serverView],
  };
  function moreView() {
    if (sub) return SUBS[sub][3]();
    return h("div", { class: "wrap" }, header("More"),
      h("div", { class: "list" }, ...Object.entries(SUBS).filter(([id]) => id === "people" || id === "report" || (!home?.basic && !(home?.android && id === "server"))).map(([id, [title, hint, ic]]) =>
        h("button", { class: "row link", onclick: () => { sub = id; render(); window.scrollTo(0, 0); } }, icon(ic), h("span", { class: "grow" }, h("span", { class: "t" }, title), h("span", { class: "d wraps" }, hint)), h("span", { class: "flip" }, icon("right"))))),
      h("h2", {}, "Language"),
      seg([["en", "English"], ["ar", "العربية"]], LANG, (l) => { store.set("lang", l); setLang(l); start(); }),
      h("p", { class: "muted" }, T`Connected to ${location.host}. To open this like an app: Share, then Add to Home Screen.`),
    );
  }

  // ------------------------------------------------------------- shell
  const header = (title) => h("div", { class: "top" }, h("h1", { class: "grow" }, title), home?.me ? h("button", { class: "me-button", "aria-label": T`${home.me.name}: people`, onclick: () => { tab = "more"; sub = "people"; render(); window.scrollTo(0, 0); } }, face(home.me)) : null);
  const back = (title) => h("div", { class: "top" }, h("button", { class: "ico", "aria-label": "Back to More", onclick: () => { sub = null; render(); } }, h("span", { class: "flip" }, icon("left"))), h("h1", { class: "grow" }, title));
  const TABS = [
    ["remote", "Remote", "remote", remoteView],
    ["watch", "Watch", "tv", watchView],
    ["family", "Family", "heart", familyView],
    ["tv", "TV", "sofa", tvView],
    ["more", "More", "menu", moreView],
  ];
  const open = (id) => {
    tab = id;
    sub = null;
    store.set("tab", id);
    render();
    window.scrollTo(0, 0);
  };
  // What's on, on every tab but the remote (which has its little TV).
  function nowBar() {
    const title = h("span", { class: "t", dir: "auto" });
    const detail = h("span", { class: "d", dir: "auto" });
    const bar = h("div", { class: "now" },
      h("button", { class: "now-main", "aria-label": "Open the remote", onclick: () => open("remote") }, icon("tv"), h("span", { class: "grow" }, title, detail)),
      h("button", { class: "ico", "aria-label": "Close the small window", onclick: safe(async () => { await call("pipStop"); refresh(); }) }, icon("x")),
      h("button", { class: "ico", "aria-label": "Play or pause", onclick: () => key("playpause") }, icon("playpause")),
    );
    return follow(bar, (s) => {
      bar.hidden = !!(s.share || s.media); // the stage says it all
      title.textContent = T(s.ok === false ? "The TV isn't answering" : s.title || "…");
      detail.textContent = T(s.ok === false ? "" : s.detail || (s.pip ? "Small window open" : ""));
      bar.children[1].hidden = !s.pip;
    });
  }

  // What this phone is sending, and the controls for photos, slides and films on the TV.
  const jobBar = h("div", { class: "job", hidden: true });
  function drawJob() {
    jobBar.hidden = !sending;
    if (!sending) return;
    const pct = Math.min(100, Math.round((100 * sending.sent) / Math.max(1, sending.total)));
    jobBar.replaceChildren(
      h("div", { class: "grow" }, h("div", { class: "t", dir: "auto" }, T`Sending ${sending.name}`), h("div", { class: "d" }, T`${pct}%. Keep this page open until it's done.`), h("div", { class: "bar" }, h("i", { style: `width:${pct}%` }))),
      h("button", { class: "ico", "aria-label": "Stop sending", onclick: () => {
        const j = sending;
        j.stopped = true;
        for (const id of j.ids) api("/api/share/stop", { body: { id } }).catch(() => {});
        call("panel.shareDo", { act: "close" }).catch(() => {});
      } }, icon("x")),
    );
  }
  const clock = (n) => {
    n = Math.max(0, Math.round(n));
    const m = Math.floor(n / 60) % 60;
    const x = String(n % 60).padStart(2, "0");
    return n >= 3600 ? `${Math.floor(n / 3600)}:${String(m).padStart(2, "0")}:${x}` : `${m}:${x}`;
  };
  function stage() {
    const el = h("div", { class: "stage", hidden: true, dir: "ltr" });
    const act = (a) => safe(async () => {
      buzz();
      await call("panel.shareDo", { act: a });
      setTimeout(refresh, 250);
    });
    const go = (args) => safe(async () => {
      await call("panel.media", args);
      setTimeout(refresh, 350);
    });
    let drag = false;
    const slide = h("input", { type: "range", min: "0", step: "1", "aria-label": "Position" });
    const time = h("span", { class: "d" });
    slide.addEventListener("input", () => {
      drag = true;
      time.textContent = T`${clock(+slide.value)} of ${clock(+slide.max)}`;
    });
    slide.addEventListener("change", () => {
      drag = false;
      go({ act: "seek", to: +slide.value })();
    });
    let shape = "";
    return follow(el, (s) => {
      const now = s.share ? `share:${s.share.count > 1}:${s.share.playing}:${s.share.kind}` : s.media ? `media:${s.media.paused}` : "";
      el.hidden = !now;
      if (now !== shape && !drag) {
        shape = now;
        if (s.share)
          el.replaceChildren(
            h("button", { class: "turn", "aria-label": "Previous", disabled: !(s.share.count > 1), onclick: act("prev") }, icon("left")),
            h("div", { class: "grow center" }, h("div", { class: "t", dir: "auto" }), h("div", { class: "d" })),
            h("button", { class: "turn", "aria-label": "Next", disabled: !(s.share.count > 1), onclick: act("next") }, icon("right")),
            s.share.kind === "photos" && s.share.count > 1 ? h("button", { class: "ico", "aria-label": s.share.playing ? "Stop the slideshow" : "Start the slideshow", onclick: act(s.share.playing ? "stop" : "play") }, icon(s.share.playing ? "pause" : "play")) : null,
            h("button", { class: "ico", "aria-label": "Close it on the TV", onclick: act("close") }, icon("x")),
          );
        else if (s.media)
          el.replaceChildren(
            h("button", { class: "turn", "aria-label": s.media.paused ? "Play" : "Pause", onclick: go({ act: "pause" }) }, icon(s.media.paused ? "play" : "pause")),
            h("div", { class: "grow" }, slide, time),
            h("button", { class: "ico", "aria-label": "Stop it on the TV", onclick: go({ act: "stop" }) }, icon("x")),
          );
      }
      if (s.share && shape.startsWith("share")) {
        const [t, d] = el.querySelectorAll(".grow > div");
        t.textContent = T(s.share.name);
        d.textContent = T(s.share.count ? T`${s.share.at + 1} of ${s.share.count}` : "Opening on the TV…");
      } else if (s.media && !drag) {
        slide.max = Math.round(s.media.duration);
        slide.value = Math.round(s.media.pos);
        time.textContent = T`${clock(s.media.pos)} of ${clock(s.media.duration)}`;
      }
    });
  }

  function render() {
    if (!token) {
      stopHere(false);
      $app.replaceChildren(pairView());
      return;
    }
    const tabs = TABS;
    const cur = tabs.find((t) => t[0] === tab) || tabs[0];
    const nav = h("nav", { class: "nav" }, ...tabs.map(([id, label, ic]) => h("button", { class: id === cur[0] ? "on" : "", "aria-current": id === cur[0] ? "page" : null, onclick: () => open(id) }, icon(ic), label)));
    $app.replaceChildren(cur[3](), h("div", { class: "dock" }, jobBar, stage(), cur[0] === "remote" ? null : nowBar(), nav));
  }
  async function start() {
    if (token) {
      try {
        await loadHome();
      } catch {
        /* drawn without the TV's own colours */
      }
    }
    render();
    refresh();
  }
  start();
})();
