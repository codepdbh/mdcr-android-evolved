#!/usr/bin/env bash
# perf.sh [seg] : perfil del juego en marcha -> work-remix/logs/perf*.txt
export MSYS_NO_PATHCONV=1
ADB=/c/Users/${USERNAME:-$USER}/AppData/Local/Android/Sdk/platform-tools/adb; P=com.mdcr.androidevolved
L="$(dirname "$0")/../work-remix/logs"; PID=$($ADB shell pidof $P:game)
$ADB shell "run-as $P sh -c 'cp /data/local/tmp/simpleperf . 2>/dev/null; ./simpleperf record -p $PID --duration ${1:-6} -f 1500 -e cpu-cycles:u -o perf.data'" 2>&1 | tail -1
$ADB shell "run-as $P ./simpleperf report -i perf.data --sort tid --percent-limit 1" > "$L/perf_tid.txt" 2>/dev/null
$ADB shell "run-as $P ./simpleperf report -i perf.data --sort dso --percent-limit 0.5" > "$L/perf_dso.txt" 2>/dev/null
$ADB shell "run-as $P ./simpleperf report -i perf.data --sort tid,dso,symbol --percent-limit 0.25" > "$L/perf_sym.txt" 2>/dev/null
tail -n +5 "$L/perf_tid.txt" | head -12; tail -n +5 "$L/perf_dso.txt" | head -14; tail -n +5 "$L/perf_sym.txt" | head -${2:-70} | sed -E "s#/data/app[^ ]*lib/arm64-v8a/##; s#/apex[^ ]*/##; s#/vendor[^ ]*/##; s# +# #g" | cut -c1-110
