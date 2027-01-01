#!/usr/bin/env bash
set -euo pipefail
# Only run on a disposable macOS runner with a fresh simulator.
test "${GITHUB_ACTIONS:-}" = true
export HOMEBREW_NO_AUTO_UPDATE=1
export HOMEBREW_NO_INSTALL_CLEANUP=1
pg=$(ls -d "$(brew --prefix)"/opt/postgresql@* 2>/dev/null | head -1 || true)
if [ -z "$pg" ]; then
 brew install postgresql@16
 pg=$(brew --prefix postgresql@16)
fi
export PATH="$pg/bin:$PATH"
export DB_PASSWORD="$(openssl rand -hex 20)"
echo "::add-mask::$DB_PASSWORD"
initdb -D "$RUNNER_TEMP/pg" -U postgres --auth-local=trust --auth-host=scram-sha-256 --pwfile=<(echo "$DB_PASSWORD")
pg_ctl -D "$RUNNER_TEMP/pg" -o '-p 55432 -h 127.0.0.1' -l "$RUNNER_TEMP/postgres.log" start
export DB_URL=jdbc:postgresql://127.0.0.1:55432/postgres
start_api(){
 server/build/install/server/bin/server >"$RUNNER_TEMP/service.log" 2>&1 &
 pid=$!
 curl -fsS --retry 15 --retry-connrefused --retry-delay 1 localhost:8080/jobs
}
start_api
device=$(xcrun simctl list devices available -j | python3 -c 'import json,sys;print(next(d["udid"] for devices in json.load(sys.stdin)["devices"].values() for d in devices if d["name"]=="iPhone 16"))')
xcrun simctl bootstatus "$device" -b
opts=(-project iosApp/FieldSync.xcodeproj -scheme FieldSync -destination "platform=iOS Simulator,id=$device" -derivedDataPath "$RUNNER_TEMP/build" -parallel-testing-enabled NO CODE_SIGNING_ALLOWED=NO SWIFT_ACTIVE_COMPILATION_CONDITIONS=RECOVERY)
xcodebuild build-for-testing "${opts[@]}"
xcrun simctl install "$device" "$RUNNER_TEMP/build/Build/Products/Debug-iphonesimulator/FieldSync.app"
launch(){
 xcrun simctl launch "$device" dev.giddy.field
 sleep 12
}
launch
mkdir -p captures
xcrun simctl io "$device" screenshot captures/ios-home.png
kill "$pid"
wait "$pid" || true
xcrun simctl terminate "$device" dev.giddy.field
xcodebuild test-without-building "${opts[@]}" -only-testing:FieldSyncTests/FieldSyncTests/testOfflineRestart
start_api
launch
xcrun simctl io "$device" screenshot captures/ios-reconnected.png
curl -fsS localhost:8080/jobs | python3 -c 'import json,sys; j=json.load(sys.stdin); assert len(j)==5 and j[0]["version"]==1 and j[0]["status"]=="In progress"'
