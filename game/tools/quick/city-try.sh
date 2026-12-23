#!/usr/bin/env bash
# city-try.sh NAME CHECKS : like city.sh, but with your own folder of changes laid over the tree. The tree stays as it is.
# 1. copy what you change to FOLDER/src/java/... (and data to FOLDER/src/resources/...), edit it there, compile it into FOLDER/out
# 2. TRY=C:/full/path/FOLDER bash tools/quick/city-try.sh myrun myCheck    3. passed? then put the same edit in the tree
cd "$(dirname "$0")/../.."; name=$1; mapfile -t L < build/city-launch.txt; read -r -a JVM <<< "${L[1]}"
# leaner than what players get: same game, less of this PC. CITY_HEAP=2g CITY_GC=UseZGC to run it as shipped
JVM=("${JVM[@]/#-Xmx*/-Xmx${CITY_HEAP:-1500m}}"); JVM=("${JVM[@]/-XX:+UseZGC/-XX:+${CITY_GC:-UseG1GC}}"); JVM=("${JVM[@]/-XX:+AlwaysPreTouch/-XX:-AlwaysPreTouch}")
. tools/one-game.sh; one_game; trap free_game EXIT INT TERM
free() { awk '/MemFree/ {print int($2/1024)}' /proc/meminfo; }
f=$(free); [ "$f" -lt "${MIN_FREE_MB:-5000}" ] && { echo "not starting: only $f MB free"; exit 3; }
# the same copy every time, only what changed gets refreshed: a fresh one was 139 MB and 20 seconds a run. One game at a time, so nobody else is in it
snap="build/snap/run"; mkdir -p $snap "build/city-shots-$name" build/logs; par() { MSYS_NO_PATHCONV=1 robocopy "$(cygpath -w "$PWD/$1")" "$(cygpath -w "$PWD/$2")" /MIR /MT:16 /R:1 /W:1 /NFL /NDL /NJH /NJS /NP > /dev/null; [ $? -lt 8 ] || { echo "copying $1 failed"; exit 4; }; }   # thousands of little files, one at a time takes minutes
# not while somebody's compiling: a half-built copy dies on the first frame
h=0; for i in $(seq 120); do mkdir build/snap/compile.lock 2>/dev/null && { h=1; break; }; sleep 1; done
trap '[ "$h" = 1 ] && rmdir build/snap/compile.lock 2>/dev/null; free_game' EXIT INT TERM
[ "$h" = 1 ] || { echo "not starting: the compile lock's been held for two minutes"; exit 5; }
[ -f build/tmp/jc/.stamp ] || { echo "not starting: the last compile failed, fix that first"; exit 5; }
par build/tmp/jc $snap/classes; par src/main/resources $snap/resources
rmdir build/snap/compile.lock; h=0
W="$(cygpath -w "$PWD/$snap")"; CP="$W\\classes;$W\\resources;$(echo "${L[2]}" | tr ';' '\n' | grep '\.jar' | paste -sd';')"
[ -d "$TRY/out" ] || { echo "TRY=folder with out/ and src/resources in it"; exit 2; }; CP="$TRY/out;$TRY/src/resources;$CP"
cores=$(( $(nproc) / 2 )); trap 'kill $J $K 2>/dev/null; free_game' EXIT INT TERM
s=$(date +%s); env -u ASTRATTO_NOVSYNC CITY_ONLY="$2" CITY_BUDGET=${CITY_BUDGET:-300} ASTRATTO_JAVA_FALLBACK=0 nice -n 10 timeout $(( ${CITY_BUDGET:-300} + 60 )) "${L[0]}" "${JVM[@]}" -XX:ActiveProcessorCount=$cores -cp "$CP" rpg.Main --city --hidden --shots "$PWD/build/city-shots-$name" > build/logs/$name.log 2>&1 & J=$!
( while sleep 5; do f=$(free); [ "$f" -lt 2500 ] && { echo "host at $f MB: stopping"; kill $J; }; done ) & K=$!
wait $J; echo "exit $? in $(( $(date +%s) - s )) s"; grep -a 'checks passed\|\[FAIL\]\|continue with\|fault:\|(till)' build/logs/$name.log | cut -c1-260
