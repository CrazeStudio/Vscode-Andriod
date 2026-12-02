#!/bin/bash
# Fast web mode: VS Code in the browser (code-server). Rendered natively by the phone's WebView, so it is quick and fits any screen.
export HOME=/root LANG=C.UTF-8

U=/root/.local/share/code-server/User
if [ ! -f /root/.local/share/code-server/.perf1 ]; then
  mkdir -p "$U"
  [ -f "$U/settings.json" ] && cp "$U/settings.json" "$U/settings.json.bak"
  cp /opt/settings.json "$U/settings.json"
  touch /root/.local/share/code-server/.perf1
fi

while true; do
  code-server --bind-addr 127.0.0.1:8081 --auth none --disable-telemetry --disable-update-check --disable-workspace-trust /root
  sleep 2
done
