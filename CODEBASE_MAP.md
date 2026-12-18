# NexoTTS — Codebase Map

> Handover map cho AI coding agent. Phiên bản hiện tại (`version.json`): Stable `2.5.0` (`versionCode=23`), Beta `2.6.0-beta.1` (`versionCode=24`).

---

## 1. Tech Stack & Build

- **Ngôn ngữ**: Kotlin `2.4.21` (Android/JVM) + C++17 (NDK/CMake `3.22.1` cho `libnexo_tts.so`). Không dùng Rust.
- **UI & Architecture**: Jetpack Compose (`composeBom 2024.09.00`, Material 3), Navigation Compose `2.8.9` (`@Serializable` type-safe routes), MVVM + manual DI (`AppContainer` trong `NexoTtsApplication.kt`, không dùng Hilt/Dagger).
- **Android / Gradle**: Gradle `9.3.1`, AGP `9.1.1`, `compileSdk = 36` (minor `1`), `targetSdk = 36`, `minSdk = 24`, Java `11`, `applicationId = "com.nexo.tts"`, `app` namespace giữ nguyên `"com.example"`.
- **Thư viện cốt lõi (`gradle/libs.versions.toml`)**:
  - Persistence: Jetpack DataStore Preferences `1.1.7` + file JSON (`kotlinx-serialization-json 1.8.0`). *Room có khai báo trong `libs.versions.toml` nhưng app không tạo Room DB riêng (chỉ giữ keep rules R8 cho WorkManager `WorkDatabase`).*
  - Background/Media: WorkManager `2.10.0` (custom init qua `Configuration.Provider`), Media3 Session `1.5.1` (`MediaSessionService`).
  - Native / ML: ONNX Runtime Android `1.22.0` (JVM/Kotlin cho VieNeu), CMake `FetchContent` biên dịch `sherpa-onnx v1.11.5` + `onnxruntime 1.17.1` static + `llama.cpp` (GGML Vulkan/KleidiAI) thành `libnexo_tts.so`.
  - Document & Networking: `pdfbox-android 2.0.27.0`, `commons-compress 1.27.1`, `mlkit-text-recognition 16.0.1`, OkHttp `4.10.0`.
  - Test: JUnit `4.13.2`, Robolectric `4.16.1`, `kotlinx-coroutines-test 1.10.2`.
- **Lệnh kiểm tra / build nhanh nhất**:
  - Full JVM + Robolectric UI tests (không cần NDK/emulator):
    `./gradlew :core:model:test :core:data:testDebugUnitTest :core:native-tts:testDebugUnitTest :app:testDebugUnitTest --console=plain`
  - Kiểm tra versioning & sinh changelog:
    `./gradlew validateAppVersion generateChangelog --console=plain && ./gradlew validateAppVersion -PreleaseChannel=beta --console=plain`
  - Kiểm tra governance CI/workflow:
    `python3 .github/scripts/test_lifecycle_system.py`
  - Build APK native (cần Android NDK + CMake + internet cho `FetchContent`; mặc định ABI `arm64-v8a`, có thể override `-PnexoNativeAbis=arm64-v8a,x86_64`):
    `./gradlew :app:assembleDebug` / `./gradlew :app:assembleRelease` *(chưa xác nhận chạy thực tế trong môi trường hiện tại — chỉ mới verify JVM compile/test).*

---

## 2. Module & Folder Map

```text
NexoTTS/
├── app/                         # Entry point, AppContainer (DI), Navigation 4-tab, Foreground/System Services, ProGuard
│   ├── src/main/java/com/example/
│   │   ├── MainActivity.kt      # NavHost 13 routes, Onboarding gate, locale wrapper, ACTION_SEND/PROCESS_TEXT
│   │   ├── NexoTtsApplication.kt# AppContainer, WorkManager Configuration.Provider, NotificationChannels
│   │   ├── ui/OnboardingScreen.kt # 1-screen onboarding khi chưa có model nào
│   │   └── service/             # NexoPlaybackService, SynthesisQueueService, NexoSystemTtsService, SynthesisCompletionNotifier
│   └── src/test/java/com/example/ # ExampleRobolectricTest.kt (E2E 4-tab UI test), ExampleUnitTest.kt
├── core/
│   ├── model/                   # Pure Kotlin JVM module: domain models, tag/pause/SRT parsers, text chunker & normalizer
│   ├── native-tts/              # C++/JNI engine (sherpa-onnx + llama.cpp), ONNX Kotlin engines (VieNeu), SeaG2p, Audio DSP/Player
│   ├── data/                    # Repositories (Settings/Models/Library/Document/Online/Update), EpubParser, QueueManager, ShareHelper
│   └── ui/                      # Shared Material 3 Theme, reusable components, Waveform, NowPlayingScreen, strings (en/vi), chime raw WAV
├── feature/
│   ├── studio/                  # Tab 1: StudioScreen, Quick Tags, SpeechPresetBar, SynthesisQueueSheet, DialogueScript, VoiceCloning
│   ├── reader/                  # Tab 2: BookshelfScreen, DocumentReaderScreen, ReaderViewModel
│   ├── library/                 # Tab 3 ("Audio"): LibraryScreen (list/search/multi-select Quick Share M4A/WAV), LibraryViewModel
│   ├── models/                  # Sub-screen từ Settings: ModelsScreen, ModelsViewModel, VoicePickerScreen/BottomSheet
│   └── settings/                # Tab 4: SettingsScreen (entry Models ở đầu), PronunciationDict, OnlineConfig, AboutScreen
├── gradle/
│   ├── libs.versions.toml       # Version catalog trung tâm
│   └── versioning.gradle.kts    # Đọc version.json -> gán versionCode/Name/Channel + tasks validateAppVersion/generateChangelog
├── .github/                     # CI, release-stable/beta workflows, scripts validate_workflows.py & test_lifecycle_system.py
├── version.json                 # Single source of truth cho version Stable & Beta
└── CHANGELOG.md                 # Tự sinh bởi task generateChangelog
```

---

## 3. Entry Points & Core Flows

### Khởi chạy & Routing
- `NexoTtsApplication` (`app/src/main/java/com/example/NexoTtsApplication.kt`): tạo 3 notification channels (`nexotts_playback_channel`, `nexotts_queue_channel`, `nexotts_completion_channel`), khởi tạo lazy `AppContainer`, cung cấp `WorkManager` config (vì `WorkManagerInitializer` đã bị gỡ trong `AndroidManifest.xml`).
- `MainActivity` (`app/src/main/java/com/example/MainActivity.kt`):
  - Wrap `LocalContext`/`LocalConfiguration` theo `settings.language` (`VI`/`EN`/`SYSTEM`).
  - Gate `OnboardingScreen` khi `!settings.onboardingCompleted && installedModelCount == 0`.
  - Quản lý 4 tab chính (`RouteStudio`, `RouteBookshelf`, `RouteLibrary`, `RouteSettings`) với `NavigationBar` (<600dp) / `NavigationRail` (>=600dp), mini-player (`NexoMiniPlayer`), và 9 sub-routes (`RouteModels`, `RouteVoicePicker`, `RouteDocumentReader`, `RouteVoiceCloning`, `RouteDialogueScript`, `RouteNowPlaying`, `RouteOnlineConfig`, `RoutePronunciationDict`, `RouteAbout`).
  - Xử lý intent ngoài: `ACTION_PROCESS_TEXT` -> `studioVm.handleSharedText(..., autoSpeak = true)`; `ACTION_SEND` (file URI -> `readerVm.importDocumentFromUri` -> `RouteDocumentReader`; text -> `RouteStudio`).
  - Xin quyền `POST_NOTIFICATIONS` (Android 13+) trì hoãn khi user bắt đầu đọc tài liệu hoặc đẩy job vào hàng đợi.

### Luồng dữ liệu chính
1. **Studio Synthesis (Offline & Online)**:
   `StudioScreen` -> `StudioViewModel` -> áp dụng `SpeechPreset` / `SpeechTagProcessor` / `PronunciationRuleApplier` ->
   - *Offline*: `ModelRepository.resolvePaths()` -> `NativeInferenceExecutor.synthesizeToWav()` (chạy trên single-thread `nexo-native-inference`) ->
     - `PIPER`/`KOKORO` -> `NativeTtsBridge` -> `nexo_tts_jni.cpp` -> `sherpa_engine.cpp`
     - `VIENEU_NANO` -> `SeaG2pPhonemizer` + `VieNeuNanoEngine` (ONNX Runtime Android)
     - `VIENEU_TURBO_ONNX` -> `SeaG2pPhonemizer` + `VieNeuTurboOnnxEngine` + `MossCodecRunner`
     - `VIENEU_TURBO` -> `NativeTtsBridge` -> `vieneu_engine.cpp` (llama.cpp GGUF)
     - Hậu kỳ: `AudioPostProcessor` (WSOLA time-stretch cho `[chậm]`/`[nhanh]`, loudness, WAV) + `SrtFormatter` -> lưu vào `LibraryRepository` -> phát qua `AudioStreamPlayer` + `SynthesisCompletionNotifier`.
   - *Online (Beta/tùy chọn)*: `OnlineTtsRepository` (OpenAI / Google Cloud) -> lưu `LibraryRepository`.
2. **Bookshelf & Background Document Reader**:
   `BookshelfScreen` / `DocumentReaderScreen` -> `ReaderViewModel` -> `DocumentTextExtractor` (PDF/DOCX/TXT/MLKit OCR) & `EpubParser` (DOM XML + cover + skip non-content) -> lưu `DocumentSessionRepository` (`reader_library.json`) -> `ReaderPlaybackController` (gapless chunk prefetch, sentence highlighting, AudioFocus auto-resume, sleep timer) -> `AudioStreamPlayer` + đồng bộ `NexoPlaybackService` (`MediaSessionService` + `ReaderMediaBridgePlayer` cho lockscreen/Bluetooth).
3. **Background Synthesis Queue**:
   `StudioScreen`/`DocumentReaderScreen` -> `SynthesisQueueManager` (`synthesis_queue.json`, tuần tự từng job, auto-pause nếu app bị kill khi `RUNNING`, kiểm tra pin sạc nếu bật `queueOnlyWhileCharging`) -> `SynthesisJobRunner` (trong `AppContainer`) -> `SynthesisQueueService` (`foregroundServiceType="dataSync"`, hỗ trợ `onTimeout` Android 15+).
4. **Model Management & Voice Cloning**:
   `ModelsScreen` -> `ModelsViewModel` -> `ModelRepository` -> `ModelDownloadWorker` (WorkManager) + `EspeakDataProvisioner` -> lưu tại `filesDir/models/<modelId>`. Clone mẫu giọng thu/import từ `VoiceCloningScreen` (`VoiceSampleRecorder`, `AudioSampleDecoder`, `OnnxDenoiserRunner`, `VieNeuVoiceStore`) lưu tại `filesDir/voice_cloning_refs/`.
5. **Android System TTS**:
   OS TTS API -> `NexoSystemTtsService` (`TextToSpeechService`) -> `ModelRepository` + `NativeInferenceExecutor`.

---

## 4. Key Contracts & Interfaces

### Domain Models & Tools (`:core:model`)
- `TtsModels.kt`: `EngineType` (`PIPER`, `KOKORO`, `VIENEU_NANO`, `VIENEU_TURBO`, `VIENEU_TURBO_ONNX`, `ONLINE`), `TtsModelSpec`, `VoiceProfile`, `TtsSynthesisParams`, `ClonedVoiceTuning`, `SynthesisState` (sealed).
- `DocumentReaderModels.kt`: `DocumentSession`, `DocumentChapter`, `ReaderChunk`, `ReaderSentenceSpan`, `ReaderBookSortMode`, `ReaderLibrarySnapshot`.
- `SpeechTagTools.kt`: `SpeechTagProcessor`, `SpeechTagSegment`, `QuickTagInsertion` — hỗ trợ thẻ song ngữ VI/EN (`[nghỉ Xs]`/`[pause Xs]`, `[chậm]`/`[slow]`, `[nhanh]`/`[fast]`, `<en>...</en>`), chuyển đổi tốc độ WSOLA và syntax highlight.
- `SpeechPresetModels.kt`: `SpeechPreset` (có optional `voiceId`), `SpeechPresetDefaults` (`KEY_STORYTELLING`, `KEY_NEWS`, `KEY_STUDY`).
- `SynthesisQueueModels.kt`: `SynthesisJob`, `SynthesisJobStatus` (`QUEUED`, `RUNNING`, `PAUSED`, `COMPLETED`, `FAILED`, `CANCELLED`).
- `TextProcessing.kt` & `ScriptAndSubtitleModels.kt` & `PronunciationModels.kt`: `TextChunker`, `VietnameseTextNormalizer`, `SpeechPauseParser`, `SrtFormatter`, `PronunciationRuleApplier`.

### Native JNI & C++ Bridge (`:core:native-tts`)
- Kotlin bridge: `NativeTtsBridge.kt` (`System.loadLibrary("nexo_tts")`, fallback an toàn khi thiếu `.so` trên JVM test) + `interface NativeAudioSink { fun onPcmChunk(samples: FloatArray, sampleRate: Int): Boolean }`.
  - Externals: `nativeProbeHardwareJson()`, `nativeBeginSession()`, `nativeInitModel(...)`, `nativeSynthesizeChunk(...)`, `nativeCancel()`, `nativeReleaseModel()`, `nativeActiveBackendName()`, `nativeLastError()`.
- C++ header: `core/native-tts/src/main/cpp/include/tts_engine.h` (`ITtsEngine`, `ModelLoadConfig`, `SynthesisRequest`, `AudioChunkCallback`, `createSherpaEngine`, `createVieNeuEngine`).
- JNI impl: `core/native-tts/src/main/cpp/src/nexo_tts_jni.cpp`; native unavailable stub cho ABI 32-bit: `src/tts_unavailable.cpp`.
- Kotlin Orchestrator: `NativeInferenceExecutor.kt` (`synthesizeToWav`, `synthesizeDialogue`, `probeHardware`, `cancelCurrent`, `release`).

### Local Storage & Data Contracts (`:core:data`)
- **DataStore (`SettingsRepository.kt`)**: tên `"nexotts_settings"`, model `UserSettings` (theme, language, backend, selectedVoiceId, `synthesisParams`, `pronunciationRules`, `onlineConfigs`, `speechPresets`, `skipNonContentEpub`, `readerFullTextMode`, `readerSentenceHighlight`, `highlightTagsInEditor`, `queueOnlyWhileCharging`, `onboardingCompleted`).
- **JSON Files trong `context.filesDir`**:
  - `audio_library/library_index.json` (`LibraryRepository`) + `nexo_<id>.wav` / `.srt`.
  - `reader_library.json` (migrate từ legacy `reader_session.json`) + `book_covers/` (`DocumentSessionRepository`).
  - `synthesis_queue.json` (`SynthesisQueueManager`).
  - `models/<modelId>/` & `espeak-ng-data/` (`ModelRepository`, `ModelDownloadWorker`, `EspeakDataProvisioner`).
  - `voice_cloning_refs/` (`ModelRepository`, `VieNeuVoiceStore`).
- **Share & FileProvider**: `AudioShareHelper.kt` (`ShareAudioFormat.M4A`/`WAV`, `DEFAULT_SIZE_WARNING_BYTES = 25 MB`, `prepareSingle`/`prepareMultiple` dùng `${applicationId}.fileprovider`).
- **Catalog**: `ModelCatalog.kt` định nghĩa 8 offline specs (`piper-vi-vais1000-medium`, `piper-vi-vivos-x-low`, `piper-en-lessac-medium`, `kokoro-multi-lang-v1_0`, `vieneu-v3-nano`, `vieneu-v3-turbo-onnx-fp32`, `vieneu-v3-turbo` [local import], `vieneu-v3-600m-gguf` [local import]) + online voices (`openai`, `gcloud`).

---

## 5. Current State

### Đã ổn định (tránh sửa tùy tiện)
- **Versioning & CI Governance**: `version.json`, `gradle/versioning.gradle.kts`, `.github/workflows/*`, `.github/scripts/*` (10/10 test `test_lifecycle_system.py` pass).
- **R8 / ProGuard & Signing**: `app/proguard-rules.pro` (đã harden cho R8 full-mode: JNI, ONNX, Serialization, Room/WorkManager, Media3, MLKit, PDFBox) và `signingConfigs` trong `app/build.gradle.kts`.
- **Core Kotlin / Data / UI Architecture**: 4-tab navigation, Onboarding, Bookshelf & Document Reader (EPUB/PDF/DOCX/TXT, sentence highlight, skip non-content), Quick Tags, Speech Presets, Synthesis Queue, Quick Share M4A/WAV, SeaG2p + Vietnamese normalizer. Toàn bộ JVM unit tests + Robolectric UI test đều đang PASS.
- **Native Piper/Kokoro/Hardware Probe**: `nexo_tts_jni.cpp`, `hardware_probe.cpp`, `sherpa_engine.cpp`, `EspeakDataProvisioner.kt`.

### Đang mở / Chưa xác nhận đầy đủ trên thiết bị thật
- **Native Build & On-Device Runtime (v2.5.0)**: toàn bộ tính năng mới ở v2.5.0 mới được xác minh qua JVM unit test & Robolectric; chưa biên dịch NDK (`libnexo_tts.so`) hay chạy thực tế trên thiết bị Android thật (`(chưa xác nhận)` hiệu năng/MediaSession/FGS thực tế).
- **Supply-chain checksums (`TODO`)**:
  - `core/native-tts/src/main/cpp/CMakeLists.txt:164`: `ort_static` và `sherpa_onnx` chưa ghim `URL_HASH SHA256`.
  - `ModelCatalog.kt`: nhiều `ModelArtifactFile.sha256` của Piper/Kokoro vẫn để chuỗi rỗng `""`.
- **Backup rules (`TODO`)**: `app/src/main/res/xml/data_extraction_rules.xml:8` còn placeholder mặc định.
- **Online TTS & VieNeu GGUF local import**: Online TTS (`OnlineTtsRepository`) gắn vai trò phụ/beta (cần user tự nhập API key); `vieneu-v3-turbo` & `vieneu-v3-600m-gguf` có `requiresLocalImport = true`.

---

## 6. Conventions & Gotchas

- **Versioning Rules (BẮT BUỘC)**:
  - `version.json` là nguồn duy nhất; KHÔNG hardcode `versionCode`/`versionName` trong `app/build.gradle.kts`.
  - `stable` và `beta` KHÔNG ĐƯỢC trùng `versionCode` hoặc `versionName`; `latestVersionCode >= max(stable, beta)`; mọi bản chưa release phải có `versionCode` tăng đơn điệu. Luôn chạy `validateAppVersion` cho cả `stable` và `-PreleaseChannel=beta` sau khi sửa.
- **Namespace vs ApplicationId**: giữ nguyên `namespace = "com.example"` ở `:app` (để không vỡ `R` và package `MainActivity`/`NexoTtsApplication`); `applicationId` là `"com.nexo.tts"`.
- **Signing & Gradle Config**: KHÔNG sửa `signingConfigs` trong `app/build.gradle.kts`, KHÔNG sửa `debug.keystore*`, KHÔNG tạo `local.properties`.
- **Threading & Native Concurrency**: mọi lệnh gọi native/ONNX PHẢI đi qua `NativeInferenceExecutor.inferenceDispatcher` (single-thread `nexo-native-inference`) — C++ engine và ONNX sessions không thread-safe khi chạy song song. `nativeReleaseModel()` và `cancelCurrent()` có cờ atomic hủy tức thì.
- **EpubParser trên JVM test**: `EpubParser.kt` cố ý dùng `javax.xml.parsers.DocumentBuilderFactory` (tắt XXE) thay vì `org.xmlpull.v1.XmlPullParser` vì Android stub `XmlPullParserFactory` lỗi trong unit test JVM thuần. Đừng đổi ngược lại.
- **WorkManager Custom Init**: `AndroidManifest.xml` đã loại bỏ `androidx.work.WorkManagerInitializer` và `NexoTtsApplication` implement `Configuration.Provider` (fix crash khi bật R8 full-mode). Không xóa đoạn provider/proguard liên quan.
- **TestTags & Accessibility**: giữ ổn định các `Modifier.testTag(...)` dùng bởi `ExampleRobolectricTest.kt` (vd: `onboarding_skip_button`, `nav_tab_studio/read/library/settings`, `bookshelf_import_button`, `settings_models_top_entry`, `models_back_button`, `about_version_text`, v.v.); mọi control tương tác phải đảm bảo touch target >= `48.dp`.
- **i18n**: mọi chuỗi UI nằm trong `core/ui/src/main/res/values/strings.xml` (EN) và `values-vi/strings.xml` (VI) — khi thêm key phải thêm đủ cả 2 file và tránh trùng tên key.
- **Native Build Conditional**: `core/native-tts/build.gradle.kts` tự động tắt `externalNativeBuild` khi không có `ANDROID_NDK_HOME`/`sdk/ndk` (trừ khi truyền `-PforceNativeBuild`), giúp JVM test chạy nhanh mà không cần NDK.
