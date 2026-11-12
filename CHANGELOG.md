# Changelog

## 2.0.0-rc.1 (versionCode 201)

Release candidate for 2.0.0. Fixes and hardening only; no new features since beta.1.

**Fixes**
- A broken reply from TMDB no longer empties a row. The row keeps its cards until the next refresh, and a single malformed title is skipped instead of failing the whole row.
- A saved key that can no longer be read now asks to be entered again instead of showing as saved.
- A background update that Android couldn't start is retried instead of waiting 12 hours.
- The Add rows grid no longer jitters when moving left and right.

**Security**
- Phone setup: wrong codes are counted per device, so another device on the network can't end setup for your phone. The code still stops after 5 minutes or 50 wrong tries in all.
- Replies from TMDB and MDBList are capped at 8 MB.
- The screen that opens cards in Stremio checks what it is asked to open before it looks anything up with your TMDB key.

**Changes**
- Home screen setup explains why its switch may turn itself back off on Android 13 and newer (Restricted settings for apps installed from a downloaded file). While the service is off, it lists the steps to turn the rows on yourself in Projectivy, with your rows in home screen order.
- The README recommends installing with adb, which keeps Home screen setup available.
- Live sports is no longer part of the public app.

**Docs**
- README: Android version support, the Restricted settings fix, known issues, and the APK file name.

## 2.0.0-beta.1 (versionCode 200)

First beta of the 2.0 rewrite in Kotlin and Jetpack Compose for TV: rows for movies, shows, streaming services and genres; Google TV, poster and landscape card styles with IMDb, Rotten Tomatoes and audience scores; cards that open in Stremio; Projectivy Home screen setup; phone setup over a QR code; and self-updates from the Channels+ update server. Installs over 1.x and removes the old 1.x rows.
