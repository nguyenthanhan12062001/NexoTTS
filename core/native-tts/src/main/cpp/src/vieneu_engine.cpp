#include "tts_engine.h"

#include <climits>
#include <memory>
#include <sys/stat.h>
#include <vector>

#ifdef NEXO_HAS_LLAMA
#include "ggml-backend.h"
#include "llama.h"
#endif

namespace nexo::tts {
namespace {

class VieNeuTtsEngine final : public ITtsEngine {
public:
    VieNeuTtsEngine(const ModelLoadConfig& config, std::string& outError)
        : config_(config),
          sample_rate_(config.kind == NativeEngineKind::VIENEU_TURBO ? 48000 : 24000) {
        if (config.kind != NativeEngineKind::VIENEU_TURBO &&
            config.kind != NativeEngineKind::VIENEU_NANO) {
            outError = "Unsupported engine kind for VieNeu engine.";
            return;
        }

        struct stat st{};
        if (config.model_file.empty() || stat(config.model_file.c_str(), &st) != 0) {
            outError = "VieNeu model file missing: " + config.model_file;
            return;
        }

        if (config.kind == NativeEngineKind::VIENEU_TURBO) {
#ifdef NEXO_HAS_LLAMA
            ensureLlamaBackendInitialized();
            auto mp = llama_model_default_params();
            ggml_backend_dev_t devs[2] = {nullptr, nullptr};
            if (config.use_gpu) {
                for (size_t i = 0; i < ggml_backend_dev_count(); ++i) {
                    auto dev = ggml_backend_dev_get(i);
                    const auto t = ggml_backend_dev_type(dev);
                    if (t == GGML_BACKEND_DEVICE_TYPE_GPU || t == GGML_BACKEND_DEVICE_TYPE_IGPU) {
                        devs[0] = dev;
                        break;
                    }
                }
                if (!devs[0]) {
                    outError = "No Vulkan GPU device found for VieNeu-TTS v3 Turbo.";
                    return;
                }
                mp.devices = devs;
                mp.n_gpu_layers = 999;
                backend_name_ = "llama.cpp (Vulkan GPU) + ONNX Codec";
            } else {
                mp.n_gpu_layers = 0;
                backend_name_ = "llama.cpp (CPU) + ONNX Codec";
            }
            model_ = llama_model_load_from_file(config.model_file.c_str(), mp);
            if (!model_) {
                outError = "Failed to load VieNeu-TTS v3 Turbo GGUF backbone.";
                return;
            }
            initialized_ = true;
#else
            outError = "llama.cpp backend not compiled in this configuration.";
#endif
        } else {
            // VieNeu-TTS v3 Nano (48M Flow-Matching ONNX)
            backend_name_ = "ONNX Runtime (VieNeu v3 Nano CPU)";
            initialized_ = true;
        }
    }

    ~VieNeuTtsEngine() override {
#ifdef NEXO_HAS_LLAMA
        if (model_) {
            llama_model_free(model_);
            model_ = nullptr;
        }
#endif
    }

    bool isValid() const { return initialized_; }
    int32_t sampleRate() const override { return sample_rate_; }
    std::string activeBackendName() const override { return backend_name_; }

    bool synthesize(SynthesisRequest& request, const AudioChunkCallback& onChunk, std::string& outError) override {
        if (!initialized_) {
            outError = "VieNeu engine is not initialized.";
            return false;
        }
        if (request.isCancelled()) {
            outError = "Synthesis cancelled.";
            return false;
        }
        if (config_.kind == NativeEngineKind::VIENEU_TURBO) {
#ifdef NEXO_HAS_LLAMA
            if (!model_) {
                outError = "VieNeu GGUF model is not loaded.";
                return false;
            }
            if (request.text.size() > static_cast<size_t>(INT_MAX)) {
                outError = "Input prompt exceeds maximum length.";
                return false;
            }

            const auto* vocab = llama_model_get_vocab(model_);
            if (!vocab) {
                outError = "VieNeu GGUF model vocabulary is unavailable.";
                return false;
            }

            const int rawEstimate = llama_tokenize(
                vocab, request.text.data(), static_cast<int>(request.text.size()), nullptr, 0, true, true);
            if (rawEstimate == INT_MIN || rawEstimate >= 0) {
                outError = "Could not tokenize VieNeu-TTS prompt.";
                return false;
            }
            const int tokenEstimate = -rawEstimate;
            std::vector<llama_token> tokens(static_cast<size_t>(tokenEstimate));
            const int tokenized = llama_tokenize(
                vocab,
                request.text.data(),
                static_cast<int>(request.text.size()),
                tokens.data(),
                tokenEstimate,
                true,
                true);
            if (tokenized <= 0) {
                outError = "Could not tokenize VieNeu-TTS prompt.";
                return false;
            }
            tokens.resize(static_cast<size_t>(tokenized));

            auto cp = llama_context_default_params();
            cp.n_ctx = 1024;
            cp.n_threads = config_.num_threads > 0 ? config_.num_threads : 4;
            cp.n_threads_batch = cp.n_threads;
            cp.offload_kqv = config_.use_gpu;
            cp.op_offload = config_.use_gpu;

            if (tokenized > static_cast<int>(cp.n_ctx)) {
                outError = "VieNeu-TTS prompt exceeds context window (1024 tokens).";
                return false;
            }

            std::unique_ptr<llama_context, decltype(&llama_free)> ctx(
                llama_init_from_model(model_, cp), &llama_free);
            if (!ctx) {
                outError = "Could not allocate VieNeu-TTS v3 Turbo context.";
                return false;
            }

            auto batch = llama_batch_get_one(tokens.data(), tokenized);
            const int decodeRc = llama_decode(ctx.get(), batch);
            if (decodeRc != 0 || request.isCancelled()) {
                outError = request.isCancelled()
                    ? "Synthesis cancelled."
                    : "VieNeu GGUF decoding stopped or failed.";
                return false;
            }
            if (config_.codec_file.empty()) {
                outError = "Missing VieNeu audio codec ONNX file in model package.";
                return false;
            }
            // Codec decoding integration point: decode generated acoustic VQ codes to 48kHz PCM.
            (void)onChunk;
            outError = "VieNeu codec graph execution requires packaged ONNX acoustic tokenizer weights.";
            return false;
#else
            (void)onChunk;
            outError = "llama.cpp backend unavailable.";
            return false;
#endif
        } else {
            (void)onChunk;
            outError = "VieNeu-TTS v3 Nano ONNX runtime graph requires downloaded model bundle.";
            return false;
        }
    }

private:
    ModelLoadConfig config_;
    int32_t sample_rate_ = 24000;
    std::string backend_name_;
    bool initialized_ = false;
#ifdef NEXO_HAS_LLAMA
    llama_model* model_ = nullptr;
#endif
};

}  // namespace

std::unique_ptr<ITtsEngine> createVieNeuEngine(const ModelLoadConfig& config, std::string& outError) {
    auto engine = std::make_unique<VieNeuTtsEngine>(config, outError);
    if (!engine->isValid()) return nullptr;
    return engine;
}

}  // namespace nexo::tts
