// Reminders with a time ("Time for your medicine"), shown over whatever is on
// until someone presses OK. Settings -> Reminders.
export const NOTE_TEXTS = ["Time for your medicine", "Drink some water", "Time to eat", "Call your family", "Check your blood pressure", "Read your daily Qur'an"];
export const EVERY_DAY = [0, 1, 2, 3, 4, 5, 6];

const at = (day, time) => {
  const [h, m] = String(time || "08:00").split(":").map(Number);
  const d = new Date(day);
  d.setHours(h, m, 0, 0);
  return d;
};
const isOn = (n, d) => n.on !== false && (n.days || EVERY_DAY).includes(d.getDay());

/** Reminders whose time came in the last minute and a half: [{...note, fire}]. */
export function dueNotes(list = [], now) {
  return list
    .map((n) => ({ ...n, when: at(now, n.time) }))
    .filter((n) => isOn(n, n.when) && now - n.when >= 0 && now - n.when < 90000)
    .map((n) => ({ ...n, fire: `note-${n.id}-${n.when.getTime()}` }));
}

/** The next times (ms), for the TV's alarms. */
export function nextNotes(list = [], now, days = 3) {
  const out = [];
  for (let i = 0; i < days; i++) {
    const day = new Date(now);
    day.setDate(day.getDate() + i);
    for (const n of list) {
      const d = at(day, n.time);
      if (isOn(n, d) && d > now) out.push(d.getTime());
    }
  }
  return [...new Set(out)].sort((a, b) => a - b);
}
