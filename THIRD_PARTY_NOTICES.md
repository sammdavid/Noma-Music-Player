# Third-Party Notices & Licensing

NOMA is licensed under the **GNU General Public License v3.0 (GPL-3.0)** (see [LICENSE](LICENSE)).

---

## 1. Library Dependencies

| Component | Artifact | License | Purpose |
|---|---|---|---|
| **AndroidX Core / Activity / Lifecycle / Palette** | `androidx.core:core-ktx`, `androidx.activity:activity-compose`, `androidx.lifecycle:*`, `androidx.palette:palette-ktx` | Apache-2.0 | Core Android platform integration, lifecycle state, and artwork palette utilities. |
| **Jetpack Compose & Material3** | `androidx.compose:compose-bom`, `material3`, `material-icons-extended` | Apache-2.0 | Declarative UI framework and Material3 components. |
| **AndroidX Navigation3** | `androidx.navigation3:navigation3-runtime`, `navigation3-ui` | Apache-2.0 | Type-safe navigation back stack and animated transitions. |
| **AndroidX Media3 (ExoPlayer & MediaSession)** | `androidx.media3:media3-exoplayer`, `media3-session`, `media3-ui` | Apache-2.0 | Local hi-fi audio playback, foreground `MediaSessionService`, and media notifications. |
| **Coil Compose** | `io.coil-kt:coil-compose` | Apache-2.0 | Asynchronous album art and remote portrait loading & caching. |
| **Kotlinx Serialization & Coroutines** | `org.jetbrains.kotlinx:kotlinx-serialization-json`, `kotlinx-coroutines-*` | Apache-2.0 | Navigation serialization and asynchronous I/O. |
| **TagLib (Android)** | `io.github.kyant0:taglib` | LGPL-2.1 / MPL-1.1 | On-device audio metadata reading and tag/cover art editing. |
| **youtubedl-android** | `io.github.junkfood02.youtubedl-android:library:0.18.1`, `:ffmpeg:0.17.2` | GPL-3.0 | Bundled Python runtime, FFmpeg binary, and yt-dlp script used only for user-initiated audio acquisition (yt-dlp itself is Unlicense; FFmpeg binary licensing depends on build flags). NOMA also bundles a current yt-dlp release zipapp (`res/raw/ytdlp_runtime`, version 2026.12.12) to replace the library's outdated bundled yt-dlp script. |
| **Plus Jakarta Sans** | Bundled font (`res/font/plus_jakarta_sans.ttf`) | SIL Open Font License 1.1 | Primary UI typography. |

---

## 2. Public Unauthenticated APIs Used (Optional Online Features)

NOMA works completely offline for local music playback. When connected to the internet, optional read-only metadata and preview features query the following public APIs (no API keys or user accounts required):

- **Deezer Public API** (`https://api.deezer.com`) — Online discovery search, trending charts, 30-second audio previews, artist portraits, and discography lookup.
- **MusicBrainz** (`https://musicbrainz.org/ws/2`), **Wikidata** (`https://www.wikidata.org`), and **Wikipedia REST API** (`https://en.wikipedia.org/api/rest_v1`) — Verified artist biographies ("About"), origin, active years, and genre tags.
- **ListenBrainz** (`https://api.listenbrainz.org`) — Similar-artist recommendations in playlists.
- **LRCLIB** (`https://lrclib.net`) — Synchronized (`.lrc`) and plain lyrics lookup.
- **iTunes / Apple Music Search** (`https://itunes.apple.com`), **Cover Art Archive** (`https://coverartarchive.org`), and **TheAudioDB** (`https://www.theaudiodb.com`) — Optional tag and cover art suggestions inside Metadata Utility.
