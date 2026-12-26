// The game on this phone: not a picture of the TV, but drawn here, from where
// everyone is. The TV sends that 25 times a second; in between, everyone keeps
// moving, and the one holding this phone moves the moment the thumb does.
globalThis.yosLive = (() => {
  let stop = null;
  let ears = new Set();
  let log = [];
  let frame = null;
  const tell = (kind, x) => { for (const f of [...ears]) f(kind, x); };
  function start(key) {
    end();
    const mine = (stop = new AbortController());
    (async () => {
      let fails = 0;
      while (stop === mine) {
        try {
          const r = await fetch("/game/live", { headers: { "X-Key": key }, signal: mine.signal });
          if (r.status === 401) return;
          if (!r.ok || !r.body) throw new Error("live");
          const reader = r.body.getReader();
          const text = new TextDecoder();
          let rest = "";
          for (;;) {
            const { done, value } = await reader.read();
            if (done || stop !== mine) break;
            fails = 0;
            rest += text.decode(value, { stream: true });
            const lines = rest.split("\n");
            rest = lines.pop();
            let last = null;
            for (const l of lines) {
              if (l[0] === "N") { log = []; frame = last = null; tell("new"); }
              else if (l[0] === "L") { const x = JSON.parse(l.slice(1)); log.push(x); tell("log", x); }
              else if (l[0] === "F") last = l;
            }
            if (last) tell("frame", (frame = JSON.parse(last.slice(1))));
          }
        } catch { /* again */ }
        if (stop !== mine) return;
        await new Promise((ok) => setTimeout(ok, Math.min(2000, 120 * ++fails)));
      }
    })();
  }
  function end() {
    stop?.abort();
    stop = null;
    log = [];
    frame = null;
  }
  /** fn(kind, x), from now on; what there is already comes first. */
  function on(fn) {
    fn("new");
    for (const x of log) fn("log", x);
    if (frame) fn("frame", frame);
    ears.add(fn);
    return () => ears.delete(fn);
  }
  return { start, end, on };
})();

// Emoji as pictures: writing them anew each time is slow on some phones.
const yosStamp = (() => {
  const made = new Map();
  return (c, e, x, y, size, k) => {
    const px = Math.max(8, Math.round(size * k));
    const id = e + px;
    let s = made.get(id);
    if (!s) {
      if (made.size > 160) made.clear();
      s = document.createElement("canvas");
      s.width = s.height = Math.ceil(px * 1.4);
      const g = s.getContext("2d");
      g.font = `${px}px system-ui, "Apple Color Emoji", "Segoe UI Emoji", "Noto Color Emoji"`;
      g.textAlign = "center";
      g.textBaseline = "middle";
      g.fillText(e, s.width / 2, s.height / 2 + px * 0.06);
      made.set(id, s);
    }
    const d = s.width / k;
    c.drawImage(s, x - d / 2, y - d / 2, d, d);
  };
})();

/** Something that draws itself on a canvas for as long as it's on the page. draw(c, w, h, dt, k): k real dots to one of ours. */
globalThis.yosStage = (canvas, draw) => {
  let last = performance.now();
  let seen = false;
  const c = canvas.getContext("2d");
  const loop = (t) => {
    if (!canvas.isConnected) { if (seen) return; return requestAnimationFrame(loop); }
    seen = true;
    requestAnimationFrame(loop);
    const k = Math.min(2, devicePixelRatio || 1);
    const [w, h] = [canvas.clientWidth, canvas.clientHeight];
    if (!w || !h) return;
    if (canvas.width !== Math.round(w * k) || canvas.height !== Math.round(h * k)) { canvas.width = Math.round(w * k); canvas.height = Math.round(h * k); }
    c.setTransform(k, 0, 0, k, 0, 0);
    draw(c, w, h, Math.min(0.1, (t - last) / 1000), k);
    last = t;
  };
  requestAnimationFrame(loop);
};

/** The field with everyone on it. me: () => this phone's id; now: () => the TV's clock. */
globalThis.yosField = (canvas, first, { me, now }) => {
  let f = first;
  let got = null; // the newest from the TV
  let all = []; // where each is drawn
  let stick = [0, 0];
  let cam = null;
  let own = null; // the painted floor
  let ink = null;
  let trail = [];
  const paper = () => {
    own = document.createElement("canvas");
    own.width = f.w * 4;
    own.height = f.h * 4;
    ink = own.getContext("2d");
    ink.scale(4, 4);
  };
  const blob = (x, y, r, color) => { ink.fillStyle = color; ink.beginPath(); ink.arc(x, y, r, 0, 7); ink.fill(); };
  const off = yosLive.on((kind, x) => {
    if (!canvas.isConnected && kind !== "new" && all.length) return off?.();
    if (kind === "new") { got = null; trail = []; if (f.kind === "paint") paper(); }
    else if (kind === "log" && f.kind === "paint") {
      if (x.map) { const i = new Image(); i.onload = () => ink.drawImage(i, 0, 0, f.w, f.h); i.src = x.map; }
      else if (f.who[x.i]) blob(x.x, x.y, x.r, f.who[x.i].color);
    } else if (kind === "frame" && x.b) {
      got = x;
      if (f.kind === "paint") {
        // From where they were to where they are, so no gaps.
        x.b.forEach(([a, b], i) => {
          const w = f.who[i];
          if (!w) return;
          const t = trail[i] || [a, b];
          if (Math.hypot(a - t[0], b - t[1]) < 12) {
            ink.strokeStyle = w.color; ink.lineWidth = (f.r + 0.5) * 2; ink.lineCap = "round";
            ink.beginPath(); ink.moveTo(t[0], t[1]); ink.lineTo(a + 0.01, b); ink.stroke();
          }
          trail[i] = [a, b];
        });
      }
    }
  });
  const ballAt = [0, 0, 0];
  let floor = null;
  yosStage(canvas, (c, w, h, dt, dpr) => {
    c.clearRect(0, 0, w, h);
    if (!got) return;
    const age = Math.max(0, Math.min(0.25, (now() - got.t) / 1000));
    const mine = f.who.findIndex((p) => p.id === me());
    got.b.forEach(([x, y, vx, vy, flags, fast], i) => {
      // Where it will be by now.
      const [ax, ay] = [x + vx * age, y + vy * age];
      const a = (all[i] ||= { x: ax, y: ay, vx: 0, vy: 0, size: 1 });
      a.flags = flags;
      if (Math.hypot(ax - a.x, ay - a.y) > 9) Object.assign(a, { x: ax, y: ay });
      if (i === mine && got.on && !flags) {
        // My own: by the same rules as on the TV, straight from the thumb, and drawn towards what the TV says.
        const g = Math.min(1, dt * f.grip);
        a.vx += (stick[0] * f.speed * (fast || 1) - a.vx) * g;
        a.vy += (stick[1] * f.speed * (fast || 1) - a.vy) * g;
        a.x += a.vx * dt + (ax - a.x) * Math.min(1, dt * 5);
        a.y += a.vy * dt + (ay - a.y) * Math.min(1, dt * 5);
      } else {
        const g = Math.min(1, dt * 16);
        a.x += (ax - a.x) * g;
        a.y += (ay - a.y) * g;
        a.vx = vx; a.vy = vy;
      }
      if (f.kind !== "bumpers") { a.x = Math.max(f.r, Math.min(f.w - f.r, a.x)); a.y = Math.max(f.r, Math.min(f.h - f.r, a.y)); }
      a.size += ((flags & 1 ? 0 : 1) - a.size) * Math.min(1, dt * 6);
    });
    // Near me on a small screen, everything on a big one or when I'm only looking.
    const pad = f.kind === "football" ? 3.4 : 1;
    const whole = Math.min(w / (f.w + pad * 2), h / (f.h + pad * 2));
    const playing = mine >= 0 && all[mine] && !(got.b[mine][4] & 1);
    const k = playing ? Math.max(whole, Math.min(Math.min(w, h) / 36, 21 / f.r)) : whole;
    const fit = (p, view, size) => (size + pad * 2 <= view / k ? size / 2 : Math.max(view / k / 2 - pad, Math.min(size + pad - view / k / 2, p)));
    const to = playing ? [fit(all[mine].x + all[mine].vx * 0.12, w, f.w), fit(all[mine].y + all[mine].vy * 0.12, h, f.h), k] : [f.w / 2, f.h / 2, k];
    cam = cam ? cam.map((v, i) => v + (to[i] - v) * Math.min(1, dt * (i === 2 ? 4 : 9))) : to;
    c.save();
    c.translate(w / 2, h / 2);
    c.scale(cam[2], cam[2]);
    c.translate(-cam[0], -cam[1]);
    const dots = cam[2] * dpr;
    const box = (color, r = 2) => { c.fillStyle = color; c.beginPath(); c.roundRect(0, 0, f.w, f.h, r); c.fill(); };
    if (f.kind === "football") {
      box("#2b8349", 0.6);
      c.fillStyle = "#2f8d50";
      for (let x = 0; x < f.w; x += 22) c.fillRect(x, 0, 11, f.h);
      c.strokeStyle = "rgb(255 255 255 / 0.55)";
      c.lineWidth = 0.28;
      c.strokeRect(0, 0, f.w, f.h);
      c.beginPath(); c.moveTo(f.w / 2, 0); c.lineTo(f.w / 2, f.h); c.moveTo(f.w / 2 + 8, f.h / 2); c.arc(f.w / 2, f.h / 2, 8, 0, 7); c.stroke();
      [0, 1].forEach((s) => {
        c.strokeRect(s ? f.w - 13 : 0, f.h / 2 - 14, 13, 28);
        c.fillStyle = f.teams[s];
        c.fillRect(s ? f.w + 0.1 : -2.7, (f.h - f.goal) / 2, 2.6, f.goal);
      });
    } else if (f.kind === "bumpers") {
      floor = floor == null ? got.floor : floor + ((got.floor || 25) - floor) * Math.min(1, dt * 8);
      c.fillStyle = "#5e3a19"; c.beginPath(); c.arc(f.w / 2, f.h / 2 + 1.4, floor + 0.9, 0, 7); c.fill();
      c.fillStyle = "#8d5a2b"; c.beginPath(); c.arc(f.w / 2, f.h / 2, floor + 0.9, 0, 7); c.fill();
      c.fillStyle = "#e3b87a"; c.beginPath(); c.arc(f.w / 2, f.h / 2, floor, 0, 7); c.fill();
    } else if (f.kind === "paint") {
      box("#e9e4d8", 1);
      if (own) c.drawImage(own, 0, 0, f.w, f.h);
    } else if (f.kind === "chairs") {
      box("#6d2538");
      if (!f.inside) { c.strokeStyle = "rgb(255 255 255 / 0.3)"; c.lineWidth = 0.3; c.setLineDash([1.2, 1.2]); c.beginPath(); c.ellipse(f.w / 2, f.h / 2, 32, 17, 0, 0, 7); c.stroke(); c.setLineDash([]); }
      f.chairs.forEach(([x, y], i) => { c.globalAlpha = f.taken.includes(i) ? 0.5 : 1; yosStamp(c, "🪑", x, y, 4.4, dots); c.globalAlpha = 1; });
    } else box("#4a2f56");
    const font = `700 ${Math.max(1.15, 11 / cam[2])}px system-ui, sans-serif`;
    all.slice(0, got.b.length).map((a, i) => ({ a, i })).sort((p, q) => (p.i === mine) - (q.i === mine) || p.a.y - q.a.y).forEach(({ a, i }) => {
      const p = f.who[i];
      if (!p || a.size < 0.04) return;
      const r = f.r * a.size;
      const has = got.bombs?.includes(i);
      if (i === mine) { c.fillStyle = "rgb(255 255 255 / 0.28)"; c.beginPath(); c.arc(a.x, a.y, r * 1.55, 0, 7); c.fill(); }
      c.fillStyle = p.color; c.beginPath(); c.arc(a.x, a.y, r, 0, 7); c.fill();
      c.lineWidth = has ? 0.6 : 0.26; c.strokeStyle = has ? "#ff5a3c" : f.kind === "chairs" && a.flags & 2 ? "#4ee08a" : "#fff"; c.stroke();
      yosStamp(c, p.face || "🙂", a.x, a.y, r * 1.12, dots);
      if (has) yosStamp(c, "💣", a.x, a.y - r * 1.5, r * (1.35 + 0.2 * Math.sin(performance.now() / 90)), dots);
      if (i !== mine) { c.font = font; c.textAlign = "center"; c.lineWidth = 0.3; c.strokeStyle = "rgb(0 0 0 / 0.55)"; c.fillStyle = "#fff"; c.strokeText(p.name, a.x, a.y + r + 1.5); c.fillText(p.name, a.x, a.y + r + 1.5); }
    });
    if (got.ball) {
      const [x, y, vx, vy] = got.ball;
      const [bx, by] = [x + vx * age, y + vy * age];
      if (Math.hypot(bx - ballAt[0], by - ballAt[1]) > 12) { ballAt[0] = bx; ballAt[1] = by; }
      const g = Math.min(1, dt * 20);
      ballAt[0] += (bx - ballAt[0]) * g;
      ballAt[1] += (by - ballAt[1]) * g;
      ballAt[2] += vx * dt * 0.45;
      c.save(); c.translate(ballAt[0], ballAt[1]); c.rotate(ballAt[2]); yosStamp(c, "⚽", 0, 0, f.ball * 1.8, dots); c.restore();
    }
    c.restore();
    // What matters but isn't on the screen: an arrow at the edge.
    if (playing) {
      const marks = [];
      if (got.ball) marks.push([ballAt[0], ballAt[1], "⚽"]);
      if (got.bombs) for (const i of got.bombs) if (i !== mine && all[i]) marks.push([all[i].x, all[i].y, "💣"]);
      if (f.kind === "chairs" && f.inside) f.chairs.forEach(([x, y], i) => !f.taken.includes(i) && marks.push([x, y, "🪑"]));
      for (const [x, y, e] of marks.slice(0, 6)) {
        const [sx, sy] = [(x - cam[0]) * cam[2] + w / 2, (y - cam[1]) * cam[2] + h / 2];
        if (sx > -4 && sy > -4 && sx < w + 4 && sy < h + 4) continue;
        const [ex, ey] = [Math.max(24, Math.min(w - 24, sx)), Math.max(24, Math.min(h - 24, sy))];
        c.fillStyle = "rgb(0 0 0 / 0.55)"; c.beginPath(); c.arc(ex, ey, 19, 0, 7); c.fill();
        yosStamp(c, e, ex, ey, 20, dpr);
        const a = Math.atan2(sy - ey, sx - ex);
        c.save(); c.translate(ex, ey); c.rotate(a); c.fillStyle = "#fff"; c.beginPath(); c.moveTo(24, 0); c.lineTo(17, -6); c.lineTo(17, 6); c.fill(); c.restore();
      }
    }
  });
  return { where: () => all, set: (x) => (f = x), stick: (x, y) => (stick = [x, y]), off };
};

/** The camel race: my own lane, and a small line of where everyone is. */
globalThis.yosLane = (canvas, first, { me, now }) => {
  let r = first;
  let got = null;
  let x = 0;
  let up = -1e9;
  const heads = [];
  const off = yosLive.on((kind, v) => { if (kind === "new") { got = null; x = 0; } else if (kind === "frame" && v.r) got = v; });
  yosStage(canvas, (c, w, h, dt, dpr) => {
    const t = now();
    const mine = Math.max(0, r.who.findIndex((p) => p.id === me()));
    const age = got ? Math.max(0, Math.min(0.3, (t - got.t) / 1000)) : 0;
    const [px, v, state] = got?.r[mine] || [0, 0, 0];
    const want = px + v * age;
    x = Math.abs(want - x) > 6 ? want : x + v * dt + (want - x - v * dt) * Math.min(1, dt * 6);
    // Sky, sand.
    const strip = 46;
    const g = c.createLinearGradient(0, strip, 0, h);
    g.addColorStop(0, "#8fd0ee"); g.addColorStop(0.5, "#f3dcae"); g.addColorStop(0.5, "#e6bf80"); g.addColorStop(1, "#c99655");
    c.fillStyle = g; c.fillRect(0, 0, w, h);
    const k = Math.max(9, Math.min(w / 27, (h - strip) / 17)); // dots to a rem
    const ground = strip + (h - strip) * 0.74;
    const at = Math.min(w * 0.24, 150);
    c.fillStyle = "rgb(120 78 30 / 0.22)";
    for (let i = Math.floor((x - at / k) / 6) - 1; i < (x + w / k) / 6 + 1; i++) c.fillRect(at + (i * 6 - x) * k, ground + 0.12 * k + ((i * 37) % 5) * 0.35 * k, 2.4 * k, 0.16 * k);
    for (const [b, e] of r.bushes) {
      const s = at + (b - x) * k;
      if (s > -60 && s < w + 60) yosStamp(c, e, s, ground - 1.55 * k, 3.6 * k, dpr);
    }
    const f = at + (r.long - x) * k;
    if (f < w + 60) for (let i = 0; i < 14; i++) for (const j of [0, 1]) { c.fillStyle = (i + j) % 2 ? "#fff" : "#222"; c.fillRect(f + j * 11, ground + 14 - (i + 1) * 13, 11, 13); }
    // The jump starts with the finger, not when the TV has heard of it.
    const p = (t - up) / 1000 / r.air;
    const y = p > 0 && p < 1 ? 4 * p * (1 - p) * 5.6 * k : 0;
    const run = v && !y ? Math.abs(Math.sin(t / 90)) * 0.35 * k : 0;
    c.fillStyle = "rgb(80 50 20 / 0.25)"; c.beginPath(); c.ellipse(at, ground + 0.2 * k, 2.6 * k * (1 - y / (9 * k)), 0.5 * k, 0, 0, 7); c.fill();
    if (state === 2) { c.fillStyle = "rgb(255 255 255 / 0.5)"; for (let i = 0; i < 4; i++) c.fillRect(at - 7 * k - ((t / 3 + i * 40) % (4 * k)), ground - (1.5 + i * 1.3) * k - y, 3.4 * k, 0.24 * k); }
    c.save();
    c.translate(at, ground - 2.6 * k - y - run);
    c.rotate(state === 1 ? 0.3 : y ? -0.18 * (1 - 2 * p) : 0);
    c.scale(-1, 1);
    yosStamp(c, "🐪", 0, 0, 6.4 * k, dpr);
    c.restore();
    if (state === 1) yosStamp(c, "💫", at + 1.6 * k, ground - 6.4 * k, 2.2 * k, dpr);
    // Everyone, along the top.
    c.fillStyle = "#14182b"; c.fillRect(0, 0, w, strip);
    c.fillStyle = "rgb(255 255 255 / 0.2)"; c.beginPath(); c.roundRect(22, strip / 2 - 3, w - 58, 6, 3); c.fill();
    yosStamp(c, "🏁", w - 18, strip / 2, 20, dpr);
    r.who.map((_, i) => i).sort((a, b) => (a === mine) - (b === mine)).forEach((i) => {
      heads[i] = (heads[i] || 0) + ((got?.r[i]?.[0] || 0) - (heads[i] || 0)) * Math.min(1, dt * 8);
      const hx = 22 + (heads[i] / r.long) * (w - 58);
      const s = i === mine ? 15 : 10;
      c.fillStyle = r.who[i].color; c.beginPath(); c.arc(hx, strip / 2, s, 0, 7); c.fill();
      if (i === mine) { c.strokeStyle = "#fff"; c.lineWidth = 2.5; c.stroke(); }
      yosStamp(c, r.who[i].face, hx, strip / 2, s * 1.15, dpr);
    });
  });
  return { set: (v) => (r = v), off, jump: () => { const t = now(); if ((t - up) / 1000 < r.air * 0.92 || got?.r[Math.max(0, r.who.findIndex((p) => p.id === me()))]?.[2] === 1) return; up = t; } };
};
