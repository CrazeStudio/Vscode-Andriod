# Third-party notices

CrazeStudio Codium downloads and installs the Linux editor and desktop packages at runtime. These binaries are not bundled in the Android APK. Their licenses remain with their respective projects and packages.

- **VSCodium** — the VSCodium project publishes free/open-source binaries under the MIT License. Project source and license: [VSCodium repository](https://github.com/VSCodium/vscodium) and [LICENSE](https://github.com/VSCodium/vscodium/blob/master/LICENSE).
- **Open VSX** — the extension gallery used by VSCodium. Registry project: [Eclipse Open VSX](https://github.com/eclipse/openvsx). Downloaded extensions retain their own authors' licenses; using Open VSX does not grant rights beyond those licenses.
- **Ubuntu and Linux desktop packages** — the rootfs and packages are obtained from Ubuntu and the configured Ubuntu repositories. Package-specific copyright and license notices are installed under `/usr/share/doc` in the guest filesystem.
- **PRoot** — the Android APK includes the PRoot binary fetched from Termux's ARM64 package repository. Its upstream project is [termux/proot](https://github.com/termux/proot); the GPL version 2 license text is bundled as `app/src/main/assets/guest/PROOT-COPYING` and installed at `/usr/share/doc/proot/copyright` in the guest filesystem.
- **TigerVNC, noVNC, websockify, Openbox, and other runtime dependencies** — these remain separate third-party components with their own licenses. Where installed as Ubuntu packages, their notices are available under `/usr/share/doc/<package>/copyright` in the guest filesystem.

This app configures VSCodium to use Open VSX and does not use Microsoft's Visual Studio Marketplace or redistribute its VSIX files. Some extensions are not available through Open VSX, and extensions that depend on Microsoft-only licensing, services, APIs, or authentication may not work. Consult each extension's license and the [VSCodium compatibility notes](https://github.com/VSCodium/vscodium/blob/master/docs/extensions-compatibility.md).
