cmake_minimum_required(VERSION 3.22.1)
project(nexo_tts LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_BUILD_TYPE Release CACHE STRING "Release optimization for neural TTS" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(NEXO_BUILD_FULL_ENGINES "Fetch and compile sherpa-onnx + llama.cpp Vulkan backends" ON)

if(ANDROID AND NOT ANDROID_ABI STREQUAL "arm64-v8a" AND NOT ANDROID_ABI STREQUAL "x86_64")
    add_library(nexo_tts SHARED src/tts_unavailable.cpp)
    target_link_libraries(nexo_tts PRIVATE log)
    target_link_options(nexo_tts PRIVATE "-Wl,-z,max-page-size=16384")
    return()
endif()

include(FetchContent)

if(NEXO_BUILD_FULL_ENGINES AND ANDROID)
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    if(ANDROID_ABI STREQUAL "arm64-v8a")
        set(GGML_CPU_KLEIDIAI ON CACHE BOOL "" FORCE)
    else()
        set(GGML_CPU_KLEIDIAI OFF CACHE BOOL "" FORCE)
    endif()
    set(GGML_BACKEND_DL ON CACHE BOOL "" FORCE)

    # Vulkan headers + host shader compiler for Adreno / Mali / Immortalis GPUs
    FetchContent_Declare(vulkan_headers
        URL https://codeload.github.com/KhronosGroup/Vulkan-Headers/tar.gz/v1.4.363
        URL_HASH SHA256=cbaf687d3c59b9666fe080e7f8396b6b4f4d344a768ee6b337c59852f4526b68)
    FetchContent_Declare(spirv_headers
        URL https://codeload.github.com/KhronosGroup/SPIRV-Headers/tar.gz/vulkan-sdk-1.4.341.0
        URL_HASH SHA256=cab0a654c4917e16367483296b44cdb1d614e3120c721beafcd37e3a8580486c)
    FetchContent_MakeAvailable(vulkan_headers spirv_headers)

    set(Vulkan_INCLUDE_DIR "${vulkan_headers_SOURCE_DIR}/include" CACHE PATH "" FORCE)
    find_library(ANDROID_VULKAN_LIBRARY vulkan REQUIRED)
    set(Vulkan_LIBRARY "${ANDROID_VULKAN_LIBRARY}" CACHE FILEPATH "" FORCE)
    find_program(HOST_GLSLC glslc NO_CMAKE_FIND_ROOT_PATH REQUIRED)
    set(Vulkan_GLSLC_EXECUTABLE "${HOST_GLSLC}" CACHE FILEPATH "" FORCE)

    file(MAKE_DIRECTORY "${CMAKE_BINARY_DIR}/spirv-config")
    file(WRITE "${CMAKE_BINARY_DIR}/spirv-config/SPIRV-HeadersConfig.cmake" "set(SPIRV-Headers_FOUND TRUE)\n")
    set(SPIRV-Headers_DIR "${CMAKE_BINARY_DIR}/spirv-config")
    include_directories("${spirv_headers_SOURCE_DIR}/include")
    set(GGML_VULKAN ON CACHE BOOL "" FORCE)

    # llama.cpp for VieNeu-TTS v3 Turbo GGUF LLM backbone
    set(LLAMA_REVISION 19cce6919992fdffd92e0ac152caaf1e2b8f254e)
    FetchContent_Declare(llama
        BINARY_DIR "${CMAKE_BINARY_DIR}/llama-${LLAMA_REVISION}"
        URL https://codeload.github.com/ggml-org/llama.cpp/tar.gz/19cce6919992fdffd92e0ac152caaf1e2b8f254e
        URL_HASH SHA256=e16c6d1076af7a2bdb351e22176dd4b302f244ac4c3822604e2ec64a8a783d44)
    FetchContent_MakeAvailable(llama)

    if(TARGET ggml-vulkan)
        target_link_options(ggml-vulkan PRIVATE "-Wl,-soname,libggml-vulkan.so" "-Wl,-z,max-page-size=16384")
        set(vulkan_source "${llama_SOURCE_DIR}/ggml/src/ggml-vulkan/ggml-vulkan.cpp")
        file(READ "${vulkan_source}" vulkan_original)
        string(REPLACE "    vkGetPhysicalDeviceFeatures2(" "    VULKAN_HPP_DEFAULT_DISPATCHER.vkGetPhysicalDeviceFeatures2(" vulkan_patched "${vulkan_original}")
        if(NOT vulkan_original STREQUAL vulkan_patched)
            file(WRITE "${vulkan_source}" "${vulkan_patched}")
        endif()
    endif()

    # sherpa-onnx for Piper (VITS) and Kokoro (StyleTTS2) + ONNX Runtime
    set(SHERPA_ONNX_ENABLE_C_API ON CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_TTS ON CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_BINARY OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_PYTHON OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_TESTS OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_CHECK OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_PORTAUDIO OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_JNI OFF CACHE BOOL "" FORCE)

    FetchContent_Declare(sherpa_onnx
        URL https://github.com/k2-fsa/sherpa-onnx/archive/refs/tags/v1.10.42.tar.gz)
    FetchContent_MakeAvailable(sherpa_onnx)
endif()

add_library(nexo_tts SHARED
    src/nexo_tts_jni.cpp
    src/hardware_probe.cpp
    src/sherpa_engine.cpp
    src/vieneu_engine.cpp
)

target_include_directories(nexo_tts PRIVATE include)
target_link_options(nexo_tts PRIVATE "-Wl,-z,max-page-size=16384")

if(ANDROID)
    target_link_libraries(nexo_tts PRIVATE android log dl)
endif()

if(NEXO_BUILD_FULL_ENGINES AND ANDROID)
    target_compile_definitions(nexo_tts PRIVATE NEXO_HAS_LLAMA=1 NEXO_HAS_SHERPA=1)
    target_link_libraries(nexo_tts PRIVATE llama llama-common sherpa-onnx-c-api)
endif()
