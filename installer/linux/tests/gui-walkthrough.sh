#!/usr/bin/env bash
# The first install with the REAL windows (zenity, under Xvfb), driven by the keyboard as a person would,
# with the simulated adb; a screenshot of each window goes to $OUTDIR. Run with: xvfb-run -a bash gui-walkthrough.sh
# Created By Shane BlackbuRn
I="$(cd "$(dirname "$0")/.." && pwd)"; OUTDIR="${OUTDIR:-/tmp/gui}"; mkdir -p "$OUTDIR"
export FA=$OUTDIR/fa HOME=$OUTDIR/home RBSB_ADB=$I/tests/fake-adb RBSB_AVAHI=$I/tests/fake-avahi RBSB_MY_IP=192.168.1.20 RBSB_PORT_OPEN=yes
rm -rf $FA $HOME; mkdir -p $FA/dev $FA/state $FA/pkgs $HOME/Downloads; : > $FA/calls
echo 192.168.1.50:40001 > $FA/watch_addr; echo 192.168.1.50:37000 > $FA/pair_addr; echo "watch SM-R950 34" > $FA/watch_spec
head -c 4096 /dev/urandom > $HOME/Downloads/rbsb-weather-watch_0.1.0-dev_debug.apk; (cd $HOME/Downloads && sha256sum *.apk > SHA256SUMS)
bash $I/rbsb-watch-installer &
P=$!
snap() { sleep 2.5; import -window root "$OUTDIR/$1.png"; }
key() { xdotool key --clearmodifiers "$@"; }
# Wait (up to 30 s) for the first window before pressing anything: twice in CI (runs 48205065358
# and 48219941846) the menu took longer than the fixed pause to open, the first Return went nowhere
# and every later key landed one window early (calls stopped at "devices").
for _ in $(seq 1 150); do xdotool search --onlyvisible --class zenity >/dev/null 2>&1 && break; sleep 0.2; done
snap 1-menu; key Return
sleep 2; snap 3-watch-steps; key Return
snap 4-address; xdotool type --delay 30 "192.168.1.50:40001"; key Return
sleep 3; snap 5-pair-intro; key Return
snap 6-pair-address; key ctrl+a; xdotool type --delay 30 "192.168.1.50:37000"; key Return; sleep 1; snap 6b-pair-code; xdotool type --delay 30 "123456"; key Return
sleep 4; snap 7-install-confirm; key Return
sleep 4; snap 8-done; key Return
sleep 1; snap 9-menu-again; kill $P 2>/dev/null

sleep 2
if [ -f "$FA/pkgs/192.168.1.50:40001/io.github.shanebl030glitch.rbsbweather.dev" ] && grep -q "am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n" "$FA/calls"; then echo "GUI WALKTHROUGH: PASSED (paired, installed, opened)"; else echo "GUI WALKTHROUGH: FAILED"; cat "$FA/calls"; exit 1; fi
