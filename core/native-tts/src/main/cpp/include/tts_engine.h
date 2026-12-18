#pragma once

#include <atomic>
#include <cstdint>
#include <functional>
#include <memory>
#include <string>
#include <vector>

namespace nexo::tts {

enum class NativeEngineKind {
    PIPER = 0,
    KOKORO = 1,
    VIENEU_NANO = 2,
    VIENEU_TURBO = 3,
};

struct HardwareInfo {
    int total_cores = 1;
    int big_cores = 1;
    int recommended_threads = 2;
    bool gpu_supported = false;
    std::string gpu_name;
    std::string vulkan_version;
};

struct ModelLoadConfig {
    NativeEngineKind kind = NativeEngineKind::PIPER;
    std::string model_dir;
    std::string model_file;
    std::string tokens_file;
    std::string lexicon_file;
    std::string voices_file;
    std::string espeak_data_dir;
    std::string codec_file;
    int num_threads = 4;
    bool use_gpu = false;
    float noise_scale = 0.667f;
    float noise_scale_w = 0.8f;
};

struct SynthesisRequest {
    std::string text;
    float speed = 1.0f;
    float noise_scale = 0.667f;
    int speaker_id = 0;
    std::string reference_audio_path;
    std::atomic<bool> cancelled{false};
    const std::atomic<bool>* external_cancelled = nullptr;

    bool isCancelled() const noexcept {
        return cancelled.load(std::memory_order_relaxed) ||
            (external_cancelled != nullptr &&
             external_cancelled->load(std::memory_order_acquire));
    }
};

using AudioChunkCallback = std::function<bool(const float* samples, int32_t count, int32_t sample_rate)>;

class ITtsEngine {
public:
    virtual ~ITtsEngine() = default;
    virtual int32_t sampleRate() const = 0;
    virtual std::string activeBackendName() const = 0;
    virtual bool synthesize(SynthesisRequest& request, const AudioChunkCallback& onChunk, std::string& outError) = 0;
};

void ensureLlamaBackendInitialized();
HardwareInfo probeHardwareCapabilities();

std::unique_ptr<ITtsEngine> createSherpaEngine(const ModelLoadConfig& config, std::string& outError);
std::unique_ptr<ITtsEngine> createVieNeuEngine(const ModelLoadConfig& config, std::string& outError);

}  // namespace nexo::tts
