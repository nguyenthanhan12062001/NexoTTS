#include "tts_engine.h"

#include <algorithm>
#include <cstring>

#ifdef NEXO_HAS_SHERPA
#include "sherpa-onnx/c-api/c-api.h"
#endif

namespace nexo::tts {
namespace {

class SherpaTtsEngine final : public ITtsEngine {
public:
    SherpaTtsEngine(const ModelLoadConfig& config, std::string& outError)
        : config_(config) {
#ifdef NEXO_HAS_SHERPA
        if (config.kind != NativeEngineKind::PIPER && config.kind != NativeEngineKind::KOKORO) {
            outError = "Unsupported engine kind for sherpa-onnx.";
            return;
        }

        SherpaOnnxOfflineTtsConfig ttsCfg;
        std::memset(&ttsCfg, 0, sizeof(ttsCfg));

        if (config.kind == NativeEngineKind::PIPER) {
            ttsCfg.model.vits.model = config.model_file.c_str();
            ttsCfg.model.vits.lexicon = config.lexicon_file.c_str();
            ttsCfg.model.vits.tokens = config.tokens_file.c_str();
            ttsCfg.model.vits.data_dir = config.espeak_data_dir.c_str();
            ttsCfg.model.vits.noise_scale = 0.667f;
            ttsCfg.model.vits.noise_scale_w = 0.8f;
            ttsCfg.model.vits.length_scale = 1.0f;
        } else {
            ttsCfg.model.kokoro.model = config.model_file.c_str();
            ttsCfg.model.kokoro.voices = config.voices_file.c_str();
            ttsCfg.model.kokoro.tokens = config.tokens_file.c_str();
            ttsCfg.model.kokoro.data_dir = config.espeak_data_dir.c_str();
            ttsCfg.model.kokoro.lexicon = config.lexicon_file.c_str();
            ttsCfg.model.kokoro.length_scale = 1.0f;
        }

        ttsCfg.model.num_threads = config.num_threads > 0 ? config.num_threads : 4;
        ttsCfg.model.debug = 1;
        ttsCfg.model.provider = config.use_gpu ? "nnapi" : "cpu";
        ttsCfg.max_num_sentences = 1;

        tts_ = SherpaOnnxCreateOfflineTts(&ttsCfg);
        if (!tts_) {
            outError = "Failed to initialize sherpa-onnx TTS session for model: " + config.model_file;
            return;
        }
        const int32_t reportedRate = SherpaOnnxOfflineTtsSampleRate(tts_);
        sample_rate_ = reportedRate > 0 ? reportedRate : 22050;
        backend_name_ = config.use_gpu ? "sherpa-onnx (NNAPI)" : "sherpa-onnx (CPU XNNPACK)";
#else
        (void)config;
        outError = "sherpa-onnx native library not compiled in this configuration.";
#endif
    }

    ~SherpaTtsEngine() override {
#ifdef NEXO_HAS_SHERPA
        if (tts_) {
            SherpaOnnxDestroyOfflineTts(tts_);
            tts_ = nullptr;
        }
#endif
    }

    bool isValid() const {
#ifdef NEXO_HAS_SHERPA
        return tts_ != nullptr;
#else
        return false;
#endif
    }

    int32_t sampleRate() const override { return sample_rate_; }
    std::string activeBackendName() const override { return backend_name_; }

    bool synthesize(SynthesisRequest& request, const AudioChunkCallback& onChunk, std::string& outError) override {
#ifdef NEXO_HAS_SHERPA
        if (!tts_) {
            outError = "Engine is not initialized.";
            return false;
        }
        if (request.isCancelled()) {
            outError = "Synthesis cancelled.";
            return false;
        }
        if (request.text.empty()) {
            return true;
        }

        struct CallbackCtx {
            SynthesisRequest* req;
            const AudioChunkCallback* cb;
            int32_t rate;
            bool aborted = false;
        } ctx{&request, &onChunk, sample_rate_, false};

        auto trampoline = [](const float* samples, int32_t n, void* arg) -> int32_t {
            auto* c = static_cast<CallbackCtx*>(arg);
            if (c->req->isCancelled()) {
                c->aborted = true;
                return 0;
            }
            if (samples && n > 0) {
                if (!(*(c->cb))(samples, n, c->rate)) {
                    c->aborted = true;
                    return 0;
                }
            }
            return 1;
        };

        const float clampedSpeed = std::clamp(request.speed, 0.25f, 4.0f);
        const SherpaOnnxGeneratedAudio* audio = SherpaOnnxOfflineTtsGenerateWithCallbackWithArg(
            tts_,
            request.text.c_str(),
            request.speaker_id,
            clampedSpeed,
            trampoline,
            &ctx);

        if (audio) {
            SherpaOnnxDestroyOfflineTtsGeneratedAudio(audio);
        }
        if (ctx.aborted || request.isCancelled()) {
            outError = "Synthesis cancelled.";
            return false;
        }
        return true;
#else
        (void)request;
        (void)onChunk;
        outError = "sherpa-onnx not enabled.";
        return false;
#endif
    }

private:
    ModelLoadConfig config_;
    int32_t sample_rate_ = 22050;
    std::string backend_name_ = "CPU";
#ifdef NEXO_HAS_SHERPA
    const SherpaOnnxOfflineTts* tts_ = nullptr;
#endif
};

}  // namespace

std::unique_ptr<ITtsEngine> createSherpaEngine(const ModelLoadConfig& config, std::string& outError) {
    auto engine = std::make_unique<SherpaTtsEngine>(config, outError);
    if (!engine->isValid()) return nullptr;
    return engine;
}

}  // namespace nexo::tts
