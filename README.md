# CrazeStudio Codium for Android

A native Android app that runs the **official VSCodium Linux ARM64 build** inside Ubuntu using PRoot. It keeps the existing Kotlin app, foreground service, Ubuntu rootfs, Xtigervnc desktop, Openbox, noVNC bridge, and WebView-based phone controls. The VSCodium binary is downloaded at first setup; it is not bundled in the APK.

```text
Android app (Kotlin)
 └─ foreground service ─ proot ─ Ubuntu arm64 rootfs
                                  ├─ Xtigervnc :1 + openbox
                                  ├─ websockify + noVNC → 127.0.0.1:6080/phone.html
                                  └─ codium (official VSCodium ARM64 .deb)
WebView ← phone.html (touch, keyboard, shortcuts, UI scale)
```

## Setup and updates

On first launch, the app downloads the Ubuntu ARM64 base rootfs and verifies it against the SHA-256 sum generated from Ubuntu's `SHA256SUMS`. Extraction checks the essential Ubuntu files rather than treating Android `tar`'s non-zero warning status alone as proof of failure; tar output is included in setup logs. A failed extraction keeps the checksum-verified archive for Retry and removes the partial staging tree. The setup script checks that the guest architecture is `arm64`, resolves the latest stable VSCodium release from the official GitHub Releases API, selects only its ARM64 Debian package, and verifies the package size and SHA-256 digest before passing it to `apt`. The package's Debian identity and architecture are checked as well. Interrupted or invalid downloads are rejected and can be retried from the setup screen.

On an existing installation, the setup version change causes the migration to run automatically. VSCodium is installed and verified before any previously installed Microsoft `code` package is removed. Existing user settings remain in `/root/.vscode-data`, and extensions remain in `/root/.vscode/extensions`; both paths persist in the app's bound home directory across restarts. The VNC desktop starts with a resolution matched to the phone's current orientation (capped to limit resource use), and noVNC can resize the session after rotation; the WebView also reapplies its pixel-aware viewport on resize.

VSCodium is configured to use the Open VSX registry. It is independent of Microsoft's Visual Studio Marketplace. Some extensions are missing from Open VSX, and certain Microsoft extensions or services may be unavailable or incompatible because they require Microsoft-specific licensing, APIs, authentication, or proprietary services. See [VSCodium's extension compatibility notes](https://github.com/VSCodium/vscodium/blob/master/docs/extensions-compatibility.md) before relying on a particular extension.

## Build the APK

With Java 17, Android SDK 34, Gradle 8.9, and `patchelf` available, run:

```bash
bash scripts/fetch-proot.sh
bash scripts/resolve-rootfs.sh
gradle assembleDebug --no-daemon
```

The GitHub Actions workflow performs these preparation steps, builds the debug APK, and uploads it as the `vscode-android-debug` artifact.

## Phone tips

- Portrait and landscape are supported; the VNC desktop starts in the current orientation and adapts when the phone rotates. Landscape with a Bluetooth keyboard remains the most comfortable setup for long coding sessions.
- The bottom toolbar includes Esc, Tab, Ctrl, Alt, Shift, arrows, and common editor shortcuts. Use **Hide bar** in the toolbar's More sheet to reclaim screen height; tap the floating arrow to restore it.
- Use the toolbar's **Open Folder** action (`Ctrl+K`, then `Ctrl+O`) to open a project.
- Shared phone storage is mounted at `/sdcard` inside Ubuntu. Grant Android storage access to use it.
- The interface-size and quality controls restart VSCodium. Logs are written to the app's `server.log` file.

## Licenses and notes

VSCodium's project is MIT-licensed. Ubuntu packages and other third-party components retain their own licenses and notices; the installed rootfs keeps package copyright notices under `/usr/share/doc`. Extensions are separately licensed by their authors. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

The app requires arm64 Android 8+ and recommends at least 4 GB RAM and about 2.5 GB free storage. PRoot is slower than native Linux for syscall-heavy work such as large dependency installs.
