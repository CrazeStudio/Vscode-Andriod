#!/bin/bash
# Configure the existing Ubuntu ARM64 rootfs and install official VSCodium. Safe to retry.
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive HOME=/root LANG=C.UTF-8

arch="$(dpkg --print-architecture)"
if [[ "$arch" != "arm64" ]]; then
  echo "ERROR: This app requires the Ubuntu ARM64 rootfs; detected dpkg architecture '$arch'. Refusing to download an editor package."
  exit 1
fi

echo 'APT::Sandbox::User "root";' > /etc/apt/apt.conf.d/99android
echo 'Acquire::Retries "3";' >> /etc/apt/apt.conf.d/99android
echo 'Dpkg::Options { "--force-unsafe-io"; };' >> /etc/apt/apt.conf.d/99android
echo '#!/bin/sh' > /usr/sbin/policy-rc.d
echo 'exit 101' >> /usr/sbin/policy-rc.d
chmod +x /usr/sbin/policy-rc.d

echo '== apt update'
apt-get update

echo '== base packages'
apt-get install -y --no-install-recommends ca-certificates wget curl python3-minimal procps dbus-x11 tigervnc-standalone-server novnc websockify openbox x11-xkb-utils xkb-data fonts-dejavu-core fonts-noto-color-emoji git openssh-client nano
apt-get install -y --no-install-recommends tigervnc-tools || echo 'tigervnc-tools not available (clipboard sync may be limited)'

echo '== VSCodium (official linux-arm64 .deb)'
codium_deb=/tmp/codium-arm64.deb
rm -f "$codium_deb" "$codium_deb.part"
python3 /opt/vscodium-install.py "$codium_deb"
# Let apt resolve dependencies from the Ubuntu repositories after package integrity is verified.
apt-get install -y "$codium_deb"
test "$(dpkg --print-architecture)" = arm64
test "$(dpkg-query -W -f='${Package}' codium)" = codium
command -v codium >/dev/null
setup_user_data="$(mktemp -d /tmp/codium-setup.XXXXXX)"
trap 'rm -rf "$setup_user_data"' EXIT
codium --no-sandbox --user-data-dir="$setup_user_data" --version
rm -rf "$setup_user_data"
trap - EXIT
rm -f "$codium_deb"

# Existing installations may contain Microsoft VS Code. Remove only after Codium is installed and verified.
if dpkg-query -W -f='${Status}' code 2>/dev/null | grep -q 'install ok installed'; then
  apt-get purge -y code
fi

mkdir -p /root/.config/openbox
cp /opt/rc.xml /root/.config/openbox/rc.xml
# Keep the setup marker last so interrupted downloads/installs are retried on next launch.
echo 3 > /opt/.codium_ready
echo '== setup complete'
