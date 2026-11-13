# Security report: Channels+ 2.0.1

Independent static audit by Codex (read-only worktree at f68fabe) and a separate review by Claude, then fixes on `fix/rc` reviewed by Codex. A second Codex audit at 69686ad added three fixes, reviewed by Claude, for 2.0.1. No dynamic attack testing (fuzzing, MITM proxy, malicious APK) was performed; where a claim rests on code inspection or unit tests, it says so.

**Result: no CRITICAL or HIGH security findings. Two MEDIUM fixed (C1, A3), one MEDIUM accepted by the owner (C2), four LOW fixed.**

## Attack surface

| Component | Exposure | Protection | Status |
|---|---|---|---|
| `MainActivity` | Exported (launcher) | Standard launcher entry | OK |
| `OpenInStremioActivity` | Exported, no permission (launchers must start it) | Inputs bounded before any TMDB lookup (C5); IMDb IDs must match `tt\d+` before building a `stremio:` link | Fixed (LOW) |
| `SearchActivity` | Exported (Search card) | Read-only search UI | OK |
| `PosterProvider` | Exported, no permission (launchers read card art) | Read mode only; exactly one path segment matching a safe-name pattern; file must exist under the poster cache | OK (art is public TMDB imagery) |
| `ProjectivySetupService` | Accessibility service | Bound only by the system (`BIND_ACCESSIBILITY_SERVICE`); events limited to Projectivy's package; ignores all events; acts only after the viewer's own Add to home screen / Update now | OK |
| `UpdateInstallReceiver` | Not exported | Explicit PendingIntent from the app's own installer session | OK |
| Phone setup server | LAN HTTP, 5 minutes, while the dialog is open | See below | C1 fixed, C2 accepted |

Permissions (merged manifest): INTERNET, RECEIVE_BOOT_COMPLETED, REQUEST_INSTALL_PACKAGES, WAKE_LOCK, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE (WorkManager), TV provider EPG read/write, and a WorkManager-internal non-exported receiver permission. No location, storage, contacts, or microphone.

## Phone setup (LAN pairing)

- Binds to the chosen LAN interface only (VPN interfaces skipped), not a wildcard address. Rejects non-private peers.
- 128-bit random token in the query; 256-bit AES key in the URL fragment, which browsers never send. Credentials are AES-GCM encrypted in the phone's browser; plaintext bodies are rejected.
- Constant-time token comparison; headers capped at 8 KB, bodies at 16 KB, 5 s socket and 15 s request limits.
- Stops after keys are saved or after 5 minutes. **C1 (fixed):** wrong codes are counted per address (up to 256 addresses tracked); after five, that address gets no more error replies. No number of wrong codes ends the session (2.0.1, 60c76c3), so other LAN devices can't cut the viewer's phone off; a 128-bit token can't be guessed in 5 minutes. A valid code is accepted from any private address.
- **C2 (accepted by the owner, MEDIUM):** the page and its script load over plain HTTP. A passive sniffer learns the token but can't decrypt or forge a payload. An active attacker on the same Wi-Fi could alter the script and read what's typed. Documented on the page and in the README; typing keys on the TV avoids it. Codex proposed turning phone setup off until it has authenticated transport; the owner chose to keep it.
- No submitted values are logged; failures log exception types only.

## Updater

- Manifest URL pinned to `https://channelsplusupdates.failfallunited.workers.dev`. Personal builds use `/personal/version.json` on the same host.
- APK URL must be HTTPS on that host, default port, no user info, query or fragment, under `/releases/`, ending `.apk`, without `..`. Redirects are refused.
- Manifest capped at 64 KB, APK at 150 MB; SHA-256 checked while streaming; partial files deleted on failure.
- Before install: package name, versionCode equal to the manifest's, and the APK's signer set equal to the installed app's. Android's PackageInstaller enforces signature continuity and blocks downgrades as well.
- Only newer versionCodes are considered, so an old or half-written manifest means "up to date".
- **C7 (fixed, LOW):** transient install-start failures retry.
- **Trust assumption:** whoever controls the Cloudflare Worker can offer an update, but it still has to be signed with the release key. The key never leaves the owner's machine (`~/.config/stremio-channels-plus/`, outside every repo).

## Credentials

- TMDB and MDBList keys are sealed with AES-256-GCM using an Android Keystore key that never leaves the device. `allowBackup=false`.
- Keys are never shown after saving and never logged; TMDB errors never include the request URL (a v3 key travels in the query, as TMDB requires).
- **C6 (fixed, LOW):** an unreadable stored key is removed so the app asks again; other Keystore errors leave it alone.
- No API keys are built into the app. The owner's real TMDB, MDBList and Sports keys and both release-signing passwords were checked against `git log -p --all` and the working tree (true/false only, values never printed): none appear.

## Network input

- **C3 (fixed, LOW):** TMDB and MDBList replies capped at 8 MB.
- **C4 (fixed, MEDIUM reliability):** malformed TMDB replies fail a row safely instead of emptying it.
- **A3 (fixed, MEDIUM, 2.0.1):** card art, title logos, search posters and service logos go through one loader (`BoundedImageLoader`): HTTPS to `image.tmdb.org` only, no redirects, 8 MB download cap, dimensions checked before decoding and decoding sampled down to at most 8 megapixels. Every image URL the app builds was checked to use that host.
- Card details are fetched with at most four requests at a time and at most 180 per publish; the details cache is synchronized for those workers.
- All HTTP clients have connect and read timeouts.

## Dependencies

Codex resolved `releaseRuntimeClasspath` (138 components: AndroidX, Compose, Kotlin, kotlinx, Okio, ZXing core) and queried each exact version against OSV, which includes GitHub advisories: **zero matches** (2026-11-11). This is a database match, not a reachability analysis, and plugins and test-only dependencies were out of scope. The app has no third-party HTTP stack.

## Release signing

APK Signature Scheme v2, certificate SHA-256 `70a48ad0d02e8fbe9aeb4f6714279d9a76a5a3b540928014378d164c828e9a3c`, the same key as 1.x so 2.0 installs as an update. Signing values are read from outside the repo and were never printed or committed.

## Not verified

- No live MITM test of the pairing page, no malicious-APK test of the updater, and no fuzzing of the parsers. These rest on code review and unit tests.
- The Cloudflare Worker's configuration and access controls were not audited.
