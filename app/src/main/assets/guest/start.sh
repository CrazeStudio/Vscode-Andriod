#!/bin/bash
# Starts the VNC display, noVNC web bridge, window manager and VS Code. Relaunches VS Code if it is closed.
export DISPLAY=:1 HOME=/root LANG=C.UTF-8
SCALE="${SCALE:-1.5}"

pkill -f Xtigervnc 2>/dev/null || true
pkill -f websockify 2>/dev/null || true
pkill -f openbox 2>/dev/null || true
rm -f /tmp/.X1-lock /tmp/.X11-unix/X1
mkdir -p /tmp/.X11-unix
cp -f /opt/phone.html /usr/share/novnc/phone.html

# Phone-friendly default settings (written once, edit freely afterwards)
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
  "extensions.autoUpdate": false
}
EOF
fi

Xtigervnc :1 -geometry 1280x720 -depth 24 -SecurityTypes None -localhost yes -rfbport 5901 -AlwaysShared -ac >/tmp/vnc.log 2>&1 &
for i in $(seq 1 40); do [ -S /tmp/.X11-unix/X1 ] && break; sleep 0.5; done

websockify --web /usr/share/novnc 6080 127.0.0.1:5901 >/tmp/ws.log 2>&1 &

# clipboard sync between VS Code and the Android clipboard (best effort)
if command -v vncconfig >/dev/null 2>&1; then vncconfig -nowin >/tmp/vncconfig.log 2>&1 & fi

dbus-uuidgen --ensure 2>/dev/null || true
eval "$(dbus-launch --sh-syntax)"
openbox >/tmp/openbox.log 2>&1 &

while true; do
  /usr/share/code/code --no-sandbox --disable-gpu --disable-dev-shm-usage --password-store=basic \
    --force-device-scale-factor="$SCALE" --user-data-dir=/root/.vscode-data /root
  sleep 2
done
