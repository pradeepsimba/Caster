cmake_minimum_required(VERSION 3.22.1)
project(freerdp_jni C)

# Expected prebuilt FreeRDP/WinPR/OpenSSL install prefix per ABI:
#   app/src/main/cpp/prebuilt/${ANDROID_ABI}
set(PREBUILT_DIR "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/${ANDROID_ABI}")

if(NOT EXISTS "${PREBUILT_DIR}/include/freerdp3/freerdp/freerdp.h")
    message(FATAL_ERROR
        "FreeRDP prebuilt headers not found at ${PREBUILT_DIR}. "
        "Run scripts/build_freerdp_android.sh first.")
endif()

add_library(freerdp_jni SHARED freerdp_jni.c remdesk_common.c)

target_compile_options(freerdp_jni PRIVATE
    -ffunction-sections
    -fdata-sections
)

target_link_options(freerdp_jni PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
)

target_include_directories(freerdp_jni PRIVATE
    "${PREBUILT_DIR}/include/freerdp3"
    "${PREBUILT_DIR}/include/winpr3"
    "${PREBUILT_DIR}/include"
)

target_link_directories(freerdp_jni PRIVATE "${PREBUILT_DIR}/lib")

find_library(log-lib log)
target_link_libraries(freerdp_jni
    -Wl,--start-group
    "${PREBUILT_DIR}/lib/libfreerdp-client3.a"
    "${PREBUILT_DIR}/lib/libfreerdp3.a"
    "${PREBUILT_DIR}/lib/libwinpr3.a"
    "${PREBUILT_DIR}/lib/libssl.a"
    "${PREBUILT_DIR}/lib/libossl_legacy_init.a"
    "${PREBUILT_DIR}/lib/liblegacy.a"
    "${PREBUILT_DIR}/lib/libcrypto.a"
    -Wl,--end-group
    z
    dl
    m
    android
    jnigraphics
    OpenSLES
    ${log-lib}
)
