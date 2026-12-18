# Architecture

| Area | Implementation |
| --- | --- |
| Import | `MainActivity` opens the system file or directory picker. `BookStore` validates, deduplicates and stores files on a serial I/O queue. |
| Library and progress | SQLite `library.db` stores books, chapters, offsets, sorting and character sets. Text and original inputs are stored by hash. |
| TXT | `TextTools` detects BOMs, character sets and languages, and supports manual decoding. `TextTools.ChapterModel` identifies chapters. |
| EPUB | `EpubBook` enforces archive resource limits, reads OPF and spine data, parses NCX/NAV and records placements for local images. Each book uses one set of UTF-16 offsets for the display, progress and narration. |
| Illustrations | `Illustration` stores a small per-text index. `IllustrationSpan` reserves space during pagination. `IllustrationLoader` decodes sampled bitmaps from the original EPUB on a worker with a bounded cache. `IllustrationPreview` handles zoom and pan. |
| Reader | `Reader` handles navigation and narration highlighting. `ReadingPage.Paginator` lays out pages. `Panels` manages appearance and narration settings. |
| Narration | `SpeechService` manages the foreground media session, audio focus and sleep timer. `NarrationText` segments text; `LocalPlayback` queues PCM audio. |
| Offline engines | `LocalVoice` manages Kokoro and Supertonic sessions. `VoiceVoxClient` communicates with separate standard and compatibility VOICEVOX service processes. |
| VoiceStudio | `Synthesis` calls model, voice and synthesis endpoints. `VoiceStudioConnection` handles HTTPS and explicitly approved LAN HTTP addresses. |
| Models and permissions | `VoicePacks` checks download sizes, SHA-256 hashes and completion markers. `QuietMonitor` measures ambient sound only when enabled. |
| Language | `AppLanguage` uses the system app language or app preference and loads English or Chinese resources. |

`MainActivity` posts book loading and imports to the serial library I/O queue and applies screen updates on the main thread. Each open request carries a screen token so a late result cannot reopen a book after the user has returned to the shelf. `SpeechService` tracks the generation of the current narration request so that loading and playback callbacks for an earlier request do not update the new one.

## Data and backups

Books and progress are stored internally. System cloud backup is disabled. A planned manual export would use the system file picker to save books, progress and reading settings, with version and archive validation on import. API keys and Android Keystore data are managed separately.
