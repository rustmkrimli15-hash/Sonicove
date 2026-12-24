# Third-party software

| Component | Upstream licensing information |
| --- | --- |
| Kotlin, coroutines and AndroidX (Compose, Material 3, Room, DataStore, Activity, Media3 and testing libraries) | Apache License 2.0 |
| OkHttp and Okio | Apache License 2.0 |
| youtubedl-android library, common and FFmpeg wrapper 0.18.1 | GPLv3. [Wrapper source and license](https://github.com/yausername/youtubedl-android/tree/0.18.1) |
| Bundled yt-dlp and its Python dependencies | [yt-dlp license and third-party notices](https://github.com/yt-dlp/yt-dlp#licensing) |
| CPython runtime | [Python license and notices](https://docs.python.org/3/license.html) |
| FFmpeg and native codecs | Configuration-dependent LGPL/GPL terms plus component notices. [Upstream licensing](https://ffmpeg.org/legal.html) |
| Jackson and Apache Commons IO | Apache License 2.0 |
| JUnit 4 | Eclipse Public License 1.0 (test dependency) |
| Gradle wrapper and Android build tools | Build-time components. Gradle wrapper is Apache License 2.0. |

The preview is intended for personal sideloading. A complete component-by-component redistribution notice and corresponding-source audit for the upstream prebuilt native bundles remains outstanding. The generated test tones and video fixtures live in the instrumentation test assets.

The app overrides the wrapper’s original yt-dlp script with the official 2026.12.6 Python wheel packaged as a zip application. The original distribution metadata and license files are included in the resource. The source artifact checksum and packaging procedure are recorded in tools/bundle_extractor.py.
