#include "tts_engine.h"

#include <algorithm>
#include <cstdio>
#include <dlfcn.h>
#include <fstream>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#ifdef NEXO_HAS_LLAMA
#include "ggml-backend.h"
#include "llama.h"
#endif

namespace nexo::tts {
namespace {

#ifdef NEXO_HAS_LLAMA
std::once_flag g_llama_init_once;
#endif

int readIntFile(const std::string& path) {
    std::ifstream in(path);
    int value = 0;
    if (in >> value) {
        return value;
    }
    return 0;
}

void detectCpuTopology(HardwareInfo& info) {
    const int total = std::max(1, static_cast<int>(std::thread::hardware_concurrency()));
    info.total_cores = total;

    std::vector<int> maxFreqs;
    maxFreqs.reserve(total);
    int highestFreq = 0;
    for (int i = 0; i < total; ++i) {
        const std::string path = "/sys/devices/system/cpu/cpu" + std::to_string(i) + "/cpufreq/cpuinfo_max_freq";
        const int freq = readIntFile(path);
        maxFreqs.push_back(freq);
        if (freq > highestFreq) highestFreq = freq;
    }

    if (highestFreq > 0) {
        // Count performance (big/prime) cores within >= 78% of max frequency (e.g. 4x A78 on SD778G)
        int bigCount = 0;
        const int threshold = static_cast<int>(highestFreq * 0.78);
        for (int freq : maxFreqs) {
            if (freq >= threshold) {
                ++bigCount;
            }
        }
        info.big_cores = std::max(1, bigCount);
    } else {
        info.big_cores = std::max(1, total / 2);
    }
    info.recommended_threads = std::clamp(info.big_cores, 1, 6);
}

void detectVulkanGpu(HardwareInfo& info) {
    bool hasVulkan11Plus = false;
    bool hasGetFeatures2 = false;

    // Query system libvulkan.so FIRST before initializing ggml-vulkan
    void* vkLib = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (vkLib) {
        using PFN_vkEnumerateInstanceVersion = int32_t (*)(uint32_t*);
        auto enumVer = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(
            dlsym(vkLib, "vkEnumerateInstanceVersion"));
        if (enumVer) {
            uint32_t ver = 0;
            if (enumVer(&ver) == 0) {
                const uint32_t major = (ver >> 22) & 0x7FU;
                const uint32_t minor = (ver >> 12) & 0x3FFU;
                const uint32_t patch = ver & 0xFFFU;
                info.vulkan_version = std::to_string(major) + "." + std::to_string(minor) + "." + std::to_string(patch);
                hasVulkan11Plus = (major > 1) || (major == 1 && minor >= 1);
            }
        } else {
            info.vulkan_version = "1.0.0";
        }
        hasGetFeatures2 = dlsym(vkLib, "vkGetPhysicalDeviceFeatures2") != nullptr;
#ifndef NEXO_HAS_LLAMA
        info.gpu_supported = hasVulkan11Plus && hasGetFeatures2;
        if (info.gpu_supported && info.gpu_name.empty()) {
            info.gpu_name = "System Vulkan " + info.vulkan_version;
        }
#endif
        dlclose(vkLib);
    }

#ifdef NEXO_HAS_LLAMA
    if (hasVulkan11Plus && hasGetFeatures2) {
        try {
            ensureLlamaBackendInitialized();
            for (size_t i = 0; i < ggml_backend_dev_count(); ++i) {
                auto dev = ggml_backend_dev_get(i);
                if (!dev) continue;
                const auto type = ggml_backend_dev_type(dev);
                if (type == GGML_BACKEND_DEVICE_TYPE_GPU || type == GGML_BACKEND_DEVICE_TYPE_IGPU) {
                    info.gpu_supported = true;
                    const char* desc = ggml_backend_dev_description(dev);
                    info.gpu_name = desc ? desc : "Vulkan GPU";
                    break;
                }
            }
        } catch (...) {
            info.gpu_supported = false;
            info.gpu_name.clear();
        }
    }
#endif
}

}  // namespace

void ensureLlamaBackendInitialized() {
#ifdef NEXO_HAS_LLAMA
    std::call_once(g_llama_init_once, []() {
        try {
            llama_backend_init();
        } catch (...) {
        }
    });
#endif
}

HardwareInfo probeHardwareCapabilities() {
    HardwareInfo info;
    detectCpuTopology(info);
    detectVulkanGpu(info);
    return info;
}

}  // namespace nexo::tts
