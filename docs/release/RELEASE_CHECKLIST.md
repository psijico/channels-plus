# Release checklist: 2.0.1, 2.0.2

**2.0.2** (versionCode 203) was released on 2026-11-12 on the owner's "push an ota for the personal and public builds as 2.0.2": a layout fix for clipping with a larger system text size. All gates below were re-run for 645c308 (105 tests, lint, signature, public dex without Sports, history secrets scan, Codex APPROVE). Public and personal feeds both serve 203, verified after download; tag `v2.0.2` and GitHub release with the public APK. Details in TEST_RESULTS.md.

2.0.1 (versionCode 202) was released on 2026-11-12 on the owner's "push the update". 2.0.0-rc.1 (201) was never deployed; 2.0.1 replaces it and goes straight to beta.1 devices.

## Gates

| Gate | Status |
|---|---|
| No unresolved CRITICAL vulnerabilities | PASS (none found) |
| No unresolved HIGH defects in core functionality | PASS (R1 fixed; R2 is Android's restriction, mitigated by the in-app hint, docs and the manual path) |
| Clean release build from `main` | PASS (`clean testDebugUnitTest assembleRelease`) |
| Automated tests | PASS (105/105) |
| APK signature and integrity | PASS (v2 signature, 1.x certificate, SHA-256 recorded) |
| Public APK has no Sports client | PASS (dex scan, no `highfly`) |
| Permissions and exported components audited | PASS (unchanged since rc.1) |
| Installation, onboarding, publishing, Home screen setup | PASS on the emulator (TEST_RESULTS.md) |
| Stremio launching | PARTIAL: search fallback verified; detail links unchanged since beta.1 |
| Untested device behavior documented | PASS (TEST_RESULTS.md, "Not verified") |
| Release notes and known issues | PASS (RELEASE_NOTES.md, README, CHANGELOG) |
| Codex review of every fix commit | PASS (rounds 1-3b; round 3 change request fixed in 036e60b) |

## Done

1. `fix/rc` fast-forwarded into `main` (4b547b5); `main` pushed to the private repo after a clean secrets scan of the whole history.
2. Public build deployed to the update Worker: live `version.json` reports 202 / 2.0.1, and the downloaded APK's SHA-256 matches.
3. Tag `v2.0.1` and a GitHub release (not a pre-release) with the APK, its checksum and these notes.
4. Personal build `ChannelsPlus-2.0.1-personal.apk` (versionName `2.0.1-personal`, same versionCode and key) left in the local `release` folder for a one-time adb install on the onn. Not uploaded anywhere.

## Still open (owner)

1. **onn:** done. The over-the-air update from beta.1 to 2.0.1 worked (owner), then the personal build was installed with adb (owner's one-time permission). Remaining: confirm Sports is back and About > Check for updates says "up to date".
2. **Personal feed:** done. `deploy.ps1 -Personal` writes `public/personal/version.json`; it serves 202 / 2.0.1-personal with `ChannelsPlus-2.0.1-personal.apk`, SHA-256 checked after download.
3. **Faster first setup:** a safer version of the shorter waits (only where the next step waits for one specific screen change) if first-time setup speed matters.

## Not to do

- Don't reuse an APK file name under `/releases/` (cached as immutable for a year).
- Don't push to `tedbigham/StremioChannels`.
- Don't publish a debug build or the personal build to the public feed.
