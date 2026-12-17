package com.nexo.tts.core.data

import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.ModelArtifactFile
import com.nexo.tts.core.model.TtsModelSpec
import com.nexo.tts.core.model.VoiceProfile

object ModelCatalog {
  val offlineModels: List<TtsModelSpec> = listOf(
    TtsModelSpec(
      id = "piper-vi-vais1000-medium",
      name = "Piper Vietnamese (Vais1000)",
      engine = EngineType.PIPER,
      languageCode = "vi",
      languageLabel = "Tiếng Việt",
      description = "Fast VITS neural voice optimized for Vietnamese CPU inference.",
      downloadSizeBytes = 64_500_000L,
      installedSizeBytes = 73_000_000L,
      sampleRateHz = 22050,
      supportsNoiseControl = true,
      files = listOf(
        ModelArtifactFile(
          relativePath = "vi_VN-vais1000-medium.onnx",
          downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/vi/vi_VN/vais1000/medium/vi_VN-vais1000-medium.onnx?download=true",
          sha256 = "",
          bytes = 63_200_000L,
        ),
        ModelArtifactFile(
          relativePath = "vi_VN-vais1000-medium.onnx.json",
          downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/vi/vi_VN/vais1000/medium/vi_VN-vais1000-medium.onnx.json?download=true",
          sha256 = "",
          bytes = 12_000L,
        ),
        ModelArtifactFile(
          relativePath = "tokens.txt",
          downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/vi/vi_VN/vais1000/medium/tokens.txt?download=true",
          sha256 = "",
          bytes = 5_000L,
        ),
      ),
      defaultVoices = listOf(
        VoiceProfile(
          id = "piper_vi_female",
          modelId = "piper-vi-vais1000-medium",
          name = "Vais1000 Nữ (Miền Nam)",
          languageCode = "vi",
          languageLabel = "Tiếng Việt",
          gender = "Nữ",
          styleTag = "Nhanh · Rõ ràng",
          engine = EngineType.PIPER,
          speakerId = 0,
        ),
      ),
    ),
    TtsModelSpec(
      id = "piper-en-lessac-medium",
      name = "Piper English US (Lessac)",
      engine = EngineType.PIPER,
      languageCode = "en",
      languageLabel = "English (US)",
      description = "Lightweight English VITS model for rapid offline reading.",
      downloadSizeBytes = 64_000_000L,
      installedSizeBytes = 71_000_000L,
      sampleRateHz = 22050,
      supportsNoiseControl = true,
      files = listOf(
        ModelArtifactFile(
          relativePath = "en_US-lessac-medium.onnx",
          downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/medium/en_US-lessac-medium.onnx?download=true",
          sha256 = "",
          bytes = 63_200_000L,
        ),
        ModelArtifactFile(
          relativePath = "en_US-lessac-medium.onnx.json",
          downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/medium/en_US-lessac-medium.onnx.json?download=true",
          sha256 = "",
          bytes = 12_000L,
        ),
        ModelArtifactFile(
          relativePath = "tokens.txt",
          downloadUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/medium/tokens.txt?download=true",
          sha256 = "",
          bytes = 5_000L,
        ),
      ),
      defaultVoices = listOf(
        VoiceProfile(
          id = "piper_en_lessac",
          modelId = "piper-en-lessac-medium",
          name = "Lessac (US)",
          languageCode = "en",
          languageLabel = "English (US)",
          gender = "Nữ",
          styleTag = "Nhẹ · Nhanh",
          engine = EngineType.PIPER,
          speakerId = 0,
        ),
      ),
    ),
    TtsModelSpec(
      id = "kokoro-multi-lang-v1_0",
      name = "Kokoro v1.0 Multi-Speaker",
      engine = EngineType.KOKORO,
      languageCode = "en",
      languageLabel = "English / Multi",
      description = "Expressive StyleTTS2 multi-voice model via sherpa-onnx.",
      downloadSizeBytes = 290_000_000L,
      installedSizeBytes = 340_000_000L,
      sampleRateHz = 24000,
      supportsStyleSpeaker = true,
      files = listOf(
        ModelArtifactFile(
          relativePath = "model.onnx",
          downloadUrl = "https://huggingface.co/onnx-community/Kokoro-82M-v1.0-ONNX/resolve/main/onnx/model_quantized.onnx?download=true",
          sha256 = "",
          bytes = 180_000_000L,
        ),
        ModelArtifactFile(
          relativePath = "tokens.txt",
          downloadUrl = "https://huggingface.co/onnx-community/Kokoro-82M-v1.0-ONNX/resolve/main/onnx/tokens.txt?download=true",
          sha256 = "",
          bytes = 5_000L,
        ),
        ModelArtifactFile(
          relativePath = "voices.bin",
          downloadUrl = "https://huggingface.co/onnx-community/Kokoro-82M-v1.0-ONNX/resolve/main/onnx/voices.bin?download=true",
          sha256 = "",
          bytes = 50_000_000L,
        ),
      ),
      defaultVoices = listOf(
        VoiceProfile(
          id = "kokoro_af_heart",
          modelId = "kokoro-multi-lang-v1_0",
          name = "Kokoro Heart (US)",
          languageCode = "en",
          languageLabel = "English (US)",
          gender = "Nữ",
          styleTag = "Tự nhiên · Truyền cảm",
          engine = EngineType.KOKORO,
          speakerId = 0,
        ),
        VoiceProfile(
          id = "kokoro_am_adam",
          modelId = "kokoro-multi-lang-v1_0",
          name = "Kokoro Adam (US)",
          languageCode = "en",
          languageLabel = "English (US)",
          gender = "Nam",
          styleTag = "Trầm ấm",
          engine = EngineType.KOKORO,
          speakerId = 1,
        ),
      ),
    ),
    TtsModelSpec(
      id = "vieneu-v3-nano",
      name = "VieNeu-TTS v3 Nano",
      engine = EngineType.VIENEU_NANO,
      languageCode = "vi",
      languageLabel = "Tiếng Việt / EN",
      description = "48M Flow-Matching model for fast bilingual Vietnamese synthesis on ARM CPU.",
      downloadSizeBytes = 280_000_000L,
      installedSizeBytes = 295_000_000L,
      sampleRateHz = 24000,
      supportsStyleSpeaker = true,
      files = listOf(
        ModelArtifactFile(
          relativePath = "model.onnx",
          downloadUrl = "https://huggingface.co/pnnbao-ump/VieNeu-TTS-v3-Nano/resolve/main/model.onnx?download=true",
          sha256 = "",
          bytes = 280_000_000L,
        ),
      ),
      defaultVoices = listOf(
        VoiceProfile(
          id = "vieneu_nano_minhquan",
          modelId = "vieneu-v3-nano",
          name = "VieNeu Nano (Nam)",
          languageCode = "vi",
          languageLabel = "Tiếng Việt",
          gender = "Nam",
          styleTag = "Flow-Matching · Nhanh",
          engine = EngineType.VIENEU_NANO,
          speakerId = 0,
        ),
      ),
    ),
    TtsModelSpec(
      id = "vieneu-v3-turbo",
      name = "VieNeu-TTS v3 Turbo (GGUF + Vulkan)",
      engine = EngineType.VIENEU_TURBO,
      languageCode = "vi",
      languageLabel = "Tiếng Việt / EN",
      description = "131M Qwen GGUF + 48kHz Audio Codec supporting Vulkan GPU and voice cloning.",
      downloadSizeBytes = 245_000_000L,
      installedSizeBytes = 270_000_000L,
      sampleRateHz = 48000,
      supportsVoiceCloning = true,
      supportsStyleSpeaker = true,
      files = listOf(
        ModelArtifactFile(
          relativePath = "vieneu-v3-turbo-q8_0.gguf",
          downloadUrl = "https://huggingface.co/pnnbao-ump/VieNeu-TTS-v3-Turbo-GGUF/resolve/main/vieneu-v3-turbo-q8_0.gguf?download=true",
          sha256 = "",
          bytes = 188_000_000L,
        ),
        ModelArtifactFile(
          relativePath = "codec.onnx",
          downloadUrl = "https://huggingface.co/pnnbao-ump/VieNeu-TTS-v3-Turbo-GGUF/resolve/main/codec.onnx?download=true",
          sha256 = "",
          bytes = 57_000_000L,
        ),
      ),
      defaultVoices = listOf(
        VoiceProfile(
          id = "vieneu_turbo_studio",
          modelId = "vieneu-v3-turbo",
          name = "VieNeu Turbo 48kHz",
          languageCode = "vi",
          languageLabel = "Tiếng Việt",
          gender = "Nữ",
          styleTag = "48kHz · Voice Cloning",
          engine = EngineType.VIENEU_TURBO,
          speakerId = 0,
        ),
      ),
    ),
  )

  val onlineVoices: List<VoiceProfile> = listOf(
    VoiceProfile(
      id = "online_openai_nova",
      modelId = "openai-tts-1",
      name = "OpenAI Nova",
      languageCode = "multi",
      languageLabel = "Đa ngôn ngữ",
      gender = "Nữ",
      styleTag = "Cloud · Tự nhiên",
      engine = EngineType.ONLINE,
      isOnline = true,
    ),
    VoiceProfile(
      id = "online_openai_onyx",
      modelId = "openai-tts-1",
      name = "OpenAI Onyx",
      languageCode = "multi",
      languageLabel = "Đa ngôn ngữ",
      gender = "Nam",
      styleTag = "Cloud · Trầm",
      engine = EngineType.ONLINE,
      isOnline = true,
    ),
    VoiceProfile(
      id = "online_gcloud_vi_a",
      modelId = "google-cloud-tts",
      name = "Google Cloud Tiếng Việt A",
      languageCode = "vi",
      languageLabel = "Tiếng Việt",
      gender = "Nữ",
      styleTag = "WaveNet",
      engine = EngineType.ONLINE,
      isOnline = true,
    ),
  )

  fun allVoices(): List<VoiceProfile> = offlineModels.flatMap { it.defaultVoices } + onlineVoices

  fun findModel(modelId: String): TtsModelSpec? = offlineModels.firstOrNull { it.id == modelId }
}
