#!/bin/sh
# Flatpak icinden baslatici
exec /app/jre/bin/java -Xmx3g -Dawt.useSystemAAFontSettings=on \
  -cp "/app/share/pad-workshop/PadWorkshop.jar:/app/share/pad-workshop/lib/*" com.tarik.pad.App "$@"
