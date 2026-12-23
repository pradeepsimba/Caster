cmake_minimum_required(VERSION 3.21)
project(psfe LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# psfe is the native helper library of Caster (power, lock, volume, process list, ...). It is built on every OS:
#   Windows       : Qt 6 + the Win32 API  -> psfe.dll   (+ the Qt DLLs it needs, copied next to it)
#   Linux / macOS : plain C++17 + POSIX   -> libpsfe.so / libpsfe.dylib (no Qt, nothing else to bundle)
# Gradle (psfe/build.gradle) passes -DPSFE_OUTPUT_DIR=<psfe>/build/native
if(NOT DEFINED PSFE_OUTPUT_DIR)
    set(PSFE_OUTPUT_DIR "${CMAKE_BINARY_DIR}/native")
endif()

add_library(psfe SHARED src/main/cpp/psfe.cpp)
target_include_directories(psfe PRIVATE src/main/cpp)

if(WIN32)
    find_package(Qt6 REQUIRED COMPONENTS Core Concurrent)
    find_package(JNI REQUIRED)

    target_compile_options(psfe PRIVATE /utf-8)
    target_link_libraries(psfe PRIVATE
        Qt6::Core
        Qt6::Concurrent
        JNI::JNI
        user32 ole32 shell32 pdh
    )

    # Put the Qt runtime DLLs next to psfe.dll so the JVM can load it.
    add_custom_command(TARGET psfe POST_BUILD
        COMMAND ${CMAKE_COMMAND} -E copy_if_different
            $<TARGET_FILE:Qt6::Core>
            $<TARGET_FILE:Qt6::Concurrent>
            "${PSFE_OUTPUT_DIR}"
    )
else()
    # Only the JNI headers are needed: the JVM that loads the library provides the JNI functions, so nothing is
    # linked against libjvm (and a headless JDK without libawt works too).
    find_package(JNI QUIET COMPONENTS JVM)
    if(JNI_FOUND)
        set(PSFE_JNI_DIRS ${JNI_INCLUDE_DIRS})
    else()
        find_path(PSFE_JNI_H jni.h HINTS "$ENV{JAVA_HOME}/include" REQUIRED)
        find_path(PSFE_JNI_MD_H jni_md.h
            HINTS "$ENV{JAVA_HOME}/include/linux" "$ENV{JAVA_HOME}/include/darwin" REQUIRED)
        set(PSFE_JNI_DIRS ${PSFE_JNI_H} ${PSFE_JNI_MD_H})
    endif()
    target_include_directories(psfe PRIVATE ${PSFE_JNI_DIRS})

    find_package(Threads REQUIRED)
    target_link_libraries(psfe PRIVATE Threads::Threads)

    target_compile_options(psfe PRIVATE -Wall -Wextra)
    # only the JNIEXPORT functions are visible from outside
    set_target_properties(psfe PROPERTIES
        CXX_VISIBILITY_PRESET hidden
        VISIBILITY_INLINES_HIDDEN ON
    )
    if(NOT CMAKE_BUILD_TYPE AND NOT CMAKE_CONFIGURATION_TYPES)
        set(CMAKE_BUILD_TYPE Release)
    endif()
endif()

# RUNTIME_ is the Windows DLL, LIBRARY_ the .so / .dylib
set_target_properties(psfe PROPERTIES
    RUNTIME_OUTPUT_DIRECTORY "${PSFE_OUTPUT_DIR}"
    RUNTIME_OUTPUT_DIRECTORY_DEBUG "${PSFE_OUTPUT_DIR}"
    RUNTIME_OUTPUT_DIRECTORY_RELEASE "${PSFE_OUTPUT_DIR}"
    LIBRARY_OUTPUT_DIRECTORY "${PSFE_OUTPUT_DIR}"
    LIBRARY_OUTPUT_DIRECTORY_DEBUG "${PSFE_OUTPUT_DIR}"
    LIBRARY_OUTPUT_DIRECTORY_RELEASE "${PSFE_OUTPUT_DIR}"
)
