# Bug fix log: 2.0.0-beta.1 to 2.0.1

2.0.0-rc.1 changes first, then the 2.0.1 additions. Branch `fix/rc`, based on `main` at f68fabe, fast-forwarded into `main` for the 2.0.1 release. Every fix has a regression test where a JVM test can reach it. Codex reviewed each commit independently (`coordination/v2-stabilization/REVIEW.md` outside the repo).

| ID | Sev | Commit | Fix | Regression test | Review |
|---|---|---|---|---|---|
| D2 | LOW | f68fabe (Codex) | Add rows grid jittered 5 px on every left/right press: focus bring-into-view measured the scaled tile. Scale moved to a graphics layer after the clickable | Emulator: tile bounds constant across 4 presses (`uiautomator`); was 952 to 947 before | Lead: approved |
| R1 | HIGH (owner rule) | 53c24f0, 6d834dc | Sports was visible in the public build (Add rows, welcome, About, API keys, phone page). Now behind `-Pchannelsplus.personal=true`; a personal build reads `/personal/version.json`. Public release dex no longer contains the Sports client or its hosts | `CatalogTest.sportsIsOnlyOfferedInBuildsThatIncludeIt`, `LocalPairingTest.sportsFieldIsOnlyOnThePageWhenAskedFor`, `UpdateManifestTest.personalBuildsReadTheirOwnFeedOnTheSameHost`; APK string scan | Codex: approved (53c24f0); 6d834dc in round 2 |
| C1 | MEDIUM | 5c070dc | Five wrong pairing codes from any LAN device ended phone setup for everyone. Now per source address (5), with a global cap (50) | `LocalPairingTest.fiveBadTokensShutOutOnlyThatDevice`, `manyBadTokensFromManyDevicesExpireTheServer` | Codex: approved |
| C3 | LOW | 41558ec | TMDB and MDBList replies were read whole into memory. Capped at 8 MB | `ResponseLimitTest` | Codex: approved |
| C4 | MEDIUM | 54f003f | A TMDB reply without a `results` list parsed as zero titles, and publishing zero titles deleted every card in the row (launchers may then drop the row). Now the row fails and keeps its cards; wrong-typed fields drop only that field or item | `TmdbCatalogTest.fieldsOfTheWrongTypeAreDroppedWithoutLosingTheRow`, `aReplyWithoutAResultsListFailsInsteadOfEmptyingTheRow` | Codex: approved (publisher's empty-list guard verified by inspection) |
| C6 | LOW | ce7fd01, 6a4b4b2 | A key that could no longer be decrypted still showed as saved. Now removed on AEADBadTag or malformed data only; other Keystore errors leave it, so a good key is never deleted while the Keystore is briefly unavailable | `CredentialStoreTest` (classifier and `readOrForget` behavior) | Codex: changes requested, addressed in 6a4b4b2 (round 2) |
| C7 | LOW | 7c5b021 | Background updater treated a failed install start as done and waited 12 h. Now retries only on `Failed`, never on permission or user-action states | `UpdateManifestTest.backgroundInstallRetriesOnlyWhenAndroidCouldNotStartIt` | Codex: approved |
| C5 | LOW | 8d000e6 | Any app could start the exported card activity and spend TMDB requests. Inputs are now bounded (title 1-300 chars, positive TMDB ID) before any lookup | `CardLaunchTest`; emulator `am start` with blank title (nothing opens) and unknown type (Stremio search) | Codex: approved |
| R2 | HIGH (feature) | 2984062 | Restricted settings silently block the setup service on Android 13+ for Downloader installs. Home screen setup now explains this and the two workarounds while the service is off | Emulator screenshot (shown when off, hidden when on) | Round 2 |
| R2b | — | b551a11 | Owner request: while Home screen setup is off, its screen shows the steps to turn the rows on by hand in Projectivy and the viewer's rows in order (the way the original app worked, without the service). The message after Add to home screen points there | `SetupRowSelectionTest.manualSetupListsSearchFirstThenThePicksInOrder`; on-screen check pending | Pending |
| L1 | LOW | 8ca7ec8 | Release log read "Update check: q72" because R8 renames classes. Outcome is now named | Emulator log | Round 2 |
| V | — | 3b39860 | versionCode 201, versionName 2.0.0-rc.1 (200 is already live as beta.1) | `aapt2 dump badging` | Round 2 |

## 2.0.1

| ID | Sev | Commit | Fix | Regression test | Review |
|---|---|---|---|---|---|
| U1 | LOW | 001acf0 | Owner report: Add to home screen "doesn't do anything" after adding rows. It was publishing (85 s for 16 new rows) with no feedback when Home screen setup is off. The button now counts rows as they go out; another press while it runs is ignored | `SetupRowSelectionTest.addButtonCountsRowsWhileTheyGoOut`; emulator | Owner retest |
| C1b | MEDIUM | 60c76c3 (Codex) | Ten LAN addresses with five wrong codes each could still end phone setup through the global cap. The cap is gone; per-address tracking is bounded to 256; a valid code is accepted from a locked-out address | `LocalPairingTest` (updated lockout tests) | Lead: approved |
| A3 | MEDIUM | 657a32e (Codex) | Network images decoded without byte or dimension limits. One loader for card art, logos, search posters and service logos: HTTPS `image.tmdb.org` only, no redirects, 8 MB cap, sampled decode up to 8 MP | `BoundedImageLoaderTest` | Lead: approved (every image URL checked to use that host) |
| A4 | LOW | e30f3e7 (Codex), d5316c5 | Card details were fetched one at a time. Now at most four at once with a synchronized cache. Codex also cut the per-pass cap from 180 to 60; restored to 180 so title logos on a fresh install aren't held back for days (rows refresh every 6 h) | `TmdbCardMetadataTest` (bounded concurrency, order) | Lead: approved with d5316c5 |
| S1 | — | b770624, 402e492, 036e60b | Owner request: speed up Home screen setup. The service remembers rows it turned on (by channel ID) and the order it arranged, walks the Projectivy rows before skipping, turns hidden rows back on and arranges from the first row out of place; if Projectivy lost its settings it sets up every row. Waits unchanged (see the incident in RELEASE_AUDIT.md) | `SetupMemoryTest` (11 tests: plan and reconcile) | Codex round 3: changes requested (only the first row was checked), fixed in 036e60b; round 3b: approved |
| V2 | — | b770624 | versionCode 202, versionName 2.0.1 | `aapt2 dump badging` | — |

Declined: Codex's proposal to turn phone setup off until it has authenticated transport (5f1b092, not merged). The owner keeps phone setup; C2 stays accepted.

## Not changed, by decision

- **C2 (MEDIUM, by design):** the phone setup page loads over plain HTTP, so an active attacker on the Wi-Fi could alter it. Keys are encrypted in the browser and the key never travels in a request, which covers passive sniffing. Pinned TLS to a LAN IP isn't possible in a phone browser without certificate warnings. Documented in the README and the page itself; typing on the TV is the alternative.
- **Faster setup waits:** shortening the fixed 0.9 s waits made the service act on the wrong Projectivy screen during emulator testing. Removed before release; a narrower version is an open owner item.
- **Pairing connections that send nothing** are not counted as bad attempts, because browsers open speculative connections that would lock out the viewer's own phone. A LAN device could hold the single-threaded server for up to ~20 s per connection during the 5-minute window. LOW; documented here.
- **Residual label text:** the strings "Sports Streams" (key label and phone-page field) remain in the public dex in code that public builds never show. No addresses or client code remain.
