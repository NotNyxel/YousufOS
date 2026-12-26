// Ludo's rules, apart from how it looks. A piece is -1 at home base, 0-50 on
// the way round (from its own start), 51-55 on its last stretch, 56 finished.
export const HOME = 56;
export const START = [0, 13, 26, 39];
export const SAFE = [0, 8, 13, 21, 26, 34, 39, 47];
const line = (a, b, f) => Array.from({ length: Math.abs(b - a) + 1 }, (_, i) => f(a + Math.sign(b - a) * i));
/** The 52 squares as [column, row] on a 15 × 15 board, from the first seat's start. */
export const PATH = [
  ...line(1, 5, (x) => [x, 6]), ...line(5, 0, (y) => [6, y]), [7, 0], ...line(0, 5, (y) => [8, y]), ...line(9, 14, (x) => [x, 6]), [14, 7],
  ...line(14, 9, (x) => [x, 8]), ...line(9, 14, (y) => [8, y]), [7, 14], ...line(14, 9, (y) => [6, y]), ...line(5, 0, (x) => [x, 8]), [0, 7], [0, 6],
];
const LAST = [(i) => [1 + i, 7], (i) => [7, 1 + i], (i) => [13 - i, 7], (i) => [7, 13 - i]];
const BASE = [[1.5, 2.5], [10.5, 2.5], [10.5, 11.5], [1.5, 11.5]];
export const squareOf = (seat, p) => (p >= 0 && p <= 50 ? (START[seat] + p) % 52 : null);

/** Where piece n of a seat stands: [column, row]. */
export function placeOf(seat, p, n) {
  if (p < 0) return [BASE[seat][0] + (n % 2) * 2, BASE[seat][1] + Math.floor(n / 2) * 2];
  if (p <= 50) return PATH[squareOf(seat, p)];
  if (p < HOME) return LAST[seat](p - 51);
  return [[6.1, 7], [7, 6.1], [7.9, 7], [7, 7.9]][seat].map((v, i) => v + (n - 1.5) * 0.18 * (i === seat % 2 ? 0 : 1));
}

/** Which of a seat's pieces can move with this die. */
export const movable = (pieces, die) => pieces.map((p, i) => (p === HOME ? -1 : p < 0 ? (die === 6 ? i : -1) : p + die <= HOME ? i : -1)).filter((i) => i >= 0);

/** After the move: {pieces, hit: [[seat, n]], again}. all: seat → pieces. */
export function move(all, seat, n, die) {
  const to = all[seat][n] < 0 ? 0 : all[seat][n] + die;
  const next = { ...all, [seat]: all[seat].map((p, i) => (i === n ? to : p)) };
  const hit = [];
  const sq = squareOf(seat, to);
  if (sq !== null && !SAFE.includes(sq))
    for (const s of Object.keys(all).map(Number)) {
      if (s === seat) continue;
      next[s] = all[s].map((p, i) => {
        if (squareOf(s, p) !== sq) return p;
        hit.push([s, i]);
        return -1;
      });
    }
  return { pieces: next, hit, again: die === 6 || hit.length > 0 || to === HOME };
}

/** What the TV plays for someone who isn't there. */
export function choose(all, seat, options, die) {
  const worth = (n) => {
    const p = all[seat][n];
    const r = move(all, seat, n, die);
    const to = r.pieces[seat][n];
    const sq = squareOf(seat, to);
    return r.hit.length * 60 + (to === HOME ? 50 : 0) + (p < 0 ? 40 : 0) + (sq !== null && SAFE.includes(sq) ? 15 : 0) + to / 10;
  };
  return [...options].sort((a, b) => worth(b) - worth(a))[0];
}
export const progress = (pieces) => pieces.reduce((a, p) => a + p + 1, 0);
