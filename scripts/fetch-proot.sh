#!/usr/bin/env bash
# Downloads an aarch64 proot + loader and installs them as libproot.so / libproot-loader.so
# (Android only lets apps execute binaries shipped in the native lib dir).
set -euo pipefail
JNI=app/src/main/jniLibs/arm64-v8a
mkdir -p "$JNI"
tmp=$(mktemp -d)
auth=()
if [ -n "${GITHUB_TOKEN:-}" ]; then auth=(-H "Authorization: Bearer $GITHUB_TOKEN"); fi
api=https://api.github.com/repos/green-green-avk/build-proot-android/releases/latest
url=$(curl -fsSL "${auth[@]}" "$api" | jq -r '.assets[].browser_download_url' | grep -i 'aarch64' | head -n1 || true)
if [ -z "$url" ]; then echo 'No aarch64 proot asset found in the release'; exit 1; fi
echo "Downloading $url"
curl -fsSL "$url" -o "$tmp/pkg"
mkdir -p "$tmp/x"
tar -xf "$tmp/pkg" -C "$tmp/x" 2>/dev/null || unzip -q "$tmp/pkg" -d "$tmp/x"
proot=$(find "$tmp/x" -type f -name proot | head -n1)
loader=$(find "$tmp/x" -type f -name 'loader*' ! -name '*32*' | head -n1)
if [ -z "$proot" ] || [ -z "$loader" ]; then echo 'proot or loader not found in archive:'; find "$tmp/x" -type f; exit 1; fi
cp "$proot" "$JNI/libproot.so"
cp "$loader" "$JNI/libproot-loader.so"
chmod 755 "$JNI"/*.so
file "$JNI"/*.so || true
