#include "tts_engine.h"

#include <atomic>
#include <jni.h>
#include <memory>
#include <mutex>
#include <sstream>
#include <string>
#include <sys/stat.h>

namespace {

std::mutex g_engine_mutex;
std::unique_ptr<nexo::tts::ITtsEngine> g_active_engine;
std::string g_cached_model_path;
nexo::tts::NativeEngineKind g_cached_kind = nexo::tts::NativeEngineKind::PIPER;
bool g_cached_gpu = false;
ino_t g_cached_inode = 0;
off_t g_cached_size = 0;
timespec g_cached_mtime{};
std::atomic<bool>* g_active_cancel_flag = nullptr;
std::string g_last_error;

std::string toStdString(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

std::string escapeJson(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        if (c == '"' || c == '\\') out.push_back('\\');
        out.push_back(c);
    }
    return out;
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
    const auto info = nexo::tts::probeHardwareCapabilities();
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
    g_last_error.clear();

    const auto kind = static_cast<nexo::tts::NativeEngineKind>(engineKind);
    const std::string path = toStdString(env, modelFile);
    struct stat st{};
    if (stat(path.c_str(), &st) != 0) {
        clearEngineLocked();
        g_last_error = "Model file does not exist: " + path;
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
    if (kind == nexo::tts::NativeEngineKind::PIPER || kind == nexo::tts::NativeEngineKind::KOKORO) {
        g_active_engine = nexo::tts::createSherpaEngine(cfg, err);
    } else {
        g_active_engine = nexo::tts::createVieNeuEngine(cfg, err);
    }

    if (!g_active_engine) {
        g_last_error = err.empty() ? "Failed to initialize TTS engine." : err;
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
    g_last_error.clear();

    if (!g_active_engine) {
        g_last_error = "No active native TTS model loaded.";
        return -1;
    }

    jclass sinkClass = env->GetObjectClass(sink);
    jmethodID onPcmMethod = env->GetMethodID(sinkClass, "onPcmChunk", "([FI)Z");
    if (!onPcmMethod) {
        g_last_error = "Missing NativeAudioSink.onPcmChunk method.";
        return -1;
    }

    nexo::tts::SynthesisRequest req;
    req.text = toStdString(env, text);
    req.speed = speed;
    req.noise_scale = noiseScale;
    req.speaker_id = speakerId;
    req.reference_audio_path = toStdString(env, referenceAudioPath);
    g_active_cancel_flag = &req.cancelled;

    std::string err;
    const bool ok = g_active_engine->synthesize(
        req,
        [&](const float* samples, int32_t count, int32_t sampleRate) -> bool {
            jfloatArray arr = env->NewFloatArray(count);
            if (!arr) return false;
            env->SetFloatArrayRegion(arr, 0, count, samples);
            jboolean keep = env->CallBooleanMethod(sink, onPcmMethod, arr, sampleRate);
            env->DeleteLocalRef(arr);
            return !env->ExceptionCheck() && keep == JNI_TRUE;
        },
        err);

    g_active_cancel_flag = nullptr;
    if (!ok) {
        g_last_error = err;
        return req.cancelled.load() ? 1 : -1;
    }
    return 0;
}

extern "C" JNIEXPORT void JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeCancel(JNIEnv*, jobject) {
    auto* flag = g_active_cancel_flag;
    if (flag) {
        flag->store(true, std::memory_order_relaxed);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeReleaseModel(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    clearEngineLocked();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nexo_tts_core_nativetts_NativeTtsBridge_nativeLastError(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_last_error.c_str());
}
