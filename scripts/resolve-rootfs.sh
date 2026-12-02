#!/usr/bin/env bash
# Finds the current Ubuntu 24.04 arm64 base rootfs and writes its URL into the app assets.
set -euo pipefail
base=https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release
entry=$(curl -fsSL "$base/SHA256SUMS" | awk '$2 ~ /base-arm64\.tar\.gz$/ { file=$2; sub(/^\*/, "", file); sha=$1 } END { if (file != "") print sha, file }')
if [ -z "$entry" ]; then echo 'Ubuntu base arm64 rootfs checksum not found'; exit 1; fi
read -r sha f <<< "$entry"
if ! [[ "$sha" =~ ^[a-fA-F0-9]{64}$ && "$f" =~ ^[A-Za-z0-9._/-]*base-arm64\.tar\.gz$ ]]; then
  echo 'Invalid Ubuntu base arm64 checksum metadata'; exit 1
fi
mkdir -p app/src/main/assets
echo "$base/$f" > app/src/main/assets/rootfs_url.txt
echo "$sha" > app/src/main/assets/rootfs_sha256.txt
cat app/src/main/assets/rootfs_url.txt
cat app/src/main/assets/rootfs_sha256.txt
