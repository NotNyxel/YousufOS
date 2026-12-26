import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import process from "node:process";
import fs from "node:fs";

const pkg = JSON.parse(fs.readFileSync(new URL("./package.json", import.meta.url), "utf8"));

const host = process.env.TAURI_DEV_HOST;

// The Android TV build carries 1080p copies of the wallpapers (made with
// scripts/tv-wallpapers.py): the TV draws the interface at 1080p.
const tv = process.env.TAURI_ENV_PLATFORM === "android";
const tvWallpapers = {
  name: "tv-wallpapers",
  enforce: "pre",
  transform: (code, id) => (tv && id.endsWith("/src/lib/wallpapers.js") ? code.replace("../assets/wallpapers/", "../assets/wallpapers-tv/") : null),
};

// Falcon Mode asks what a button looks like highlighted without highlighting it
// (class "fz"), and there the page's own focus isn't to be seen at all.
const falconFocus = {
  name: "falcon-focus",
  enforce: "post",
  generateBundle(_, bundle) {
    for (const f of Object.values(bundle)) if (f.type === "asset" && f.fileName.endsWith(".css")) f.source = String(f.source).replace(/:focus(?![-\w])/g, ":is(:where(html:not(.falcon) *):focus,.fz)").replace(/\[data-reads-rtl\]/g, ":dir(rtl)");
  },
};

export default defineConfig({
  plugins: [tvWallpapers, react(), tailwindcss(), falconFocus],
  define: { __APP_VERSION__: JSON.stringify(pkg.version) },
  // Tauri expects a fixed port and wants to see Rust errors.
  clearScreen: false,
  server: {
    port: 1420,
    strictPort: true,
    host: host || "127.0.0.1",
    hmr: host ? { protocol: "ws", host, port: 1421 } : undefined,
    watch: { ignored: ["**/src-tauri/**"] },
  },
  build: {
    target: "es2021",
    chunkSizeWarningLimit: 1500,
  },
});
