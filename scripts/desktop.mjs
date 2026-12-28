// Builds the version without a web engine (desktop/), and puts it where Tauri takes it along.
// node scripts/desktop.mjs
import { execFileSync } from "node:child_process";
import { createHash } from "node:crypto";
import { copyFileSync, existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";

const run = (c, a, o) => execFileSync(c, a, { encoding: "utf8", ...o });
const target = run("rustc", ["-vV"]).match(/^host: (.*)$/m)[1].trim();
const exe = target.includes("windows") ? ".exe" : "";
run("cargo", ["build", "--release", "--locked", "--manifest-path", "desktop/Cargo.toml"], { stdio: "inherit" });
mkdirSync("src-tauri/binaries", { recursive: true });
copyFileSync(`desktop/target/release/yousufos-rust${exe}`, `src-tauri/binaries/yousufos-rust-${target}${exe}`);

// Windows: mpv's library comes along (.github/workflows/parts.yml keeps it); on Linux it's a package.
if (exe) {
  const [tag, sum] = ["mpv-windows-1", "ac63b27c00c601d7d02af9a4197401cf9468da51a14bf7c4ede64f637932a50b"];
  const file = "src-tauri/binaries/libmpv-2.dll";
  const right = () => existsSync(file) && createHash("sha256").update(readFileSync(file)).digest("hex") === sum;
  if (!right()) {
    const r = await fetch(`https://github.com/NotNyxel/YousufOS/releases/download/${tag}/libmpv-2.dll`);
    if (!r.ok) throw new Error(`mpv's library: HTTP ${r.status}`);
    writeFileSync(file, Buffer.from(await r.arrayBuffer()));
    if (!right()) throw new Error("mpv's library isn't the one that was expected");
  }
  copyFileSync(file, "desktop/target/release/libmpv-2.dll");
}
