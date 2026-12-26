// The phone's side of the games on the TV. It shows what the TV asks for
// ("view") and sends presses back. Everything is in the two languages at once.
(() => {
  const AR = {
    "Play on the TV": "العب على التلفاز", "Your name": "اسمك", "Code on the TV": "الرمز على التلفاز", "Join": "انضم", "Leave": "خروج",
    "That's not the code on the TV.": "ليس هذا الرمز الظاهر على التلفاز.", "Too many tries. Wait a minute.": "محاولات كثيرة. انتظر دقيقة.", "That's more phones than the TV can take.": "هذا أكثر مما يتحمله التلفاز من الهواتف.", "The TV doesn't answer. Are you on the same Wi-Fi?": "التلفاز لا يجيب. هل أنت على شبكة الواي فاي نفسها؟",
    "You're in!": "أنت معنا!", "You choose the game": "أنت تختار اللعبة", "{} chooses the game": "{} يختار اللعبة", "Needs one more phone": "تحتاج هاتفاً آخر", "Needs {} phones": "تحتاج {} هواتف",
    "Correct!": "صحيح!", "Not this time": "ليس هذه المرة", "No answer": "لم تُجب", "{} points": "{} نقطة", "Place {}": "المركز {}", "Sent. Wait for the others…": "وصلت. انتظر الآخرين…",
    "Choose what to draw": "اختر ما سترسمه", "Draw:": "ارسم:", "Undo": "تراجع", "Clear": "مسح", "{} is drawing. What is it?": "{} يرسم. ما هذا؟", "Your guess": "تخمينك", "Send": "أرسل", "So close!": "قريب جداً!", "No, try again": "لا، حاول مرة أخرى", "You got it!": "عرفتها!", "{} of {} got it": "عرفها {} من {}",
    "Left": "يسار", "Right": "يمين", "Get ready…": "استعد…", "Tap left, right, left, right!": "يسار، يمين، يسار، يمين!", "You're there!": "وصلت!",
    "Roll": "ارمِ", "Your turn!": "دورك!", "Which piece?": "أي قطعة؟", "Piece {}": "القطعة {}", "at home base": "في البداية", "nearly home": "قريبة من النهاية", "{} to go": "بقي {}",
    "You won!": "فزت!", "{} won": "فاز {}", "Again": "مرة أخرى", "Another game": "لعبة أخرى", "The game is over": "انتهت اللعبة", "Thanks for playing. Open the games on the TV to play again.": "شكراً للعب. افتح الألعاب على التلفاز للعب مرة أخرى.", "Connecting again…": "جارٍ الاتصال من جديد…", "Joining…": "جارٍ الانضمام…",
    "Pull!": "اسحب!", "Tap as fast as you can!": "اضغط بأسرع ما يمكن!", "Your team: {}": "فريقك: {}", "Hold to look": "اضغط مطولاً لترى", "Don't let anyone see your screen": "لا تدع أحداً يرى شاشتك",
    "You're out of the loop!": "أنت برا السالفة!", "Everyone else knows the word. Don't get caught.": "الجميع يعرف الكلمة. لا تنكشف.", "The word": "الكلمة", "Ready to vote": "جاهز للتصويت", "Waiting for the others ({}/{})": "بانتظار البقية ({}/{})", "Who is out of the loop?": "من برا السالفة؟", "What was the word?": "ما هي الكلمة؟",
    "Make up an answer that could be true": "اخترع إجابة تبدو صحيحة", "Your made-up answer": "إجابتك المخترعة", "That's too close to the truth! Write another.": "قريبة جداً من الحقيقة! اكتب غيرها.", "Which one is true?": "أي إجابة صحيحة؟",
    "Just watch": "أشاهد فقط", "You're watching": "أنت تشاهد", "I want to play": "أريد أن ألعب", "Asked. The host can let you in.": "وصل طلبك. صاحب اللعبة يستطيع إدخالك.", "The TV's screen": "شاشة التلفاز", "People": "الأشخاص", "Playing": "يلعبون", "Watching": "يشاهدون", "Nobody is watching": "لا أحد يشاهد", "Move to watching": "إلى المشاهدين", "Remove": "إخراج", "Let in": "إدخال", "Swap": "تبديل", "Who makes room for {}?": "من يفسح المجال لـ {}؟", "They take over the seat and the points.": "يأخذ المكان والنقاط.", "Back": "رجوع", "Done": "تم", "wants to play": "يريد اللعب", "You're playing now!": "أنت تلعب الآن!", "The host took you off. You can join again in a few minutes.": "أخرجك صاحب اللعبة. يمكنك الانضمام بعد دقائق.", "Go!": "انطلق!", "Loading the TV's screen…": "جارٍ تحميل شاشة التلفاز…", "Take {} off?": "إخراج {}؟", "Quick tap: get ready": "استعد",
    "Wait for the colour…": "انتظر اللون…", "NOW!": "الآن!", "Too early!": "مبكر جداً!", "{} ms": "{} ملّي ثانية",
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
  const COLORS = ["#e5484d", "#2f7de1", "#2f9e6e", "#dc9a1c", "#9b5de5", "#e8702a", "#12a5a5", "#d6457f", "#7a8b1f", "#5b6ee1", "#a0522d", "#3aa0d8", "#b0409c", "#5f7a8a", "#c23b22", "#1f8a4c"];
  const AWAY = "The host took you off. You can join again in a few minutes.";
  const ICONS = { trivia: "🧠", draw: "✏️", race: "🐪", ludo: "🎲", spy: "🕵️", tug: "💪", bluff: "🤥", tap: "⚡" };
  const FACES = ["🦅", "🐪", "🐎", "🦁", "🐱", "🐼", "🦊", "🐬", "🦉", "🐢", "🐰", "🦄"];
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));

  let me = null; // {id, key, color, name, face, code}
  try { me = JSON.parse(mem.get("me")); } catch { /* new */ }
  const code = new URLSearchParams(location.search).get("c") || "";
  // The phone's own number: joining twice (a tap too many, an answer lost on the way) is still one player.
  const device = mem.get("device") || Array.from(crypto.getRandomValues(new Uint32Array(4)), (n) => n.toString(36)).join("");
  mem.set("device", device);

  async function ask(path, body, ms = 5000) {
    const stop = new AbortController();
    const timer = setTimeout(() => stop.abort(), ms);
    if (!body && ms > 9000) poll = stop;
    try {
      const r = await fetch(path, { method: body ? "POST" : "GET", signal: stop.signal, headers: { "X-Key": me?.key || "-", ...(body ? { "Content-Type": "application/json" } : {}) }, body: body && JSON.stringify(body) });
      const j = await r.json().catch(() => ({}));
      if (!r.ok) throw Object.assign(new Error(j.error || "tv"), { status: r.status });
      return j;
    } finally {
      clearTimeout(timer);
    }
  }
  let poll = null; // the request that waits for news

  // ---- The TV's clock ---------------------------------------------------------
  // Every countdown ends at the same moment on the TV and on all phones. The
  // quickest answer tells the time best: the least of it was spent on the way.
  let off = 0;
  let best = Infinity;
  const tvNow = () => Date.now() + off;
  async function setClock(times) {
    for (let k = 0; k < times; k++) {
      try {
        const a = Date.now();
        const { now: at } = await ask("/game/time", null, 3000);
        const b = Date.now();
        if (b - a <= best) { best = b - a; off = at - (a + b) / 2; }
      } catch { /* next time */ }
      await wait(60);
    }
    best += 4; // clocks drift: a newer answer that's nearly as quick wins
  }
  setInterval(() => { if (me?.key && !document.hidden) setClock(1); }, 12000);

  // ---- Presses -------------------------------------------------------------------
  // They go in a numbered row and are sent again until the TV confirms them. One
  // request at a time, so they can't overtake each other; what's pressed
  // meanwhile goes along with the next one.
  let row = [];
  let next = 0; // number of the first one in the row (0: not known yet)
  let going = 0; // how many are on their way
  let busy = false;
  const TOTALS = ["run", "pull"]; // only the newest matters
  function send(type, data) {
    const tail = row.length > going ? row[row.length - 1] : null;
    if (tail && tail.type === type && TOTALS.includes(type)) tail.data = data;
    else if (tail && type === "ink" && tail.type === "ink" && !data.new && tail.data.p.length + data.p.length <= 380) tail.data.p.push(...data.p);
    else row.push({ type, data });
    flush();
  }
  async function flush() {
    if (busy || !next) return;
    busy = true;
    let fails = 0;
    const slow = setTimeout(() => document.body.classList.add("slow"), 900);
    while (row.length && me?.key) {
      going = Math.min(row.length, 24);
      try {
        const r = await ask("/game/input", { n: next, list: row.slice(0, going) }, 2500);
        const took = Math.max(0, r.last - next + 1);
        row.splice(0, took);
        next += took;
        fails = 0;
        if (!took) await wait(150);
      } catch (e) {
        if (e.status === 401) { row = []; break; }
        await wait(Math.min(1200, 120 * ++fails));
      }
      going = 0;
    }
    going = 0;
    busy = false;
    clearTimeout(slow);
    document.body.classList.remove("slow");
    if (row.length && me?.key) flush();
  }

  const face = (p, big) => h("span", { class: "face" + (big ? " big" : ""), style: `background:${COLORS[p.color % 16] || "#555"}` }, p.face || "🙂");
  const page = (...kids) => {
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === "ar" ? "rtl" : "ltr";
    if (me) document.documentElement.style.setProperty("--me", COLORS[me.color % 16]);
    const list = kids.flat().filter(Boolean);
    // Something new glides in; the same thing drawn again stays put.
    if (fresh) for (const [i, k] of list.filter((k) => !k.classList.contains("top") && !k.classList.contains("bar")).entries()) { k.classList.add("in"); k.style.setProperty("--i", i); }
    fresh = false;
    app.replaceChildren(...list);
  };
  let fresh = true;
  /** Confetti from the middle of the screen. */
  function burst(n = 26) {
    const box = h("div", { class: "burst", "aria-hidden": "true" }, Array.from({ length: n }, (_, i) => h("i", { style: `--x:${Math.round((Math.random() - 0.5) * 110)}vmin;--y:${Math.round(-20 - Math.random() * 60)}vmin;--r:${Math.round(Math.random() * 900 - 450)}deg;background:${COLORS[i % 16]};animation-delay:${Math.round(Math.random() * 90)}ms` })));
    document.body.append(box);
    setTimeout(() => box.remove(), 1900);
  }

  // ---- The TV's screen on this phone ---------------------------------------------
  // Off on a phone until it's asked for; next to the game where there's room.
  const tv = document.getElementById("tv");
  const roomy = matchMedia("(min-width: 700px) and (min-height: 480px)");
  let off_tv = null; // stops it
  const wants = () => !!me?.key && (me.watch || (mem.get("tv") ?? (roomy.matches ? "1" : "0")) === "1");
  function screen() {
    const on = wants();
    document.body.classList.toggle("tv", on);
    document.body.classList.toggle("watch", !!(me?.key && me.watch));
    if (on && !off_tv) off_tv = tvScreen(tv, () => me?.key || "-", () => { off_tv?.(); off_tv = null; });
    else if (!on && off_tv) { off_tv(); off_tv = null; }
    app.querySelector("[data-tv]")?.setAttribute("aria-pressed", String(on));
  }
  roomy.addEventListener("change", screen);
  const top = () => h("div", { class: "top" }, face(me), h("span", { class: "name" }, h("bdi", {}, me.name)),
    people && h("button", { class: "icon", "aria-label": T("People"), title: T("People"), onclick: () => sheet() }, "👥", h("b", { class: "dot", hidden: !asking() }, String(asking()))),
    !me.watch && h("button", { class: "icon", "data-tv": true, "aria-label": T("The TV's screen"), title: T("The TV's screen"), "aria-pressed": String(wants()), onclick: () => { mem.set("tv", wants() ? "0" : "1"); screen(); } }, "📺"),
    h("button", { onclick: leave }, T("Leave")));

  // ---- Who plays: the host's phone ------------------------------------------------
  let people = null; // {busy, list}
  let open = null; // the sheet
  const asking = () => (people?.list || []).filter((p) => p.watch && p.hand).length;
  function setPeople(p) {
    const was = asking();
    if (JSON.stringify(p || null) === JSON.stringify(people)) return;
    const had = !!people;
    people = p || null;
    if (had !== !!people) { const t = app.querySelector(".top"); t?.replaceWith(top()); }
    const dot = app.querySelector(".dot");
    if (dot) { dot.textContent = asking(); dot.hidden = !asking(); }
    if (asking() > was) buzz([30, 50, 30]);
    if (open) people ? open.draw() : open.close();
  }
  function sheet() {
    if (open || !people) return;
    let swap = null; // the one coming in
    let sure = null; // the one being taken off
    const body = h("div", { class: "rows" });
    const act = (d) => { buzz(); send("people", d); swap = sure = null; draw(); };
    const small = (label, on, cls) => h("button", { class: "small " + (cls || ""), onclick: on }, T(label));
    const row = (p, ...acts) => h("div", { class: "row" + (p.here === false ? " gone" : "") }, face(p), h("span", { class: "name", title: p.hand && p.watch ? T("wants to play") : null }, p.hand && p.watch && "✋ ", h("bdi", {}, p.name)), acts);
    const draw = () => {
      const [play, look] = [people.list.filter((p) => !p.watch), people.list.filter((p) => p.watch)];
      if (swap && !look.some((p) => p.id === swap.id)) swap = null;
      if (swap) return body.replaceChildren(h("h2", {}, T("Who makes room for {}?", swap.name)), h("p", {}, T("They take over the seat and the points.")), ...play.map((p) => h("button", { class: "row", onclick: () => act({ do: "swap", id: swap.id, with: p.id }) }, face(p), h("span", { class: "name" }, h("bdi", {}, p.name)))), h("button", { class: "wide soft", onclick: () => { swap = null; draw(); } }, T("Back")));
      const take = (p) => (sure === p.id ? small("Remove", () => act({ do: "remove", id: p.id }), "red") : small("✕", () => { sure = p.id; draw(); }, "x"));
      body.replaceChildren(h("h2", {}, T("Playing")), ...play.map((p) => row(p, small("Move to watching", () => act({ do: "watch", id: p.id })), p.id !== me.id && take(p))),
        h("h2", {}, T("Watching")), ...(look.length ? look.sort((a, b) => !!b.hand - !!a.hand).map((p) => row(p, small("Let in", () => act({ do: "play", id: p.id })), small("Swap", () => { swap = p; draw(); }), take(p))) : [h("p", {}, T("Nobody is watching"))]));
    };
    const close = () => { open = null; box.classList.add("bye"); setTimeout(() => box.remove(), 220); document.removeEventListener("keydown", esc); };
    const esc = (e) => e.key === "Escape" && close();
    const box = h("div", { class: "sheet", role: "dialog", "aria-modal": "true", "aria-label": T("People"), onclick: (e) => e.target === box && close() }, h("div", { class: "panel" }, body, h("button", { class: "wide", onclick: close }, T("Done"))));
    open = { draw, close };
    draw();
    document.addEventListener("keydown", esc);
    document.body.append(box);
  }

  // ---- Looking on --------------------------------------------------------------------
  let hand = false;
  function looking() {
    const ask = h("button", { class: "wide", onclick: () => { hand = !hand; buzz(); send("hand", hand); paint(); } });
    const note = h("p", { style: "min-height:26px" });
    const paint = () => { ask.className = "wide" + (hand ? " soft" : ""); ask.textContent = hand ? "✋ " + T("Back") : "✋ " + T("I want to play"); note.textContent = hand ? T("Asked. The host can let you in.") : ""; };
    paint();
    page(top(), h("div", { class: "seat" }, h("p", { class: "big", style: "opacity:1" }, "👀 ", T("You're watching")),
      h("div", { class: "wows" }, ["👏", "😂", "😮", "❤️", "🔥", "🎉"].map((f) => h("button", { "aria-label": f, onclick: (e) => { buzz(8); send("wow", f); const b = e.currentTarget; b.classList.remove("hop"); void b.offsetWidth; b.classList.add("hop"); } }, f))), ask, note));
  }

  // ---- Keys, for a computer -------------------------------------------------------------
  // data-key: what presses it. A held key counts once.
  const keyed = (k) => [...document.querySelectorAll("[data-key]")].find((b) => b.dataset.key.split(" ").includes(k) && !b.disabled);
  document.addEventListener("keydown", (e) => {
    if (open || e.repeat || e.ctrlKey || e.metaKey || e.altKey || /INPUT|TEXTAREA/.test(e.target.tagName)) return;
    const b = keyed(e.code);
    if (!b) return;
    e.preventDefault();
    if (b.dataset.press) b.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true, cancelable: true, pointerId: 1 }));
    else b.click();
    b.classList.add("down");
    setTimeout(() => b.classList.remove("down"), 90);
  });
  document.addEventListener("keyup", (e) => { const b = keyed(e.code); if (b?.dataset.press) b.dispatchEvent(new PointerEvent("pointerup", { bubbles: true })); });
  const kbd = (k) => h("kbd", { "aria-hidden": "true" }, k);
  const leftOf = (x) => (x.ends ? Math.max(0, (x.ends - tvNow()) / 1000) : x.seconds);
  const bar = (x) => x.seconds ? h("div", { class: "bar" }, h("i", { style: `animation-duration:${x.seconds}s;animation-delay:${(leftOf(x) - x.seconds).toFixed(2)}s` })) : null;
  async function leave() {
    run++;
    poll?.abort();
    row = [];
    await ask("/game/input", { n: next || 1e9, list: [{ type: "leave" }] }, 2500).catch(() => {});
    out();
    join();
  }
  function out() {
    me = { ...me, key: null };
    mem.set("me", JSON.stringify(me));
    setPeople(null);
    hand = false;
    screen();
  }

  // ---- Joining -------------------------------------------------------------
  async function enter(num, name, pick, watch) {
    let r;
    for (let k = 0; !r; k++) {
      try { r = await ask("/game/join", { code: num, name, face: pick, device, watch: !!watch }, 5000); } catch (e) {
        // Lost on the way: again. (It can't make a second player.)
        if (e.status || k >= 4) throw e;
        await wait(200 + 250 * k);
      }
    }
    me = { id: r.id, key: r.key, color: r.color, watch: r.watch, name: name.trim().slice(0, 14), face: pick, code: num };
    mem.set("me", JSON.stringify(me));
    row = [];
    next = r.last + 1;
    hand = false;
    setClock(6);
    screen();
    listen();
  }
  /** The TV opened the games again, or this phone was away too long: back in without asking. */
  async function again() {
    if (!me?.name || !me.code) return false;
    try { await enter(me.code, me.name, me.face, me.watch); return true; } catch (e) { if (e.message === "away") { out(); join(T(AWAY)); return true; } return false; }
  }
  function join(why) {
    let pick = me?.face || FACES[Math.floor(Math.random() * FACES.length)];
    const err = h("p", { class: "err", role: "alert" }, why || "");
    const name = h("input", { placeholder: T("Your name"), "aria-label": T("Your name"), maxlength: 14, autocomplete: "off", value: me?.name || "", dir: "auto" });
    const num = h("input", { placeholder: T("Code on the TV"), "aria-label": T("Code on the TV"), inputmode: "numeric", maxlength: 4, autocomplete: "off", value: code, dir: "ltr" });
    const go = h("button", { class: "wide" }, T("Join"));
    let watch = false;
    const eye = h("button", { class: "wide soft", onclick: () => { watch = true; setTimeout(() => (watch = false)); } }, "👀 ", T("Just watch"));
    const faces = h("div", { class: "faces" });
    const paint = () => faces.replaceChildren(...FACES.map((f) => h("button", { type: "button", "aria-label": f, "aria-pressed": String(f === pick), class: f === pick && "on", onclick: () => { pick = f; paint(); } }, f)));
    paint();
    page(
      h("div", { class: "top" }, h("span", { class: "name" }), h("button", { onclick: () => { lang = lang === "ar" ? "en" : "ar"; mem.set("lang", lang); me = { ...me, name: name.value }; join(); } }, lang === "ar" ? "English" : "العربية")),
      h("div", { class: "mid" }, h("h1", {}, T("Play on the TV")), h("form", { onsubmit: async (e) => {
        e.preventDefault();
        if (!name.value.trim()) return name.focus();
        if (!num.value.trim()) return num.focus();
        if (go.disabled) return;
        err.textContent = "";
        const look = watch;
        go.disabled = eye.disabled = true;
        go.textContent = T("Joining…");
        try {
          await enter(num.value.trim(), name.value, pick, look);
        } catch (x) {
          go.disabled = eye.disabled = false;
          go.textContent = T("Join");
          err.textContent = T({ code: "That's not the code on the TV.", wait: "Too many tries. Wait a minute.", full: "That's more phones than the TV can take.", away: AWAY }[x.message] || "The TV doesn't answer. Are you on the same Wi-Fi?");
        }
      } }, name, faces, code ? null : num, go, eye, err)),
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
        const r = await ask("/game/state?v=" + v, null, 26000);
        if (mine !== run) return;
        fails = 0;
        if (!next) { next = (r.last || 0) + 1; flush(); }
        v = r.v;
        if (r.you) you(r.you);
        const x = { ...r.s, ...(r.me || {}) };
        setPeople(x.people);
        if (x.view === "closed") return closed();
        if (me.watch) { if (now?.view !== "looking") { now = { view: "looking" }; fresh = true; looking(); } continue; }
        show(x);
      } catch (e) {
        if (mine !== run) return;
        if (e.status === 401) return (await again()) || (out(), join());
        if (++fails === 3) { now = null; page(top(), h("div", { class: "mid" }, h("p", {}, T("Connecting again…")))); v = 0; }
        if (fails > 25) return closed();
        await wait(Math.min(2500, 150 * fails));
      }
    }
  }
  /** The host changed what this phone is: looking on, or in someone's place. */
  function you(y) {
    if (y.id === me.id && y.watch === !!me.watch) return;
    const plays = me.watch && !y.watch;
    me = { ...me, ...y };
    mem.set("me", JSON.stringify(me));
    now = null;
    hand = false;
    screen();
    if (plays) {
      buzz([40, 60, 40, 60, 120]);
      burst();
      const t = h("div", { class: "toast", role: "status" }, T("You're playing now!"));
      document.body.append(t);
      setTimeout(() => t.remove(), 2600);
    }
  }
  function closed() {
    run++;
    setPeople(null);
    off_tv?.();
    off_tv = null;
    document.body.classList.remove("tv", "watch");
    now = null;
    fresh = true;
    row = [];
    const box = h("div", { class: "mid" }, h("h1", {}, T("The game is over")), h("p", {}, T("Thanks for playing. Open the games on the TV to play again.")));
    page(box);
    // Opened again on the TV: straight back in.
    (async () => {
      for (let k = 0; k < 240 && box.isConnected; k++) {
        await wait(3000);
        if (document.hidden || !box.isConnected) continue;
        try { await ask("/game/time", null, 2500); } catch { continue; }
        if (box.isConnected && (await again())) return;
      }
    })();
  }
  // Back from another app, or the Wi-Fi is back: ask now instead of when the old request gives up.
  const wake = () => { if (!document.hidden && me?.key && poll) { poll.abort(); setClock(2); } };
  document.addEventListener("visibilitychange", wake);
  window.addEventListener("online", wake);
  function show(x) {
    const make = VIEWS[x.view] || VIEWS.wait;
    if (now && now.view === x.view && now.key === x.key && now.update) return now.update(x);
    fresh = now?.view !== x.view || now?.key !== x.key;
    now = { view: x.view, key: x.key };
    now.update = make(x);
  }
  const message = (title, text, big) => page(top(), h("div", { class: "mid" }, big, h("h1", {}, title), text && h("p", {}, text)));

  const VIEWS = {
    // 3, 2, 1 together with the TV.
    count(x) {
      const num = h("div", { class: "num" });
      let was = null;
      const tick = () => {
        if (was != null && !num.isConnected) return clearInterval(timer);
        const n = Math.ceil(leftOf(x));
        if (n === was) return;
        was = n;
        if (n > 3) return num.replaceChildren(h("span", { class: "emo" }, ICONS[x.game]), h("h1", {}, both(x.name)));
        buzz(n > 0 ? 25 : 120);
        num.replaceChildren(h("span", { class: "n" }, n > 0 ? String(n) : T("Go!")));
      };
      const timer = setInterval(tick, 50);
      tick();
      page(top(), h("div", { class: "mid" }, num));
      return () => {};
    },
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
          host ? h("div", { class: "games" }, (y.games || []).map((g) => h("button", { disabled: n < g.least, onclick: () => { buzz(); send("start", g.id); } }, h("span", {}, ICONS[g.id]), both(g), n < g.least && h("small", { style: "display:block;font-size:13px;font-weight:600" }, g.least > 2 ? T("Needs {} phones", g.least) : T("Needs one more phone")))))
            : [face(me, true), boss && h("p", {}, T("{} chooses the game", boss.name))]));
      };
      draw(x);
      return draw;
    },
    choice(x) {
      let picked = x.picked;
      const note = h("p", { style: "min-height:28px;text-align:center;margin-top:12px" });
      const opts = h("div", { class: "opts" + (x.options.length > 4 ? " many" : "") }, x.options.map((o, n) => h("button", { dir: "auto", "data-key": `Digit${n + 1} Numpad${n + 1}`, style: `background:${x.colors[n % x.colors.length]}`, onclick: () => { if (picked != null) return; buzz(); picked = n; paint(); send("answer", { i: x.i, n: o.n ?? n, left: leftOf(x) }); } }, kbd(n + 1), h("span", {}, both(o)))));
      const paint = () => { [...opts.children].forEach((b, n) => { b.className = picked == null ? "" : n === picked ? "on" : "off"; }); note.textContent = picked == null ? "" : T("Sent. Wait for the others…"); };
      page(top(), bar(x), h("div", { class: "ask", dir: "auto" }, both(x.q)), opts, note);
      paint();
      return (y) => { if (y.picked != null) { picked = y.picked; paint(); } };
    },
    answer(x) {
      const ok = x.picked === x.right;
      buzz(ok ? [30, 60, 30] : 60);
      if (ok) burst();
      message(ok ? T("Correct!") : x.picked == null ? T("No answer") : T("Not this time"), "", h("span", { class: "emo" }, ok ? "✅" : x.picked == null ? "⏰" : "❌"));
      app.querySelector(".mid").append(h("p", { dir: "auto" }, both(x.options[x.right])), h("span", { class: "big" }, T("{} points", x.points || 0)), h("p", {}, T("Place {}", x.place)));
      return () => {};
    },
    pick(x) {
      buzz([40, 60, 40]);
      page(top(), bar(x), h("div", { class: "mid" }, h("h1", {}, T("Choose what to draw")), x.words.map((w, n) => h("button", { class: "wide", style: "min-height:76px;font-size:24px", onclick: () => { buzz(); send("pick", { turn: x.turn, n }); } }, both(w)))));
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
      const put = send;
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
        h("form", { onsubmit: (e) => { e.preventDefault(); const v = box.value.trim(); if (!v) return; buzz(); send("guess", { turn: x.turn, text: v }); box.value = ""; say.textContent = ""; } }, box, h("button", { class: "wide" }, T("Send"))), say));
      return (y) => { if (y.msg && y.msg.n !== last) { last = y.msg.n; say.textContent = T(y.msg.said === "close" ? "So close!" : "No, try again"); buzz(40); } };
    },
    good(x) {
      buzz([30, 60, 30]);
      burst();
      message(T("You got it!"), T("{} points", x.points), h("span", { class: "emo" }, "🎉"));
      return () => {};
    },
    run(x) {
      let next = 0;
      let n = 0; // steps altogether
      let told = 0;
      let state = x;
      const title = h("div", { class: "big", style: "text-align:center;margin-bottom:14px;min-height:36px" });
      const feet = ["Left", "Right"].map((k, i) => h("button", { "data-press": 1, "data-key": i ? "ArrowRight KeyD KeyL" : "ArrowLeft KeyA KeyJ", onpointerdown: (e) => { e.preventDefault(); if (!state.go || state.place || i !== next) return; next = 1 - i; n++; buzz(8); paint(); } }, T(k), kbd(i ? "→" : "←")));
      const paint = () => feet.forEach((b, i) => { b.className = state.go && !state.place && i === next ? "next" : ""; });
      const timer = setInterval(() => { if (!title.isConnected) return clearInterval(timer); if (n !== told) send("run", (told = n)); }, 110);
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
      const b = h("button", { class: "roll", "data-key": "Space Enter", onclick: () => { buzz(30); b.disabled = true; send("roll", { n: x.n }); } }, T("Roll"));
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
        return h("button", { class: "wide", "data-key": `Digit${n + 1} Numpad${n + 1}`, style: "min-height:76px", onclick: () => { buzz(); send("piece", { n: x.n, piece: n }); } }, T("Piece {}", n + 1), h("small", { style: "display:block;font-weight:600;opacity:.7" }, p < 0 ? T("at home base") : p > 50 ? T("nearly home") : T("{} to go", 56 - p)));
      })));
      return () => {};
    },
    // Two teams on a rope: taps altogether, like the race.
    pull(x) {
      let n = 0;
      let told = 0;
      let state = x;
      const title = h("div", { class: "big", style: "text-align:center;margin-bottom:6px;min-height:36px" });
      const team = h("p", { style: "text-align:center;margin-bottom:14px;opacity:1" });
      const b = h("button", { class: "tug", "data-press": 1, "data-key": "Space", onpointerdown: (e) => { e.preventDefault(); if (!state.go) return; n++; buzz(6); } }, T("Pull!"), kbd("␣"));
      const timer = setInterval(() => { if (!title.isConnected) return clearInterval(timer); if (n !== told) send("pull", { i: x.i, n: (told = n) }); }, 110);
      const set = (y) => {
        if (y.go && !state.go) buzz(120);
        state = y;
        title.textContent = y.go ? T("Tap as fast as you can!") : `${T("Get ready…")} ${y.count || ""}`;
        b.disabled = !y.go;
      };
      team.textContent = T("Your team: {}", both(x.team));
      b.style.background = x.color;
      page(top(), title, team, b);
      set(x);
      return set;
    },
    // The word, only while the finger is on it.
    secret(x) {
      const inside = h("div", { class: "hid" });
      const show = (on) => inside.replaceChildren(...(on ? (x.spy ? [h("span", { style: "font-size:60px" }, "🕵️"), h("h1", {}, T("You're out of the loop!")), h("p", {}, T("Everyone else knows the word. Don't get caught."))] : [h("p", {}, T("The word")), h("h1", { style: "font-size:40px" }, both(x.word))]) : [h("span", { style: "font-size:60px" }, "🙈"), h("h1", {}, T("Hold to look")), h("p", {}, T("Don't let anyone see your screen"))]));
      const card = h("button", { class: "card", "data-press": 1, "data-key": "Space", onpointerdown: (e) => { e.preventDefault(); show(true); buzz(); }, onpointerup: () => show(false), onpointerleave: () => show(false), onpointercancel: () => show(false), oncontextmenu: (e) => e.preventDefault() }, inside);
      const line = h("p", { style: "min-height:26px;text-align:center;margin:12px 0", dir: "auto" });
      const ready = h("button", { class: "wide", onclick: () => { buzz(); ready.disabled = true; send("ready", x.i); } }, T("Ready to vote"));
      const set = (y) => {
        line.textContent = y.ask ? both(y.ask) : "";
        ready.style.display = y.talk ? "" : "none";
        if (y.done) { ready.disabled = true; ready.textContent = T("Waiting for the others ({}/{})", y.ready, y.of); }
      };
      show(false);
      page(top(), bar(x), card, line, ready);
      set(x);
      return set;
    },
    vote(x) {
      let picked = x.picked;
      const list = h("div", { class: "list pickable" });
      const paint = () => list.replaceChildren(...x.players.filter((p) => p.id !== me.id).map((p) => h("button", { class: picked === p.id ? "on" : "", onclick: () => { buzz(); picked = p.id; paint(); send("vote", { i: x.i, who: p.id }); } }, face(p), h("span", { dir: "auto" }, p.name))));
      paint();
      page(top(), bar(x), h("div", { class: "ask" }, both(x.q)), list);
      return () => {};
    },
    write(x) {
      const note = h("p", { style: "min-height:30px;opacity:1", role: "status" });
      const box = h("input", { placeholder: T("Your made-up answer"), "aria-label": T("Your made-up answer"), maxlength: 40, autocomplete: "off", enterkeyhint: "send", dir: "auto" });
      let last = x.msg?.n;
      const go = h("button", { class: "wide" }, T("Send"));
      page(top(), bar(x), h("div", { class: "ask", dir: "auto" }, both(x.q)), h("div", { class: "mid", style: "justify-content:flex-start" }, h("p", {}, T("Make up an answer that could be true")),
        h("form", { onsubmit: (e) => { e.preventDefault(); const v = box.value.trim(); if (!v || go.disabled) return; buzz(); go.disabled = true; note.textContent = T("Sent. Wait for the others…"); send("write", { i: x.i, text: v }); } }, box, go), note));
      return (y) => { if (y.msg && y.msg.n !== last) { last = y.msg.n; go.disabled = false; box.value = ""; note.textContent = T("That's too close to the truth! Write another."); buzz(60); } };
    },
    // Everyone's screen changes at the same moment of the TV's clock; the phone
    // itself measures how long the finger took, so the Wi-Fi plays no part in it.
    tap(x) {
      let lit = 0;
      let done = false;
      const b = h("button", { class: "flash", "data-press": 1, "data-key": "Space", onpointerdown: (e) => {
        e.preventDefault();
        if (done) return;
        done = true;
        clearTimeout(timer);
        const ms = lit ? Math.max(1, Math.round((e.timeStamp || performance.now()) - lit)) : -1;
        b.className = "flash " + (lit ? "hit" : "early");
        b.textContent = lit ? T("{} ms", ms) : T("Too early!");
        buzz(lit ? 20 : [60, 40, 60]);
        send("hit", { i: x.i, ms });
      } }, T("Wait for the colour…"));
      const timer = setTimeout(() => requestAnimationFrame(() => {
        if (done || !b.isConnected) return;
        b.className = "flash now";
        b.textContent = T("NOW!");
        requestAnimationFrame((t) => (lit = t));
      }), Math.max(0, x.at - tvNow()));
      page(top(), b);
      if (x.done) { done = true; clearTimeout(timer); b.className = "flash hit"; b.textContent = ""; }
      return () => {};
    },
    note(x) {
      buzz(x.good ? [30, 60, 30] : 30);
      const draw = (y) => {
        message(both(y), y.sub ? both(y.sub) : "", h("span", { class: "emo" }, y.emoji || "✨"));
        const mid = app.querySelector(".mid");
        if (y.points != null) mid.append(h("span", { class: "big" }, T("{} points", y.points)));
        if (y.place) mid.append(h("p", {}, T("Place {}", y.place)));
      };
      draw(x);
      return draw;
    },
    over(x) {
      const first = x.list[0];
      const won = first.id === me.id;
      buzz(won ? [60, 60, 60, 60, 160] : 40);
      if (won) burst(60);
      const draw = (y) => page(top(), h("div", { class: "mid" }, face(first, true), h("h1", {}, x.team ? both(x.team) : won ? T("You won!") : T("{} won", first.name)), h("div", { class: "list" }, x.list.map((p, i) => h("div", { class: p.id === me.id && "me" }, face(p), h("span", { dir: "auto" }, p.name), h("b", {}, x.counts ? p.points : ["🥇", "🥈", "🥉"][i] || i + 1))))),
        y.host === me.id && h("div", { class: "two", style: "margin-top:14px" }, h("button", { class: "wide", onclick: () => send("again") }, T("Again")), h("button", { class: "wide soft", onclick: () => send("lobby") }, T("Another game"))));
      draw(x);
      return draw;
    },
  };
  const PIPS = { 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8] };
  const die = (n) => h("div", { class: "die", role: "img", "aria-label": String(n || "") }, Array.from({ length: 9 }, (_, i) => h("i", { class: n && PIPS[n].includes(i) && "p" })));

  // A phone that was playing goes on where it was (same game, page opened again).
  if (me?.key) { setClock(6); screen(); listen(); }
  else join();
})();
