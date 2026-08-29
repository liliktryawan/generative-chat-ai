cmake_minimum_required(VERSION 3.22.1)

project("llama-engine" VERSION 1.0.0 LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED true)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED true)

set(GGML_BACKEND_DL OFF CACHE BOOL "Disable dynamic backend loading" FORCE)
set(GGML_CPU_ALL_VARIANTS OFF CACHE BOOL "Disable all CPU variants" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "Build static libraries" FORCE)

if(DEFINED ANDROID_ABI)
    message(STATUS "Detected Android ABI: ${ANDROID_ABI}")
    if(ANDROID_ABI STREQUAL "arm64-v8a")
        set(GGML_SYSTEM_ARCH "ARM")
        set(GGML_OPENMP ON)
    elseif(ANDROID_ABI STREQUAL "x86_64")
        set(GGML_SYSTEM_ARCH "x86")
        set(GGML_OPENMP OFF)
    endif()
endif()

set(LLAMA_SRC ${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp)
add_subdirectory(${LLAMA_SRC} build-llama)

add_library(llama-engine SHARED
        ai_chat.cpp)

target_compile_definitions(llama-engine PRIVATE
        GGML_SYSTEM_ARCH=${GGML_SYSTEM_ARCH}
        GGML_OPENMP=$<BOOL:${GGML_OPENMP}>
)

target_include_directories(llama-engine PRIVATE
        ${LLAMA_SRC}
        ${LLAMA_SRC}/common
        ${LLAMA_SRC}/include
        ${LLAMA_SRC}/ggml/include
        ${LLAMA_SRC}/ggml/src)

target_link_libraries(llama-engine
        llama
        llama-common
        ggml
        ggml-base
        ggml-cpu
        android
        log)
