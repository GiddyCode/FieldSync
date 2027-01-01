#!/usr/bin/env bash
set -eu
mkdir -p captures
server/build/install/server/bin/server >captures/server.log 2>&1 &
pid=$!
trap 'kill "$pid" || true' EXIT
curl --retry 12 --retry-connrefused --retry-delay 1 -fsS localhost:8080/jobs
./gradlew :androidApp:connectedDebugAndroidTest
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb shell am start -W -n dev.giddy.field/.MainActivity
sleep 6
capture() {
 adb shell uiautomator dump /sdcard/view.xml
 adb exec-out cat /sdcard/view.xml > "captures/$1.xml"
 adb exec-out screencap -p > "captures/$1.png"
}
tap() {
 read -r x y < <(python3 - "$1" "$2" <<'PY'
import re,sys,xml.etree.ElementTree as ET
node=next(e for e in ET.parse('captures/'+sys.argv[1]+'.xml').iter('node') if e.get('text')==sys.argv[2])
a,b,c,d=map(int,re.findall(r'\d+',node.get('bounds')))
print((a+c)//2,(b+d)//2)
PY
)
 adb shell input tap "$x" "$y"
 sleep 2
}
capture home
tap home 'See all'
capture list
tap list 'AC repair'
capture detail
grep -q 'Work status' captures/detail.xml
kill "$pid"
wait "$pid" || true
tap detail 'In progress'
capture saved
grep -q 'Saved on this phone' captures/saved.xml
adb shell am force-stop dev.giddy.field
adb shell am start -W -n dev.giddy.field/.MainActivity
sleep 3
capture restored
grep -q 'Sync pending' captures/restored.xml
server/build/install/server/bin/server >>captures/server.log 2>&1 &
pid=$!
curl --retry 12 --retry-connrefused --retry-delay 1 -fsS localhost:8080/jobs
sleep 16
capture recovered
! grep -q 'Sync pending' captures/recovered.xml || exit 1
curl -fsS localhost:8080/jobs | python3 -c 'import json,sys; j=json.load(sys.stdin); assert len(j)==5 and j[0]["version"]==1 and j[0]["status"]=="In progress"'
