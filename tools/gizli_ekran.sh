#!/bin/bash
# Test pencerelerini kullanicinin ekranindan uzak tutmak icin ekransiz ic ice gnome-shell (+ Xwayland, Java icin).
# Kullanim: tools/gizli_ekran.sh start | stop | display
T=~/.cache/padatolyesi/ekran; SOCK=padatolyesi-0
alive() { [ -S "$XDG_RUNTIME_DIR/$SOCK" ] && pgrep -f "[w]ayland-display $SOCK" >/dev/null; }
case "${1:-start}" in
stop) pkill -f "[w]ayland-display $SOCK"; sleep 1; rm -f "$XDG_RUNTIME_DIR/$SOCK" "$XDG_RUNTIME_DIR/$SOCK.lock" ;;
xauth) ls -t $XDG_RUNTIME_DIR/.mutter-Xwaylandauth.* | head -1 ;;
display) grep -o 'public X11 display :[0-9]*' "$T/shell.log" | tail -1 | grep -o ':[0-9]*' ;;
start)
  alive && exit 0
  rm -f "$XDG_RUNTIME_DIR/$SOCK" "$XDG_RUNTIME_DIR/$SOCK.lock"
  mkdir -p "$T/config/glib-2.0/settings" "$T/data" "$T/cache"
  cat > "$T/bus.xml" <<X
<!DOCTYPE busconfig PUBLIC "-//freedesktop//DTD D-Bus Bus Configuration 1.0//EN" "http://www.freedesktop.org/standards/dbus/1.0/busconfig.dtd">
<busconfig><type>session</type><listen>unix:dir=$T</listen><auth>EXTERNAL</auth>
<policy context="default"><allow send_destination="*" eavesdrop="true"/><allow eavesdrop="true"/><allow own="*"/></policy></busconfig>
X
  printf "[org/gnome/shell]\nwelcome-dialog-last-shown-version='999'\n\n[org/gnome/desktop/interface]\nenable-hot-corners=false\n" > "$T/config/glib-2.0/settings/keyfile"
  cat > "$T/start.sh" <<X
#!/bin/bash
export XDG_CONFIG_HOME=$T/config XDG_DATA_HOME=$T/data XDG_CACHE_HOME=$T/cache GSETTINGS_BACKEND=keyfile
unset WAYLAND_DISPLAY DISPLAY
exec gnome-shell --headless --virtual-monitor 1600x1000 --wayland-display $SOCK > $T/shell.log 2>&1
X
  chmod +x "$T/start.sh"
  setsid /usr/bin/dbus-run-session --dbus-daemon=/usr/bin/dbus-daemon --config-file="$T/bus.xml" -- "$T/start.sh" > "$T/drs.log" 2>&1 < /dev/null &
  for i in $(seq 1 30); do alive && exit 0; sleep 0.5; done
  echo "gizli ekran baslamadi: $T/shell.log" >&2; exit 1 ;;
esac
