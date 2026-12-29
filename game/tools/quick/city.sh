#!/usr/bin/env bash
# city.sh name checks : straight into the game off build/tmp/jc, same guards as tools/city-par.sh
cd "$(dirname "$0")/../.."; name=$1; mapfile -t L < build/city-launch.txt; read -r -a JVM <<< "${L[1]}"
# leaner than what players get: same game, less of this PC. CITY_HEAP=2g CITY_GC=UseZGC to run it as shipped
JVM=("${JVM[@]/#-Xmx*/-Xmx${CITY_HEAP:-1500m}}"); JVM=("${JVM[@]/-XX:+UseZGC/-XX:+${CITY_GC:-UseG1GC}}"); JVM=("${JVM[@]/-XX:+AlwaysPreTouch/-XX:-AlwaysPreTouch}")
case "$name" in lag*|*[Ff]ps*|bench*) SHARE=;; *) SHARE=${SHARE-1};; esac   # SHARE= in front of it for anything that measures speed
. tools/one-game.sh; one_game; trap free_game EXIT INT TERM
free() { awk '/MemFree/ {print int($2/1024)}' /proc/meminfo; }
two=; [ "$LOCK" = build/snap/lock2 ] && two=1; [ -d build/snap/lock2 ] && MIN_FREE_MB=${MIN_FREE_MB:-3800}
f=$(free); [ "$f" -lt "${MIN_FREE_MB:-5000}" ] && { echo "not starting: only $f MB free"; exit 3; }
# the same copy every time, only what changed gets refreshed: a fresh one was 139 MB and 20 seconds a run. One copy a slot, so nobody else is in it
snap="build/snap/run${two:+2}"; mkdir -p $snap "build/city-shots-$name" build/logs; par() { MSYS_NO_PATHCONV=1 robocopy "$(cygpath -w "$PWD/$1")" "$(cygpath -w "$PWD/$2")" /MIR /MT:16 /R:1 /W:1 /NFL /NDL /NJH /NJS /NP > /dev/null; [ $? -lt 8 ] || { echo "copying $1 failed"; exit 4; }; }   # thousands of little files, one at a time takes minutes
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
# two of them share the PC, so they get half as long again
[ "$(slots)" = 2 ] && [ -n "$SHARE" ] && CITY_BUDGET=$(( ${CITY_BUDGET:-300} * 3 / 2 ))
s=$(date +%s); env -u ASTRATTO_NOVSYNC CITY_ONLY="$2" CITY_BUDGET=${CITY_BUDGET:-300} ASTRATTO_JAVA_FALLBACK=0 nice -n 10 timeout $(( ${CITY_BUDGET:-300} + 60 )) "${L[0]}" "${JVM[@]}" -XX:ActiveProcessorCount=$cores -cp "$CP" rpg.Main --city --hidden --shots "$PWD/build/city-shots-$name" > build/logs/$name.log 2>&1 & J=$!
( low=0; while sleep 5; do f=$(free)
  # the second one goes first and early, long before the first is in any trouble
  if [ -n "$two" ]; then [ "$f" -lt 3000 ] && low=$((low+1)) || low=0; [ $low -ge 2 ] && { one_slot "$name stopped, $f MB free"; kill $J; break; }; [ "$(slots)" = 1 ] && { echo "back to one game: stopping"; kill $J; break; }; fi
  [ "$f" -lt 2500 ] && { echo "host at $f MB: stopping"; [ "$(slots)" = 2 ] && one_slot "$f MB free"; kill $J; }; done ) & K=$!
wait $J; e=$?; echo "exit $e in $(( $(date +%s) - s )) s"; [ "$(slots)" = 2 ] && grep -aqiE 'out of memory|EXCEPTION_ACCESS_VIOLATION|context lost|device removed' build/logs/$name.log && one_slot "$name crashed"; grep -a 'checks passed\|\[FAIL\]\|continue with\|fault:\|(till)' build/logs/$name.log | cut -c1-260
# graded on the spot, once the next one in line has the PC. Under 5 is a failed run, whatever the checks said
R=build/reels/$name.reel; [ -f "$R" ] && [ "$(stat -c %Y "$R")" -ge "$s" ] || exit 0
free_game; o=$(bash tools/quick/exstress.sh "$name"); r=$?; echo "$o" | grep -E '^[0-9]+ |GRADE|^REJECTED|^the worst'; [ $r = 4 ] && { echo "the film's REJECTED: fix it and shoot it again, don't send it to anybody"; exit 6; }; exit 0
