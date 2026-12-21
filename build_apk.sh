#!/usr/bin/env bash
set -e
cd "$(dirname "$0")" || exit 1

if [ -z "$ANDROID_HOME" ] && [ -d "/home/prasanth/android-sdk" ]; then
    export ANDROID_HOME="/home/prasanth/android-sdk"
fi

if [ -x "/usr/lib/jvm/java-17-openjdk-amd64/bin/java" ]; then
    export JAVA_HOME="/usr/lib/jvm/java-17-openjdk-amd64"
else
    for jdk in "$HOME/.gradle/jdks/"*17* "$HOME/.gradle/jdks/"*21* "$HOME/.gradle/jdks/"*25*; do
        if [ -x "$jdk/bin/java" ]; then
            export JAVA_HOME="$jdk"
            break
        fi
    done
fi

chmod +x gradlew
./gradlew :app:assembleRelease
APK=$(ls -t app/build/outputs/apk/release/*.apk 2>/dev/null | head -n 1)
[ -n "$APK" ] && echo "Output APK: $PWD/$APK"
