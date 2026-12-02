#!/usr/bin/env bash
# Finds the current Ubuntu 24.04 arm64 base rootfs and writes its URL into the app assets.
set -euo pipefail
base=https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release
f=$(curl -fsSL "$base/SHA256SUMS" | awk '{print $2}' | tr -d '*' | grep 'base-arm64.tar.gz$' | head -n1)
if [ -z "$f" ]; then echo 'Ubuntu base arm64 rootfs not found'; exit 1; fi
mkdir -p app/src/main/assets
echo "$base/$f" > app/src/main/assets/rootfs_url.txt
cat app/src/main/assets/rootfs_url.txt
