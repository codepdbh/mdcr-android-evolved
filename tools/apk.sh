#!/usr/bin/env bash
# Compila el APK (debug: con símbolos para perfilar) y, con "install", lo instala en el teléfono conectado.
cd "$(dirname "$0")/../android" || exit 1
export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"
[ -x "$JAVA_HOME/bin/javac" ] || export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
kind=${1:-debug}; task=assembleDebug; [ "$kind" = release ] && task=assembleRelease
./gradlew --console=plain -q "$task" || exit 1
apk=$(ls -t app/build/outputs/apk/$kind/*.apk | head -1); ls -la "$apk"
if [ "$2" = install ]; then "${ADB:-/c/Users/${USERNAME:-$USER}/AppData/Local/Android/Sdk/platform-tools/adb}" install -r "$apk"; fi
