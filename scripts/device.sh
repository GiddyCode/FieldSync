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
# With A stopped at v1, an independent REST writer advances to v2.
adb shell am force-stop dev.giddy.field
curl -fsS -X POST localhost:8080/jobs -d '{"key":"second-device","id":1,"version":1,"status":"Completed"}'
kill "$pid"
wait "$pid" || true
adb shell am start -W -n dev.giddy.field/.MainActivity
sleep 3
capture stale
tap stale 'See all'
capture staleList
tap staleList 'AC repair'
capture staleOrder
tap staleOrder 'Assigned'
server/build/install/server/bin/server >>captures/server.log 2>&1 &
pid=$!
sleep 15
capture conflict
grep -q 'Two updates' captures/conflict.xml
adb shell am force-stop dev.giddy.field
adb shell am start -W -n dev.giddy.field/.MainActivity
sleep 3
capture deferred
tap deferred 'See all'
capture conflictList
grep -q 'Review conflict' captures/conflictList.xml
tap conflictList 'AC repair'
capture choices
tap choices 'On this phone · Assigned'
adb shell input swipe 520 1600 520 800
sleep 1
capture selected
tap selected 'Confirm choice'
sleep 8
curl -fsS localhost:8080/jobs | python3 -c 'import json,sys; j=json.load(sys.stdin); assert j[0]["version"]==3 and j[0]["status"]=="Assigned"'
