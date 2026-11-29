// Sets the disposable mapQa build's synthetic billing fixture through its shell-only provider.
// Touches only com.bontecou.whereday.mapqa: no real billing, purchase or other package.
// Device: ANDROID_SERIAL when set, otherwise the single attached adb device (refuses to guess between several).
import {execFileSync} from "node:child_process";
import {existsSync} from "node:fs";
import {homedir} from "node:os";
import {join} from "node:path";

const STATES = new Set(["renewing-yearly", "checking", "pending", "unverified", "lapsed", "none", "clear"]);
const sdkAdb = join(process.env.ANDROID_HOME ?? join(homedir(), "Library/Android/sdk"), "platform-tools/adb");
const adb = existsSync(sdkAdb) ? sdkAdb : "adb";

function serial() {
  if (process.env.ANDROID_SERIAL) return process.env.ANDROID_SERIAL;
  const attached = execFileSync(adb, ["devices"], {encoding: "utf8"}).split("\n").slice(1)
    .map((line) => line.trim().split(/\s+/)).filter(([id, state]) => id && state === "device").map(([id]) => id);
  if (attached.length !== 1) throw new Error(`Set ANDROID_SERIAL: ${attached.length} adb devices attached`);
  return attached[0];
}

export function setFixture(state) {
  if (!STATES.has(state)) throw new Error(`Unknown fixture state ${state}`);
  const args = ["-s", serial(), "shell", "content", "call", "--uri", "content://com.bontecou.whereday.mapqa.subscriptionpreview", "--method"];
  const out = execFileSync(adb, state === "clear" ? [...args, "clear"] : [...args, "set", "--arg", state], {encoding: "utf8"});
  if (!out.includes(`presentation=${state}`)) throw new Error(`Provider did not confirm ${state}: ${out.trim()}`);
  console.log(`mapQa billing fixture: ${state}`);
}
