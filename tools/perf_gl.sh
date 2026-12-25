#!/usr/bin/env bash
# perf_gl.sh [hilo] [seg]: coste inclusivo por función en un hilo ("MC3 OpenGL", "MC3 GPU", "MC3 game")
export MSYS_NO_PATHCONV=1
ADB=/c/Users/${USERNAME:-$USER}/AppData/Local/Android/Sdk/platform-tools/adb; P=com.mdcr.androidevolved
PID=$($ADB shell pidof $P:game); T=$($ADB shell "cd /proc/$PID/task; grep -l '${1:-MC3 OpenGL}' */comm" | cut -d/ -f1)
$ADB shell "run-as $P ./simpleperf record -t $T --duration ${2:-4} -f 1500 -g -e cpu-cycles:u -o perfg.data" 2>&1 | tail -1
$ADB shell "run-as $P ./simpleperf report -i perfg.data --children --sort symbol,dso --percent-limit 0.6" 2>/dev/null | tail -n +6 | grep -v '^ *|\|^ *$\|--' | sed -E 's#/data/app.*lib/#/#; s#/[a-z/0-9.]*/##; s# +# #g' | head -${3:-70}
