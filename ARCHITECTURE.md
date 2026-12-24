# Architecture

The app uses a single Kotlin Android module. MainActivity receives native Android shares and connects Compose to a Media3 controller. The application owns Room and the serial import coordinator. UI state lives in Compose, library state in Room and appearance preferences in DataStore.

## Import

TikTokProvider validates TikTok hosts and video paths, resolves supported short redirects and calls the packaged yt-dlp executable with structured arguments. Optional oEmbed metadata can supply a title and thumbnail. The download requests a combined video stream to preserve its actual soundtrack. Local imports copy the selected content URI while it is accessible.

MediaExtractor inspects actual tracks. AAC video imports stream-copy packets with FFmpeg and preserve the MP4 edit list using the audio sample rate as the movie timescale. Other supported codecs use the bundled FFmpeg runtime. Audio-only input retains its bytes. Imports check for matching source IDs and SHA-256 hashes, validate media, generate local artwork, move files to unique paths and then insert the Room row. Startup reconciles interrupted jobs and abandoned files.

## Playback and editing

Playback owns one ExoPlayer and MediaSession. The activity connects through MediaController. Android handles audio focus, media notifications and external media controls. The service saves the queue and position. Editor previews use the same service. Loop previews use Media3 clipping and repeat mode. Studio decodes PCM into a bounded peak envelope and caches it. Rendered edits run through an FFmpeg filter graph and a selected encoder. Originals remain available.

## Storage

Originals, derivatives and artwork reside under the app files directory. Room stores file references, metadata, playlists, membership, likes, import history and presets. The exported schemas are in app/schemas. Backup uses a versioned manifest and checksums, stages archive entries and validates audio before applying Room changes. The Android document picker controls external destinations. Sharing grants access to an individual cache export through FileProvider.
