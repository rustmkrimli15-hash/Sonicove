# Tronix

Tronix is a native Android sound library. Share a video or audio file, select files in **Import sounds**, or paste a public TikTok video link. Imported media lives in app-private storage and plays offline. The library opens empty on a new installation.

## Preview

The library supports search, likes, playlists, editable metadata and artwork. Open a sound’s menu to export or share it. The editor builds a waveform from decoded audio and can render a selection with speed, pitch, bass, gain, reverb and fades. Settings includes a local backup and restore tool.

## Build and install

Use JDK 17, the Android SDK, and the checked-in Gradle wrapper. Install the Android 17 platform (platforms;android-37.0) and build-tools 37.0.0. Set ANDROID_HOME to the SDK directory. Run the following from this project.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest
```

The preview supports Android 9 or later on ARM64 and x86_64. On a phone, open the preview APK in My Files and follow Android’s installation prompt. Uninstalling Tronix removes its private library. Export a backup first if you want to retain it.

## Verification and limits

See [Acceptance tests](ACCEPTANCE_TESTS.md). TikTok availability depends on the video, network and bundled extractor. The share-to-offline workflow passed on Android 15 with a TikTok photo slideshow and a regular video. The regular video’s saved audio matched the source sample for sample. If extraction fails, import a saved local video. Physical Samsung and Bluetooth behavior still need device testing. This preview uses button-based queue reordering. Live processing covers speed and pitch. Other effects have a rendered preview. Interrupted imports can be retried in Import history.

## Home screen

![Fresh installation on the Android 15 emulator](docs/home.png)
