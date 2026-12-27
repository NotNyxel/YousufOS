// Builds the version without a web engine (desktop/), and puts it where Tauri takes it along.
// node scripts/desktop.mjs
import { execFileSync } from "node:child_process";
import { copyFileSync, mkdirSync } from "node:fs";

const run = (c, a, o) => execFileSync(c, a, { encoding: "utf8", ...o });
const target = run("rustc", ["-vV"]).match(/^host: (.*)$/m)[1].trim();
const exe = target.includes("windows") ? ".exe" : "";
run("cargo", ["build", "--release", "--locked", "--manifest-path", "desktop/Cargo.toml"], { stdio: "inherit" });
mkdirSync("src-tauri/binaries", { recursive: true });
copyFileSync(`desktop/target/release/yousufos-rust${exe}`, `src-tauri/binaries/yousufos-rust-${target}${exe}`);
