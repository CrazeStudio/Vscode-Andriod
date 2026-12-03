#!/bin/bash
# Desktop mode: VNC display + noVNC bridge + window manager + the real VS Code. Relaunches VS Code if it is closed.
export DISPLAY=:1 HOME=/root LANG=C.UTF-8
SCALE="${SCALE:-1.5}"

pkill -f Xtigervnc 2>/dev/null || true
pkill -f websockify 2>/dev/null || true
pkill -f openbox 2>/dev/null || true
rm -f /tmp/.X1-lock /tmp/.X11-unix/X1
mkdir -p /tmp/.X11-unix
cp -f /opt/phone.html /usr/share/novnc/phone.html

# Light, phone-friendly settings (applied once; the previous file is kept as settings.json.bak)
SET=/root/.vscode-data/User/settings.json
if [ ! -f /root/.vscode-data/.perf1 ]; then
  mkdir -p "$(dirname "$SET")"
  [ -f "$SET" ] && cp "$SET" "$SET.bak"
  cp /opt/settings.json "$SET"
  touch /root/.vscode-data/.perf1
fi

Xtigervnc :1 -geometry 1280x720 -depth 24 -SecurityTypes None -localhost yes -rfbport 5901 -AlwaysShared -ac >/tmp/vnc.log 2>&1 &
for i in $(seq 1 40); do [ -S /tmp/.X11-unix/X1 ] && break; sleep 0.5; done

websockify --web /usr/share/novnc 6080 127.0.0.1:5901 >/tmp/ws.log 2>&1 &

# clipboard sync between VS Code and the Android clipboard (best effort)
if command -v vncconfig >/dev/null 2>&1; then vncconfig -nowin >/tmp/vncconfig.log 2>&1 & fi

dbus-uuidgen --ensure 2>/dev/null || true
eval "$(dbus-launch --sh-syntax)"
openbox >/tmp/openbox.log 2>&1 &

# Same flags as the first working build; anything fancier made VS Code crash under proot.
while true; do
  echo "[start] launching VS Code (scale $SCALE)"
  /usr/share/code/code --no-sandbox --disable-gpu --disable-dev-shm-usage --password-store=basic \
    --force-device-scale-factor="$SCALE" --user-data-dir=/root/.vscode-data /root
  echo "[start] VS Code exited with code $?"
  sleep 2
done
