# VS Code for Android (real VS Code, no emulation)

Native Kotlin app that runs the **actual VS Code desktop app (Linux ARM64 build)** inside the app. Nothing is emulated: the app unpacks an Ubuntu arm64 rootfs, runs it with `proot`, starts a VNC display (Xtigervnc), and shows it in a WebView through noVNC with a phone toolbar.

```
Android app (Kotlin)
 └─ foreground service ─ proot ─ Ubuntu arm64 rootfs
                                  ├─ Xtigervnc :1 + openbox (maximized windows)
                                  ├─ websockify + noVNC  → 127.0.0.1:6080/phone.html
                                  └─ /usr/share/code/code  (official VS Code ARM64 .deb)
WebView ← phone.html (touch, Esc/Tab/Ctrl/Alt/arrows, shortcuts, UI scale)
```

## Get the APK
Every push to `main` runs the **Build APK** workflow (Actions tab). Download `vscode-android-debug` from the run's artifacts and install it.

## First launch
The app downloads the Ubuntu rootfs and installs VS Code (about 10 to 20 minutes, internet needed, ~2 GB free storage). After that it starts in seconds.

## Phone tips
- Landscape + a Bluetooth keyboard works best; the bottom bar gives Esc, Tab, Ctrl, Alt, Shift, arrows and common VS Code shortcuts.
- `Scale` changes the VS Code UI scale (0.6 to 3.0). Default 1.0.
- Use the phone toolbar's **Open Folder** action (VS Code's `Ctrl+K`, then `Ctrl+O`) to open a project.
- Shared phone storage is mounted inside VS Code at `/sdcard` (grant storage access when Android asks).
- Logs: app files dir `server.log`.

## Notes
- Needs arm64 Android 8+ and 4 GB RAM or more.
- The Marketplace is Microsoft's; the official build's license restricts its use to Microsoft products. Use Open VSX (VSCodium) if you plan to redistribute.
- proot is slower than native on syscall-heavy work (large git or npm installs).
