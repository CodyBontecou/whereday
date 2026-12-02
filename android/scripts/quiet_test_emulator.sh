#!/usr/bin/env bash
# Keeps system "isn't responding" dialogs off a test emulator before instrumentation starts.
# A slow 2-core emulator often has the Pixel Launcher stall during first boot. Its dialog then takes
# window focus from every test that follows (RootViewWithoutFocusException / aerr_close in diagnostics).
set -u
serial_args=()
if [ -n "${ANDROID_SERIAL:-}" ]; then serial_args=(-s "$ANDROID_SERIAL"); fi
run() { adb "${serial_args[@]}" shell "$@"; }

# Hidden error dialogs make Android close the stalled process instead of asking.
run settings put global hide_error_dialogs 1
# The system reads that setting only on a configuration change, so cause one and restore the default.
run settings put system font_scale 1.05
sleep 1
run settings put system font_scale 1.0
run svc power stayon true
run input keyevent KEYCODE_WAKEUP
run wm dismiss-keyguard

# A dialog raised before the setting applied stays up, so close each one that is showing.
for attempt in 1 2 3 4 5; do
  run uiautomator dump /sdcard/quiet-emulator.xml >/dev/null 2>&1 || true
  bounds=$(run cat /sdcard/quiet-emulator.xml 2>/dev/null | tr '>' '\n' | grep -E 'resource-id="android:id/aerr_close"' | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | head -1)
  if [ -z "$bounds" ]; then
    echo "No system error dialog is showing."
    break
  fi
  read -r x1 y1 x2 y2 <<<"$(echo "$bounds" | grep -oE '[0-9]+' | tr '\n' ' ')"
  echo "Closing a system error dialog (attempt $attempt)."
  run input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
  sleep 3
done
run rm -f /sdcard/quiet-emulator.xml
exit 0
