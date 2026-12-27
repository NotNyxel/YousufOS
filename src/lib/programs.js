/** How much of a programme is over, in percent (a sliver at least; 0: not known). */
export const share = (p) => (p?.end > p?.start ? Math.max(3, Math.min(100, ((Date.now() - p.start) / (p.end - p.start)) * 100)) : 0);
