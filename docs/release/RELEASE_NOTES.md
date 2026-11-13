# Channels+ for Stremio 2.0.2

Fits the screen with a larger system text size, on top of 2.0.1's faster Home screen setup and the fixes and hardening from 2.0.0-rc.1. If you have 2.0.1, 2.0.0-beta.1 or 1.0.5, the app offers this version as an update by itself.

## Install

Download `ChannelsPlus-2.0.2.apk` from the release page and check its SHA-256 below. Installing with `adb install` is recommended: on Android 13 and newer it keeps Home screen setup available (see Known issues). Downloader works too. It installs over beta.1 and over 1.x (same signing key), keeping beta.1's settings. 1.x settings aren't carried over.

**Needs:** Android TV or Google TV with Android 8.0 or newer, Stremio, and a free TMDB API key. Projectivy Launcher is recommended. An MDBList key is optional.

## New in 2.0.2

- **No more cut-off lists.** Lists used to stop along a hard line near the top and bottom of the screen. They now scroll out at the screen edge, and the menu fades out where there is more to scroll.
- **The Channels+ name stays put** at the top of the menu instead of scrolling away.
- **Larger text sizes fit.** With a large text size (Settings > Display > Text size), the welcome screen scrolls instead of being cut off, Add rows tiles grow to fit two lines of title, and descriptions get up to five lines.
- **The Set up from phone window fits** inside the screen.

## New in 2.0.1

- **Home screen setup only does what's needed.** It remembers the rows it has turned on and arranged in Projectivy, so Update now only sets up rows that are new, re-added or out of place. With nothing new it finishes in about a minute instead of many minutes.
- **Rows changed in Projectivy are put back.** Before skipping, setup walks your rows on the Projectivy home screen. Rows that were hidden or moved there are turned back on and put back in order. If Projectivy lost its settings, every row is set up again.
- **Add to home screen shows its progress** ("Adding rows… 3 of 17") while rows publish. Pressing it again while it runs does nothing.
- **Faster first publish.** Title details for cards (logos, genres, runtimes) are fetched four at a time.
- **A manual path.** While Home screen setup is off, its screen lists the steps to turn the rows on yourself in Projectivy, with your rows in home screen order.

## Fixed since beta.1

- A broken reply from TMDB no longer empties a row. The row keeps its cards until the next refresh.
- A saved key that can't be read anymore asks to be entered again instead of showing as saved.
- A background update that Android couldn't start is retried.
- The Add rows grid no longer jitters when moving left and right.

## Security

- Phone setup: wrong codes from other devices on your network can't end your phone's setup.
- Replies from TMDB and MDBList are size-limited. Card art, search posters and service logos only load from TMDB's image server, with download and image-size limits.
- Card links are checked before Channels+ looks anything up with your TMDB key.

## Known issues

- **Home screen setup is blocked for apps installed with Downloader on Android 13+.** Android's Restricted settings turn the switch straight back off, and Google TV has no screen to allow it. It happens once per install, not on every update. Either turn rows on and order them yourself in Projectivy (Home screen setup shows how), or run this once from a computer with adb, then turn the switch on again:
  `adb shell appops set com.stremiochannelsplus.tv ACCESS_RESTRICTED_SETTINGS allow`
- Rows are turned on but not reordered on Android 12 and older.
- A first setup of many rows still takes several minutes: each row is moved one remote press at a time, and Projectivy has no faster way.
- The setup progress screen doesn't block the remote; pressing buttons while it works may interrupt it.
- Projectivy keeps a row's first logo; remove and re-add the row to change it.
- Phone setup's page loads over plain HTTP on your network (keys are encrypted on the phone). On a network you don't trust, type keys on the TV.
- Streaming service rows use US availability only.

## Checksum

SHA-256 of `ChannelsPlus-2.0.2.apk`: `c2cee7c930361e3a2eef14b52383fb47e8e45479f0bdebf662215932d1d51431`
