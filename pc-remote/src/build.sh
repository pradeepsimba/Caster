#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR="$(cd "$ROOT_DIR/.." && pwd)/applications"
PKG_NAME="caster-pc-remote"
VERSION="1.0.0"
DEB_STAGE="$ROOT_DIR/.deb_stage"

mkdir -p "$DIST_DIR"

echo "=== Building Linux .deb package ==="
rm -rf "$DEB_STAGE"
mkdir -p "$DEB_STAGE/DEBIAN" \
         "$DEB_STAGE/usr/bin" \
         "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote" \
         "$DEB_STAGE/usr/share/applications" \
         "$DEB_STAGE/usr/share/icons/hicolor/128x128/apps" \
         "$DEB_STAGE/usr/share/icons/hicolor/scalable/apps"

cat > "$DEB_STAGE/DEBIAN/control" <<EOF
Package: $PKG_NAME
Version: $VERSION
Section: utils
Priority: optional
Architecture: all
Depends: python3 (>= 3.8), python3-tk, xdotool
Maintainer: Caster <caster@local>
Description: Caster PC Remote Desktop Receiver
 Standalone desktop receiver for controlling mouse, keyboard, and media
 from the Caster Android app over Wi-Fi with pairing authentication.
EOF

cat > "$DEB_STAGE/DEBIAN/postinst" <<'EOF'
#!/usr/bin/env sh
set -e
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -f -t /usr/share/icons/hicolor || true
fi
if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database /usr/share/applications || true
fi
EOF
chmod 0755 "$DEB_STAGE/DEBIAN/postinst"

cp "$ROOT_DIR/caster_pc_remote/__init__.py" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/app.py" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/input_backend.py" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/qr.py" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/screen_capture.py" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/caster.png" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/caster.ico" "$DEB_STAGE/usr/lib/$PKG_NAME/caster_pc_remote/"
cp "$ROOT_DIR/caster_pc_remote/caster.png" "$DEB_STAGE/usr/share/icons/hicolor/128x128/apps/$PKG_NAME.png"
cp "$ROOT_DIR/caster_pc_remote/icon.svg" "$DEB_STAGE/usr/share/icons/hicolor/scalable/apps/$PKG_NAME.svg"
cp "$ROOT_DIR/linux/caster-pc-remote.desktop" "$DEB_STAGE/usr/share/applications/"

cat > "$DEB_STAGE/usr/bin/$PKG_NAME" <<'EOF'
#!/usr/bin/env bash
export PYTHONPATH="/usr/lib/caster-pc-remote${PYTHONPATH:+:$PYTHONPATH}"
exec python3 -m caster_pc_remote.app "$@"
EOF
chmod 0755 "$DEB_STAGE/usr/bin/$PKG_NAME"
chmod 0755 "$DEB_STAGE/DEBIAN"

DEB_OUT="$DIST_DIR/${PKG_NAME}_${VERSION}_all.deb"
dpkg-deb --build --root-owner-group "$DEB_STAGE" "$DEB_OUT"
rm -rf "$DEB_STAGE"
echo "Built Linux .deb: $DEB_OUT"

echo "=== Checking Windows .exe build ==="
if command -v pyinstaller >/dev/null 2>&1 && [[ "$(uname -s)" == MINGW* || "$(uname -s)" == MSYS* || "$(uname -s)" == CYGWIN* ]]; then
    pyinstaller --noconfirm --distpath "$DIST_DIR" --workpath "$ROOT_DIR/build_win" "$ROOT_DIR/windows/caster_pc_remote.spec"
    echo "Built Windows .exe: $DIST_DIR/CasterPcRemote.exe"
elif command -v wine >/dev/null 2>&1 && wine pyinstaller --version >/dev/null 2>&1; then
    wine pyinstaller --noconfirm --distpath "$DIST_DIR" --workpath "$ROOT_DIR/build_win" "$ROOT_DIR/windows/caster_pc_remote.spec"
    echo "Built Windows .exe via Wine: $DIST_DIR/CasterPcRemote.exe"
else
    echo "Skipping .exe build on Linux host (run pc_application\\windows\\build_windows.bat on Windows with PyInstaller to produce CasterPcRemote.exe)."
fi
