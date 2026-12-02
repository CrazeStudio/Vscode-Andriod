#!/usr/bin/env bash
# Takes aarch64 proot, its loader and libtalloc from the official Termux package repo and installs them
# as libproot.so / libproot-loader.so / libtalloc.so (Android only runs binaries from the native lib dir).
set -euo pipefail
JNI=app/src/main/jniLibs/arm64-v8a
BASE=https://packages.termux.dev/apt/termux-main
tmp=$(mktemp -d)
mkdir -p "$JNI"

curl -fsSL "$BASE/dists/stable/main/binary-aarch64/Packages" -o "$tmp/Packages"

getdeb() {
  awk -v p="$1" 'BEGIN{RS="";FS="\n"} {n="";f="";for(i=1;i<=NF;i++){if($i~/^Package: /)n=substr($i,10);if($i~/^Filename: /)f=substr($i,11)} if(n==p){print f;exit}}' "$tmp/Packages"
}

for pkg in proot libtalloc; do
  f=$(getdeb "$pkg")
  if [ -z "$f" ]; then echo "Package $pkg not found in Termux repo"; exit 1; fi
  echo "Downloading $pkg: $f"
  curl -fsSL "$BASE/$f" -o "$tmp/$pkg.deb"
  dpkg-deb -x "$tmp/$pkg.deb" "$tmp/$pkg"
done

proot=$(find "$tmp/proot" -type f -name proot | head -n1)
loader=$(find "$tmp/proot" -type f -name loader | head -n1)
talloc=$(find "$tmp/libtalloc" -type f -name 'libtalloc.so*' | head -n1)
if [ -z "$proot" ] || [ -z "$loader" ] || [ -z "$talloc" ]; then
  echo 'Missing files in Termux packages:'; find "$tmp/proot" "$tmp/libtalloc" -type f; exit 1
fi

cp "$proot" "$JNI/libproot.so"
cp "$loader" "$JNI/libproot-loader.so"
cp "$talloc" "$JNI/libtalloc.so"
chmod 755 "$JNI"/*.so

# Re-link so the dynamic linker finds libtalloc.so next to libproot.so instead of the Termux prefix.
patchelf --remove-rpath "$JNI/libproot.so" || true
need=$(patchelf --print-needed "$JNI/libproot.so" | grep talloc || true)
if [ -n "$need" ]; then patchelf --replace-needed "$need" libtalloc.so "$JNI/libproot.so"; fi
patchelf --set-soname libtalloc.so "$JNI/libtalloc.so"

echo '--- libproot.so needs:'
patchelf --print-needed "$JNI/libproot.so"
file "$JNI"/*.so || true
