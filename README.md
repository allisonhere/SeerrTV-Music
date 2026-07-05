# SeerrTV Music

![License](https://img.shields.io/badge/license-MIT-blue.svg?style=for-the-badge)
![Platform](https://img.shields.io/badge/platform-Android%20TV-3DDC84.svg?style=for-the-badge&logo=android&logoColor=white)

A fork of [SeerrTV](https://github.com/devmesh-git/seerrtv) that adds a **music request mode**, turning the app into an Android TV client for Lidarr-based music workflows — alongside all of the original movie/TV functionality for Seerr, Jellyseerr, and Overseerr.

Installs as a separate app (`ca.devmesh.seerrtv.music`), so it can live side by side with the official SeerrTV from the Play Store.

## What this fork adds

### Music request mode

A new **Music Requests** section (Settings → Music Requests, or the ♪ icon in the home-screen top bar) with two backend modes:

- **Direct Lidarr Mode ("Direct Add")** — the app talks straight to your Lidarr server's v1 API:
  - Connection test, with root folders and quality/metadata profiles loaded from Lidarr
  - Artist and album search (MusicBrainz-backed, via Lidarr lookup)
  - Artist pages with album lists and availability status
  - One-press album add: monitors the album in Lidarr and optionally triggers an indexer search
  - Configurable defaults: root folder, quality profile, metadata profile, monitor behavior, search-on-add
  - Optional local request list instead of direct add (for shared devices without an approval backend — clearly labeled, since Direct Lidarr Mode has no multi-user approval workflow)
- **MusicSeerr mode** — support for a MusicSeerr-compatible request backend (Overseerr-style API with pending/approved/declined states), implemented defensively since no fixed spec exists yet.

Music UI is music-specific by design: cover art, artist/title/year, and request status — no seasons, episodes, TMDB ratings, or trailers bolted on.

### Everything else

All upstream SeerrTV features are unchanged: movie/TV browsing and discovery, requests with HD/4K tiers, issue reporting, Plex/Jellyfin/Emby/local/API-key authentication, multi-user profiles, localization, and the TV launcher variant. See the [upstream README](https://github.com/devmesh-git/seerrtv#readme) for full documentation. Existing movie/TV configuration is never touched by the music feature — music mode is off by default.

## Requirements

- Android TV device (or emulator), API 25+
- A Seerr / Jellyseerr / Overseerr server for movies & TV
- A [Lidarr](https://lidarr.audio) server for music (Direct Lidarr Mode)

## Install

Build from source (no releases yet):

```bash
git clone git@github.com:allisonhere/SeerrTV-Music.git
cd SeerrTV-Music
./gradlew :tv:assembleDirectAppDebug
adb install -r tv/build/outputs/apk/directApp/debug/*.apk
```

Needs JDK 21 for Gradle. On macOS the repo's `gradle.properties` picks up Android Studio's bundled JBR automatically; on Linux/Windows point Gradle at a JDK 21 in `~/.gradle/gradle.properties`, e.g.:

```properties
# Linux with Android Studio in /opt
org.gradle.java.home=/opt/android-studio/jbr
```

## Music setup

1. Open **Settings → Music Requests** (or press the ♪ icon in the top bar).
2. Cycle **Music backend** to **Direct Lidarr Mode**.
3. Enter your Lidarr URL (e.g. `http://192.168.1.50:8686`) and API key (Lidarr → Settings → General → Security).
4. **Test Connection**, then pick the default root folder and quality/metadata profiles.
5. **Save**, then **Browse Music**.

Tip for emulator testing: use `10.0.2.2` in place of `localhost` to reach services on the host machine.

## Development

- Music code lives in its own layer: `model/MusicModels.kt`, `data/MusicApiService.kt`, `viewmodel/MusicViewModel.kt`, `ui/music/`
- Pure logic (URL building, Lidarr payloads/parsing) is Android-free in the `MusicApi` object and covered by JVM unit tests:

```bash
./gradlew :tv:testDirectAppDebugUnitTest
```

Upstream's [contributing guidelines](CONTRIBUTING.md) apply to the movie/TV code. Note the music screens intentionally use native Compose focus (exempted from the app's central D-pad controller), unlike the movie/TV screens.

## Credits & license

Original app by [DevMesh](https://devmesh.ca) and the [Seerr community](https://github.com/devmesh-git/seerrtv) — this fork only adds the music layer. Licensed under the [MIT License](LICENSE), same as upstream.
