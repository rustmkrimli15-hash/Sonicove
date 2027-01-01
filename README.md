# Sonicove

Sonicove is a native Android sound library for importing, playing and editing audio. Share a video or audio file, select local files, or import an accessible public TikTok link. Imported sounds are stored in the app's private storage and can be played offline. A fresh installation starts with an empty library.

The current project is **1.0.3**. It was previously called Tronix and the Android package remains `com.tronix.app`.

## Features

- Import audio and video soundtracks, search your library, like sounds and organize playlists.
- Play audio with a queue, repeat and shuffle, a mini-player, playback speed and a sleep timer. Drag along the waveform to seek, then slide upward for fine control and release to play from that point.
- Edit a selection using a waveform, speed, pitch, bass, gain, reverb and fades; render an edited copy while preserving the original.
- Edit metadata and artwork, export or share sounds, and create or restore a local backup.
- Customize the appearance, including your own colors, background colors, AMOLED black and reduced motion.

![Sonicove home screen from the 0.6.0 preview](docs/0.6.0/home.png)

## Download

[Download Sonicove for Android](https://github.com/rustmkrimli15-hash/Sonicove/releases/latest). GitHub builds retain the original preview signing certificate for in-place updates.

## Build and install

Requirements: JDK 17, Android SDK platform `android-37.0`, build tools `37.0.0`, and the checked-in Gradle wrapper. Set `ANDROID_HOME` to your Android SDK directory.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For an optimized local preview, run `./gradlew -PsonicovePreview assembleRelease`. This signs `app/build/outputs/apk/release/app-release.apk` with the local debug certificate. An in-place update requires the same signing certificate as the installed build.

To run instrumentation tests on a connected device or emulator:

```sh
./gradlew connectedDebugAndroidTest
```

Sonicove supports Android 9 (API 28) or later on ARM64 and x86_64 devices. The debug APK is for development and sideloading. Uninstalling the app removes its private library, so export a backup first if you want to keep it.

## Testing and limitations

See [acceptance tests](ACCEPTANCE_TESTS.md) for observed results and the version tested. Earlier emulator checks included successful live TikTok imports and offline playback; extractor startup alone does not establish that a live import works. Availability can vary with the video, network and bundled extractor. If an import fails, try a local file you are authorized to use.

Version 0.8.1 addresses the finite-repeat failure recorded in 0.8.0 and 0.7.0; the regression test passed on an Android 15 emulator. Physical-device behavior, including Bluetooth and frame pacing, remains unverified in the documented results. See the acceptance tests for details.

## Project documentation

- [Architecture](ARCHITECTURE.md)
- [Changelog](CHANGELOG.md)
- [Third-party software and licensing](THIRD_PARTY_LICENSES.md)
