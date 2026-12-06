#!/bin/bash
# Linux'ta calistir (deneme icin). Mac surumu: ./package-mac.sh -> ~/PadWorkshop-Mac.zip
cd "$(dirname "$0")"
[ -f build/PadWorkshop.jar ] || ./build.sh
J=$(ls -d ~/.local/opt/jdk-21* 2>/dev/null | head -1)/bin/java; [ -x "$J" ] || J=java
exec "$J" -Xmx3g -Dawt.useSystemAAFontSettings=on -cp "build/PadWorkshop.jar:lib/*" com.tarik.pad.App "$@"
