#!/bin/bash
# Starts the VNC display, noVNC web bridge, window manager and VS Code. Relaunches VS Code if it is closed.
export DISPLAY=:1 HOME=/root LANG=C.UTF-8
SCALE="${SCALE:-1.0}"

pkill -f Xtigervnc 2>/dev/null || true
pkill -f websockify 2>/dev/null || true
pkill -f openbox 2>/dev/null || true
rm -f /tmp/.X1-lock /tmp/.X11-unix/X1
mkdir -p /tmp/.X11-unix
cp -f /opt/phone.html /usr/share/novnc/phone.html

Xtigervnc :1 -geometry 1280x720 -depth 24 -SecurityTypes None -localhost yes -rfbport 5901 -AlwaysShared -ac >/tmp/vnc.log 2>&1 &
for i in $(seq 1 40); do [ -S /tmp/.X11-unix/X1 ] && break; sleep 0.5; done

websockify --web /usr/share/novnc 6080 127.0.0.1:5901 >/tmp/ws.log 2>&1 &

dbus-uuidgen --ensure 2>/dev/null || true
eval "$(dbus-launch --sh-syntax)"
openbox >/tmp/openbox.log 2>&1 &

while true; do
  /usr/share/code/code --no-sandbox --disable-gpu --disable-dev-shm-usage --password-store=basic \
    --force-device-scale-factor="$SCALE" --user-data-dir=/root/.vscode-data /root
  sleep 2
done
