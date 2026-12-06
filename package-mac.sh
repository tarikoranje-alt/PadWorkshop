#!/bin/bash
# Mac icin "Pad Workshop.app": icinde Apple Silicon (aarch64) ve Intel (x64) Java 21 (Eclipse Temurin JRE).
# Cikti: ~/PadWorkshop-Mac.zip
set -e
cd "$(dirname "$0")"
./build.sh
OUT=build/mac
APP="$OUT/Pad Workshop.app"
CACHE=build/jre-cache
rm -rf "$OUT" && mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources" "$APP/Contents/app/lib" "$CACHE"
for arch in aarch64 x64; do
  tgz="$CACHE/jre-$arch.tar.gz"
  old=~/oyunlar/KelimeNinnisi/desktop/build/jre-cache/jre-$arch.tar.gz
  [ ! -s "$tgz" ] && [ -s "$old" ] && cp "$old" "$tgz"
  if [ ! -s "$tgz" ]; then
    echo "Java indiriliyor ($arch)..."
    curl -sL -o "$tgz" "https://api.adoptium.net/v3/binary/latest/21/ga/mac/$arch/jre/hotspot/normal/eclipse"
  fi
  rm -rf "$CACHE/x-$arch" && mkdir -p "$CACHE/x-$arch" && tar -xzf "$tgz" -C "$CACHE/x-$arch"
  home=$(find "$CACHE/x-$arch" -maxdepth 4 -type d -path "*Contents/Home" | head -1)
  mkdir -p "$APP/Contents/runtime-$arch"
  cp -a "$home"/. "$APP/Contents/runtime-$arch/"
done
cp build/PadWorkshop.jar "$APP/Contents/app/"
cp lib/*.jar "$APP/Contents/app/lib/"
cp mac/PadWorkshop.icns "$APP/Contents/Resources/"
cat > "$APP/Contents/MacOS/PadWorkshop" <<'SH'
#!/bin/bash
# Pad Workshop baslatici: islemciye uygun gomulu Java ile calistirir.
DIR="$(cd "$(dirname "$0")/.." && pwd)"
case "$(uname -m)" in
  arm64) JAVA="$DIR/runtime-aarch64/bin/java" ;;
  *)     JAVA="$DIR/runtime-x64/bin/java" ;;
esac
if [ ! -x "$JAVA" ]; then JAVA="$(/usr/libexec/java_home -v 21+ 2>/dev/null)/bin/java"; fi
exec "$JAVA" -Xmx3g -Xdock:name="Pad Workshop" -Xdock:icon="$DIR/Resources/PadWorkshop.icns" \
  -Dapple.awt.application.appearance=NSAppearanceNameDarkAqua -Dsun.java2d.metal=true \
  -cp "$DIR/app/PadWorkshop.jar:$DIR/app/lib/*" com.tarik.pad.App "$@"
SH
chmod +x "$APP/Contents/MacOS/PadWorkshop"
VER=$(grep -o 'VERSION = "[^"]*"' src/com/tarik/pad/App.java | cut -d'"' -f2)
cat > "$APP/Contents/Info.plist" <<PL
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleName</key><string>Pad Workshop</string>
  <key>CFBundleDisplayName</key><string>Pad Workshop</string>
  <key>CFBundleIdentifier</key><string>com.tarik.padworkshop</string>
  <key>CFBundleVersion</key><string>$VER</string>
  <key>CFBundleShortVersionString</key><string>$VER</string>
  <key>CFBundleExecutable</key><string>PadWorkshop</string>
  <key>CFBundleIconFile</key><string>PadWorkshop</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>LSMinimumSystemVersion</key><string>11.0</string>
  <key>NSHighResolutionCapable</key><true/>
  <key>LSApplicationCategoryType</key><string>public.app-category.music</string>
  <key>NSHumanReadableCopyright</key><string>Pad Workshop</string>
</dict>
</plist>
PL
cat > "$OUT/READ ME FIRST.txt" <<'TXT'
Pad Workshop — Mac

1) Drag "Pad Workshop.app" into your Applications folder.
2) The first time, macOS may say it "cannot verify" the app (it is not from the App Store).
   Fix (pick one):
   a) System Settings → Privacy & Security → at the bottom, "Open Anyway".
   b) or run this once in Terminal:
        xattr -dr com.apple.quarantine "/Applications/Pad Workshop.app"
3) Plug in your Launchpad over USB. The app finds it by itself ("Launchpad connected" on the home screen).
   If not: gear icon on the home screen → choose the device by hand (the one that says "MIDI", not "DAW").
4) Have a ready-made Launchpad pack (.zip)? Drag and drop it on the home screen.
   For your own song: "New project". Language: gear icon → Appearance → Language.

Your songs are kept in: ~/Library/Application Support/PadWorkshop/projeler

— Türkçe —
1) "Pad Workshop.app" dosyasını Uygulamalar klasörüne sürükle.
2) macOS "doğrulayamadı" derse: Sistem Ayarları → Gizlilik ve Güvenlik → "Yine de Aç".
3) Launchpad'ini USB ile tak; uygulama kendiliğinden bulur.
4) Dili değiştirmek için: dişli → Görünüm → Dil (Language).
TXT
rm -f ~/PadWorkshop-Mac.zip
(cd "$OUT" && zip -qry ~/PadWorkshop-Mac.zip "Pad Workshop.app" "READ ME FIRST.txt")
ls -la ~/PadWorkshop-Mac.zip
