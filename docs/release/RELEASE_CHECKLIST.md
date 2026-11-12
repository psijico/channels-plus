# Release checklist: 2.0.0-rc.1

## Gates

| Gate | Status |
|---|---|
| No unresolved CRITICAL vulnerabilities | PASS (none found) |
| No unresolved HIGH defects in core functionality | PASS (R1 fixed; R2 is Android's restriction, mitigated by the in-app hint, docs and a manual path) |
| Clean release build | PASS |
| Automated tests | PASS (89/89 in both build flavors of the flag) |
| APK signature and integrity | PASS (v2 signature, 1.x certificate, SHA-256 recorded) |
| Permissions and exported components audited | PASS |
| Installation, onboarding, channel publishing | PASS on the emulator |
| Stremio launching | PARTIAL: search fallback verified on the emulator for rc.1; detail links unchanged since beta.1 |
| Untested device behavior documented | PASS (TEST_RESULTS.md, "Not verified") |
| Release notes and known issues | PASS (RELEASE_NOTES.md, README, CHANGELOG) |
| Codex review of every fix commit | PASS (round 1: 6 approved, 1 changes requested and addressed; round 2: 5 approved) |

## Owner steps before publishing (need explicit approval)

1. **Test** the fresh rc.1 on the emulator (installed and waiting on the welcome screen).
2. **Personal build first.** Build with `-Pchannelsplus.personal=true` (versionName `2.0.0-rc.1-personal`, same versionCode 201) and publish it to `/version.json` while only the owner's devices are on beta.1, so the onn moves to the personal feed. Or sideload it on the onn directly.
3. **Deploy script:** add a `-Personal` switch to `D:\ChannelsPlus-Updates\deploy.ps1` that writes `public/personal/version.json`. APKs stay under `/releases/` with unique names (`ChannelsPlus-2.0.0-rc.1-personal.apk`).
4. **Public build** to `/version.json`: `ChannelsPlus-2.0.0-rc.1.apk`, versionCode 201, SHA-256 above. Then check the live `version.json` and the APK's SHA-256.
5. **onn:** confirm the over-the-air update and that Sports is still there on the personal build.
6. **GitHub:** merge `fix/rc` into `main`, secrets scan, push `main`, tag `v2.0.0-rc.1`, create a pre-release with the APK, its checksum and RELEASE_NOTES.md.
7. **Later, 2.0.0 final:** after the RC has run on the onn, bump to versionCode 202 / `2.0.0` with no code changes, and repeat 4 and 6.

## Not to do

- Don't reuse an APK file name under `/releases/` (cached as immutable for a year).
- Don't push to `tedbigham/StremioChannels`.
- Don't publish a debug build.
