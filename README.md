# Sonicove

Sonicove is a native Android sound library for importing, playing and editing audio. Share a video or audio file, select local files, or import an accessible public TikTok link. Imported sounds are stored in the app's private storage and can be played offline. A fresh installation starts with an empty library.

The current project is a **0.6.6 preview**. It was previously called Tronix; the Android package remains `com.tronix.app`.

## Features

- Import audio and video soundtracks, search your library, like sounds and organize playlists.
- Play audio with a queue, repeat and shuffle, a mini-player, playback speed and a sleep timer.
- Edit a selection using a waveform, speed, pitch, bass, gain, reverb and fades; render an edited copy while preserving the original.
- Edit metadata and artwork, export or share sounds, and create or restore a local backup.
- Customize the appearance, including AMOLED mode and reduced motion.

![Sonicove home screen from the 0.6.0 preview](docs/0.6.0/home.png)

## Download

Download preview APKs from [GitHub Releases](https://github.com/rustmkrimli15-hash/Sonicove/releases). Choose the latest Sonicove preview for the newest available build.

## Build and install

Requirements: JDK 17, Android SDK platform `android-37.0`, build tools `37.0.0`, and the checked-in Gradle wrapper. Set `ANDROID_HOME` to your Android SDK directory.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To run instrumentation tests on a connected device or emulator:

```sh
./gradlew connectedDebugAndroidTest
```

The preview supports Android 9 (API 28) or later on ARM64 and x86_64 devices. The debug APK is for development and sideloading. Uninstalling the app removes its private library, so export a backup first if you want to keep it.

## Testing and limitations

See [acceptance tests](ACCEPTANCE_TESTS.md) for observed results and the version tested. Earlier emulator checks included successful live TikTok imports and offline playback; extractor startup alone does not establish that a live import works. Availability can vary with the video, network and bundled extractor. If an import fails, try a local file you are authorized to use.

The 0.6.0 emulator checks span multiple runs and include an intermittent editor range issue. Physical-device behavior, including Bluetooth and frame pacing, remains unverified in the documented results. These historical results do not establish a full test pass for 0.6.6.

## Project documentation

- [Architecture](ARCHITECTURE.md)
- [Changelog](CHANGELOG.md)
- [Third-party software and licensing](THIRD_PARTY_LICENSES.md)
