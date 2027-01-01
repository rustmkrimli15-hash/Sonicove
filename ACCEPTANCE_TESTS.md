# Acceptance tests

## Sonicove 1.0.3

- All 13 JVM tests passed. Android lint reported 0 errors and 39 warnings. All 38 Android 15 x86_64 debug instrumentation checks passed in one round, split across two emulators (26 and 12), including local soundtrack preservation, backup and native extractor startup. No live TikTok import was attempted.
- Earlier full rounds had failures in the checks. The precise scrub check read a cached position from before the move. The Settings tab check looked for the closed page without waiting. Once, the plain rows check sampled the glass selector below its title. The brightness matched that selector, which points to a page that was still scrolling, but the failure did not recur in later runs. All three now wait for a settled screen. The plain rows check still fails when a card is put behind the rows.
- By hand in a debug build: two Play next sounds landed under Up next with shuffle on. After a forced stop, the queue order and the second copy of a repeated track were restored. Dragging 220 px at one-tenth speed moved a 90 second track by 2.0 seconds. Compared the glass with 1.0.2 over a high-contrast cover.
- The optimized APK is 1.0.3 (29) with ARM64 and x86_64 libraries, an intact ZIP, and the same permissions and signing certificate as 1.0.2. Installed it over 1.0.2 with three imported sounds. The library, current track and position were kept, and Home, Now Playing, precise scrubbing and Settings opened without a crash.
- Frame timing was not measured again on the final build. Physical phones, the Android 12 glass, older Android versions and large text were not checked for the final build.

## Sonicove 1.0.2

- All 13 JVM tests passed. Android lint reported 0 errors and 39 warnings. All 38 Android 15 x86_64 debug instrumentation checks passed in one run on the released source, including local soundtrack preservation, backup and native extractor startup. No live TikTok import was attempted.
- A new check that Settings rows sit directly on the page failed on 1.0.1 and passed after the cards were removed. The background check was rewritten for the AMOLED black switch, and failed before the switch existed.
- An earlier full run, before the switch was added, passed 36 of 38. Both failures were in the checks: one expected Liquid Glass without scrolling, the other expected an empty library.
- The optimized APK is 1.0.2 (28) with ARM64 and x86_64 libraries, an intact ZIP, and the same permissions and signing certificate as 1.0.1. Installed it over 1.0.1 on the Android 15 emulator without a crash. With AMOLED black on, tapping Midnight changed nothing. With it off, Midnight was applied.
- Reviewed the Settings list, all six pages, the four Appearance tabs, My colors and the Effects sheet by eye in debug builds. Frame timing, large text, physical phones and older Android versions were not tested for this release.

## Sonicove 1.0.1

- All 13 JVM tests passed. Android lint reported 0 errors and 39 warnings. All 37 Android 15 x86_64 debug instrumentation checks passed in one run on the released source, including local soundtrack preservation, backup and native extractor startup. No live TikTok import was attempted.
- Eight new checks failed on 1.0.0 before the changes and passed after them. They cover the shared header and returning to the Settings list, One color, My colors, background brightness, background color, the running sleep timer, deleting equalizer presets and typing a preset name above the keyboard. The average light along the right screen edge was 45.7 in Settings and 56.1 on Home. It is now 56.1 in Settings, Home, Library and Playlists.
- Earlier full runs had one or two failures. The transparency check had to scroll further, because the color choices now come first. The preset check read a field that was partly behind the navigation bar. The warning about built-in preset names moved into the field label so that it cannot be hidden.
- The optimized APK is 1.0.1 (27) with ARM64 and x86_64 libraries, an intact ZIP, and the same permissions and signing certificate as 1.0.0. Installed it over 1.0.0 on the Android 15 emulator. On an optimized build that differed only in the spacing of one Import heading, imported a local file, played it and checked Settings, the three color choices and the sleep timer without a crash.
- Reviewed all Settings pages except Downloads & imports by eye, two of the new backgrounds, and Settings at 320 × 569 with 130% text. Frame timing, physical phones and older Android versions were not tested.

## Sonicove 1.0.0

- All 13 JVM tests and all 29 Android 15 x86_64 debug instrumentation tests passed in one run per suite. The Android run covered local soundtrack preservation, repeat and A–B preview, search, playlist selection, Settings navigation, both glass styles and native extractor startup. No live TikTok import was attempted. Tests now wait for the displayed trim range and refresh stale accessibility nodes while navigating.
- Release lint passed. Debug lint reported 0 errors and 26 warnings. The optimized APK is version 1.0.0 (26) with ARM64 and x86_64 libraries. ZIP integrity and signature checks passed. The permissions and signing certificate match the published 0.9.9 preview. Installed 1.0.0 over 0.9.9 and opened MainActivity on the Android 15 emulator.
- Reviewed all six Settings sections in the optimized APK using a synthetic library, including both glass styles at 55% transparency, the pinned preview while scrolling, the equalizer and the storage and restore actions. Checked 320 × 640 at 130% text size. A separate debug run showed the glow speed control appearing after enabling Animated glow.
- Android flagged 41 of 127 frames during an initial secondary-page sample. With an empty library and six open/back cycles through Appearance, Playback and Library, RC2 recorded 77 of 233 janky frames and 1.0.0 recorded 36 of 295. A further 1.0.0 sample with the mini-player recorded 31 of 322. These are short emulator samples with varying host load, not a controlled phone benchmark. Physical-device timing, predictive back cancellation on a phone and older Android versions remain unverified.

## Sonicove 1.0.0 RC2

- All 13 JVM tests passed. Android lint reported 0 errors and 37 warnings. Verified the optimized local APK as 1.0.0-rc2 (25), with ARM64 and x86_64 libraries, intact ZIP and the RC1 signing certificate.
- Android 15 x86_64 debug instrumentation passed 25 of 29 on the first run. Playlist selection, Quick Search and the effects/sleep timer check passed in isolation. The A–B preview test timed out twice with the full 45-second range displayed. It passed after adding an assertion that waits for the requested 0.500–1.900 second range before starting the loop. Playback code was unchanged. No clean single run of all 29 was established. Native extractor startup passed, live TikTok import was not attempted.
- Reviewed the menu, all six destinations, both glass styles, Bass and Voice curves and ranked play counts in the optimized APK using a synthetic library. Debug checks also covered Appearance tabs and 320 × 640 at 130% font scale. The optimized emulator recorded 12 of 114 janky frames on the secondary pages and 19 of 291 over six open/back cycles through Appearance, Playback and Library. These samples are not physical device benchmarks. No S25 Ultra or older Android testing.

## Sonicove 1.0.0 RC1

- All 29 Android 15 x86_64 debug checks passed across runs. The first group covered 12 foundation tests including native extractor startup. A separate run passed all 14 UI tests, both repeat tests and the theme test. Earlier attempts included emulator shutdowns, intermittent queue, timing and stale accessibility results, and an outdated uppercase Equalizer assertion. The final run used the revised drag handle and refreshed screen bounds, with the assertion matching the redesigned heading.

- All 13 JVM tests passed. Android lint reported 0 errors and 37 warnings. The optimized local APK identifies as 1.0.0-rc1 (24), contains ARM64 and x86_64 libraries, passes ZIP and signature verification and matches the 0.9.1 preview signing certificate.
- Reviewed the redesigned Settings index, all six destinations and the four Appearance tabs on Android 15. Also checked a compact 320 × 640 viewport with enlarged text. On the optimized APK with a synthetic 12-track library, checked Home, playback, long-title expansion, Settings, both glass choices, Library search and dock search. No crash appeared in the crash log during these checks.
- For two player open/back cycles per style on the Android 15 x86_64 emulator, Android flagged 10 of 131 frames with Frosted Glass and 6 of 89 with Liquid Glass as janky. These short samples show occasional missed frames and cannot predict S25 Ultra performance. No physical phone, older Android version or live TikTok import was tested.

## Sonicove 0.9.9 preview

- All 13 JVM tests passed. Android lint reported 0 errors and 37 warnings, the same count as 0.9.1. Verified the optimized APK as 0.9.9 (23), with ARM64 and x86_64 libraries, an intact ZIP, the same permissions and the same signing certificate as 0.9.1.
- All 29 Android 15 x86_64 debug instrumentation checks passed in one run, including native extractor startup. Earlier runs had failures. Three were faults in the checks: one assumed its own track was last in the library, and the slowed-down bar check changed the animation speed while the app was closed. Once, `libraryClearsPlayerAndLongTrackKeepsControls` timed out while moving a queue row. The cause was not found, and it passed in every later run. No live TikTok import was attempted.
- New checks for the cover staying in its ring during swipes, the order of the corner styles, the contents of Effects and the way the navigation bar leaves the screen failed before the changes and passed after them. The swipe check also requires the player to follow a pull, which was not seen failing on its own.
- 0.9.9 was first published with a navigation bar that never hid. That was a misreading of the report, and the APK was replaced. Hiding is back. The bar used to stop at the gesture area, where its last strip vanished in one frame. It now slides through that area and fades. Filmed in slow motion over white covers.
- Filmed swipes, partial and full pulls, opening, closing, Edit sound and the way back on the emulator. This also found the Home page flashing behind the editor for one frame, which was fixed and filmed again.
- First Now Playing opening after a cold start, optimized builds, code compilation reset, four starts each. Longest app-side frame, median: 103 ms on 0.9.1 and 32 ms on 0.9.9. Later openings: 13 ms on both. An earlier 0.9.9 round, started while the computer was still busy, had a median of 49 ms with one 169 ms frame.
- The replacement APK measured 33 ms for the first opening and 20 ms for later ones, four starts, without a new 0.9.1 comparison. Installed it over the first 0.9.9, then hid and restored the bar and opened Now Playing and Effects without a crash. The first 0.9.9 build was also installed over 0.9.1 and opened Now Playing, the editor, Library, Settings and About. Physical phones and older Android versions were not tested.

## Sonicove 0.9.1 preview

- All 12 JVM tests passed. Android lint reported 0 errors and 37 warnings, 15 of them notices about newer dependency or plugin versions. Verified the optimized APK as 0.9.1 (22), with ARM64 and x86_64 libraries, an intact ZIP, the same permissions and the same signing certificate as the published 0.9.0.
- All 25 Android 15 x86_64 debug instrumentation checks passed in one run starting from cleared app data. Only the version number and release notes changed afterwards. These include soundtrack preservation, repeat, backup and native extractor startup. In an earlier run on a populated library, `selectingSoundsKeepsContextAndPlaylistPickerAppendsInOrder` and `libraryClearsPlayerAndLongTrackKeepsControls` failed. Both passed on cleared data. No live TikTok import was attempted.
- The visual pass found that quick search from Library could lift the search bar about 655 px too high and hide the results until the keyboard closed. The published 0.9.0 did not do this in four tries. The main activity now declares `adjustResize`. A new check failed before the change and passed after it.
- Installed the optimized APK over 0.9.0 with a populated library, then checked a cold start, search, playback, Now Playing and the editor without a crash. Compared Import, Playlists, Queue and the editor with 0.9.0, and checked the other pages, sheets, dialogs and both glass styles. Checked Home, Now Playing, the editor and Queue at 320 × 640 with 130% text.
- Player opening, paused, five openings per run, alternating builds on an emulator with host graphics. Longest app-side frame: 167 and 158 ms on 0.9.0, 155 and 26 ms on the new build. This does not establish a speedup. The first opening can still drop frames. Physical phones and older Android versions were not tested.

## Sonicove 0.9.0 preview

- All 8 JVM tests passed. Android lint reported 0 errors and 22 warnings. Verified the optimized APK as 0.9.0 (21), ARM64 and x86_64, with an intact ZIP and the same signing certificate as 0.8.8.
- All 18 Android 15 x86_64 debug instrumentation checks passed on the first UI build, including repeat, soundtrack preservation and native extractor startup. After the title fade, sheet contrast and compact header adjustments, all 6 player checks passed across runs. One emulator closed during the rerun. Five passed together on a populated emulator. The remaining check looks for “Library row 1” at the end of the list, where separate visual test tracks appeared instead. It passed with its own fixtures in isolation. No live TikTok import was attempted.
- The first optimized build crashed when opening Now Playing with an uncached waveform. The optimizer had removed a ZIP field constructor used by reflection. Kept those constructors and verified the rebuilt APK on fresh app data with local test tracks. Playback, pause, Now Playing, the queue and the editor waveform worked without another crash.
- Visually checked Home, Library list and grid, the final row above the dock, a slowed tab switch, both glass finishes at 55% transparency, Settings and About. Also checked the player, queue and Appearance at 320 × 640 with 130% text. No extra capsule appeared under the gesture bar when the dock slid away.
- Optimized emulator samples at normal animation speed, 392 × 850. Android flagged 24/239 then 1/255 frames during Liquid scrolling, and 30/212 then 21/244 during Frosted scrolling. For two player open/close cycles per sample, Liquid recorded 32/69, 12/93 and 9/87. Frosted recorded 16/123 and 8/124. The first Liquid sample was particularly uneven. The emulator showed system responsiveness warnings during setup. Load and warm-up varied, so these samples cannot establish a speedup on a physical phone. The S25 Ultra and older Android versions were not tested.

## Sonicove 0.8.8 preview

- All 8 JVM tests passed. Android lint finished with 0 errors and 22 warnings. The optimized preview is 0.8.8 (20), with ARM64 and x86_64 libraries. Verified ZIP integrity and a certificate match with 0.8.7.
- All 18 Android 15 x86_64 debug instrumentation checks passed across runs. Selection, search and replay passed on the initial UI build. The gesture and editor transport checks passed on retry. The initial emulator session closed during testing. In the long-title and queue check the 45-second fixture ended before reorder, changing the active row. With a longer test fixture the check passed, including reorder, disabled Save, Undo, shuffle order and moving a shuffled track. All 10 foundation checks and both repeat checks passed together on the final app code. These include local soundtrack preservation and native extractor startup. No live TikTok import was attempted.
- Installed the initial debug preview over 0.8.7. Installed the optimized APK over the final 0.8.8 debug build and verified a cold start with a populated library, local playback, expansion and collapse, Library list and grid, and Settings. Checked Appearance at 320 × 640 with 130% text, and compared Liquid and Frosted Glass on the debug build.
- On the emulator, the optimized build recorded 164 janky frames out of 423 during a mixed playback, player and Library sample. The debug scrolling sample also took longer than the earlier 0.8.7 run. Host load and timing differed between runs, so these results do not establish a speed improvement. Physical devices, including the S25 Ultra, and older Android versions remain untested.

## Sonicove 0.8.7 startup

After the animation optimizations, verified both glass styles visually on Android 15. Mini-player replay, selection, scrolling and queue checks passed. The interrupted expansion drag timed out once and passed on an isolated retry. No S25 Ultra frame timing was measured.

On Android 15 x86_64, upgraded 0.8.6 to the first 0.8.7 build and installed the refined build over it. Captured cold starts with an empty library and with two local sounds. At 2× animation duration the final wave stayed centered through the splash handoff, lifted above the name and faded into populated Home without an empty-library frame. Returning from the launcher reused the activity (HOT). All 8 JVM tests and both local import device tests passed. Lint reported 0 errors and 22 warnings. Verified APK 0.8.7 (19), ZIP integrity and matching 0.8.6 signing certificate. Physical devices, older Android versions and live imports were not tested.

## Sonicove 0.8.6 UI preview

- All 8 JVM tests passed. Android lint reported 0 errors and 22 warnings. Verified the 0.8.6 (18) debug APK, ZIP integrity, arm64-v8a and x86_64 libraries, portrait declarations and matching 0.8.5 signing certificate. An earlier 0.8.6 build installed over 0.8.5 on Android 15 x86_64.
- Compared Liquid and Frosted Glass in the emulator, reduced the grain and darkened the gaps around the dock. Checked the previous and next buttons in Frosted, saved appearance choices, mini-player replay, scroll hiding and recovery, the final library row, long titles, queue reorder and Undo. At 320 × 640 with 130% text, the import action stayed above the keyboard and a 00:03.723 trim start survived visiting Import.
- An editor preview briefly left no matching library track. Back skipped Now Playing until the empty-queue check was limited to Queue. The gesture and editor tests passed after that fix, including preview restoration, live pitch and speed, the exact 00:04.784 trim start and Import → Now Playing → Import → Home.
- The search test caught a stale Home destination. After the correction it passed the Home and Library return paths, selection across tab changes and finding an unliked sound during a Liked filter, then restoring the filter on close.
- All 6 UI cases passed on the final APK in separate runs. One interrupted-expansion test timed out waiting for the header to follow the drag. It passed unchanged on an isolated retry. Emulator runs were split after disconnects. All 10 foundation checks and both repeat checks passed before the final navigation correction. These included offline extractor startup. No live TikTok import, physical-device frame timing or pre-Android 12 rendering check was performed.

## Sonicove 0.8.5 UI preview

- All 8 JVM tests passed, including all 24 greeting hours and trim timestamp conversions. Lint reported 0 errors and 22 warnings, including warnings about fixed portrait orientation and the translucent share activity. Verified the 0.8.5 (17) APK, ZIP integrity, both portrait declarations and the same signing certificate as 0.8.1. The in-place upgrade succeeded on Android 15 x86_64.
- After emulator disconnects, all 6 UI cases passed in separate runs. At 392 × 850 the Library scrolled behind Liquid Glass, the navigation bar hid and returned on reverse scroll, the mini-player moved with it, and the final row menu cleared the player. Checked the two glass styles and saved settings, search, playback gestures, queue reorder and Undo, and editor preview restoration. The scroll test refreshes cached accessibility positions and waits for the last row to clear the player.
- With auto-rotate on, the app stayed in portrait for both sideways sensor positions. Home showed Good night and a moon at 11:39 p.m. Dragging the waveform handles changed the selection from 00:00.000–00:15.046 to 00:03.948–00:10.384. Search showed the matching row above the keyboard at 320 × 640 and 130% font size.
- All 10 FoundationTest cases passed, including both share flows, local imports, rendering, backup and extractor startup. The emulator disconnected during the subsequent repeat run. Both repeat cases passed separately on a fresh emulator. No live TikTok import, pre-Android 12 glass check or physical-device motion measurements were performed.

## Sonicove 0.8.1 repeat fix

On Android 15 x86_64 the regression test prepared a previous track, replaced it and requested two repeats. Version 0.8.0 timed out after eight wraps. After upgrading to 0.8.1, both repeat tests passed and the counted test passed again separately with exactly two wraps and repeat off. All six JVM tests passed. Lint reported 0 errors and 16 warnings. APK version, ZIP integrity and signing certificate continuity were verified. No live imports were tested.

## Sonicove 0.8.0 UI preview

- Built the debug APK and instrumentation APK. All 6 JVM tests passed. Android lint reported 0 errors and 16 warnings. ZIP integrity and signature checks passed. The APK identifies as Sonicove 0.8.0 (15), package `com.tronix.app`, launcher `.MainActivity`, with the same debug certificate as 0.7.0. Installing the final APK over 0.7.0 succeeded on a temporary Android 15 x86_64 emulator.
- After restarting an interrupted emulator run, all 6 PlayerChromeTest cases passed at 392 × 850. The new test uses ten tracks, scrolls the last row above the mini-player, taps the last row's menu, opens Now Playing and Effects, checks Trim, Effects and Export, then moves a queue row while preserving the current track. The settings test verifies Frosted Glass and 80% transparency in DataStore and checks style, intensity and density after activity recreation.
- A smaller 360 × 780 run at 130% font size during development exposed cramped queue actions and a drag targeting the wrong row. After using the row menu and track-specific handles, the small-screen test passed. Both lines of the title, playback controls and all four dock labels fit. On the final build, visual checks covered the Library fade and end gap, Liquid Glass and Frosted Glass, and moving artwork colors in Now Playing. No physical-device frame pacing or haptics measurements were made.
- All 10 FoundationTest cases passed, including local imports, backup, rendering and extractor startup. No live TikTok import was attempted. The natural queue boundaries test passed. The finite two-repeat test failed in the combined run, passed in isolation, then failed again after playing other media. It continued past two repeats with the loop counters cleared. The 0.7.0 APK also reproduced the failure after playing another track. The playback service is unchanged in this UI update.

## Sonicove 0.7.0 UI preview

- The debug APK built successfully. All six JVM tests passed. Android lint reported 0 errors and 18 warnings, including two suggestions to defer reading animation offsets until layout.
- APK inspection confirmed version 0.7.0 (14), package `com.tronix.app`, launcher `.MainActivity`, and the same verified signing certificate as 0.6.6. Installation over 0.6.6 succeeded on a temporary Android 15 x86_64 emulator at 392 × 850.
- The first UI run missed two Appearance controls after fixed-distance swipes. After scrolling the Settings viewport to the required controls, all five PlayerChromeTest tests passed in the final run. Coverage included settings persistence, library and playlist actions, quick search and tab restoration, gestures and scrubbing, end-of-queue replay, Play/Pause after preview, live speed and pitch, and restoration of playback parameters.
- Visual checks covered Home mosaics with test covers, Now Playing, the mini-player, the keyboard and expanded search, the Settings menu, the live Appearance sample, glow controls, and editor sliders. Physical-device frame pacing and haptics remain unverified. These UI checks did not test extractor startup or a live TikTok import.

## Tronix 0.3.1 launcher fix

The 0.3.0 APK had a malformed launcher category (`android:intent.category.LAUNCHER`), so Android installed the package without registering an app-drawer launch target. The 0.3.1 manifest uses `android.intent.category.LAUNCHER`. Android `aapt dump badging` reports `com.tronix.app.MainActivity` as the launchable activity, and `apksigner verify` passes with the Android debug signer. The five JVM tests and lint completed successfully. No device or emulator was connected for an install/launch check. This verifies launcher metadata only; it does not test extractor startup or a live TikTok import.

Android 15 x86_64 emulator. PASS entries below were exercised by the instrumentation suite. The M4A fixture covers the Opus-or-M4A case. Bluetooth and One UI require a physical device.


### Import tests

| Test | Result |
| --- | --- |
| Share a standard public TikTok video URL to Tronix. | PASS |
| Share a supported shortened TikTok URL. | PASS |
| Import a URL manually. | NOT TESTED |
| Import a local MP4 video. | PASS |
| Import an existing MP3 file. | PASS |
| Import an existing Opus or M4A file. | PASS |
| Import multiple local files. | PASS |
| Import the same URL twice. | PASS |
| Import an identical audio file twice. | PASS |
| Handle an invalid URL. | PASS |
| Handle a video without audio. | PASS |
| Cancel an ongoing import. | NOT TESTED |
| Retry a failed import. | NOT TESTED |

### Offline tests

| Test | Result |
| --- | --- |
| Import an audio file. | PASS |
| Enable airplane mode. | PASS |
| Play the imported audio. | PASS |
| Seek within the audio. | PASS |
| Restart the application. | NOT TESTED |
| Verify the file remains accessible. | NOT TESTED |
| Verify its artwork remains visible. | NOT TESTED |
| Verify playlists remain functional. | NOT TESTED |

### Playback tests

| Test | Result |
| --- | --- |
| Lock the screen during playback. | NOT TESTED |
| Minimize the application during playback. | PASS |
| Use media notification controls. | NOT TESTED |
| Use Bluetooth or headphone controls when available. | NOT TESTED |
| Test shuffle. | NOT TESTED |
| Test repeat modes. | NOT TESTED |
| Reorder the queue. | NOT TESTED |
| Test interruption by another audio application. | NOT TESTED |

### Editor tests

| Test | Result |
| --- | --- |
| Generate a waveform from actual audio. | PASS |
| Trim a specific region. | PASS |
| Loop a selected segment. | NOT TESTED |
| Change playback speed. | NOT TESTED |
| Change pitch independently. | PASS |
| Apply bass boost. | PASS |
| Apply volume boost. | PASS |
| Apply reverb. | PASS |
| Apply fades. | PASS |
| Export edited audio. | PASS |
| Verify the exported audio actually contains the selected processing. | PASS |
| Verify the original audio remains unchanged. | PASS |

### Backup tests

| Test | Result |
| --- | --- |
| Create a backup. | PASS |
| Restore into an empty library. | NOT TESTED |
| Merge with an existing library. | PASS |
| Verify playlist ordering. | NOT TESTED |
| Verify artwork. | PASS |
| Verify audio file checksums. | PASS |
| Reject a corrupted backup. | PASS |
| Ensure a failed restoration does not destroy existing data. | PASS |

### UI tests

| Test | Result |
| --- | --- |
| Verify dark mode. | NOT TESTED |
| Verify AMOLED mode. | NOT TESTED |
| Verify dynamic artwork colors. | NOT TESTED |
| Verify small-screen layouts. | NOT TESTED |
| Verify system navigation insets. | NOT TESTED |
| Verify activity recreation. | PASS |
| Verify empty states. | PASS |
| Verify loading states. | NOT TESTED |
| Verify error states. | NOT TESTED |

## Delivery build

Five JVM tests and nine Android instrumentation tests passed. The DSP test measured gain, bass response, pitch, duration, fades, reverb tail and peak limits in decoded output. The debug build and lint completed with zero lint errors and 22 warnings. The delivered APK installed and cold-launched on Android 15. The home screenshot records the fresh installation on a 320 × 640 emulator.

## Live TikTok check — 2026-12-08, build 2

The supplied vt.tiktok.com share resolved to photo post 7713650304541134119. A cold Android ACTION_SEND with the original short URL completed on the Android 15 emulator. After enabling airplane mode and tapping Play sound, the media session reported PLAYING for that post with 17.55 seconds buffered. A separate download from the same post contained 17.57 seconds of AAC. Immediately after leaving airplane mode one short-link resolution failed. With Wi-Fi restored, sharing it again reported Duplicate and offered Play sound and Keep both.

## TikTok acceptance procedure

1. On the Galaxy S25 Ultra, install the preview and share an accessible video you are authorized to save using **TikTok → Share → Tronix**.
2. Wait for Completed. Play the sound and compare the voiceover, edit and duration with the video.
3. Enable airplane mode, restart Tronix, open the library and seek within the sound.
4. Reconnect and share the shortened URL for the same video. Check that Tronix offers the existing sound before downloading again.

## Regular video — build 3

An Android ACTION_SEND delivered the [Hank Green video](https://www.tiktok.com/@hankgreen1/video/7047596209028074758) to the app on the Android 15 emulator. The import completed. The independently downloaded source had an HEVC video stream and 44.1 kHz stereo AAC. Build 2 retained the compressed audio packets but lost the starting AAC skip metadata. Build 3 preserves that timing during stream copy.

The stored M4A and original video audio stream both produced SHA-256 `addb5d79a8f214643fd1507f74466f228c830b495dd7bfdcb02b2279284bdaed` for the compressed AAC payload and `d6b9302ca3a4d7c714f8ddd55c61d550e25ca9958b21285a39482ec1203ca4ef` for decoded signed 16-bit PCM. With airplane mode enabled and Wi-Fi and mobile data disabled, Play sound started the media session for that same post and buffered 21.247 seconds. Physical speaker output was not measured.

## Live TikTok check — 0.2.0 preview

A fresh Android ACTION_SEND of the regular video linked above completed on the Android 15 emulator. The stored audio was 44.1 kHz stereo AAC. Its decoded PCM SHA-256 was `d6b9302ca3a4d7c714f8ddd55c61d550e25ca9958b21285a39482ec1203ca4ef`, matching the independently downloaded source verified for build 3. The instrumentation check that starts the bundled extractor and reads its version is a separate test.

## Tronix 0.2.0 preview acceptance

- Build and inspection passed. Five JVM tests passed. Lint reported 0 errors and 10 warnings. The preview is package `com.tronix.app`, version code 4, with Android 9 as the minimum and both ARM64 and x86_64 runtimes. The APK signature verifies and matches the 0.1.0 preview signer.
- The Android 15 and Android 11 emulator runs covered the nine foundation tests and the player interaction test. The player test exercised rapid Back and reopen, dismissal by button and swipe, canceled and short drags, a track change during expansion, and missing artwork. The same session continued playing without a seek, timeline, shuffle, repeat, or play-state event during the navigation checks.
- The scrubber stayed near the held touch position and committed one seek on release. Leaving a loop preview restored the previous track, queue, paused position, shuffle, and repeat. The foundation tests covered local video and audio import, Android share intents, playback in the background, waveform rendering, audio export, and backup and restore.
- Checked the blurred glass on Android 15 and tinted fallback on Android 11, with bright artwork, dark artwork, and AMOLED in the player. The Android 11 interaction test ran with the system animation scale set to zero. The Android 15 run exercised Tronix’s Reduce motion preference.
- Installing 0.2.0 over 0.1.0 preserved a seeded sound, playlist, and playlist order. The audio and artwork SHA-256 values matched across the upgrade.
- Physical-device verification remains for GPU smoothness, TalkBack, lock-screen controls, and Bluetooth.

## Tronix 0.2.1 preview

The v0.2.0 baseline played through all six combinations of repeat-one, repeat-all, and repeat-off in single- and two-sound queues on Android 15. The old Play handler issued only play() for an ended sound, and the service initialized repeat from its default. Version 0.2.1 uses Media3’s play/pause handling and saves normal-session repeat and shuffle independently of editor preview.

The in-place Android 15 upgrade from v0.2.0 preserved seeded sound and playlist records, member order, audio and artwork hashes, and the appearance preference file. The APK uses the same debug signer as v0.2.0.

Android 15 software-rendered emulator frame timings used Android Window FrameMetrics during drag, reversal, and scrolling scenarios. With the precomputed blurred backdrop and thumbnail cache, player p95 moved from 370.7 ms to 270.1 ms across the two runs. Library scrolling p95 moved from 134.4 ms to 129.9 ms. These measurements were collected on an x86_64 emulator. The 8.3 ms frame budget for 120 Hz and physical Galaxy S25 Ultra behavior remain unverified.

The bundled extractor startup check read version `2026.12.06`. In a separate live Android 15 check on the signed 0.2.1 APK, Android sharing first reported the known TikTok video `7047596209028074758` as a duplicate. **Keep both** then completed a fresh import. The decoded audio SHA-256 was `d6b9302ca3a4d7c714f8ddd55c61d550e25ca9958b21285a39482ec1203ca4ef`, matching the source verified for build 3.

The final build passed APK inspection and all five JVM tests. Lint reported zero errors and 12 warnings. APK inspection found both ARM64 and x86_64, and all 17 bundled native and extractor entries matched v0.2.0. Room remains on schema version 2.

Android 15 checks exercised the six natural-end repeat cases, replay through the mini-player, a real A–B loop wrap, editor state restoration, and transport continuity during player gestures. The foundation coverage included local imports, sharing, background playback, export rendering, backup and restore, and extractor startup.

The Android 11 player interaction test passed with the system animation scale set to zero. It covered the tinted fallback, drag cancellation, collapse and reopen, scrubbing, an A–B loop wrap, and editor preview restoration.

On Android 15, all 13 distinct instrumentation checks passed across the full run and the targeted UI rerun. The UI rerun covered sound selection on Home, Library, and a playlist, collapse back to Library, Settings, and the playlist, searchable adds to empty and populated playlists, duplicate marking, append order, menu likes and unlikes, metadata dialog entry, queue insertion and append, and restoration of the glass and density choices after activity recreation.

At a 320 × 640 dp emulator viewport with font scale 1.25, the sound sheet launched the system artwork picker, share chooser, and export picker. The delete confirmation opened and was canceled. External file selection and a full round trip through every remaining sound action still require verification.

## 0.2.1 follow-up — save confirmation and playback chip

The Import history card now marks a completed save with a green check and **Saved**, shows the saved sound and artist, and offers Play sound plus a Sound menu that opens the existing sound actions. This keeps saving separate from playback so an import does not replace or start the active queue.

The Media3 session now provides a resume-app PendingIntent and explicit display title alongside the existing track title and artist metadata. Android creates the home-screen media chip while a track is actively playing; saving alone does not start playback. The in-app mini-player remains attached to the current library item and can be used while playback is paused.

The follow-up build compiled, assembled, and passed lint with 0 errors and 12 warnings. All five JVM tests passed. The 0.2.1 debug APK signature verifies, with version code 5, version 0.2.1, min SDK 28, and target SDK 37. This follow-up was not installed on a device in this session, so the Saved card appearance and Android media chip still need a device smoke check.

## Tronix 0.3.0 preview

All five JVM unit tests, lint, and all 15 instrumentation tests passed on the Android 15 x86_64 emulator (`RusonixGlass35`), including the new translucent `ShareActivity` auto-close import test, the 2-repeat finite loop playback boundary test, and the Now Playing `Loop` options sheet test (`Off`, `Infinite`, `1 time`, `2 times`, `5 times`, `10 times`, `25 times`, `All`). Bundled `yt-dlp` startup (`2026.12.06`) passed via `nativeExtractorStarts`; a live network TikTok share-sheet download and physical Samsung One UI 7 status-bar pill / notification tap still require physical device verification.

## 0.6.0 Flow preview

Final APK version code 10, SHA-256 `4787c3d58ed5a2b3d805e24535586c520c2f467681f24e43111169b52c76155a`. The launcher, arm64-v8a and x86_64 entries were present. The signature verified with the same debug certificate as the 0.5.0 UI fix. Six JVM tests passed. Lint reported 0 errors and 30 warnings.

The final build limits the Settings Back handler to visible Settings screens. The playlist and Settings recreation check passed in isolation. On a fresh Android 15 session at 420 × 1000 dp all 15 device checks passed across runs. The combined run passed the ten foundation checks and two player checks, then timed out on A–B playback with the editor still displaying the full 45-second range. The command ended before the repeat suite completed. A separate run of the gesture/editor check and both repeat checks passed 3/3. The intermittent range issue remains unresolved.

Android 15 x86_64, temporary read-only emulator sessions. The initial session closed during instrumentation. In the next run all ten FoundationTest checks passed, including local soundtrack preservation, waveform and DSP rendering, Android sharing, backup and rollback, playback and extractor startup. No live TikTok import was attempted. Android system dialogs blocked three UI checks and a repeat boundary check failed. Both RepeatPlaybackTest checks passed on retry. The mini-player replay and player gesture / editor restoration checks passed in a subsequent run at 420 × 1000 dp. These results span multiple runs.

On a 320 × 640 dp screen Settings was reachable. The [motion frames](0.6.0/movingA.png) and [second capture](0.6.0/movingB.png) showed the background at (6,83) changing from RGB (37,34,46) to (43,40,53) in the scaled captures. With Reduce motion enabled the same sample held at (39,36,48). This checks visible movement, not frame pacing. The [player capture](0.6.0/player.png) shows the seek controls and waveform at the larger viewport.

Still unverified on hardware: frame pacing, Bluetooth, widget controls, EQ output, audible crossfade continuity and sleep timer expiry. No end-to-end pass for every new bulk action, cover picker, undo or comparison control.
