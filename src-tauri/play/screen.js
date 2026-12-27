// The TV's screen on this phone. The TV sends its page as it is (see
// src/party/mirror.js); here it's drawn in a frame of its own, changing only
// what changed, so everything glides as it does on the TV. (In Falcon Mode there is
// no page: then it sends small pictures, one after the other.)
window.tvScreen = (box, key, gone) => {
  const frame = document.createElement("iframe");
  frame.setAttribute("sandbox", "allow-same-origin"); // looks only: nothing in it can run
  frame.setAttribute("aria-hidden", "true");
  frame.tabIndex = -1;
  box.replaceChildren(frame);
  let on = true;
  let stop = null;
  let doc = null;
  let shown = "";

  const get = async (path, ms) => {
    stop = new AbortController();
    const timer = setTimeout(() => stop.abort(), ms);
    try {
      const r = await fetch(path, { signal: stop.signal, headers: { "X-Key": key() } });
      if (!r.ok) throw Object.assign(new Error("tv"), { status: r.status });
      return r;
    } finally {
      clearTimeout(timer);
    }
  };
  // The page as big as the TV's, then made small: line breaks fall where they do there.
  const fit = () => {
    const k = box.clientWidth / 1280;
    frame.style.transform = `scale(${k})`;
  };
  const eye = new ResizeObserver(fit);
  eye.observe(box);

  /** Makes the old element like the new one. data-n is the same element on the TV. */
  function same(old, now) {
    for (const a of [...old.attributes]) if (!now.hasAttribute(a.name)) old.removeAttribute(a.name);
    for (const a of now.attributes) if (old.getAttribute(a.name) !== a.value) old.setAttribute(a.name, a.value);
    const have = new Map();
    for (const c of old.children) have.set(c.getAttribute("data-n"), c);
    // What the TV took away goes first: then what stays needn't be moved (which would start its animation again).
    const stay = new Set(Array.from(now.children, (c) => c.getAttribute("data-n")));
    for (const [n, c] of have) if (!stay.has(n)) { c.remove(); have.delete(n); }
    let at = old.firstChild;
    for (const c of [...now.childNodes]) {
      if (c.nodeType === 3) {
        if (at && at.nodeType === 3) {
          if (at.data !== c.data) at.data = c.data;
          at = at.nextSibling;
        } else old.insertBefore(doc.importNode(c, true), at);
        continue;
      }
      if (c.nodeType !== 1) continue;
      const known = have.get(c.getAttribute("data-n"));
      if (known && known.tagName === c.tagName) {
        // What stood in between is gone from the TV.
        while (at && at !== known && at.nodeType === 3) { const x = at.nextSibling; at.remove(); at = x; }
        if (at === known) at = at.nextSibling;
        else old.insertBefore(known, at);
        same(known, c);
        have.delete(c.getAttribute("data-n"));
      } else old.insertBefore(doc.importNode(c, true), at);
    }
    while (at) { const x = at.nextSibling; if (at.nodeType === 3) at.remove(); at = x; }
    for (const c of have.values()) c.remove();
  }
  function draw(text) {
    const s = JSON.parse(text);
    const page = doc.documentElement;
    page.dir = s.dir;
    page.lang = s.lang;
    page.className = s.cls;
    page.style.cssText = s.style;
    for (const [k, v] of Object.entries(s.data)) page.dataset[k] = v;
    const next = new DOMParser().parseFromString(s.body, "text/html").body;
    same(doc.body, next);
  }
  let sheet = null; // where the pictures go
  let link = "";
  async function picture(blob) {
    if (!sheet) box.replaceChildren((sheet = Object.assign(document.createElement("img"), { alt: "" })));
    // Decoded before it's shown: no blank moment in between.
    const next = URL.createObjectURL(blob);
    const img = new Image();
    img.src = next;
    await img.decode().catch(() => {});
    sheet.src = next;
    if (link) { const old = link; setTimeout(() => URL.revokeObjectURL(old), 400); }
    link = next;
  }
  (async () => {
    let css = null;
    let v = 0;
    let fails = 0;
    while (on) {
      if (document.hidden) { await new Promise((r) => setTimeout(r, 500)); continue; }
      try {
        const r = await get("/game/screen?v=" + v, 26000);
        if ((r.headers.get("Content-Type") || "").startsWith("image/")) {
          const next = +r.headers.get("X-V") || 0;
          await picture(await r.blob());
          if (!on) return;
          v = next;
          fails = 0;
          box.classList.add("ready");
          continue;
        }
        const j = await r.json();
        if (!on) return;
        fails = 0;
        v = j.v;
        if (!j.html) continue;
        if (css == null) {
          css = await (await get("/game/screen.css", 9000)).text();
          if (!css) { css = null; v = 0; await new Promise((r) => setTimeout(r, 300)); continue; }
          doc = frame.contentDocument;
          doc.open();
          doc.write("<!doctype html><html><head></head><body></body></html>");
          doc.close();
          const st = doc.createElement("style");
          st.textContent = css + FONTS;
          doc.head.append(st);
          fit();
        }
        if (j.html !== shown) draw((shown = j.html));
        box.classList.add("ready");
      } catch (e) {
        if (!on) return;
        if (e.status === 401) return gone();
        await new Promise((r) => setTimeout(r, Math.min(3000, 250 * ++fails)));
      }
    }
  })();
  const FONTS = `@font-face{font-family:"Manrope Variable";src:url(/latin.ttf);font-weight:200 800}
@font-face{font-family:"Noto Kufi Arabic Variable";src:url(/arabic.ttf);font-weight:100 900;unicode-range:U+0600-06FF,U+0750-077F,U+08A0-08FF,U+FB50-FDFF,U+FE70-FEFF}
[data-glide]{transition:transform 240ms linear}
html,body{margin:0;background:var(--canvas,#0a0c16)!important;overflow:hidden!important;height:100%}`;
  return () => {
    on = false;
    stop?.abort();
    eye.disconnect();
    if (link) URL.revokeObjectURL(link);
    box.classList.remove("ready");
    box.replaceChildren();
  };
};
