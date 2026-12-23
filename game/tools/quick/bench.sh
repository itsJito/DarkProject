#!/usr/bin/env bash
# bench.sh NAME : frame times over the DevCity tour, off build/tmp/jc, sharpness fixed so runs compare. RPG_SEE_ALL=1 draws people behind you too
cd "$(dirname "$0")/../.."; name=$1; mapfile -t L < build/city-launch.txt; read -r -a JVM <<< "${L[1]}"
. tools/one-game.sh; one_game; trap free_game EXIT INT TERM
f=$(awk '/MemFree/ {print int($2/1024)}' /proc/meminfo); [ "$f" -lt "${MIN_FREE_MB:-5000}" ] && { echo "not starting: only $f MB free"; exit 3; }
h=0; for i in $(seq 120); do mkdir build/snap/compile.lock 2>/dev/null && { h=1; break; }; sleep 1; done; [ "$h" = 1 ] || { echo "not starting: somebody's compiling"; exit 5; }
trap 'rmdir build/snap/compile.lock 2>/dev/null; free_game' EXIT INT TERM
[ -f build/tmp/jc/.stamp ] || { echo "not starting: the last compile failed"; exit 5; }
snap=build/snap/run; mkdir -p $snap build/logs; for p in "build/tmp/jc classes" "src/main/resources resources"; do set -- $p; MSYS_NO_PATHCONV=1 robocopy "$(cygpath -w "$PWD/$1")" "$(cygpath -w "$PWD/$snap/$2")" /MIR /MT:16 /R:1 /W:1 /NFL /NDL /NJH /NJS /NP > /dev/null; [ $? -lt 8 ] || { echo "copying $1 failed"; exit 4; }; done
rmdir build/snap/compile.lock; trap 'kill $J 2>/dev/null; free_game' EXIT INT TERM
W="$(cygpath -w "$PWD/$snap")"; CP="$W\\classes;$W\\resources;$(echo "${L[2]}" | tr ';' '\n' | grep '\.jar' | paste -sd';')"
go() { RPG_BENCH_FRAMES=${FRAMES:-240} RPG_RENDER_SCALE=${RPG_RENDER_SCALE:-0.85} RPG_PROF=1 ASTRATTO_JAVA_FALLBACK=0 timeout ${BENCH_BUDGET:-240} "${L[0]}" "${JVM[@]}" -cp "$CP" rpg.Main --bench > build/logs/$1.log 2>&1 & J=$!
  S0=$(awk '/^cpu /{print $2+$3+$4,$5}' /proc/stat); wait $J; rc=$?; S1=$(awk '/^cpu /{print $2+$3+$4,$5}' /proc/stat); echo "$S0 $S1" | awk '{b=$3-$1;i=$4-$2;printf "[PC] the whole processor was %.0f%% busy during this run\n",100*b/(b+i)}' | tee -a build/logs/$1.log; echo "$1: exit $rc"; iconv -c -t ascii build/logs/$1.log | grep -E "^== |frame  mean|route map" | cut -c1-140; }
# PAIR=1: once drawing everybody, once not, same turn and same code, so nobody else's run sits in between
[ -n "$PAIR" ] && RPG_SEE_ALL=1 go $name-all
go $name
