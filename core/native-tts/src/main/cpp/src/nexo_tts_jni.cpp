#include "tts_engine.h"

#include <atomic>
#include <cstdio>
#include <iomanip>
#include <jni.h>
#include <memory>
#include <mutex>
#include <sstream>
#include <string>
#include <sys/stat.h>

namespace {

std::mutex g_engine_mutex;
std::mutex g_error_mutex;
std::unique_ptr<nexo::tts::ITtsEngine> g_active_engine;
std::string g_cached_model_path;
nexo::tts::NativeEngineKind g_cached_kind = nexo::tts::NativeEngineKind::PIPER;
bool g_cached_gpu = false;
ino_t g_cached_inode = 0;
off_t g_cached_size = 0;
timespec g_cached_mtime{};
std::atomic<bool> g_cancel_requested{false};
std::string g_last_error;

void setLastError(const std::string& msg) {
    std::lock_guard<std::mutex> errLock(g_error_mutex);
    g_last_error = msg;
}

std::string getLastError() {
    std::lock_guard<std::mutex> errLock(g_error_mutex);
    return g_last_error;
}

std::string toStdString(JNIEnv* env, jstring jstr) {
    if (!jstr || env->ExceptionCheck()) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

std::string escapeJson(const std::string& s) {
    std::ostringstream out;
    for (unsigned char uc : s) {
        switch (uc) {
            case '"': out << "\\\""; break;
            case '\\': out << "\\\\"; break;
            case '\b': out << "\\b"; break;
            case '\f': out << "\\f"; break;
            case '\n': out << "\\n"; break;
            case '\r': out << "\\r"; break;
            case '\t': out << "\\t"; break;
            default:
                if (uc < 0x20) {
                    out << "\\u00"
                        << std::hex << std::setw(2) << std::setfill('0')
                        << static_cast<unsigned int>(uc)
                        << std::dec;
                } else {
                    out << static_cast<char>(uc);
                }
                break;
        }
    }
    return out.str();
}

void clearEngineLocked() {
    g_active_engine.reset();
    g_cached_model_path.clear();
    g_cached_inode = 0;
    g_cached_size = 0;
    g_cached_mtime = {};
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeProbeHardwareJson(JNIEnv* env, jobject) {
    nexo::tts::HardwareInfo info;
    try {
        info = nexo::tts::probeHardwareCapabilities();
    } catch (...) {
        info = nexo::tts::HardwareInfo{};
    }
    std::ostringstream oss;
    oss << "{"
        << "\"totalCores\":" << info.total_cores << ","
        << "\"bigCores\":" << info.big_cores << ","
        << "\"recommendedThreads\":" << info.recommended_threads << ","
        << "\"gpuSupported\":" << (info.gpu_supported ? "true" : "false") << ","
        << "\"gpuName\":\"" << escapeJson(info.gpu_name) << "\","
        << "\"vulkanVersion\":\"" << escapeJson(info.vulkan_version) << "\""
        << "}";
    return env->NewStringUTF(oss.str().c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeInitModel(
    JNIEnv* env,
    jobject,
    jint engineKind,
    jstring modelDir,
    jstring modelFile,
    jstring tokensFile,
    jstring lexiconFile,
    jstring voicesFile,
    jstring espeakDataDir,
    jstring codecFile,
    jint numThreads,
    jboolean useGpu) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    setLastError("");

    if (engineKind < 0 || engineKind > static_cast<jint>(nexo::tts::NativeEngineKind::VIENEU_TURBO)) {
        clearEngineLocked();
        setLastError("Unsupported native engine kind: " + std::to_string(engineKind));
        return JNI_FALSE;
    }

    const auto kind = static_cast<nexo::tts::NativeEngineKind>(engineKind);
    const std::string path = toStdString(env, modelFile);
    struct stat st{};
    if (path.empty() || stat(path.c_str(), &st) != 0) {
        clearEngineLocked();
        setLastError("Model file does not exist: " + path);
        return JNI_FALSE;
    }

    const bool cacheHit = g_active_engine &&
        g_cached_kind == kind &&
        g_cached_gpu == static_cast<bool>(useGpu) &&
        g_cached_model_path == path &&
        g_cached_inode == st.st_ino &&
        g_cached_size == st.st_size &&
        g_cached_mtime.tv_sec == st.st_mtim.tv_sec &&
        g_cached_mtime.tv_nsec == st.st_mtim.tv_nsec;

    if (cacheHit) {
        return JNI_TRUE;
    }

    // Enforce single active engine/model in RAM
    clearEngineLocked();

    nexo::tts::ModelLoadConfig cfg;
    cfg.kind = kind;
    cfg.model_dir = toStdString(env, modelDir);
    cfg.model_file = path;
    cfg.tokens_file = toStdString(env, tokensFile);
    cfg.lexicon_file = toStdString(env, lexiconFile);
    cfg.voices_file = toStdString(env, voicesFile);
    cfg.espeak_data_dir = toStdString(env, espeakDataDir);
    cfg.codec_file = toStdString(env, codecFile);
    cfg.num_threads = numThreads > 0 ? numThreads : 4;
    cfg.use_gpu = static_cast<bool>(useGpu);

    std::string err;
    try {
        if (kind == nexo::tts::NativeEngineKind::PIPER || kind == nexo::tts::NativeEngineKind::KOKORO) {
            g_active_engine = nexo::tts::createSherpaEngine(cfg, err);
        } else {
            g_active_engine = nexo::tts::createVieNeuEngine(cfg, err);
        }
    } catch (const std::exception& ex) {
        g_active_engine.reset();
        err = ex.what();
    } catch (...) {
        g_active_engine.reset();
        err = "Unexpected native exception while initializing TTS engine.";
    }

    if (!g_active_engine) {
        setLastError(err.empty() ? "Failed to initialize TTS engine." : err);
        return JNI_FALSE;
    }

    g_cached_kind = kind;
    g_cached_gpu = cfg.use_gpu;
    g_cached_model_path = path;
    g_cached_inode = st.st_ino;
    g_cached_size = st.st_size;
    g_cached_mtime = st.st_mtim;
    return JNI_TRUE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeSynthesizeChunk(
    JNIEnv* env,
    jobject,
    jstring text,
    jfloat speed,
    jfloat noiseScale,
    jint speakerId,
    jstring referenceAudioPath,
    jobject sink) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    setLastError("");

    if (!g_active_engine) {
        setLastError("No active native TTS model loaded.");
        return -1;
    }
    if (!sink) {
        setLastError("Audio sink cannot be null.");
        return -1;
    }

    jclass sinkClass = env->GetObjectClass(sink);
    if (!sinkClass) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        setLastError("Failed to resolve NativeAudioSink class.");
        return -1;
    }
    jmethodID onPcmMethod = env->GetMethodID(sinkClass, "onPcmChunk", "([FI)Z");
    env->DeleteLocalRef(sinkClass);
    if (!onPcmMethod || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        setLastError("Missing NativeAudioSink.onPcmChunk method.");
        return -1;
    }

    nexo::tts::SynthesisRequest req;
    req.text = toStdString(env, text);
    req.speed = speed;
    req.noise_scale = noiseScale;
    req.speaker_id = speakerId;
    req.reference_audio_path = toStdString(env, referenceAudioPath);
    g_cancel_requested.store(false, std::memory_order_release);
    req.external_cancelled = &g_cancel_requested;

    std::string err;
    const bool ok = g_active_engine->synthesize(
        req,
        [&](const float* samples, int32_t count, int32_t sampleRate) -> bool {
            if (!samples || count <= 0) return true;
            if (env->ExceptionCheck()) return false;
            jfloatArray arr = env->NewFloatArray(count);
            if (!arr) return false;
            env->SetFloatArrayRegion(arr, 0, count, samples);
            if (env->ExceptionCheck()) {
                env->DeleteLocalRef(arr);
                return false;
            }
            jboolean keep = env->CallBooleanMethod(sink, onPcmMethod, arr, sampleRate);
            env->DeleteLocalRef(arr);
            return !env->ExceptionCheck() && keep == JNI_TRUE;
        },
        err);

    const bool wasCancelled = req.isCancelled();
    g_cancel_requested.store(false, std::memory_order_relaxed);
    if (!ok) {
        setLastError(err);
        return wasCancelled ? 1 : -1;
    }
    return 0;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeCancel(JNIEnv*, jobject) {
    g_cancel_requested.store(true, std::memory_order_release);
}

extern "C" JNIEXPORT void JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeReleaseModel(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    g_cancel_requested.store(true, std::memory_order_release);
    clearEngineLocked();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeLastError(JNIEnv* env, jobject) {
    const std::string err = getLastError();
    return env->NewStringUTF(err.c_str());
}
