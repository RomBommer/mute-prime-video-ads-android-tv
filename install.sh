#!/bin/bash
# Installs the app on an Android TV over adb and grants what it needs:
#   notification access (to read Prime Video's play state), READ_LOGS (the video format and picture group
#   from the system log, and which app is on screen), and the overlay permission (the PIN number strip).
# Usage: ./install.sh <tv-address:port>    for example: ./install.sh 192.0.2.10:5555
set -u; cd "$(dirname "$0")"; D=${1:-${TV_ADB:-}}; P=local.tv.addimmer
die(){ echo "STOP: $*"; exit 1; }
[ -n "$D" ] || die "give the TV's adb address, for example: ./install.sh 192.0.2.10:5555"
T=(); command -v timeout >/dev/null && T=(timeout 60); command -v gtimeout >/dev/null && T=(gtimeout 60)   # macOS has no timeout by default
A=("${T[@]}" adb -s "$D")
case "$D" in *:*) "${T[@]}" adb connect "$D" | grep -q connected || die "cannot reach $D";; esac
[ "$("${A[@]}" get-state 2>/dev/null)" = device ] || die "the TV has not allowed this computer yet: accept the prompt on the TV"
[ -f prime-ad-dimmer.apk ] || die "build it first: ./build.sh"
"${A[@]}" install -r prime-ad-dimmer.apk || die "install refused"
"${A[@]}" shell "cmd notification allow_listener $P/$P.Dimmer; pm grant $P android.permission.READ_LOGS; appops set $P SYSTEM_ALERT_WINDOW allow"
"${A[@]}" shell am start -n $P/.Main >/dev/null; sleep 5
"${A[@]}" shell dumpsys notification | grep -A25 "Live notification listeners" | grep -q "$P" || die "the service did not start"
"${A[@]}" shell dumpsys package $P | grep -q "READ_LOGS: granted=true" || echo "WARN: READ_LOGS not granted: ads are muted but not darkened"
echo "INSTALLED. On the TV: Pair with this TV (Sony BRAVIA only, needed for darkening), then Test now."
