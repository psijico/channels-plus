# Channels+ for Stremio (2.0)

Rows of movies, shows and live sports on an Android TV home screen. Each card opens in Stremio.
This is a ground-up rewrite of the 1.x app in Kotlin and Jetpack Compose with Material 3.

Channels+ is an independent app. It is not made by or affiliated with Stremio.
This product uses the TMDB API but is not endorsed or certified by TMDB.

## Build

Needs JDK 17 and the Android 17 SDK (API 37).

```
gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug build installs as `com.stremiochannelsplus.tv.dev`, next to an installed 1.x.
Release signing reads `RELEASE_*` values from a git-ignored `local.properties`.
No API key is built into the app: each viewer enters their own on the TV.
