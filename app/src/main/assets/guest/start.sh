#!/bin/bash
# Starts the VNC display, noVNC web bridge, window manager and VSCodium. Relaunches it if closed.
set -euo pipefail
export DISPLAY=:1 HOME=/root LANG=C.UTF-8 XDG_CONFIG_HOME=/root/.config
# Explicit Open VSX registry endpoints; do not use Microsoft's Visual Studio Marketplace.
export VSCODE_GALLERY_SERVICE_URL=https://open-vsx.org/vscode/gallery
export VSCODE_GALLERY_ITEM_URL=https://open-vsx.org/vscode/item
export VSCODE_GALLERY_EXTENSION_URL_TEMPLATE='https://open-vsx.org/vscode/gallery/{publisher}/{name}/latest'
export VSCODE_GALLERY_RESOURCE_URL_TEMPLATE='https://open-vsx.org/vscode/unpkg/{publisher}/{name}/{version}/{path}'
SCALE="${SCALE:-1.5}"
GEOMETRY="${GEOMETRY:-1280x720}"
if [[ ! "$GEOMETRY" =~ ^[0-9]+x[0-9]+$ ]]; then
  echo "Invalid VNC geometry: $GEOMETRY" >&2
  exit 1
fi

if [ "$(dpkg --print-architecture)" != arm64 ] || ! command -v codium >/dev/null 2>&1; then
  echo 'VSCodium is not installed for ARM64. Return to the app setup screen and retry installation.' >&2
  exit 1
fi

pkill -f Xtigervnc 2>/dev/null || true
pkill -f websockify 2>/dev/null || true
pkill -f openbox 2>/dev/null || true
rm -f /tmp/.X1-lock /tmp/.X11-unix/X1
mkdir -p /tmp/.X11-unix
cp -f /opt/phone.html /usr/share/novnc/phone.html

# Keep current user settings and extensions intact across app restarts and the editor migration.
SET=/root/.vscode-data/User/settings.json
if [ ! -f "$SET" ]; then
  mkdir -p "$(dirname "$SET")"
  cat > "$SET" <<'EOF'
{
  "window.menuBarVisibility": "compact",
  "window.titleBarStyle": "custom",
  "editor.minimap.enabled": false,
  "editor.smoothScrolling": false,
  "workbench.list.smoothScrolling": false,
  "terminal.integrated.smoothScrolling": false,
  "editor.cursorSmoothCaretAnimation": "off",
  "workbench.reduceMotion": "on",
  "workbench.startupEditor": "none",
  "telemetry.telemetryLevel": "off",
  "update.mode": "none",
  "extensions.autoUpdate": true
}
EOF
fi
# The previous wrapper default disabled extension updates; migrate only that exact setting.
sed -i 's/"extensions.autoUpdate"[[:space:]]*:[[:space:]]*false/"extensions.autoUpdate": true/' "$SET"

Xtigervnc :1 -geometry "$GEOMETRY" -depth 24 -SecurityTypes None -localhost yes -rfbport 5901 -AlwaysShared -ac >/tmp/vnc.log 2>&1 &
for i in $(seq 1 40); do [ -S /tmp/.X11-unix/X1 ] && break; sleep 0.5; done

websockify --web /usr/share/novnc 6080 127.0.0.1:5901 >/tmp/ws.log 2>&1 &

# Clipboard sync between VSCodium and the Android clipboard (best effort).
if command -v vncconfig >/dev/null 2>&1; then vncconfig -nowin >/tmp/vncconfig.log 2>&1 & fi

dbus-uuidgen --ensure 2>/dev/null || true
eval "$(dbus-launch --sh-syntax)"
openbox >/tmp/openbox.log 2>&1 &

while true; do
  codium --no-sandbox --disable-gpu --disable-dev-shm-usage --password-store=basic \
    --force-device-scale-factor="$SCALE" \
    --user-data-dir=/root/.vscode-data \
    --extensions-dir=/root/.vscode/extensions \
    /root
  sleep 2
done
