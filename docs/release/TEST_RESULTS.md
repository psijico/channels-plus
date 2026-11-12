# Test results: 2.0.0-rc.1

Build: `fix/rc` at b551a11 (code); docs committed after. Date: 2026-11-11. Unit tests at b551a11: 90 run, 0 failures. The emulator runs below used the build at 8ca7ec8; b551a11 adds only the manual Projectivy guide on Home screen setup, which has not yet been checked on screen.

## Final artifact

| | |
|---|---|
| File | `ChannelsPlus-2.0.0-rc.1.apk` (1,855,336 bytes) |
| SHA-256 | `187701bf5b1795bee2ea3edc9ec1bba18c1af005774066ea2b34359a72e37d42` |
| Package / version | `com.stremiochannelsplus.tv`, versionCode 201, versionName 2.0.0-rc.1, minSdk 26, targetSdk 37 |
| Signature | `apksigner verify`: Verifies, v2 scheme; certificate SHA-256 `70a48ad0d02e8fbe9aeb4f6714279d9a76a5a3b540928014378d164c828e9a3c` (the 1.x key) |

## Automated

| Check | Result | Who |
|---|---|---|
| Clean build (`clean testDebugUnitTest lintDebug assembleRelease`) | PASS | Claude |
| Unit tests, public build | PASS: 89 run, 0 failures, 0 errors, 0 skipped | Claude, Codex |
| Unit tests, personal build (`-Pchannelsplus.personal=true`) | PASS: 89 run, 0 failures | Claude, Codex |
| Android Lint (debug) | PASS: 0 errors, 53 warnings (style, InlinedApi, the intended exported PosterProvider) | Claude |
| Release build with R8 | PASS | Claude, Codex |
| Release dex has no Sports client hosts (`highfly`) | PASS | Claude, Codex (independent) |
| Merged manifest and exported components reviewed | PASS (see SECURITY_REPORT.md) | Claude, Codex |
| Resolved dependency advisories (138 components, OSV/GHSA) | PASS: 0 matches | Codex |
| Secrets in git history and tree (real key and password values) | PASS: none found | Claude |

Coverage by area: corrupted/oversized API replies (`TmdbCatalogTest`, `ResponseLimitTest`, `RatingsTest`, `SportsCatalogTest`), pairing security (`LocalPairingTest`: tokens, plaintext rejection, AES-GCM vectors, lockout per device and global, dropped connections), update integrity (`UpdateManifestTest`: host/path pinning, checksum, size cap, downgrade, retry rules, personal feed), credentials (`CredentialStoreTest`), card launch input (`CardLaunchTest`).

## Emulator (emulator-5554, Android TV 14 / API 34, Projectivy installed)

All on the signed release build.

| Check | Result |
|---|---|
| Install rc.1 over beta.1 with adb | PASS: rows and settings kept |
| No Sports in welcome, Add rows, API keys, About | PASS (screenshots) |
| Add rows: no jitter on left/right | PASS: tile bounds unchanged across 4 presses |
| Enter TMDB and MDBList keys on the TV (masked field) | PASS: both "Saved" |
| Update now publishes | PASS: Search + 4 rows x 30 cards, metadata on 120 programs |
| Turn on Home screen setup in Accessibility settings (through the UI) | PASS |
| Restricted-settings hint: shown when service off, hidden when on | PASS |
| Projectivy setup turns rows on | PASS: 5 rows, "finished", no failures |
| Rows on the Projectivy home screen with Google TV cards and scores | PASS (screenshot) |
| Card launch: blank title opens nothing; unknown type opens Stremio search | PASS (`am start`) |
| About > Check for updates against the live feed (beta.1, 200) | PASS: "up to date" |
| Final build over the previous rc.1 with saved keys: keys read, publish and setup | PASS |
| Uninstall and fresh install of the final build | PASS: welcome screen, rows removed from Projectivy |

## Not verified

| Item | Why |
|---|---|
| Over-the-air update beta.1 to rc.1 | Needs a Cloudflare deploy (owner approval). The same updater path was verified for 1.0.5 to beta.1 on the emulator and the onn |
| Personal build install and its `/personal/version.json` feed | Feed not deployed yet |
| onn hardware with rc.1 | The onn is off-limits to agents; owner to test |
| Phone setup from a real phone | The emulator's address isn't reachable from a phone; covered by socket-level unit tests |
| Opening a content card into a Stremio detail page | Not done by agents (house rule); the detail-link code is unchanged since beta.1, which the owner used on the onn |
| Restricted settings on a Downloader install of rc.1 | Behavior is Android's; reproduced earlier with beta.1 on the onn and emulator |
| Android 8-12 devices | No hardware or emulator image tested |
