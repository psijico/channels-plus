# Release audit: Channels+ 2.0.1

**Status: released 2026-11-12** on the owner's approval. The rc.1 audit recommended a CONDITIONAL GO; the owner accepted R2 and C2, tested on the emulator, and asked for 2.0.1 with faster Home screen setup. The over-the-air update and the onn remain UNVERIFIED until the onn updates.

## Process

1. **Audit (rc.1):** Claude and Codex audited v2 `main` (f68fabe) independently. No CRITICAL findings.
2. **Fixes (rc.1):** 13 commits on `fix/rc`, each reviewed by Codex (rounds 1 and 2).
3. **Owner testing:** a fresh rc.1 on the emulator surfaced one bug (Add to home screen looked idle while publishing), fixed in 001acf0.
4. **Codex v2.1 audit:** four findings. Three fixed by Codex and reviewed by Claude (60c76c3, 657a32e, e30f3e7), with one adjustment (d5316c5: keep 180 detail requests per pass so title logos aren't held back). The fourth, disabling phone setup, was declined by the owner; C2 stays accepted.
5. **2.0.1 (owner request):** Home screen setup skips work it already did (b770624, 402e492, 036e60b). Codex round 3 found that only the first row was checked; fixed in 036e60b and approved in round 3b.
6. **Validation:** 105 tests, signed release builds, dex scan, emulator runs, live deploy check (TEST_RESULTS.md).

## Findings and outcome

| ID | Sev | Finding | Outcome |
|---|---|---|---|
| R1 | HIGH (owner rule) | Sports shown in the public build | Fixed in rc.1: build flag, own update feed (not deployed yet), client stripped from public APK |
| R2 | HIGH (feature) | Restricted settings block Home screen setup for Downloader installs on Android 13+ | Mitigated: in-app hint and manual steps, README recommends adb. Can't be fixed in the app |
| C4 | MEDIUM | Broken TMDB reply emptied a row | Fixed |
| C1 | MEDIUM | LAN devices could end phone setup | Fixed in rc.1 per device; global cap removed in 60c76c3 |
| C2 | MEDIUM | Phone setup page over plain HTTP | Accepted by the owner, documented |
| A3 | MEDIUM | Network images decoded without size limits | Fixed (657a32e) |
| A4 | LOW | Card details fetched one at a time (slow first publish) | Fixed (e30f3e7, d5316c5) |
| U1 | LOW | Add to home screen gave no feedback for a minute or more | Fixed (001acf0) |
| S1 | — | Update now repeated the whole Projectivy setup every time | Improved in 2.0.1 (setup memory) |
| R3 | MEDIUM | No row ordering on Android 12 and older | Documented |
| C3, C5, C6, C7 | LOW | Reply size, card input, unreadable key, update retry | Fixed |
| D1, D2, L1 | LOW | README file name, Add rows jitter, obfuscated log | Fixed |

## Incident during 2.0.1 testing

A first attempt to speed up setup let the service act as soon as Projectivy's screen changed instead of after a fixed 0.9 s. During emulator tests (while Projectivy was also restarted under low memory) the emulator's Projectivy ended up with Continue Watching hidden, all Channels+ rows hidden and a stray app category. The change was removed before release; waits are the same as rc.1. With the owner's approval, Projectivy on the emulator was restored (category deleted, Continue Watching shown and moved back to the top, rows turned on and re-arranged). No device other than the emulator was involved.

## Residual risks

- The OTA from beta.1 to 2.0.1 hasn't been seen on a real device yet.
- Behavior on Android 8-12 hardware is untested.
- The setup service depends on Projectivy's settings and home screen layout; a Projectivy update could break automatic arrangement. Publishing doesn't depend on it.
- Setup memory trusts that what Projectivy shows matches what it remembers; it re-checks by walking the rows, but a Projectivy change that the walk can't see (for example a row's settings other than Visible) isn't detected.
- The setup progress screen doesn't block the remote.
- A first setup of many rows still takes several minutes.
