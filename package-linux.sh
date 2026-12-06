#!/bin/bash
# Linux icin tasinabilir paket: icinde Java 21 (Eclipse Temurin JRE) gelir, kurulum gerekmez.
#   ./package-linux.sh [x64|aarch64]   (varsayilan x64)  ->  ~/PadWorkshop-Linux-<arch>.tar.gz
set -e
cd "$(dirname "$0")"
ARCH=${1:-x64}
./build.sh
OUT=build/linux-$ARCH
D="$OUT/PadWorkshop"
CACHE=build/jre-cache
rm -rf "$OUT" && mkdir -p "$D/app/lib" "$CACHE"
tgz="$CACHE/jre-linux-$ARCH.tar.gz"
if [ ! -s "$tgz" ]; then
  echo "Java indiriliyor (linux $ARCH)..."
  curl -sL -o "$tgz" "https://api.adoptium.net/v3/binary/latest/21/ga/linux/$ARCH/jre/hotspot/normal/eclipse"
fi
rm -rf "$CACHE/lx-$ARCH" && mkdir -p "$CACHE/lx-$ARCH" && tar -xzf "$tgz" -C "$CACHE/lx-$ARCH"
mkdir -p "$D/runtime" && cp -a "$CACHE/lx-$ARCH"/*/. "$D/runtime/"
cp build/PadWorkshop.jar "$D/app/" && cp lib/*.jar "$D/app/lib/"
cp mac/icon-1024.png "$D/icon.png"
cp LICENSE "$D/"
cat > "$D/pad-workshop" <<'SH'
#!/bin/sh
# Pad Workshop baslatici
DIR="$(cd "$(dirname "$(readlink -f "$0")")" && pwd)"
exec "$DIR/runtime/bin/java" -Xmx3g -Dawt.useSystemAAFontSettings=on \
  -cp "$DIR/app/PadWorkshop.jar:$DIR/app/lib/*" com.tarik.pad.App "$@"
SH
cat > "$D/add-to-menu.sh" <<'SH'
#!/bin/sh
# Puts Pad Workshop in your app menu (no root needed). / Pad Workshop'u uygulama menusune ekler.
DIR="$(cd "$(dirname "$(readlink -f "$0")")" && pwd)"
mkdir -p "$HOME/.local/share/applications"
cat > "$HOME/.local/share/applications/pad-workshop.desktop" <<EOD
[Desktop Entry]
Type=Application
Name=Pad Workshop
Comment=Make and play light-and-sound songs on a Novation Launchpad or on screen
Exec="$DIR/pad-workshop"
Icon=$DIR/icon.png
Terminal=false
Categories=AudioVideo;Audio;Music;
StartupWMClass=com-tarik-pad-App
EOD
echo "Pad Workshop added to your app menu."
SH
cat > "$D/README.txt" <<'TXT'
Pad Workshop — Linux

1) Unpack this folder anywhere (for example in your home folder).
2) Start it:      ./pad-workshop
   App menu:      ./add-to-menu.sh   (once; then find "Pad Workshop" in your apps)
3) Plug in your Launchpad over USB; the app finds it by itself.
   If it does not, your user may need access to MIDI devices (group "audio" on some systems).
Language: gear icon → Appearance → Language.
Your songs are kept in ~/.local/share/PadWorkshop/projeler

— Türkçe —
Klasörü bir yere çıkar, ./pad-workshop ile aç. Menüye eklemek için bir kere ./add-to-menu.sh çalıştır.
TXT
chmod +x "$D/pad-workshop" "$D/add-to-menu.sh"
rm -f ~/PadWorkshop-Linux-$ARCH.tar.gz
tar -czf ~/PadWorkshop-Linux-$ARCH.tar.gz -C "$OUT" PadWorkshop
ls -la ~/PadWorkshop-Linux-$ARCH.tar.gz
