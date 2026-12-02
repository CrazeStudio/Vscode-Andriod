#!/usr/bin/env python3
"""Fetch and validate the official VSCodium Linux ARM64 Debian release asset."""
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request

API_URL = "https://api.github.com/repos/VSCodium/vscodium/releases/latest"
ARM64_DEB = re.compile(r"^codium_[A-Za-z0-9.+~-]+_arm64\.deb$")
SHA256 = re.compile(r"^[a-fA-F0-9]{64}$")
USER_AGENT = "CrazeStudio-VSCodium-Android"


def request(url):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/vnd.github+json"})
    return urllib.request.urlopen(req, timeout=60)


def checksum_from_sidecar(asset, all_assets):
    sidecar = next((item for item in all_assets if item.get("name") == asset["name"] + ".sha256"), None)
    if sidecar is None:
        raise RuntimeError("Official release metadata has no SHA-256 digest or checksum asset")
    with request(sidecar["browser_download_url"]) as response:
        fields = response.read(4096).decode("ascii", "strict").strip().split()
    if not fields:
        raise RuntimeError("Official VSCodium SHA-256 checksum file is empty")
    value = fields[0]
    if not SHA256.fullmatch(value):
        raise RuntimeError("Official VSCodium SHA-256 checksum file is malformed")
    return value.lower()


def download_verified(asset, expected, destination):
    partial = destination + ".part"
    digest = hashlib.sha256()
    received = 0
    last_percent = 0
    expected_size = asset.get("size")
    try:
        with request(asset["browser_download_url"]) as response, open(partial, "wb") as output:
            while True:
                block = response.read(1024 * 1024)
                if not block:
                    break
                output.write(block)
                digest.update(block)
                received += len(block)
                if expected_size:
                    percent = min(100, received * 100 // int(expected_size))
                    if percent >= last_percent + 10 or percent == 100:
                        last_percent = percent
                        print(f"VSCodium download: {percent}%", flush=True)
        if expected_size is not None and received != int(expected_size):
            raise RuntimeError(f"VSCodium package size mismatch: expected {expected_size}, received {received}")
        if digest.hexdigest() != expected:
            raise RuntimeError("VSCodium package SHA-256 mismatch; package rejected")
        package = subprocess.check_output(["dpkg-deb", "--field", partial, "Package"], text=True).strip()
        architecture = subprocess.check_output(["dpkg-deb", "--field", partial, "Architecture"], text=True).strip()
        if package != "codium" or architecture != "arm64":
            raise RuntimeError(f"Unexpected Debian package identity: {package}/{architecture}")
        os.replace(partial, destination)
    except Exception:
        try:
            os.remove(partial)
        except FileNotFoundError:
            pass
        raise


def main():
    if len(sys.argv) != 2:
        raise RuntimeError("Usage: vscodium-install.py /tmp/codium-arm64.deb")
    destination = os.path.abspath(sys.argv[1])
    if subprocess.check_output(["dpkg", "--print-architecture"], text=True).strip() != "arm64":
        raise RuntimeError("Unsupported Linux architecture: VSCodium ARM64 installation requires dpkg arm64")

    with request(API_URL) as response:
        release = json.load(response)
    if release.get("draft") or release.get("prerelease"):
        raise RuntimeError("Latest VSCodium release is not a stable published release")
    assets = release.get("assets", [])
    packages = [item for item in assets if ARM64_DEB.fullmatch(item.get("name", ""))]
    if len(packages) != 1:
        raise RuntimeError("Latest VSCodium release must contain exactly one ARM64 Debian package")
    asset = packages[0]
    digest_field = asset.get("digest", "")
    if digest_field.startswith("sha256:"):
        expected = digest_field.removeprefix("sha256:").lower()
    else:
        expected = checksum_from_sidecar(asset, assets)
    if not SHA256.fullmatch(expected):
        raise RuntimeError("Official VSCodium release SHA-256 digest is malformed")

    print(f"Downloading official VSCodium {release['tag_name']} ARM64 package")
    download_verified(asset, expected, destination)
    print(f"Verified VSCodium ARM64 package SHA-256: {expected}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, urllib.error.URLError, subprocess.CalledProcessError) as exc:
        print(f"VSCodium download/verification failed: {exc}", file=sys.stderr)
        sys.exit(1)
