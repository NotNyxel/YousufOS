// Drawing, the same on the phone that draws and on the TV: both do the same
// steps on a page of the same size, so both show the same picture.
globalThis.yosInk = (() => {
  const [W, H] = [1000, 750];
  const COLORS = ["#1b1b1f", "#7c7f87", "#ffffff", "#8a5a34", "#e0342f", "#ff8a1f", "#ffd21f", "#f3c9a5", "#2f9e4f", "#8fd14f", "#19b5b0", "#2f7de1", "#1d3f9a", "#8b4fd9", "#f062a6", "#6b1f2f"];
  const SIZES = [5, 12, 28, 60];
  const page = (canvas) => {
    canvas.width = W;
    canvas.height = H;
    const c = canvas.getContext("2d", { willReadFrequently: true });
    c.lineCap = c.lineJoin = "round";
    clear(c);
    return c;
  };
  const clear = (c) => {
    c.fillStyle = "#fff";
    c.fillRect(0, 0, W, H);
  };
  /** A line from its point number `from` on: a curve through the middles, so it has no corners. */
  function line(c, x, from = 0) {
    const p = x.p;
    const n = p.length / 2;
    if (!n) return;
    c.strokeStyle = COLORS[x.c] || COLORS[0];
    c.lineWidth = SIZES[x.w] || SIZES[1];
    c.beginPath();
    const X = (i) => p[i * 2];
    const Y = (i) => p[i * 2 + 1];
    if (n === 1) {
      c.moveTo(X(0), Y(0));
      c.lineTo(X(0) + 0.1, Y(0));
      return c.stroke();
    }
    let i = Math.max(1, from - 1);
    if (i === 1) c.moveTo(X(0), Y(0));
    else c.moveTo((X(i - 2) + X(i - 1)) / 2, (Y(i - 2) + Y(i - 1)) / 2);
    if (i > 1) i--;
    for (; i < n - 1; i++) c.quadraticCurveTo(X(i), Y(i), (X(i) + X(i + 1)) / 2, (Y(i) + Y(i + 1)) / 2);
    c.lineTo(X(n - 1), Y(n - 1));
    c.stroke();
  }
  /** Fills what's of one colour round a point. Soft edges are filled over too, so no white rim stays. */
  function fill(c, x, y, k) {
    x = Math.max(0, Math.min(W - 1, Math.round(x)));
    y = Math.max(0, Math.min(H - 1, Math.round(y)));
    const img = c.getImageData(0, 0, W, H);
    const d = new Uint32Array(img.data.buffer);
    const hex = parseInt(COLORS[k].slice(1), 16);
    const ink = (255 << 24) | ((hex & 255) << 16) | (hex & 0xff00) | (hex >> 16);
    const want = d[y * W + x];
    if (want === ink >>> 0) return;
    const [r, g, b] = [want & 255, (want >> 8) & 255, (want >> 16) & 255];
    const like = (i) => {
      const v = d[i];
      return v === want || Math.abs((v & 255) - r) + Math.abs(((v >> 8) & 255) - g) + Math.abs(((v >> 16) & 255) - b) < 110;
    };
    const seen = new Uint8Array(W * H);
    const todo = [y * W + x];
    while (todo.length) {
      const at = todo.pop();
      if (seen[at]) continue;
      const row = at - (at % W);
      let a = at;
      let z = at;
      while (a > row && !seen[a - 1] && like(a - 1)) a--;
      while (z < row + W - 1 && !seen[z + 1] && like(z + 1)) z++;
      let up = false;
      let down = false;
      for (let i = a; i <= z; i++) {
        seen[i] = 1;
        d[i] = ink;
        if (i >= W) {
          const ok = !seen[i - W] && like(i - W);
          if (ok && !up) todo.push(i - W);
          up = ok;
        }
        if (i < W * (H - 1)) {
          const ok = !seen[i + W] && like(i + W);
          if (ok && !down) todo.push(i + W);
          down = ok;
        }
      }
    }
    // One dot further all round: under the soft edge of the lines, so no rim shows.
    for (let i = 0; i < seen.length; i++) {
      if (seen[i] !== 1) continue;
      const col = i % W;
      for (const n of [col ? i - 1 : i, col < W - 1 ? i + 1 : i, i >= W ? i - W : i, i < W * (H - 1) ? i + W : i])
        if (!seen[n]) {
          seen[n] = 2;
          d[n] = ink;
        }
    }
    c.putImageData(img, 0, 0);
  }
  const one = (c, x) => (x.clear ? clear(c) : x.fill ? fill(c, x.fill[0], x.fill[1], x.c) : line(c, x));
  /** Everything again, from the last time it was wiped. */
  function all(c, list) {
    clear(c);
    let from = 0;
    list.forEach((x, i) => x.clear && (from = i));
    for (const x of list.slice(from)) one(c, x);
  }
  return { W, H, COLORS, SIZES, page, line, fill, all, one };
})();
