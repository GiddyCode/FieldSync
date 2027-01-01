# FieldSync | Acceptance criteria
Overall status **INCOMPLETE**. Design review, 1 January 2027. Every row is **NOT IMPLEMENTED**. Observed result for each is no source or tests present, no command run. Initial ls -la showed only work/ and outputs/, git status reported no repository. Paths, commands and evidence below are planned. Replace each result with observations and artifact paths after execution.

## Plan
A technician opens assigned work, changes status without signal, then sees acknowledgement or chooses between divergent updates. SwiftUI and Compose observe one KMP repository using Coroutines, SQLDelight and a Ktor REST client with Kotlin Serialization. A Ktor service stores orders (id, assignee, status, version) and operation receipts in PostgreSQL. Local orders retain confirmed version and pending edits (UUID, order, base version, desired status, sequence, state). Commit edit and queue together. Serialize delivery per order, retaining immutable requests across ambiguous failures. Advance subsequent local edits only after a confirmed predecessor. Scope receipt to actor and operation, reject payload reuse, commit receipt and conditional update together. Resolve stale versions explicitly, never by device time.

## Verification setup
Use synthetic assignments for two technicians and a disposable PostgreSQL database. Run a reachable test API, restrict access by identity and keep secrets outside Git. Use device A and B as the same technician, repeat with platforms swapped. Disconnect only A from API, verify requests fail, and restore access without tapping refresh. Reconnect while running or reopen after termination. No guarantee of execution while force-stopped.

Planned command keys (run at repository root)
- S — `./gradlew :shared:allTests` with JVM and iOS simulator test targets
- P — `./gradlew :server:test` against real PostgreSQL
- A — `./gradlew :androidApp:assembleDebug :androidApp:connectedDebugAndroidTest`
- I — `xcodebuild test -project iosApp/FieldSync.xcodeproj -scheme FieldSync -destination 'platform=iOS Simulator,name=iPhone 17 Pro'`

| ID | Requirement and planned source | Automation | Manual check and evidence to retain | Status |
|---|---|---|---|---|
|01|SwiftUI calls shared domain and sync, iosApp/|I native integration|Trace status tap into shared repository and reconnect worker. Save XCTest log and call sites.|NOT IMPLEMENTED|
|02|Compose calls same domain and sync, androidApp/|A instrumentation|Repeat 01 on Android. Save instrumentation log and call sites.|NOT IMPLEMENTED|
|03|Only assigned orders appear, shared/ and server/|S P A I assignment filtering|Seed one foreign order. Load online then reopen offline. Compare visible IDs with authorized seed, retain screenshots.|NOT IMPLEMENTED|
|04|Offline status and operation persist atomically, shared/ SQLDelight|S rollback and reopen, A I disk tests|Edit offline, wait for saved label, force-stop and reopen offline. Capture status and same queued UUID before and after.|NOT IMPLEMENTED|
|05|Reconnect drains durable queue, shared/ sync|S retry and ordering, A I network recovery|After 04 restore API. Verify queue empties automatically and B sees final status after reload. Record API log and database rows.|NOT IMPLEMENTED|
|06|Replay cannot duplicate writes, server/ receipts|P concurrent replay and lost response, S stable ID|Drop response after commit, terminate A and relaunch. Capture repeated UUID, one receipt and one version increment in PostgreSQL.|NOT IMPLEMENTED|
|07|Concurrent edits detected, shared/ and server/|P conditional write, S A I conflict state|From Assigned edit A offline to In progress, B online to Completed. Reconnect A. Capture both choices and unchanged server version after rejection. Defer, reopen and verify conflict persists.|NOT IMPLEMENTED|
|08|Explicit resolution, shared/ resolver|S P A I both branches and second race|Repeat 07 per choice. Server choice discards conflicting local intent and refreshes. Local choice submits new UUID against displayed version. Change B again before confirmation to verify renewed conflict. Retain traces and final states.|NOT IMPLEMENTED|
|09|Shared business rules pass, shared/src/commonTest|S status validation, assignment and state transitions|Inspect target reports for executed cases, no failures or skipped required tests. Archive XML.|NOT IMPLEMENTED|
|10|Shared synchronization tests pass, shared/src/commonTest|S persistence, retries, ordering, conflicts and resolution|Inspect executed cases on both targets, archive test counts and XML. Require real persistence and API checks above independently.|NOT IMPLEMENTED|

## Environment and next steps
Xcode 27.0, booted iPhone 17 Pro iOS 26.0 and emulator-5554 observed with device access. Java 17 path and Gradle 8.12 cache present. No gradle or psql on PATH. Verify compatible wrapper and PostgreSQL service before integration. After concept approval build shared persistence and API first, bind both clients, run matrix, record measured timings and gate report, run GitHub Actions and capture real screenshots for portfolio. Defer demo video until supplied.

## Approved Concept 03 additions
11. NOT IMPLEMENTED — shared search by name/site and category intersection. Run S, A and I, search Oak offline under Repairs then Cleaning, capture matching and empty results.
12. NOT IMPLEMENTED — native foreground location, local distance sorting. Run S, A and I with simulated Toronto coordinates then denied permission. Capture nearest order and fallback without distances.
