// The phone's side of the games on the TV. It shows what the TV asks for
// ("view") and sends presses back. Everything is in the two languages at once.
(() => {
  const AR = {
    "Play on the TV": "العب على التلفاز", "Your name": "اسمك", "Code on the TV": "الرمز على التلفاز", "Join": "انضم", "Leave": "خروج",
    "That's not the code on the TV.": "ليس هذا الرمز الظاهر على التلفاز.", "Too many tries. Wait a minute.": "محاولات كثيرة. انتظر دقيقة.", "Eight are playing already.": "يلعب ثمانية بالفعل.", "The TV doesn't answer. Are you on the same Wi-Fi?": "التلفاز لا يجيب. هل أنت على شبكة الواي فاي نفسها؟",
    "You're in!": "أنت معنا!", "You choose the game": "أنت تختار اللعبة", "{} chooses the game": "{} يختار اللعبة", "Needs one more phone": "تحتاج هاتفاً آخر",
    "Correct!": "صحيح!", "Not this time": "ليس هذه المرة", "No answer": "لم تُجب", "{} points": "{} نقطة", "Place {}": "المركز {}", "Sent. Wait for the others…": "وصلت. انتظر الآخرين…",
    "Choose what to draw": "اختر ما سترسمه", "Draw:": "ارسم:", "Undo": "تراجع", "Clear": "مسح", "{} is drawing. What is it?": "{} يرسم. ما هذا؟", "Your guess": "تخمينك", "Send": "أرسل", "So close!": "قريب جداً!", "No, try again": "لا، حاول مرة أخرى", "You got it!": "عرفتها!", "{} of {} got it": "عرفها {} من {}",
    "Left": "يسار", "Right": "يمين", "Get ready…": "استعد…", "Tap left, right, left, right!": "يسار، يمين، يسار، يمين!", "You're there!": "وصلت!",
    "Roll": "ارمِ", "Your turn!": "دورك!", "Which piece?": "أي قطعة؟", "Piece {}": "القطعة {}", "at home base": "في البداية", "nearly home": "قريبة من النهاية", "{} to go": "بقي {}",
    "You won!": "فزت!", "{} won": "فاز {}", "Again": "مرة أخرى", "Another game": "لعبة أخرى", "The game is over": "انتهت اللعبة", "Thanks for playing. Open the games on the TV to play again.": "شكراً للعب. افتح الألعاب على التلفاز للعب مرة أخرى.", "Connecting again…": "جارٍ الاتصال من جديد…",
  };
  const mem = { get: (k) => { try { return localStorage.getItem("yos." + k); } catch { return null; } }, set: (k, v) => { try { localStorage.setItem("yos." + k, v); } catch { /* not kept */ } } };
  let lang = mem.get("lang") || (/^ar/.test(navigator.language) ? "ar" : "en");
  const T = (k, ...v) => v.reduce((s, x) => s.replace("{}", typeof x === "string" ? `\u2068${x}\u2069` : x), (lang === "ar" && AR[k]) || k);
  const both = (x) => (x ? x[lang] ?? x.en : "");
  const app = document.getElementById("app");
  const h = (tag, props, ...kids) => {
    const e = document.createElement(tag);
    for (const [k, v] of Object.entries(props || {})) {
      if (v == null || v === false) continue;
      if (k.startsWith("on")) e.addEventListener(k.slice(2), v);
      else if (k === "style") e.style.cssText = v;
      else e.setAttribute(k, v === true ? "" : v);
    }
    e.append(...kids.flat().filter((k) => k != null && k !== false));
    return e;
  };
  const buzz = (n = 12) => navigator.vibrate && navigator.vibrate(n);
  const COLORS = ["#e5484d", "#2f7de1", "#2f9e6e", "#dc9a1c", "#9b5de5", "#e8702a", "#12a5a5", "#d6457f"];
  const FACES = ["🦅", "🐪", "🐎", "🦁", "🐱", "🐼", "🦊", "🐬", "🦉", "🐢", "🐰", "🦄"];
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));

  let me = null; // {id, key, color, name, face, code}
  try { me = JSON.parse(mem.get("me")); } catch { /* new */ }
  const code = new URLSearchParams(location.search).get("c") || "";
  async function ask(path, body) {
    const r = await fetch(path, { method: body ? "POST" : "GET", headers: { "X-Key": me?.key || "-", ...(body ? { "Content-Type": "application/json" } : {}) }, body: body && JSON.stringify(body) });
    const j = await r.json().catch(() => ({}));
    if (!r.ok) throw Object.assign(new Error(j.error || "tv"), { status: r.status });
    return j;
  }
  const send = (type, data) => ask("/game/input", { type, data }).catch(() => {});

  const face = (p, big) => h("span", { class: "face" + (big ? " big" : ""), style: `background:${COLORS[p.color % 8] || "#555"}` }, p.face || "🙂");
  const page = (...kids) => {
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === "ar" ? "rtl" : "ltr";
    if (me) document.documentElement.style.setProperty("--me", COLORS[me.color % 8]);
    app.replaceChildren(...kids.flat().filter(Boolean));
  };
  const top = () => h("div", { class: "top" }, face(me), h("span", { class: "name", dir: "auto" }, me.name), h("button", { onclick: leave }, T("Leave")));
  const bar = (x) => x.seconds ? h("div", { class: "bar" }, h("i", { style: `animation-duration:${x.seconds}s` })) : null;
  async function leave() {
    await send("leave");
    me = { ...me, key: null };
    mem.set("me", JSON.stringify(me));
    join();
  }

  // ---- Joining -------------------------------------------------------------
  function join(why) {
    let pick = me?.face || FACES[Math.floor(Math.random() * FACES.length)];
    const err = h("p", { class: "err", role: "alert" }, why || "");
    const name = h("input", { placeholder: T("Your name"), "aria-label": T("Your name"), maxlength: 14, autocomplete: "off", value: me?.name || "", dir: "auto" });
    const num = h("input", { placeholder: T("Code on the TV"), "aria-label": T("Code on the TV"), inputmode: "numeric", maxlength: 4, autocomplete: "off", value: code, dir: "ltr" });
    const faces = h("div", { class: "faces" });
    const paint = () => faces.replaceChildren(...FACES.map((f) => h("button", { type: "button", "aria-label": f, "aria-pressed": String(f === pick), class: f === pick && "on", onclick: () => { pick = f; paint(); } }, f)));
    paint();
    page(
      h("div", { class: "top" }, h("span", { class: "name" }), h("button", { onclick: () => { lang = lang === "ar" ? "en" : "ar"; mem.set("lang", lang); me = { ...me, name: name.value }; join(); } }, lang === "ar" ? "English" : "العربية")),
      h("div", { class: "mid" }, h("h1", {}, T("Play on the TV")), h("form", { onsubmit: async (e) => {
        e.preventDefault();
        if (!name.value.trim()) return name.focus();
        if (!num.value.trim()) return num.focus();
        err.textContent = "";
        try {
          const r = await ask("/game/join", { code: num.value.trim(), name: name.value, face: pick });
          me = { ...r, name: name.value.trim().slice(0, 14), face: pick };
          mem.set("me", JSON.stringify(me));
          listen();
        } catch (x) {
          err.textContent = T({ code: "That's not the code on the TV.", wait: "Too many tries. Wait a minute.", full: "Eight are playing already." }[x.message] || "The TV doesn't answer. Are you on the same Wi-Fi?");
        }
      } }, name, faces, code ? null : num, h("button", { class: "wide" }, T("Join")), err)),
    );
  }

  // ---- What the TV asks for --------------------------------------------------
  let run = 0;
  let now = null; // {view, key, update}
  async function listen() {
    const mine = ++run;
    let v = 0;
    let fails = 0;
    now = null;
    while (mine === run) {
      try {
        const r = await ask("/game/state?v=" + v);
        if (mine !== run) return;
        fails = 0;
        v = r.v;
        const x = { ...r.s, ...(r.me || {}) };
        if (x.view === "closed") return closed();
        show(x);
      } catch (e) {
        if (mine !== run) return;
        if (e.status === 401) return join();
        if (++fails === 3) { now = null; page(top(), h("div", { class: "mid" }, h("p", {}, T("Connecting again…")))); v = 0; }
        if (fails > 25) return closed();
        await wait(Math.min(3000, 300 * fails));
      }
    }
  }
  function closed() {
    run++;
    page(h("div", { class: "mid" }, h("h1", {}, T("The game is over")), h("p", {}, T("Thanks for playing. Open the games on the TV to play again."))));
  }
  function show(x) {
    const make = VIEWS[x.view] || VIEWS.wait;
    if (now && now.view === x.view && now.key === x.key && now.update) return now.update(x);
    now = { view: x.view, key: x.key, update: make(x) };
  }
  const message = (title, text, big) => page(top(), h("div", { class: "mid" }, big, h("h1", {}, title), text && h("p", {}, text)));

  const VIEWS = {
    wait(x) {
      const draw = (y) => message(both(y), "", face(me, true));
      draw(x);
      return draw;
    },
    lobby(x) {
      const draw = (y) => {
        const host = y.host === me.id;
        const n = (y.players || []).length;
        const boss = (y.players || []).find((p) => p.id === y.host);
        page(top(), h("div", { class: "mid" }, h("h1", {}, host ? T("You choose the game") : T("You're in!")),
          host ? h("div", { class: "games" }, (y.games || []).map((g) => h("button", { disabled: n < g.least, onclick: () => { buzz(); send("start", g.id); } }, h("span", {}, { trivia: "🧠", draw: "✏️", race: "🐪", ludo: "🎲" }[g.id]), both(g), n < g.least && h("small", { style: "display:block;font-size:13px;font-weight:600" }, T("Needs one more phone")))))
            : [face(me, true), boss && h("p", {}, T("{} chooses the game", boss.name))]));
      };
      draw(x);
      return draw;
    },
    choice(x) {
      let picked = x.picked;
      const note = h("p", { style: "min-height:28px;text-align:center;margin-top:12px" });
      const opts = h("div", { class: "opts" }, x.options.map((o, n) => h("button", { dir: "auto", style: `background:${x.colors[n]}`, onclick: () => { if (picked != null) return; buzz(); picked = n; paint(); send("answer", { i: x.i, n }); } }, both(o))));
      const paint = () => { [...opts.children].forEach((b, n) => { b.className = picked == null ? "" : n === picked ? "on" : "off"; }); note.textContent = picked == null ? "" : T("Sent. Wait for the others…"); };
      page(top(), bar(x), h("div", { class: "ask", dir: "auto" }, both(x.q)), opts, note);
      paint();
      return (y) => { if (y.picked != null) { picked = y.picked; paint(); } };
    },
    answer(x) {
      const ok = x.picked === x.right;
      buzz(ok ? [30, 60, 30] : 60);
      message(ok ? T("Correct!") : x.picked == null ? T("No answer") : T("Not this time"), "", h("span", { style: "font-size:84px;line-height:1" }, ok ? "✅" : x.picked == null ? "⏰" : "❌"));
      app.querySelector(".mid").append(h("p", { dir: "auto" }, both(x.options[x.right])), h("span", { class: "big" }, T("{} points", x.points || 0)), h("p", {}, T("Place {}", x.place)));
      return () => {};
    },
    pick(x) {
      buzz([40, 60, 40]);
      page(top(), bar(x), h("div", { class: "mid" }, h("h1", {}, T("Choose what to draw")), x.words.map((w, n) => h("button", { class: "wide", style: "min-height:76px;font-size:24px", onclick: () => { buzz(); send("pick", n); } }, both(w)))));
      return () => {};
    },
    draw(x) {
      let ink = 0;
      const got = h("p", { style: "margin-inline-start:auto" });
      const c = h("canvas", { width: 1200, height: 900, "aria-label": both(x.word) });
      const g = c.getContext("2d");
      const lines = [];
      const stroke = (l, from) => {
        g.strokeStyle = x.inks[l.c];
        g.lineWidth = l.c === 7 ? 60 : 12;
        g.lineCap = g.lineJoin = "round";
        g.beginPath();
        const p = l.p.slice(Math.max(0, from - 2));
        g.moveTo(p[0] * 1200, p[1] * 900);
        if (p.length < 4) g.lineTo(p[0] * 1200 + 0.1, p[1] * 900);
        for (let i = 2; i < p.length; i += 2) g.lineTo(p[i] * 1200, p[i + 1] * 900);
        g.stroke();
      };
      const again = () => { g.fillStyle = "#fff"; g.fillRect(0, 0, 1200, 900); lines.forEach((l) => stroke(l, 0)); };
      again();
      // Points go to the TV in small bundles, in order.
      let queue = [];
      let busy = false;
      const flush = async () => {
        if (busy) return;
        busy = true;
        while (queue.length) {
          const m = queue.shift();
          while (m.type === "ink" && queue[0]?.type === "ink" && !queue[0].data.new && m.data.p.length + queue[0].data.p.length <= 380) m.data.p.push(...queue.shift().data.p);
          for (let k = 0; k < 4; k++) {
            try { await ask("/game/input", m); break; } catch (e) { if (e.status !== 429 && e.status) break; await wait(150); }
          }
          await wait(55);
        }
        busy = false;
      };
      const put = (type, data) => { queue.push({ type, data }); flush(); };
      let on = null;
      const at = (e) => { const r = c.getBoundingClientRect(); return [(e.clientX - r.left) / r.width, (e.clientY - r.top) / r.height].map((n) => Math.round(Math.max(0, Math.min(1, n)) * 1000) / 1000); };
      c.addEventListener("pointerdown", (e) => { e.preventDefault(); if (on) return; c.setPointerCapture(e.pointerId); on = { id: e.pointerId, l: { c: ink, p: at(e) } }; lines.push(on.l); stroke(on.l, 0); put("ink", { new: true, c: ink, p: [...on.l.p] }); });
      c.addEventListener("pointermove", (e) => {
        if (!on || on.id !== e.pointerId) return;
        const from = on.l.p.length;
        for (const m of e.getCoalescedEvents?.().length ? e.getCoalescedEvents() : [e]) {
          const [a, b] = at(m);
          const n = on.l.p.length;
          if (Math.abs(a - on.l.p[n - 2]) + Math.abs(b - on.l.p[n - 1]) > 0.006) on.l.p.push(a, b);
        }
        if (on.l.p.length > from) { stroke(on.l, from); put("ink", { p: on.l.p.slice(from) }); }
      });
      const up = (e) => { if (on?.id === e.pointerId) on = null; };
      c.addEventListener("pointerup", up);
      c.addEventListener("pointercancel", up);
      const inks = h("div", { class: "inks" });
      const paint = () => inks.replaceChildren(...x.inks.map((k, n) => h("button", { class: n === ink && "on", "aria-label": n === 7 ? "Eraser" : `Colour ${n + 1}`, style: `background:${k}`, onclick: () => { ink = n; paint(); } }, n === 7 ? "🧽" : "")));
      paint();
      const count = (y) => { got.textContent = T("{} of {} got it", y.got || 0, y.of); };
      count(x);
      page(top(), bar(x), h("div", { style: "display:flex;align-items:center;gap:8px;margin-bottom:10px" }, h("span", { class: "big" }, T("Draw:"), " ", both(x.word)), got), h("div", { class: "pad" }, c), inks,
        h("div", { class: "two" }, h("button", { class: "wide soft", onclick: () => { lines.pop(); again(); put("undo"); } }, T("Undo")), h("button", { class: "wide soft", onclick: () => { lines.length = 0; again(); put("clear"); } }, T("Clear"))));
      return count;
    },
    guess(x) {
      const say = h("p", { class: "big", style: "min-height:36px;opacity:1", role: "status" });
      const box = h("input", { placeholder: T("Your guess"), "aria-label": T("Your guess"), maxlength: 30, autocomplete: "off", autocapitalize: "off", enterkeyhint: "send", dir: "auto" });
      let last = x.msg?.n;
      page(top(), bar(x), h("div", { class: "mid", style: "justify-content:flex-start;padding-top:4vh" }, h("h1", {}, T("{} is drawing. What is it?", x.by)), h("p", { style: "font-size:26px;letter-spacing:.3em;opacity:1", dir: lang === "ar" ? "rtl" : "ltr" }, both(x.blanks)),
        h("form", { onsubmit: (e) => { e.preventDefault(); const v = box.value.trim(); if (!v) return; buzz(); send("guess", v); box.value = ""; say.textContent = ""; } }, box, h("button", { class: "wide" }, T("Send"))), say));
      return (y) => { if (y.msg && y.msg.n !== last) { last = y.msg.n; say.textContent = T(y.msg.said === "close" ? "So close!" : "No, try again"); buzz(40); } };
    },
    good(x) {
      buzz([30, 60, 30]);
      message(T("You got it!"), T("{} points", x.points), h("span", { style: "font-size:84px;line-height:1" }, "🎉"));
      return () => {};
    },
    run(x) {
      let next = 0;
      let n = 0;
      let state = x;
      const title = h("div", { class: "big", style: "text-align:center;margin-bottom:14px;min-height:36px" });
      const feet = ["Left", "Right"].map((k, i) => h("button", { onpointerdown: (e) => { e.preventDefault(); if (!state.go || state.place || i !== next) return; next = 1 - i; n++; buzz(8); paint(); } }, T(k)));
      const paint = () => feet.forEach((b, i) => { b.className = state.go && !state.place && i === next ? "next" : ""; });
      const timer = setInterval(() => { if (!title.isConnected) return clearInterval(timer); if (n) { send("run", n); n = 0; } }, 140);
      const set = (y) => {
        if (y.go && !state.go) buzz(120);
        state = y;
        title.textContent = y.place ? `${T("You're there!")} ${["🥇", "🥈", "🥉"][y.place - 1] || T("Place {}", y.place)}` : y.go ? T("Tap left, right, left, right!") : `${T("Get ready…")} ${y.count || ""}`;
        paint();
      };
      page(top(), title, h("div", { class: "feet" }, feet));
      set(x);
      return set;
    },
    roll(x) {
      buzz([40, 60, 40]);
      const b = h("button", { class: "roll", onclick: () => { buzz(30); b.disabled = true; send("roll"); } }, T("Roll"));
      page(top(), h("div", { class: "mid", style: "gap:34px" }, h("h1", {}, T("Your turn!")), b));
      return () => {};
    },
    die(x) {
      page(top(), h("div", { class: "mid" }, die(x.die)));
      return () => {};
    },
    piece(x) {
      page(top(), h("div", { class: "mid" }, die(x.die), h("h1", {}, T("Which piece?")), x.options.map((n) => {
        const p = x.pieces[n];
        return h("button", { class: "wide", style: "min-height:76px", onclick: () => { buzz(); send("piece", n); } }, T("Piece {}", n + 1), h("small", { style: "display:block;font-weight:600;opacity:.7" }, p < 0 ? T("at home base") : p > 50 ? T("nearly home") : T("{} to go", 56 - p)));
      })));
      return () => {};
    },
    over(x) {
      const first = x.list[0];
      const won = first.id === me.id;
      buzz(won ? [60, 60, 60, 60, 160] : 40);
      const draw = (y) => page(top(), h("div", { class: "mid" }, face(first, true), h("h1", {}, won ? T("You won!") : T("{} won", first.name)), h("div", { class: "list" }, x.list.map((p, i) => h("div", { class: p.id === me.id && "me" }, face(p), h("span", { dir: "auto" }, p.name), h("b", {}, x.counts ? p.points : ["🥇", "🥈", "🥉"][i] || i + 1))))),
        y.host === me.id && h("div", { class: "two", style: "margin-top:14px" }, h("button", { class: "wide", onclick: () => send("again") }, T("Again")), h("button", { class: "wide soft", onclick: () => send("lobby") }, T("Another game"))));
      draw(x);
      return draw;
    },
  };
  const PIPS = { 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8] };
  const die = (n) => h("div", { class: "die", role: "img", "aria-label": String(n || "") }, Array.from({ length: 9 }, (_, i) => h("i", { class: n && PIPS[n].includes(i) && "p" })));

  // A phone that was playing goes on where it was (same game, page opened again).
  if (me?.key) listen();
  else join();
})();
