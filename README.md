# VS Code for Android

Runs VS Code on your phone, inside the app. Nothing to set up by hand.

- **Fast web mode (default):** VS Code in the browser engine (code-server) drawn natively by the phone, so it is quick and fits portrait and landscape. A key bar gives Esc, Tab, Ctrl/Alt/Shift, arrows and common shortcuts.
- **Desktop mode:** the real VS Code desktop app (Linux ARM64) on a VNC display, installed only when you first switch to it.

Under the hood: an Ubuntu arm64 system runs with `proot`; a foreground service keeps VS Code alive.

## Get the app
Open **Releases**, download `VSCode-Android.apk` and install it. Every push to `main` rebuilds it (Actions tab).

The APK is signed with the fixed key in `keystore/`, so new versions install over old ones and keep your downloaded system and projects.

## First launch
Downloads the Ubuntu base and code-server (about 250 MB, ~8 min, about 1.2 GB storage). Use Wi-Fi.

## Tips
- ⋯ in the key bar opens the menu: switch mode, restart, text size, engine, key bar, view log.
- Your files are in `/root` inside VS Code; shared storage is at `/sdcard`.
- If something breaks, menu → **View log** → Copy.

## Notes
- Needs arm64 Android 8+ and 3 GB RAM or more.
- The signing key is public in this repo: fine for personal use, not for store publishing.
