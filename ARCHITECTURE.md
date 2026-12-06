# Architecture

| Area | Implementation |
| --- | --- |
| Import | `MainActivity` opens the system file or directory picker. `BookStore` validates, deduplicates and stores files on a serial I/O queue. |
| Library and progress | SQLite `library.db` stores books, chapters, offsets, sorting and character sets. Text and original inputs are stored by hash. |
| TXT | `TextTools` detects BOMs, character sets and languages, and supports manual decoding. `ChapterModel` identifies chapters. |
| EPUB | `EpubBook` enforces archive resource limits, reads OPF and spine data, parses NCX/NAV and produces text and chapter offsets. |
| Reader | `Reader` and `PageLayout` handle layout, pagination, progress and narration highlighting. `Panels` provides settings. |
| Narration | `SpeechService` manages the foreground media session, audio focus and sleep timer. `NarrationText` segments text; `LocalPlayback` queues PCM audio. |
| Offline engines | `LocalVoice` manages Kokoro and Supertonic sessions. `VoiceVoxClient` communicates with separate standard and compatibility VOICEVOX service processes. |
| VoiceStudio | `Synthesis` calls model, voice and synthesis endpoints. `VoiceStudioConnection` handles HTTPS and explicitly approved LAN HTTP addresses. |
| Models and permissions | `VoicePacks` checks download sizes, SHA-256 hashes and completion markers. `QuietMonitor` measures ambient sound only when enabled. |
| Language | `AppLanguage` uses the system app language or app preference and loads English or Chinese resources. |

Format parsing and model management live in separate classes. Callbacks preserve the ordering of work across the main thread, library I/O, inference and playback buffers. Adapter classes handle callbacks with mutable local state or more complex thread transitions.

## Data and backups

Books and progress are stored internally. System cloud backup is disabled. A planned manual export would use the system file picker to save books, progress and reading settings, with version and archive validation on import. API keys and Android Keystore data are managed separately.
