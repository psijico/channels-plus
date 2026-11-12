# Channels+ for Stremio

Rows of movies and shows on your Android TV home screen. Pick a card and it opens in Stremio.

![A Google TV style card on the Projectivy home screen, with the title's logo, a ratings banner and full-screen art](docs/screenshots/home-google-tv.png)

Channels+ 2.0 is a ground-up rewrite of the 1.x app in Kotlin and Jetpack Compose for TV, with Material 3.

Channels+ is an independent app. It is not made by or affiliated with Stremio, Projectivy, TMDB, MDBList or any streaming service.
This product uses the TMDB API but is not endorsed or certified by TMDB.

## Contents

- [What you need](#what-you-need)
- [Install](#install)
- [First run](#first-run)
- [Features](#features)
- [Getting your keys](#getting-your-keys)
- [Privacy and security](#privacy-and-security)
- [Troubleshooting](#troubleshooting)
- [Known issues](#known-issues)
- [Building from source](#building-from-source)
- [Useful links](#useful-links)
- [Credits](#credits)

## What you need

| | Needed? | What for |
|---|---|---|
| An Android TV or Google TV device, Android 8.0 or newer | Required | Channels+ runs on the TV |
| [Stremio](https://www.stremio.com/downloads) for Android TV | Required | Every card opens in Stremio |
| A [TMDB](https://www.themoviedb.org/) account and API key | Required, free | Titles, descriptions, art and logos |
| [Projectivy Launcher](https://play.google.com/store/apps/details?id=com.spocky.projengmenu) | Recommended | Shows the rows on your home screen, in your order |
| An [MDBList](https://mdblist.com/) API key | Optional, free | IMDb, Rotten Tomatoes and audience scores on cards |
| A phone on the same Wi-Fi | Optional | Typing keys on your phone instead of with the remote |

Channels+ publishes standard Android TV home screen channels. It's built and tested with Projectivy Launcher, and the automatic row setup only works there. Other launchers that show third-party channels may work, but you arrange the rows yourself.

**Android versions.** Channels+ installs on Android 8.0 (API 26) and newer. It has been tested on an Android TV 14 emulator and on an onn Google TV streaming device. The automatic Home screen setup turns rows on with any supported version, but it can only put them in order on Android 13 and newer; on older versions, order them in Projectivy's settings.

Streaming service rows use US availability from TMDB.

## Install

Download `ChannelsPlus-<version>.apk` from this repo's [Releases](../../releases) page. Each release lists the file's SHA-256 checksum.

### Recommended: adb from a computer

Installing with [adb](https://developer.android.com/tools/adb) keeps the automatic [Home screen setup](#home-screen-setup-projectivy) available. Android 13 and newer block it for apps installed from a downloaded file, and Google TV has no screen to allow it.

1. On the TV, turn on Developer options (Settings > System > About, select **Android TV OS build** seven times), then turn on **USB debugging** or **Wireless debugging** under Developer options.
2. On the computer, connect: `adb connect <TV IP address>` (accept the prompt on the TV).
3. Install: `adb install ChannelsPlus-<version>.apk`
4. Open **Channels+** from the TV's apps list.

### Or: Downloader on the TV

1. In the [Downloader](https://play.google.com/store/apps/details?id=com.esaba.downloader) app, open the APK's link and allow Downloader to install unknown apps when Android asks.
2. Open **Channels+** from the TV's apps list.

Everything works, but on Android 13 and newer the Home screen setup switch will turn itself back off. Turn the rows on yourself in Projectivy (the app shows the steps and your row order), or run the one adb command in [Troubleshooting](#the-home-screen-setup-switch-turns-itself-back-off). This only happens at the first install, not with updates.

After that, Channels+ updates itself (see [Updates](#updates)).

**Coming from 1.x?** 1.0.5 offers 2.0 by itself the next time you open it. Earlier 1.x versions have no updater, so install 1.0.5 or 2.0 by hand first. 2.0 installs over 1.x as an update and removes the old 1.x rows, but it doesn't carry over 1.x settings. Enter your keys and pick your rows again.

## First run

![The welcome screen](docs/screenshots/welcome.png)

The welcome screen walks through three steps:

1. **Pick your rows.** Trending, streaming services and genres.
2. **Add a free TMDB key.** Type it in, or scan a QR code and type it on your phone.
3. **Add them to your home screen.** After that, rows refresh by themselves.

If Projectivy is installed, the welcome screen also has a shortcut to Android's accessibility settings. There you turn on **Channels+ Home screen setup**, which lets Channels+ show its new rows in Projectivy and put them in your order (see [Home screen setup](#home-screen-setup-projectivy)).

## Features

### Rows for your home screen

![Add rows, with streaming service tiles](docs/screenshots/add-rows.png)

Under **Add rows**, pick any of these. Each one becomes its own row on the home screen.

- **Movies and TV:** Now Playing, Popular, Trending Today, Trending This Week, Upcoming and Top Rated movies. Popular, Top Rated, Trending Today, Trending This Week, Airing Today and On The Air TV.
- **Streaming services:** Movies and Shows rows for Netflix, HBO Max, Disney+, Hulu, Prime Video, Paramount+, Apple TV and Discovery+. Each row shows what's streaming on that service in the US, with the service's logo on the row.
- **Genres:** Action, Comedy, Horror, Sci-Fi, Documentary and Family movies.
- **Search:** a card that opens a search screen for any movie or show.

New installs start with Popular Movies, Popular TV, Trending Movies This Week and Trending TV This Week.

### Your rows

![Your rows, in home screen order](docs/screenshots/your-rows.png)

**Your rows** lists the rows in the order they appear on the home screen, below Continue Watching. Open a row to move it up or down or to remove it. **Update now** publishes right away and shows when the home screen was last updated. Otherwise rows refresh on their own every 6 hours while the TV is online.

### Cards open in Stremio

Selecting a card opens it in Stremio:

- A movie opens at its list of streams.
- A show opens at the episode Stremio has you on, so shows you're partway through pick up where you left off.

Channels+ doesn't host, proxy or store any streams. Playback is entirely up to Stremio and the addons you have installed.

### Card styles and ratings

![Card style and ratings settings](docs/screenshots/cards.png)

Under **Cards**, choose how titles look:

- **Google TV (recommended):** wide art with the title's logo and a score banner along the bottom. When a card is focused, Projectivy can show a faded full-screen version of its art behind the row, with the title, year, genres, runtime and a short description. To get the full-screen art, set Projectivy's wallpaper to **Focused program**.
- **Poster:** tall posters with a ratings bar.
- **Landscape:** wide art with a ratings bar.

With an MDBList key, cards show IMDb, Rotten Tomatoes and audience scores. Only real scores appear: a title without scores shows none. Turn **Show ratings on cards** off to hide them. Google TV cards then keep the title's logo on clean art.

Art is checked for brightness so text stays readable on bright pictures. The full-screen version gets a deeper fade on the left and along the bottom, where the launcher draws its text.

### Home screen setup (Projectivy)

![The setup screen while Channels+ arranges rows](docs/screenshots/setup-progress.png)

Android doesn't let an app turn on or reorder its own home screen rows in Projectivy. Channels+ includes an optional accessibility service, **Channels+ Home screen setup**, that does it for you:

- After you add rows and choose **Add to home screen**, it opens Projectivy's channel settings, turns on the new rows and puts them in your order.
- A progress screen covers the TV while it works, with an estimate of how long it will take (about 26 seconds a row on a fresh setup). You don't need to press anything.
- It only works inside Projectivy, and only during a setup you started.

Turn it on from **Home screen setup** in the app, or in Android's Settings > Accessibility. If you'd rather not use it, enable and order the rows yourself in Projectivy's settings.

If the switch turns itself back off, Android is blocking it because the app came from a downloaded file. The Home screen setup screen explains this and lists the steps to turn the rows on yourself in Projectivy, with your rows in order. [Troubleshooting](#the-home-screen-setup-switch-turns-itself-back-off) has the adb fix.

### API keys and phone setup

**API keys** holds your TMDB key (required) and your MDBList key (optional).

- Keys are encrypted on the TV and never shown again after saving.
- **Set up from phone** shows a QR code. Scan it with a phone on the same Wi-Fi to open a page where you type or paste keys. Keys are encrypted before they leave the phone. The code stops working once keys are saved or after 5 minutes. A device that tries 5 wrong codes is shut out, and the code stops working after 50 wrong tries in all.

### Updates

![About, with the update check](docs/screenshots/about.png)

Channels+ checks for a new version about every 12 hours, and you can check yourself from **About**. Each download is checked against its published checksum and the app's own signing certificate before it's installed. The first time, Android asks you to allow Channels+ to install unknown apps.

## Getting your keys

### TMDB (required, free)

1. Create an account at [themoviedb.org/signup](https://www.themoviedb.org/signup) and confirm your email.
2. Open [Settings > API](https://www.themoviedb.org/settings/api) and request an API key. Choose **Developer**, accept the terms and fill in the short form. Personal use is fine.
3. Copy either the **API Key** (short) or the **API Read Access Token** (long). Channels+ accepts both.
4. In Channels+, open **API keys > TMDB** and type it in, or use **Set up from phone**.

More details: [TMDB's getting started guide](https://developer.themoviedb.org/docs/getting-started).

### MDBList (optional, free)

1. Sign in at [mdblist.com](https://mdblist.com/).
2. Open [Preferences](https://mdblist.com/preferences/) and find **API Access**. Generate a key if you don't have one.
3. In Channels+, open **API keys > MDBList** and enter it.

The free tier allows a limited number of requests a day. Channels+ fetches scores in batches and keeps them on the TV for a week (a day for titles with no scores yet), so a normal set of rows stays well within the limit.

## Privacy and security

- No API keys are built into the app. Each viewer uses their own, encrypted on the TV with a key from the Android Keystore that never leaves the device.
- Keys are never shown after saving, never written to logs and never included in backups (app backup is off).
- Phone setup works only on your local network, with a one-time QR code that expires after 5 minutes. Keys are encrypted on the phone, but the setup page itself loads over plain HTTP, so someone actively tampering with your Wi-Fi could change it. On a network you don't trust, type the keys on the TV instead.
- Channels+ has no accounts, analytics or ads. It only contacts TMDB, MDBList (if you add a key) and its update server.
- An update installs only if the file matches its checksum and is signed with the same key as the installed app.

## Troubleshooting

**The rows don't show up in Projectivy.** Open Channels+ and choose **Your rows > Update now**. If **Channels+ Home screen setup** is off, turn it on, or enable the rows yourself in Projectivy's channel settings.

#### The Home screen setup switch turns itself back off

On Android 13 and newer, Android's Restricted settings block accessibility services for apps installed from a downloaded file, such as with Downloader. Phones let you allow it from App info, but Google TV has no such screen, so the switch just turns back off. This happens once per install, not on every update, and the fix stays in place through updates. Uninstalling and installing again with Downloader brings it back.

Either:

- Turn the rows on and order them yourself in Projectivy's settings. Everything else in Channels+ works the same.
- Or, from a computer with [adb](https://developer.android.com/tools/adb) connected to the TV, run this once, then turn the switch on again:

  ```
  adb shell appops set com.stremiochannelsplus.tv ACCESS_RESTRICTED_SETTINGS allow
  ```

**A row's logo doesn't change.** Projectivy keeps a row's logo from when the row was first created. Remove the row in Channels+, choose Update now, then add it again.

**I don't see the full-screen art.** In Projectivy, set the wallpaper to **Focused program**. It only applies to the Google TV card style.

**No ratings on cards.** Check that an MDBList key is saved and **Show ratings on cards** is on. New titles often don't have scores yet.

**"Add your TMDB key".** Nothing can be published without a TMDB key. Add one under **API keys**.

**An update won't install.** Allow Channels+ to install unknown apps when Android asks. Some TVs put that setting under Settings > Security.

**The home screen changed back to the stock Google TV launcher.** That's Projectivy losing its home screen takeover, not Channels+. Open Projectivy once, or check its settings for the takeover options.

## Known issues

- **Home screen setup is blocked for Downloader installs** on Android 13 and newer. See [above](#the-home-screen-setup-switch-turns-itself-back-off).
- **Rows aren't reordered on Android 12 and older.** Home screen setup turns them on; order them in Projectivy.
- **The setup progress screen doesn't block the remote.** Pressing buttons while it works may interrupt it. If it stops, choose Update now again.
- **Projectivy keeps a row's first logo.** See [above](#troubleshooting).
- **Phone setup uses plain HTTP on your network.** See [Privacy and security](#privacy-and-security).
- **Streaming service rows are US only.** They use TMDB's US availability.

## Building from source

Needs JDK 17 and the Android SDK for API 37.

```
gradlew :app:testDebugUnitTest :app:assembleDebug
```

- The debug build installs as `com.stremiochannelsplus.tv.dev`, next to a release or 1.x install.
- Release signing reads `RELEASE_*` values from a git-ignored `local.properties`. Debug and release builds are signed with different keys, so switching an install between them needs an uninstall.
- No API key is built into the app, and none is needed to build it.

```
app/src/main/java/app/channelsplus/
  catalog/   the rows on offer
  tmdb/      TMDB lists, search and card details
  ratings/   MDBList scores and the art Channels+ draws for cards
  sports/    an optional row kept to personal builds for now
  publish/   home screen channels, refresh work and opening cards in Stremio
  setup/     the Projectivy setup service and its progress screen
  pairing/   phone setup
  update/    self-updates
  ui/        the app's screens
```

## Useful links

- Stremio: [download](https://www.stremio.com/downloads)
- Projectivy Launcher: [Google Play](https://play.google.com/store/apps/details?id=com.spocky.projengmenu)
- TMDB: [sign up](https://www.themoviedb.org/signup) · [API settings](https://www.themoviedb.org/settings/api) · [API docs](https://developer.themoviedb.org/docs/getting-started) · [terms of use](https://www.themoviedb.org/api-terms-of-use)
- MDBList: [site](https://mdblist.com/) · [preferences and API key](https://mdblist.com/preferences/)
- Sideloading: [Downloader](https://play.google.com/store/apps/details?id=com.esaba.downloader) · [adb](https://developer.android.com/tools/adb)

## Credits

Developed by psijico, 2026.

Titles, descriptions and art come from [TMDB](https://www.themoviedb.org/). Scores come from [MDBList](https://mdblist.com/). Service names and logos belong to their owners and are used only to label rows.
