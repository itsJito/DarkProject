#!/usr/bin/env bash
# city.sh name checks : straight into the game off build/tmp/jc, same guards as tools/city-par.sh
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
# CITY_BUILD=build/trial/somebody plays a frozen copy of their own (classes in it, resources too if they differ). Everybody else's runs never see it
B="${CITY_BUILD:-build/tmp/jc}"; R=src/main/resources; [ -n "$CITY_BUILD" ] && { [ -f "$B/classes/rpg/Main.class" ] || { echo "not starting: no game in $B/classes"; exit 5; }; [ -d "$B/resources" ] && R="$B/resources"; B="$B/classes"; echo "playing the copy in $B"; }
[ -n "$CITY_BUILD" ] || [ -f build/tmp/jc/.stamp ] || { echo "not starting: the last compile failed, fix that first"; exit 5; }
par "$B" $snap/classes; par "$R" $snap/resources
rmdir build/snap/compile.lock; h=0
W="$(cygpath -w "$PWD/$snap")"; CP="$W\\classes;$W\\resources;$(echo "${L[2]}" | tr ';' '\n' | grep '\.jar' | paste -sd';')"
cores=$(( $(nproc) / 2 )); trap 'kill $J $K 2>/dev/null; free_game' EXIT INT TERM
s=$(date +%s); env -u ASTRATTO_NOVSYNC CITY_ONLY="$2" CITY_BUDGET=${CITY_BUDGET:-300} ASTRATTO_JAVA_FALLBACK=0 nice -n 10 timeout $(( ${CITY_BUDGET:-300} + 60 )) "${L[0]}" "${JVM[@]}" -XX:ActiveProcessorCount=$cores -cp "$CP" rpg.Main --city --hidden --shots "$PWD/build/city-shots-$name" > build/logs/$name.log 2>&1 & J=$!
( while sleep 5; do f=$(free); [ "$f" -lt 2500 ] && { echo "host at $f MB: stopping"; kill $J; }; done ) & K=$!
wait $J; echo "exit $? in $(( $(date +%s) - s )) s"; grep -a 'checks passed\|\[FAIL\]\|continue with\|fault:\|(till)' build/logs/$name.log | cut -c1-260
