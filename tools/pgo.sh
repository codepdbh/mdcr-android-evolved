#!/usr/bin/env bash
# Optimización guiada por perfil (PGO) del APK.
#   tools/pgo.sh gen    compila e instala la versión que graba. Juega un rato (carrera con lluvia, menús, ciudad)
#   tools/pgo.sh use    manda la app a Inicio (ahí escribe el perfil), lo trae y compila e instala con él
# El perfil queda en work-remix/pgo/mdcr.profdata (fuera de git: sale del código del juego) y los demás
# compilados (tools/apk.sh) lo usan solos. Tras tocar mucho código o volver a elevar el juego, repetir.
set -e
adb() { MSYS_NO_PATHCONV=1 "$ADB" "$@"; }
cd "$(dirname "$0")/.."
SDK=/c/Users/${USERNAME:-$USER}/AppData/Local/Android/Sdk; ADB=${ADB:-$SDK/platform-tools/adb}; P=com.mdcr.androidevolved
F=/sdcard/Android/data/$P/files/mdcr.profraw; D=work-remix/pgo
export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"
case $1 in
gen) (cd android && ./gradlew --console=plain -q -PmdcrPgo=gen assembleDebug)
     adb install -r android/app/build/outputs/apk/debug/*-debug.apk ;;
use) mkdir -p $D
     adb shell rm -f $F; adb shell input keyevent HOME; sleep 4
     adb pull $F $D/mdcr.profraw; adb shell rm -f $F
     "$(ls -d $SDK/ndk/28.2*/toolchains/llvm/prebuilt/windows-x86_64/bin)/llvm-profdata.exe" merge -o $D/mdcr.profdata $D/mdcr.profraw
     ls -la $D; bash tools/apk.sh debug install ;;
*) sed -n 2,7p "$0"; exit 1 ;;
esac
