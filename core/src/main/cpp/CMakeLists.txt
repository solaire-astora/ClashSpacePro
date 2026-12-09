cmake_minimum_required(VERSION 3.10)

project(clash-bridge C)

set(CMAKE_POSITION_INDEPENDENT_CODE on)
set(CMAKE_C_FLAGS_RELEASE "${CMAKE_C_FLAGS_RELEASE} -O3")

# libclash.so (the Go core), libclash.h (its cgo header) and version.h are prebuilt by
# core/build-libclash.sh and committed: the PICO Vibe Lab cloud build runs no Go and no git.
# libclash.so sits in src/main/jniLibs, which is how it gets into the APK.
set(CLASH_LIB_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${CMAKE_ANDROID_ARCH_ABI}")
foreach (prebuilt "${CLASH_LIB_DIR}/libclash.so" "${CMAKE_CURRENT_SOURCE_DIR}/libclash.h" "${CMAKE_CURRENT_SOURCE_DIR}/version.h")
    if (NOT EXISTS "${prebuilt}")
        message(FATAL_ERROR "Missing ${prebuilt}: run core/build-libclash.sh")
    endif ()
endforeach ()

# bridge.h / trace.h, shared with the Go side.
include_directories("${CMAKE_CURRENT_SOURCE_DIR}/../golang/native")

link_directories("${CLASH_LIB_DIR}")

add_library(bridge SHARED main.c jni_helper.c bridge_helper.c)
target_link_libraries(bridge log clash)
