// Opens a file sent from a phone, to be shown page by page. Each kind loads
// its own library only when it's needed.
//   open(kind, bytes, el) -> { count(), show(i), close() }
// pptx and pdf: a page is a slide. Word, Excel and text: a page is a screenful.

export const KIND = { pdf: "pdf", pptx: "pptx", ppsx: "pptx", docx: "docx", xlsx: "xlsx", csv: "csv", txt: "txt", md: "txt" };
export const kindOf = (name) => KIND[String(name || "").toLowerCase().split(".").pop()] || "";

export async function openDocument(kind, bytes, el) {
  el.replaceChildren();
  if (kind === "pdf") return pdf(bytes, el);
  if (kind === "pptx") return slides(bytes, el);
  if (kind === "docx") {
    const { renderAsync } = await import("docx-preview");
    // Links and scripts in a document do nothing here; altChunks are other files inside it.
    await renderAsync(bytes, el, undefined, { inWrapper: false, renderAltChunks: false, ignoreLastRenderedPageBreak: true });
    return screenfuls(el);
  }
  if (kind === "xlsx") {
    const read = (await import("read-excel-file/browser")).default;
    table(el, await read(new Blob([bytes])));
    return screenfuls(el);
  }
  const text = new TextDecoder().decode(bytes);
  if (kind === "csv") table(el, [{ data: text.split(/\r?\n/).filter(Boolean).slice(0, 2000).map(csvLine) }]);
  else {
    const pre = document.createElement("pre");
    pre.dir = "auto";
    pre.textContent = text.slice(0, 400000);
    el.append(pre);
  }
  return screenfuls(el);
}

async function pdf(bytes, el) {
  const lib = await import("pdfjs-dist/legacy/build/pdf.mjs");
  const { default: worker } = await import("pdfjs-dist/legacy/build/pdf.worker.min.mjs?url");
  lib.GlobalWorkerOptions.workerSrc = worker;
  const task = lib.getDocument({ data: bytes });
  const doc = await task.promise;
  const canvas = document.createElement("canvas");
  el.append(canvas);
  let job = null;
  let turn = 0;
  return {
    count: () => doc.numPages,
    async show(i) {
      const mine = ++turn;
      job?.cancel();
      const page = await doc.getPage(i + 1);
      if (mine !== turn) return;
      const one = page.getViewport({ scale: 1 });
      const fit = Math.min(el.clientWidth / one.width, el.clientHeight / one.height);
      const v = page.getViewport({ scale: fit * Math.min(2, window.devicePixelRatio || 1) });
      // Drawn aside first, so the old page stays until the new one is ready.
      const next = document.createElement("canvas");
      next.width = v.width;
      next.height = v.height;
      job = page.render({ canvas: next, viewport: v });
      try {
        await job.promise;
      } catch (e) {
        if (e?.name === "RenderingCancelledException") return;
        throw e;
      }
      if (mine !== turn) return;
      canvas.width = v.width;
      canvas.height = v.height;
      canvas.style.width = `${one.width * fit}px`;
      canvas.style.height = `${one.height * fit}px`;
      canvas.getContext("2d").drawImage(next, 0, 0);
    },
    close: () => task.destroy(),
  };
}

async function slides(bytes, el) {
  const { PptxViewer, RECOMMENDED_ZIP_LIMITS, buildPresentation, parseZipLazyMedia } = await import("@aiden0z/pptx-renderer");
  const deck = buildPresentation(await parseZipLazyMedia(bytes, RECOMMENDED_ZIP_LIMITS), { lazySlides: true });
  const box = document.createElement("div");
  el.append(box);
  const viewer = new PptxViewer(box, { fitMode: "contain", pdfjs: false });
  viewer.load(deck);
  // As big as fits; the viewer follows the box's width.
  const fit = Math.min(el.clientWidth / viewer.slideWidth, el.clientHeight / viewer.slideHeight);
  box.style.width = `${Math.floor(viewer.slideWidth * fit)}px`;
  box.style.background = "#fff";
  return { count: () => viewer.slideCount, show: (i) => viewer.renderSlide(i), close: () => viewer.destroy() };
}

function screenfuls(el) {
  // A little of the last screenful stays, so nobody loses their place.
  const step = () => Math.max(1, el.clientHeight * 0.9);
  return {
    count: () => Math.max(1, Math.ceil((el.scrollHeight - el.clientHeight) / step()) + 1),
    show: (i) => el.scrollTo({ top: i * step() }),
    close() {},
  };
}

function csvLine(line) {
  const out = [];
  for (const m of line.matchAll(/(?:^|[,;\t])(?:"((?:[^"]|"")*)"|([^,;\t]*))/g)) out.push(m[1] !== undefined ? m[1].replaceAll('""', '"') : m[2]);
  return out;
}

const cell = (v) => (v === null || v === undefined ? "" : v instanceof Date ? v.toISOString().slice(0, 10) : typeof v === "number" ? String(+v.toFixed(6)) : String(v));
function table(el, sheets) {
  for (const { sheet, data } of sheets) {
    if (sheet) {
      const h = document.createElement("h2");
      h.textContent = sheet;
      el.append(h);
    }
    const t = document.createElement("table");
    for (const row of data.slice(0, 2000)) {
      const tr = t.insertRow();
      for (const v of row.slice(0, 60)) {
        const td = tr.insertCell();
        td.textContent = cell(v);
        td.dir = "auto";
        if (typeof v === "number") td.className = "num";
      }
    }
    el.append(t);
  }
}
