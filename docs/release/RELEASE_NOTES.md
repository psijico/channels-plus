# Channels+ for Stremio 2.0.0-rc.1

Release candidate for 2.0.0. This build fixes and hardens beta.1; it adds no new features.

## Install

Download `ChannelsPlus-2.0.0-rc.1.apk` and check its SHA-256 against the one on the release page. Install it with Downloader or `adb install`. It installs over beta.1 and over 1.x (same signing key), keeping beta.1's settings. 1.x settings aren't carried over.

If you have 1.0.5 or beta.1, it will be offered as an update by the app itself once it's published to the update server.

**Needs:** Android TV or Google TV with Android 8.0 or newer, Stremio, and a free TMDB API key. Projectivy Launcher is recommended. An MDBList key is optional.

## What's fixed

- A broken reply from TMDB no longer empties a row. The row keeps its cards until the next refresh.
- A saved key that can't be read anymore now asks to be entered again instead of showing as saved.
- A background update that Android couldn't start is retried.
- The Add rows grid no longer jitters when moving left and right.

## Security

- Phone setup counts wrong codes per device, so another device on your network can't cut your phone off.
- Replies from TMDB and MDBList are size-limited.
- Card links are checked before Channels+ looks anything up with your TMDB key.

## Changed

- **Home screen setup** explains why its switch may turn itself back off on Android 13 and newer and what to do (see Known issues).
- Live sports is no longer part of the public app.

## Known issues

- **Home screen setup is blocked for apps installed with Downloader on Android 13+.** Android's Restricted settings turn the switch straight back off, and Google TV has no screen to allow it. It happens once per install, not on every update. Either turn rows on and order them yourself in Projectivy, or run this once from a computer with adb, then turn the switch on again:
  `adb shell appops set com.stremiochannelsplus.tv ACCESS_RESTRICTED_SETTINGS allow`
- Rows are turned on but not reordered on Android 12 and older.
- The setup progress screen doesn't block the remote; pressing buttons while it works may interrupt it.
- Projectivy keeps a row's first logo; remove and re-add the row to change it.
- Phone setup's page loads over plain HTTP on your network (keys are encrypted on the phone). On a network you don't trust, type keys on the TV.
- Streaming service rows use US availability only.

## Checksum

SHA-256 of `ChannelsPlus-2.0.0-rc.1.apk`: `88351dc8fb987b3415261b2fd3a74f54a1df2879fbc0919bef280087c983d5d4`
