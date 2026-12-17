// Sets the disposable mapQa build's synthetic billing fixture through its shell-only provider.
// Touches only com.bontecou.whereday.mapqa: no real billing, purchase or other package.
// Device: ANDROID_SERIAL when set, otherwise the single attached adb device (refuses to guess between several).
import {execFileSync} from "node:child_process";
import {existsSync} from "node:fs";
import {homedir} from "node:os";
import {join} from "node:path";

const STATES = new Set(["renewing-yearly", "lifetime", "lifetime-renewing", "checking", "pending", "unverified", "lapsed", "none", "clear"]);
const sdkAdb = join(process.env.ANDROID_HOME ?? join(homedir(), "Library/Android/sdk"), "platform-tools/adb");
const adb = existsSync(sdkAdb) ? sdkAdb : "adb";

const QA_PACKAGE = "com.bontecou.whereday.mapqa";

function shell(id, ...args) {
  return execFileSync(adb, ["-s", id, "shell", ...args], {encoding: "utf8"}).trim();
}

// Devices with the QA package, counted once each: a phone on USB and on Wi-Fi adb is two adb entries for one device.
function serial() {
  if (process.env.ANDROID_SERIAL) return process.env.ANDROID_SERIAL;
  const attached = execFileSync(adb, ["devices"], {encoding: "utf8"}).split("\n").slice(1)
    .map((line) => line.trim().split(/\s+/)).filter(([id, state]) => id && state === "device").map(([id]) => id);
  const devices = new Map();
  for (const id of attached) {
    if (!shell(id, "pm", "list", "packages", QA_PACKAGE).split("\n").some((line) => line.trim() === `package:${QA_PACKAGE}`)) continue;
    const hardware = shell(id, "getprop", "ro.serialno") || id;
    if (!devices.has(hardware)) devices.set(hardware, id);
  }
  if (devices.size !== 1) throw new Error(`Set ANDROID_SERIAL: ${devices.size} devices with ${QA_PACKAGE} attached`);
  return [...devices.values()][0];
}

export function setFixture(state) {
  if (!STATES.has(state)) throw new Error(`Unknown fixture state ${state}`);
  const args = ["-s", serial(), "shell", "content", "call", "--uri", `content://${QA_PACKAGE}.subscriptionpreview`, "--method"];
  const out = execFileSync(adb, state === "clear" ? [...args, "clear"] : [...args, "set", "--arg", state], {encoding: "utf8"});
  if (!out.includes(`presentation=${state}`)) throw new Error(`Provider did not confirm ${state}: ${out.trim()}`);
  console.log(`mapQa billing fixture: ${state}`);
}
