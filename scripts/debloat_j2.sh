#!/usr/bin/env bash
# Optional safe ADB debloat helper for an old Galaxy J2 (no root required).
# Review each package before uncommenting.
set -e
echo "Connected devices:"
adb devices
echo "Disabling example unused packages (edit list as needed)..."
for pkg in \
  com.facebook.katana \
  com.facebook.services \
  com.microsoft.skydrive; do
  adb shell pm uninstall --user 0 "$pkg" 2>/dev/null || true
done
echo "Done."
