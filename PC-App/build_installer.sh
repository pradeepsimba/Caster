#!/usr/bin/env bash
# Builds the Caster PC Remote installer for the OS this runs on (jpackage cannot cross-build):
#   Linux                  -> .deb  (or: ./build_installer.sh rpm)
#   Windows (in Git Bash)  -> .exe  (or: ./build_installer.sh msi)
#   macOS                  -> .dmg
set -euo pipefail
cd "$(dirname "$0")"

die() { echo "Error: $*" >&2; exit 1; }
need() { command -v "$1" >/dev/null 2>&1 || die "'$1' not found. $2"; }

case "$(uname -s)" in
    Linux)                os=linux;   type="${1:-deb}" ;;
    MINGW*|MSYS*|CYGWIN*) os=windows; type="${1:-exe}" ;;
    Darwin)               os=mac;     type="${1:-dmg}" ;;
    *) die "unsupported OS: $(uname -s)" ;;
esac

case "$os:$type" in
    linux:deb)
        need dpkg-deb "Install it with: sudo apt install dpkg"
        need fakeroot "Install it with: sudo apt install fakeroot" ;;
    linux:rpm)
        need rpmbuild "Install it with: sudo apt install rpm" ;;
    windows:exe|windows:msi)
        # jpackage needs WiX; the native library needs CMake, Visual Studio C++ tools and Qt 6
        command -v candle >/dev/null 2>&1 || command -v wix >/dev/null 2>&1 ||
            die "WiX Toolset not found. Install it (https://wixtoolset.org) and add it to PATH."
        need cmake "Install CMake and add it to PATH." ;;
    mac:dmg) ;;
    *) die "cannot build a '$type' installer on $os" ;;
esac

# Use JAVA_HOME if it has jpackage, else a JDK 25 that Gradle downloaded earlier.
if [[ -z "${JAVA_HOME:-}" || ! -e "$JAVA_HOME/bin/jpackage" && ! -e "$JAVA_HOME/bin/jpackage.exe" ]]; then
    for jdk in "$HOME"/.gradle/jdks/*25*; do
        if [[ -e "$jdk/bin/jpackage" || -e "$jdk/bin/jpackage.exe" ]]; then
            export JAVA_HOME="$jdk"
            break
        fi
    done
fi
[[ -n "${JAVA_HOME:-}" ]] || die "JDK 25 not found. Install it and set JAVA_HOME."
echo "JDK: $JAVA_HOME"

if [[ "$os" != windows ]] && ! command -v cmake >/dev/null 2>&1; then
    echo "Note: cmake not found, building without the optional native library (command line tools are used instead)."
fi

bash ./gradlew clean jpackage -PinstallerType="$type"

echo
echo "Installer:"
ls -1 "$PWD"/build/jpackage/*."$type"
