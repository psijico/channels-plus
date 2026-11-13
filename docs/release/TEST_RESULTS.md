# Test results: 2.0.1

Released build: `main` at 4b547b5 (tag `v2.0.1`). Date: 2026-11-12. The rc.1 results further down still apply to everything 2.0.1 didn't change.

## Released artifact

| | |
|---|---|
| File | `ChannelsPlus-2.0.1.apk` (1,855,332 bytes) |
| SHA-256 | `53c15646aeb61de72fdd707ac1f791b9d730b753aae6261374061bb368ea2f35` |
| Package / version | `com.stremiochannelsplus.tv`, versionCode 202, versionName 2.0.1, minSdk 26, targetSdk 37 |
| Signature | `apksigner verify`: v2 scheme; certificate SHA-256 `70a48ad0d02e8fbe9aeb4f6714279d9a76a5a3b540928014378d164c828e9a3c` (the 1.x key) |
| Personal build (not published) | `ChannelsPlus-2.0.1-personal.apk`, versionName 2.0.1-personal, same versionCode and certificate, SHA-256 `65a2656ad6b86daa493874dfe0ba9cdc28070ccc49ca0636c5e5c0b6a9c14a46` |

## Automated

| Check | Result |
|---|---|
| `clean testDebugUnitTest assembleRelease` on `main` | PASS: 105 tests, 0 failures, 0 errors |
| Android Lint (debug) | PASS: 0 errors |
| Public release dex has no Sports client host (`highfly`) | PASS |
| Secrets in git history and tree (real key and password values) | PASS: none found |
| Codex reviews | 001acf0-era fixes reviewed by Claude; b770624 + 402e492 changes requested, 036e60b approved (round 3b) |

## Live deploy

| Check | Result |
|---|---|
| Update Worker `version.json` | PASS: versionCode 202, versionName 2.0.1, APK under `/releases/` |
| APK download from the Worker | PASS: HTTP 200, 1,855,332 bytes, SHA-256 matches the manifest |
| GitHub | `main` pushed, tag `v2.0.1`, release with the APK (not a pre-release) |

## Emulator (emulator-5554, Android TV 14 / API 34, Projectivy 4.73)

Signed release builds of 2.0.1 during development; the final code matches 036e60b plus docs.

| Check | Result |
|---|---|
| Fresh install, keys typed on the TV, welcome screen | PASS (rc.1, owner session) |
| Add to home screen with 16 new service rows | PASS: rows publish; with U1 the button shows progress (owner retested) |
| First full setup, 27 rows, original waits (rc.1, owner run) | 14 min 6 s: publish 13 s, turn on 3 min 44 s, arrange 10 min 9 s |
| Full setup after Projectivy lost its settings (2.0.1, rows still in relative order) | PASS: 4 min 56 s, 27 rows on, 3 moves |
| Update now with nothing changed, first-row check | PASS: 25 s including publish |
| Rows pushed below Projectivy's own rows, then Update now | PASS: detected, 162 moves in 8 min, final order Continue Watching, the 27 rows, Projectivy's rows |
| Update now with nothing changed, full row walk (036e60b) | PASS: 61 s including publish; plan "turn on 0 of 27, arrange from 27" |
| Faster-wait experiment | FAIL, removed: Projectivy left with Continue Watching and all rows hidden and a stray category; restored with the owner's approval (RELEASE_AUDIT.md) |

## Not verified

| Item | Why |
|---|---|
| Over-the-air update beta.1 to 2.0.1 on a real device | Deployed; the onn (beta.1) is the first real device to take it. Agents don't touch the onn |
| Personal build on the onn and its own feed | Personal APK awaits a manual adb install; `/personal/version.json` isn't deployed |
| A row moved or hidden in Projectivy below the first row | Covered by `SetupMemoryTest` reconcile tests; not reproduced on the emulator to avoid changing the owner's Projectivy setup again |
| Manual Projectivy steps on screen | Shown while Home screen setup is off; not checked step by step on screen by an agent |
| Phone setup from a real phone | The emulator's address isn't reachable from a phone; covered by socket-level unit tests |
| Opening a content card into a Stremio detail page | Not done by agents (house rule); the detail-link code is unchanged since beta.1 |
| Android 8-12 devices | No hardware or emulator image tested |

# Test results: 2.0.0-rc.1 (not deployed)

Build: `fix/rc` at b551a11. Date: 2026-11-11. Unit tests: 90 run, 0 failures. Emulator runs used the build at 8ca7ec8.

## Automated

| Check | Result | Who |
|---|---|---|
| Clean build (`clean testDebugUnitTest lintDebug assembleRelease`) | PASS | Claude |
| Unit tests, public build | PASS: 89 run, 0 failures | Claude, Codex |
| Unit tests, personal build (`-Pchannelsplus.personal=true`) | PASS: 89 run, 0 failures | Claude, Codex |
| Android Lint (debug) | PASS: 0 errors, 53 warnings | Claude |
| Release dex has no Sports client hosts | PASS | Claude, Codex (independent) |
| Merged manifest and exported components reviewed | PASS (see SECURITY_REPORT.md) | Claude, Codex |
| Resolved dependency advisories (138 components, OSV/GHSA) | PASS: 0 matches | Codex |

## Emulator

| Check | Result |
|---|---|
| Install rc.1 over beta.1 with adb | PASS: rows and settings kept |
| No Sports in welcome, Add rows, API keys, About | PASS |
| Add rows: no jitter on left/right | PASS |
| Enter TMDB and MDBList keys on the TV | PASS |
| Update now publishes | PASS: Search + 4 rows x 30 cards, metadata on 120 programs |
| Turn on Home screen setup through the UI | PASS |
| Restricted-settings hint shown only while the service is off | PASS |
| Projectivy setup turns rows on | PASS: 5 rows |
| Card launch: blank title opens nothing; unknown type opens Stremio search | PASS (`am start`) |
| About > Check for updates against the live feed | PASS: "up to date" |
| Uninstall and fresh install | PASS |
