# NexoTTS Changelog

## Stable Releases

### 2.3.0 (code 19 · pending)
- Added Multi-Speaker Script / Dialogue mode ([Speaker]: text) with per-role offline voice casting, configurable inter-turn pauses, loudness leveling, and combined WAV + SRT export.
- Upgraded Document Reader v2 with background 1-chunk prefetch for gapless reading, multi-document Bookshelf, chunk Bookmarks, and one-tap Audiobook (WAV + SRT) export to Library.
- Upgraded Voice Cloning Pro with .json backup/import, live DSP sample quality analyzer (SNR, clipping, active speech warnings), and multi-sample speaker embedding averaging (up to 3 extra samples).
- Added inline [nghỉ 0.5s]/[nghỉ 1s] pause tags across all offline engines, optional RMS/Peak loudness normalization, and automatic SubRip (.SRT) subtitle generation and export in Studio and Library.
- Added Android ACTION_PROCESS_TEXT ('Read with NexoTTS') and ACTION_SEND (text & TXT/PDF/EPUB) integration, plus upgraded System TTS service with onGetVoices(), language auto-routing, full ClonedVoiceTuning, and noiseScaleW sync.
- Added Library sequential playlist queue (Play All, Next/Previous, 0.75x–2.0x playback speed) in MiniPlayer and Now Playing, plus Pronunciation Dictionary JSON/CSV import/export and live listen preview.
- Enabled R8 code minification and resource shrinking for release builds with dedicated ProGuard keep rules for JNI, ONNX Runtime, Kotlinx Serialization, WorkManager, and PDF/EPUB extractors.

_No published releases yet._

## Beta Releases

### 2.3.0-beta.1 (code 20 · pending)
- Multi-Speaker Script / Dialogue mode with per-role offline voice casting and combined WAV + SRT export.
- Document Reader v2: gapless prefetch, multi-book shelf, bookmarks, and Audiobook WAV + SRT export.
- Voice Cloning Pro: JSON backup/import, real-time DSP sample quality meter, and multi-sample embedding averaging.
- Studio [nghỉ] pause tags, RMS/Peak loudness normalization, automatic .SRT export, Library playlist queue, Dictionary JSON/CSV I/O + preview, Android Share/ProcessText & System TTS sync, and R8 release minification.

_No published releases yet._

