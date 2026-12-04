#!/usr/bin/env bash
# Builds rbsb-watch-installer_<version>_all.deb (Linux Mint 22 / Ubuntu 24.04 and newer) and its
# SHA256SUMS line, into ./dist. Runs the scenario tests first. Created By Shane BlackbuRn
set -euo pipefail
cd "$(dirname "$0")"
V=$(sed -n 's/^VERSION="\(.*\)"/\1/p' rbsb-watch-installer)
echo "Scenario tests"; bash tests/run-tests.sh | tail -1
R=$(mktemp -d); P="$R/pkg"
install -Dm755 rbsb-watch-installer "$P/usr/bin/rbsb-watch-installer"
install -Dm755 rbsb-watch-diagnose "$P/usr/bin/rbsb-watch-diagnose"
install -d "$P/usr/share/man/man1"; gzip -9n < rbsb-watch-installer.1 > "$P/usr/share/man/man1/rbsb-watch-installer.1.gz"; chmod 644 "$P/usr/share/man/man1/rbsb-watch-installer.1.gz"
gzip -9n < rbsb-watch-diagnose.1 > "$P/usr/share/man/man1/rbsb-watch-diagnose.1.gz"; chmod 644 "$P/usr/share/man/man1/rbsb-watch-diagnose.1.gz"
install -Dm644 rbsb-watch-installer.desktop "$P/usr/share/applications/rbsb-watch-installer.desktop"
for s in 48 128 256; do install -Dm644 "icons/rbsb-watch-installer-$s.png" "$P/usr/share/icons/hicolor/${s}x${s}/apps/rbsb-watch-installer.png"; done
D="$P/usr/share/doc/rbsb-watch-installer"; install -d "$D"
install -m644 INSTALLER_GUIDE.md "$D/INSTALLER_GUIDE.md"
cat > "$D/copyright" <<C
Format: https://www.debian.org/doc/packaging-manuals/copyright-format/1.0/
Upstream-Name: rbsb-watch-installer
Source: https://github.com/shanebl030-glitch/RBSB-Weather-Watch

Files: *
Copyright: 2026 Shane BlackbuRn
License: All rights reserved
 Created By Shane BlackbuRn.
C
printf 'rbsb-watch-installer (%s) noble; urgency=medium\n\n  * See CHANGELOG.md in RBSB-Weather-Watch.\n\n -- Shane BlackbuRn <shanebl030-glitch@users.noreply.github.com>  %s\n' "$V" "$(date -R)" | gzip -9n > "$D/changelog.gz"
install -d "$P/DEBIAN"
SIZE=$(du -sk "$P/usr" | cut -f1)
cat > "$P/DEBIAN/control" <<C
Package: rbsb-watch-installer
Version: $V
Architecture: all
Maintainer: Shane BlackbuRn <shanebl030-glitch@users.noreply.github.com>
Installed-Size: $SIZE
Depends: adb (>= 1:30), zenity, avahi-utils, iproute2, xdg-user-dirs, python3, iputils-ping
Section: utils
Priority: optional
Homepage: https://github.com/shanebl030-glitch/RBSB-Weather-Watch
Description: Installs RBSB-Weather Watch on a Samsung Galaxy Watch
 A graphical tool for Linux Mint that installs, updates or removes
 RBSB-Weather Watch on a Galaxy Watch over Wi-Fi: it finds and pairs with
 the watch, checks the APK's SHA-256, installs it and opens it, with a plain
 explanation for every problem. It never touches a phone.
 .
 Created By Shane BlackbuRn.
C
mkdir -p dist; OUT="dist/rbsb-watch-installer_${V}_all.deb"
fakeroot dpkg-deb --build -Zxz "$P" "$OUT" >/dev/null 2>&1 || dpkg-deb --root-owner-group --build -Zxz "$P" "$OUT" >/dev/null
rm -rf "$R"
(cd dist && sha256sum "$(basename "$OUT")" > "$(basename "$OUT").sha256")
echo "Built $OUT"; cat "$OUT.sha256"
