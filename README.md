<div align="center">

# N O M A

**A minimal, local-first hi-fi music player for Android.**

Built with Jetpack Compose, Material 3, AndroidX Media3 (ExoPlayer), and Navigation3.

![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-182A21?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-182A21?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.03.01-182A21?style=flat-square&logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3%20ExoPlayer-1.4.1-182A21?style=flat-square)
![License](https://img.shields.io/badge/License-GPL--3.0-182A21?style=flat-square)

</div>

---

<p align="center">
  <img src="screenshots/1.png" width="100%" alt="NOMA Home and Library in AMOLED and Light themes" />
</p>

<p align="center">
  <img src="screenshots/2.png" width="100%" alt="NOMA Now Playing in Normal mode, Immersive mode, and Synced Lyrics" />
</p>

---

## Features

### Local Hi-Fi Playback & Player Experience
- **Background Playback & MediaSession:** Powered by AndroidX Media3 (`ExoPlayer` + `MediaSessionService`) with lock screen controls, headset/Bluetooth transport support, and audio output device switching.
- **Dual-Mode Now Playing:** Seamlessly morphs between **Normal** and full-bleed **Immersive** mode with an ambient blurred artwork backdrop, live 52-bar waveform scrubber, and plain audio spec readout (codec, bit depth, sample rate, active EQ marker).
- **Crossfade:** Optional fade-out/fade-in between tracks with an adjustable 1–12 s duration (Settings > Crossfade). Applied as a volume ramp after the EQ chain; skipped for repeat-one and very short tracks.
- **10-Band Parametric & Graphic Equalizer + Live RTA:** Switch seamlessly between a **Parametric EQ** (up to 10 draggable 64-bit RBJ biquad bands: Bell, Low/High Shelf, Low/High Cut with pinch-to-Q and tap-to-type precision) and a **10-Band Graphic EQ** (`31 Hz–16 kHz`, `±18 dB` with magnetic `0 dB` snap), backed by a **4096-point Real-Time Analyzer** (`Off` / `Post-EQ` / `Pre + Post` ghost trace), auto-headroom preamp, and custom saved presets.
- **Synchronized Lyrics:** Automatic `.lrc` / synced & plain lyrics overlay via embedded tags and LRCLIB, with a unified dark/AMOLED backdrop across all themes and tap-to-seek lyrics lines.
- **Floating Morphing Dock:** Glassmorphic navigation bar and mini-player that smoothly merges on scroll, plus swipe-to-dismiss & pause on collection pages.

### Library, Playlists & Metadata
- **Smart Library & Filter Sheet:** Browse by **Playlists**, **Albums**, **Artists**, **Genres**, and **Tracks** with a unified bottom-sheet filter for media type and audio codec (`FLAC`, `WAV`, `MP3`, `AAC`, `OGG`, `OPUS`).
- **Favorites & `.m3u8` Playlists:** Built-in **Favorites** playlist synced with hearted tracks, custom user playlists with cover art cropping, instant **Shuffle**, and `.m3u8` import/export.
- **Queue Maker:** Dedicated queue builder and live queue editor (`Play next`, `Add to queue`, reorder, remove).
- **On-Device Metadata Editor:** Edit track title, artist, album, genre, year, track number, and embedded cover art directly on local audio files via TagLib.
- **Folder Filtering:** Choose which local storage folders NOMA scans into your library.

### Optional Online Discovery & Rich Artist Profiles *(No API Keys or Login)*
- **Online Discovery & 30s Previews:** Dedicated **Search** tab powered by Deezer's public API with a recently viewed history of opened artists, albums, and tracks, an inline `All | Tracks | Albums | Artists` filter dropdown inside the search bar, a Download Queue shortcut beside the search bar, pagination, and inline 30-second previews (play/pause on the artwork, no visualizer) that pause local playback without touching your main queue.
- **Unified Artist & Album Pages:** View local or online Deezer artists with a compact 2×2 **Discography** grid (`View All`), online **Top 5 Tracks** previews, track-disambiguated artist portraits, and verified **Artist About** bios via MusicBrainz, Wikidata, and Wikipedia.
- **Download Queue (Deezer → Local Library):** Tapping the download icon on any Deezer track adds it to the **Download Queue** and opens it. The queue shows active downloads with a live progress bar and status (`Fetching song`, percentage), queued tracks, and completed rows with a checkmark and an **Add to playlist** action; each pending row can be cancelled, and completed rows can be cleared with the header trash button (confirmation first). Tapping the download notification opens the Download Queue directly. yt-dlp (`youtubedl-android`, metadata-only probing) automatically finds the official upload — preferring the artist's YouTube **"… - Topic"** channel, then the artist's own channel — when it is a strong, un-flagged title/artist/duration match, and starts downloading with your saved format (**Original** best stream with no transcode, **Opus**, **AAC**, or **MP3**). If no verified official upload exists, the row shows **Choose source** and opens the ranked candidate picker with confidence labels and version badges (Live / Remix / Cover / Instrumental / Sped-up / Slowed, plus duration mismatch warnings). Downloads run sequentially in a foreground service; imported files are saved under `Music/Noma/` by default (configurable in **Profile → Download Directory**), automatically enriched with high-resolution cover art and tags from **Apple Music → Deezer → MusicBrainz** (in that order, falling back to Deezer track metadata), deduplicated against your library, and immediately playable. Metadata similarity is heuristic — audio identity is never guaranteed by matching.
- **Playlist Recommendations:** Discover similar tracks directly inside playlists powered by ListenBrainz + Deezer previews.

### Personalization & Connectivity
- **Minimalist First-Run Onboarding:** Clean 3-page introduction (**Welcome → App access → Get Started**) with inline permission toggles for Music & Audio and Notifications.
- **Themes & Appearance Customization:** **Light** (warm paper), **Dark**, and true **AMOLED** black with optional **Follow system theme** (Dark or AMOLED), **Immersive Now Playing** toggle with custom auto-fullscreen timer (1–10 s), **Waveform vs. Minimal** playback scrubber selector, and **Auto-merge bottom dock** toggle — all in **Settings → Appearance**.
- **PC Connect (Companion Server):** Built-in LAN/USB HTTP & NSD companion server with 6-digit PIN pairing, bearer-token auth, range audio streaming, track uploads, and remote desktop playback handoff.
- **Mobile-Data Guard:** **Settings → Downloads → Download over mobile data** (off by default = Wi-Fi only). If a queued download is about to start on mobile data, NOMA warns first and lets you continue or cancel it.
- **In-App GitHub Updates:** Reminds you on cold launch when a newer GitHub release is available (**Update** / **Remind me later**) and downloads + installs the APK directly inside the app with a live progress bar.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin `2.3.20` (JVM 17) |
| UI | Jetpack Compose (BOM `2026.03.01`) + Material 3 |
| Navigation | AndroidX Navigation3 (`1.0.1`) |
| Audio Engine | AndroidX Media3 (`1.4.1`) — ExoPlayer + MediaSessionService |
| Image Loading | Coil Compose (`2.7.0`) |
| Tag Editing | TagLib Android (`1.0.5`) |
| Audio Acquisition | youtubedl-android `library` (`0.18.1`) + `ffmpeg` (`0.17.2`), GPL-3.0; bundled yt-dlp `2026.12.12` zipapp overrides the library's outdated script |
| SDK | `compileSdk` / `targetSdk` **36** (Android 16) · `minSdk` **24** (Android 7.0) |

---

## Building From Source

### Prerequisites
- JDK 17
- Android SDK Platform 36 (`compileSdk = 36`)
- Android Studio (latest stable) or Gradle CLI

### Build Commands

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build minified release APK
./gradlew assembleRelease
```

The built APKs are output to:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

> **Acquisition runtime size:** the bundled yt-dlp Python runtime and FFmpeg libraries add roughly 30–50 MB to the APK. To keep this bounded, the APK currently ships the `arm64-v8a` ABI only. Acquisition needs network access and does not support sign-in/cookies or age-restricted sources; metadata matching is heuristic — verified official uploads auto-acquire while other tracks fall back to manual candidate selection.

### Install via ADB

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## Third-Party Notices & License

NOMA is open-source software licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full dependency and API attributions.
