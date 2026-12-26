// The family board: notes, a shopping list and birthdays, written on the TV's
// phone panel by anyone in the family and shown on the home screen.
const id = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 5);
const DAY = 86400e3;
export const EMPTY = { notes: [], shopping: [], birthdays: [] };

const midnight = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate());
/** A birthday's next date. 29 February is kept on 28 February in ordinary years. */
export function nextBirthday({ day, month }, now) {
  const on = (y) => new Date(y, month - 1, month === 2 && day === 29 && new Date(y, 1, 29).getMonth() !== 1 ? 28 : day);
  const d = on(now.getFullYear());
  return d < midnight(now) ? on(now.getFullYear() + 1) : d;
}
/** Soonest first: [{...birthday, in: days, date}]. */
export const birthdays = (list = [], now) => list.map((b) => ({ ...b, date: nextBirthday(b, now) })).map((b) => ({ ...b, in: Math.round((b.date - midnight(now)) / DAY) })).sort((a, b) => a.in - b.in);

export const recentNotes = (list = [], now) => list.filter((n) => now - n.at < 14 * DAY);

/** What a phone may do with it; words(): trims and shortens. onNote: tells the TV. */
export function boardActions({ settings, update, words, person, onNote, did }) {
  const b = { ...EMPTY, ...settings.board };
  const put = (key, fn) => update("board", (old = {}) => ({ ...EMPTY, ...old, [key]: fn(old[key] || []) }));
  const ok = { ok: true };
  return {
    "board.get": () => ({ notes: [...b.notes].reverse(), shopping: b.shopping, birthdays: birthdays(b.birthdays, new Date()).map(({ id: i, name, day, month, in: left }) => ({ id: i, name, day, month, in: left })) }),
    "board.note": ({ text }, who) => {
      const m = words(text);
      if (!m) return { error: "Write a message first." };
      const p = person(who);
      put("notes", (l) => [...l, { id: id(), text: m, by: p.name || "", color: p.color || "", at: Date.now() }].slice(-30));
      onNote(p.name, m);
      did("note", p.name);
      return ok;
    },
    "board.noteDelete": ({ id: i }) => (put("notes", (l) => l.filter((x) => x.id !== i)), ok),
    // Several at once, one a line or with commas: "milk, eggs".
    "board.item": ({ text }, who) => {
      const items = String(text || "").split(/[\n,،]+/).map((x) => words(x, 60)).filter(Boolean).slice(0, 20);
      if (!items.length) return { error: "Write what to buy first." };
      const by = person(who).name || "";
      put("shopping", (l) => [...l, ...items.filter((x) => !l.some((o) => !o.done && o.text.toLowerCase() === x.toLowerCase())).map((x) => ({ id: id(), text: x, by, done: false }))].slice(-100));
      did("item", by, items.length);
      return ok;
    },
    "board.itemDone": ({ id: i, done }) => (put("shopping", (l) => l.map((x) => (x.id === i ? { ...x, done: !!done } : x))), ok),
    "board.clear": () => (put("shopping", (l) => l.filter((x) => !x.done)), ok),
    "board.birthday": ({ name, day, month }) => {
      const n = words(name, 40);
      if (!n) return { error: "Write a name first." };
      const [d, m] = [+day, +month];
      if (!(m >= 1 && m <= 12 && d >= 1 && d <= new Date(2024, m, 0).getDate())) return { error: "That day doesn't exist." };
      put("birthdays", (l) => [...l, { id: id(), name: n, day: d, month: m }].slice(-60));
      return ok;
    },
    "board.birthdayDelete": ({ id: i }) => (put("birthdays", (l) => l.filter((x) => x.id !== i)), ok),
  };
}
