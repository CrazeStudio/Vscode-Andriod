#!/bin/bash
# Setup / update inside the Ubuntu arm64 rootfs (runs under proot). Safe to run again.
set -e
export DEBIAN_FRONTEND=noninteractive HOME=/root LANG=C.UTF-8

echo 'APT::Sandbox::User "root";' > /etc/apt/apt.conf.d/99android
echo 'Acquire::Retries "3";' >> /etc/apt/apt.conf.d/99android
echo 'Dpkg::Options { "--force-unsafe-io"; };' >> /etc/apt/apt.conf.d/99android
echo '#!/bin/sh' > /usr/sbin/policy-rc.d
echo 'exit 101' >> /usr/sbin/policy-rc.d
chmod +x /usr/sbin/policy-rc.d

echo '== apt update'
apt-get update

echo '== base packages'
apt-get install -y --no-install-recommends ca-certificates wget curl procps dbus-x11 tigervnc-standalone-server novnc websockify openbox x11-xkb-utils xkb-data fonts-dejavu-core fonts-noto-color-emoji git openssh-client nano
apt-get install -y --no-install-recommends tigervnc-tools || echo 'tigervnc-tools not available (clipboard sync may be limited)'

echo '== VS Code (official linux-arm64 .deb)'
if [ ! -x /usr/share/code/code ]; then
  wget -nv -O /tmp/code.deb 'https://update.code.visualstudio.com/latest/linux-deb-arm64/stable'
  echo 'code code/add-microsoft-repo boolean false' | debconf-set-selections || true
  apt-get install -y /tmp/code.deb
  rm -f /tmp/code.deb
fi

mkdir -p /root/.config/openbox
cp /opt/rc.xml /root/.config/openbox/rc.xml
echo 2 > /opt/.vscode_ready
echo '== setup complete'
