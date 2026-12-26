// The looks YousufOS can wear (Settings -> Appearance -> Layout). Each has its
// own home screen, loaded only when it's the one in use, and one of three ways
// around: a rail at the side, a menu on top, or none (the home screen is the menu).
// falcon: nothing on it scrolls, so Falcon Mode can draw it (lib/falcon.js).
export const LAYOUTS = [
  { id: "classic", label: "Classic", hint: "The original: a big clock, the next prayer and your apps", nav: "side", ticker: true, falcon: true },
  { id: "cinema", label: "Cinema", hint: "Full-screen pictures, a menu on top and your apps in a dock", nav: "top", load: () => import("./Cinema") },
  { id: "discover", label: "Discover", hint: "Rows of channels, apps and news; the top tells you about what you're pointing at", nav: "top", look: "tabs", load: () => import("./Discover") },
  { id: "guide", label: "Guide", hint: "Television first: the channel you watched last, and your own channels with what's on", nav: "side", falcon: true, load: () => import("./Guide") },
  { id: "mosaic", label: "Mosaic", hint: "Everything at once, on big tiles", nav: "side", falcon: true, load: () => import("./Mosaic") },
  { id: "calm", label: "Calm", hint: "The picture, the time and a few words", nav: "none", falcon: true, load: () => import("./Calm") },
];
export const layoutOf = (id) => LAYOUTS.find((l) => l.id === id) || LAYOUTS[0];
