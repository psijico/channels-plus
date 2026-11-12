# Release audit: Channels+ 2.0.0-rc.1

**Recommendation: CONDITIONAL GO** for publishing 2.0.0-rc.1 as a release candidate, once the owner accepts the limitations below and has tested it. Not yet GO for 2.0.0 final, which should follow an RC run on real hardware.

## Process

1. **Audit (Phase 1-2):** Claude and Codex audited v2 `main` (f68fabe) independently. Codex worked read-only in its own worktree. No CRITICAL findings.
2. **Plan approved by the owner** (fixes, docs, rc.1, emulator validation, no deploy or push).
3. **Fixes (Phase 3):** 13 commits on `fix/rc`, each reviewed by Codex. Round 1: 6 approved, 1 change requested (stronger C6 test), done. Round 2: 5 approved, including an independent scan of the release dex.
4. **Validation (Phase 4):** clean builds, 89 tests in both build variants, lint, signature, dependency advisories, secret scan, and an end-to-end run on the emulator with the signed release build.

## Findings and outcome

| ID | Sev | Finding | Outcome |
|---|---|---|---|
| R1 | HIGH (owner rule) | Sports shown in the public build | Fixed: build flag, own update feed, client stripped from public APK |
| R2 | HIGH (feature) | Restricted settings block Home screen setup for Downloader installs on Android 13+ | Mitigated: in-app hint, README, manual Projectivy path, adb fix. Can't be fixed in the app |
| C4 | MEDIUM | Broken TMDB reply emptied a row | Fixed |
| C1 | MEDIUM | Any LAN device could end phone setup | Fixed |
| C2 | MEDIUM | Phone setup page over plain HTTP | Accepted, documented |
| R3 | MEDIUM | No row ordering on Android 12 and older, undocumented | Documented |
| C3, C5, C6, C7 | LOW | Reply size, card input, unreadable key, update retry | Fixed |
| D1, D2, L1 | LOW | README file name, Add rows jitter, obfuscated log | Fixed |
| D3 | — | Transitive dependency advisories | Checked: none |

Details: BUG_FIX_LOG.md, SECURITY_REPORT.md, TEST_RESULTS.md.

## Conditions for GO

1. The owner accepts R2 (Downloader installs need adb or manual Projectivy setup for automatic row arrangement) and C2 (plain-HTTP phone page on the local network).
2. The owner tests the fresh install on the emulator.
3. After deploy: the over-the-air update beta.1 to rc.1 and the personal build on the onn are confirmed (UNVERIFIED today).

## Residual risks

- Behavior on Android 8-12 hardware is untested.
- The setup service depends on Projectivy's settings screens; a Projectivy update that changes them could break automatic arrangement. Publishing itself doesn't depend on it.
- The setup progress screen doesn't block the remote.
- Pairing connections that send nothing aren't counted (to avoid locking out real phones), so a LAN device can slow phone setup during its 5 minutes.
