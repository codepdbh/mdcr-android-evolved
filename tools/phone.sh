#!/usr/bin/env bash
# Atajos para probar en el teléfono: shot <nombre>, tap x y, ui (textos y centros), log, start
export PATH=$PATH:/c/Users/${USERNAME:-$USER}/AppData/Local/Android/Sdk/platform-tools MSYS_NO_PATHCONV=1
P=com.mdcr.androidevolved; L="$(dirname "$0")/../work-remix/logs"
case $1 in
 shot) adb exec-out screencap -p > "$L/$2.png"; python - "$L/$2.png" "$L/$2.jpg" <<'P'
import sys
from PIL import Image
i=Image.open(sys.argv[1]).convert('RGB'); i.thumbnail((1200,1200)); i.save(sys.argv[2],quality=85)
P
 ;;
 tap) adb shell input swipe $2 $3 $2 $3 ${4:-150};;
 ui) adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | python -c "
import sys,re
for m in re.finditer(r'text=\"([^\"]*)\".*?content-desc=\"([^\"]*)\".*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',sys.stdin.buffer.read().decode('utf8','replace')):
    t=m[1] or m[2]
    if t: print((int(m[3])+int(m[5]))//2,(int(m[4])+int(m[6]))//2,t)";;
 a) adb shell input swipe 1993 843 1993 843 120;; b) adb shell input swipe 2158 678 2158 678 120;; x) adb shell input swipe 1828 678 1828 678 120;; y) adb shell input swipe 1993 513 1993 513 120;;
 up) adb shell input swipe 321 598 321 598 120;; down) adb shell input swipe 321 939 321 939 120;; left) adb shell input swipe 151 768 151 768 120;; right) adb shell input swipe 492 768 492 768 120;; go) adb shell input swipe 1283 962 1283 962 120;;
 seq) shift; for k in "$@"; do case $k in [0-9]*) sleep $k;; *) bash "$0" $k;; esac; done;;
 log) adb shell cat /sdcard/Android/data/$P/files/mcdub3remix_log.txt;;
 start) adb shell am start -n $P/.LauncherActivity;;
esac
