#!/bin/bash
# Flathub dosyalarini uretir.
#   ./flathub/hazirla.sh GITHUB_KULLANICI_ADI            -> Flathub'a gonderilecek tarif (GitHub'daki etiketten derler)
#   ./flathub/hazirla.sh GITHUB_KULLANICI_ADI --yerel    -> bu bilgisayardaki klasorden derleyen deneme tarifi
# Ayarlar: SURUM (varsayilan 1.0.0), LISANS (varsayilan MIT)
set -e
cd "$(dirname "$0")"
GH=${1:?GitHub kullanici adini yaz: ./flathub/hazirla.sh kullaniciadi}
MOD=${2:-}
SURUM=${SURUM:-1.0.0}
LISANS=${LISANS:-MIT}
TARIH=${TARIH:-$(date +%F)}
ID="io.github.${GH//-/_}.PadWorkshop"   # Flathub: kullanici adindaki - yerine _
sub() { sed -e "s|@GHU@|${GH//-/_}|g" -e "s|@ID@|$ID|g" -e "s|@GH@|$GH|g" -e "s|@SURUM@|$SURUM|g" -e "s|@LISANS@|$LISANS|g" -e "s|@TARIH@|$TARIH|g" "$1"; }
sub app.desktop.in > "$ID.desktop"
sub app.metainfo.xml.in > "$ID.metainfo.xml"
if [ "$MOD" = "--yerel" ]; then
  APP="{type: dir, path: .., skip: [build, mac]}"
  XRES="{type: file, path: pad-xresources.c}"
  OUT="$ID.yerel.yml"
else
  COMMIT=$(git -C .. rev-parse "v$SURUM^{commit}" 2>/dev/null || echo "ETIKETIN_COMMIT_KODU")
  APP="{type: git, url: 'https://github.com/$GH/PadWorkshop.git', tag: 'v$SURUM', commit: '$COMMIT'}"
  XRES="{type: git, url: 'https://github.com/$GH/PadWorkshop.git', tag: 'v$SURUM', commit: '$COMMIT'}"
  OUT="$ID.yml"
fi
sub app.yml.in | sed -e "s|@KAYNAK_APP@|$APP|" -e "s|@KAYNAK_XRES@|$XRES|" > "$OUT"
# git kaynaginda pad-xresources.c flathub/ klasorunde durur
[ "$MOD" = "--yerel" ] || sed -i "s|gcc -O2 -o pad-xresources pad-xresources.c|gcc -O2 -o pad-xresources flathub/pad-xresources.c|" "$OUT"
echo "Hazir: flathub/$OUT, flathub/$ID.desktop, flathub/$ID.metainfo.xml"
desktop-file-validate "$ID.desktop" && echo "desktop dosyasi: tamam"
appstreamcli validate --no-net --explain "$ID.metainfo.xml" || true
