# Tronix 0.6.0 release recommendations

Reviewed the fixed 0.5.0 preview on a temporary Android 15 x86_64 emulator at 900 × 1800 and 680 × 1360 pixels. Screenshots are scaled down. The library contained the bundled 15-second Pulse study MP3 imported through Choose files.

## Fix before adding features

| Observed behavior | Proposed change and acceptance check |
| --- | --- |
| At 320 dp wide, the final Settings tab disappears on [Home](tinyhome.png), [Library](small.png) and [Playlists](tinyplaylists.png). | In PlayerChrome.kt reserve four equal touch targets. Hide the active label first. Verify all four tabs and Search at 320 dp with enlarged text and Spacious density. |
| The [forward button](chips.png) becomes an empty sliver after scrolling to the bottom. Even at the [larger size](player.png) the lower row starts partially offscreen. | In Pages.kt remove the second Queue shortcut, keep the header shortcut, and give both seek buttons equal room. Verify 5, 10, 15 and 30 seconds. Replace the fixed Forward10 icon when the step differs. |
| [Settings](speed.png) displays 1.3× for 1.25×. SettingsPage.kt writes DataStore and Playback.kt reads defaultSpeed from a separate preferences file. | Show exact values and use one saved source. Select 1.25×, restart the service and compare the actual speed with Settings. Persistence finding is from code. |
| Search opens Library without a focused field. Back from Now Playing → Edit opens [Library](return.png). | Focus Search on explicit request, including when already on Library. Return from Editor to its entry screen with position and scroll intact. |
| [Home](mini.png) shows one track three times. Continue listening calls play with the full library and position zero in TronixScreen.kt. | Resume the existing queue and timestamp. Hide the redundant card for the current mini-player item. Verify a paused playlist stays in order. |
| [Import history](history.png) offers Retry for expired file access. The failure was triggered by an ADB share intent. The picker succeeded. | Offer Choose again for expired grants, retain Retry for temporary network errors. Check with an actual file-sharing app. |

## Features worth shipping

1. Split [Queue](queue.png) into Now playing and Up next. Add drag reorder with accessible move actions, undo removal and Save as playlist.
2. Add bulk Add to playlist in [Library](grid.png). Keep selected items visible across filtering, show the count and skip existing members.
3. Add a single original/edited comparison control in the [editor](export.png) that plays the same selection and preserves the original. Distinguish live controls from effects requiring a rendered preview.

Keep the [current appearance](settings.png) and artwork tint. Group settings into Appearance, Playback, Library and [Storage & backup](storage2.png) with summaries such as “1.25× · 10 s”.

## Coverage

Observed navigation, local file import, playback through the end, player collapse, Queue, Library list/grid, Playlists landing page, editor controls and Settings. Reviewed code for playback restoration, import errors, rendering and backup. Waveform completion, multi-item operations, actual export, backup round trip, live TikTok, physical-device performance, lock screen and Bluetooth remain unverified in this pass.
