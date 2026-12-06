#!/bin/bash
# Pad Workshop derler -> build/PadWorkshop.jar (+ lib/ kutuphaneleri)
set -e
cd "$(dirname "$0")"
JAVA_HOME=${JAVA_HOME:-$(ls -d ~/.local/opt/jdk-21* 2>/dev/null | head -1)}
JAVAC=${JAVA_HOME:+$JAVA_HOME/bin/}javac
JAR=${JAVA_HOME:+$JAVA_HOME/bin/}jar
CP=$(ls lib/*.jar | tr '\n' ':')
rm -rf build/classes && mkdir -p build/classes
find src -name '*.java' > build/sources.txt
if ! $JAVAC --release 21 -encoding UTF-8 -Xlint:-options -cp "$CP" -d build/classes @build/sources.txt > build/javac.log 2>&1; then
  grep -v "^Note:" build/javac.log; echo "DERLEME HATASI"; exit 1
fi
grep -v "^Note:" build/javac.log || true
(cd src && find . -type f ! -name "*.java" -exec cp --parents {} ../build/classes/ \;)
printf 'Main-Class: com.tarik.pad.App\nClass-Path: %s\n' "$(cd lib && ls *.jar | sed 's|^|lib/|' | tr '\n' ' ')" > build/manifest.txt
$JAR cfm build/PadWorkshop.jar build/manifest.txt -C build/classes .
rm -rf build/lib && cp -r lib build/lib
echo "OK build/PadWorkshop.jar"
