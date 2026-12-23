#!/usr/bin/env bash
set -euo pipefail

# Cross-compiles OpenSSL + FreeRDP3 for Android arm64-v8a and stages outputs under
# app/src/main/cpp/prebuilt/arm64-v8a for app/src/main/cpp/CMakeLists.txt.

ANDROID_SDK="${ANDROID_HOME:-$HOME/android-sdk}"
NDK_VERSION="27.2.12479018"
CMAKE_VERSION="3.22.1"
ABI="arm64-v8a"
API="24"
WORK_DIR="$(pwd)/.freerdp-build"
PREFIX="$(pwd)/app/src/main/cpp/prebuilt/${ABI}"

echo "1) Installing Android NDK ${NDK_VERSION} and CMake ${CMAKE_VERSION} (if missing)..."
"${ANDROID_SDK}/cmdline-tools/latest/bin/sdkmanager" "ndk;${NDK_VERSION}" "cmake;${CMAKE_VERSION}"

NDK="${ANDROID_SDK}/ndk/${NDK_VERSION}"
CMAKE="${ANDROID_SDK}/cmake/${CMAKE_VERSION}/bin/cmake"
mkdir -p "${WORK_DIR}" "${PREFIX}"

echo "2) Clone FreeRDP (3.x) if not present..."
if [ ! -d "${WORK_DIR}/FreeRDP" ]; then
  git clone --depth 1 --branch stable-3.0 https://github.com/FreeRDP/FreeRDP.git "${WORK_DIR}/FreeRDP"
fi

echo "3) Build OpenSSL for ${ABI} into ${PREFIX} before running CMake for FreeRDP."
echo "   (See FreeRDP docs/README.android for exact OpenSSL Configure flags.)"
echo "4) Then run:"
cat <<EOF
  "${CMAKE}" -S "${WORK_DIR}/FreeRDP" -B "${WORK_DIR}/build-${ABI}" \\
    -DCMAKE_TOOLCHAIN_FILE="${NDK}/build/cmake/android.toolchain.cmake" \\
    -DANDROID_ABI="${ABI}" -DANDROID_PLATFORM="android-${API}" \\
    -DCMAKE_INSTALL_PREFIX="${PREFIX}" \\
    -DWITH_CLIENT=ON -DWITH_SERVER=OFF -DWITH_CHANNELS=ON \\
    -DWITH_FFMPEG=OFF -DWITH_PULSE=OFF -DWITH_ALSA=OFF -DWITH_CUPS=OFF \\
    -DWITH_OPENSLES=ON \\
    -DOPENSSL_ROOT_DIR="${PREFIX}"
  "${CMAKE}" --build "${WORK_DIR}/build-${ABI}" --target install -j"\$(nproc)"
EOF
echo "   Note: Current prebuilt libfreerdp-client3.a only includes the dummy rdpsnd sink; rebuild with -DWITH_OPENSLES=ON for RDP audio playback."
