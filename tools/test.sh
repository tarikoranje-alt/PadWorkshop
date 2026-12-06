#!/bin/bash
# Uctan uca test + ekran goruntuleri (gizli ekranda). Goruntuler: ~/Pictures/claude/padatolyesi/
set -e
cd "$(dirname "$0")/.."
./build.sh >/dev/null
J=$(ls -d ~/.local/opt/jdk-21* | head -1)/bin
CP="build/classes:$(ls lib/*.jar | tr '\n' ':')"
mkdir -p build/test
$J/javac --release 21 -encoding UTF-8 -cp "$CP" -d build/test test/com/tarik/pad/*.java
tools/gizli_ekran.sh start
DATA=$(mktemp -d "${PAD_TMP:-${TMPDIR:-/tmp}}/padveri.XXXX")
trap 'rm -rf "$DATA"' EXIT          # test verisi her seferinde silinsin (yer kaplamasin)
OUT=${PAD_OUT:-$HOME/Pictures/claude/padatolyesi}; rm -rf "$OUT"; mkdir -p "$OUT"
DISPLAY=$(tools/gizli_ekran.sh display) XAUTHORITY=$(tools/gizli_ekran.sh xauth) WAYLAND_DISPLAY= timeout 120 $J/java -Dpad.data="$DATA" -Dpad.test=1 -Dpad.silent=1 -Dpad.lang=${PAD_LANG:-tr} \
  -cp "build/test:$CP" com.tarik.pad.Shots "$OUT"
