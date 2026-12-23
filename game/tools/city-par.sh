#!/usr/bin/env bash
# Runs city acceptance checks in parallel JVMs, from a frozen copy of the compiled game, so the code can be edited and
# recompiled while they run (the JVMs read classes lazily: run straight from build/classes, a recompile mid-run pulled
# classes out from under them).
#
#   tools/city-par.sh shards [N]              the whole suite split N ways (default 3), balanced by the last full run's
#                                             build/logs/section-times.tsv - a fast screen; the serial full run
#                                             (./gradlew cityAcceptance) stays the record, order-dependent checks show there
#   tools/city-par.sh run name=checks ...     named subsets side by side, e.g.
#                                             tools/city-par.sh run qa=animQa heist=burglary ems=emsScenes,medicalResponse
#
# From game/. Compiles once with Gradle; no Gradle runs while the checks do. Each JVM writes build/logs/<name>.log and its
# shots to build/city-shots-<name>. Extra env (CITY_DRAW, CITY_CHAOS_ROUNDS, ...) passes through to every JVM.
# Time: each JVM stops starting sections after CITY_BUDGET seconds (default 270, a 5-minute stress run) and prints a "continue with:" line
# naming what's left; CITY_QUICK=1 shortens the long soaks.
# Host safety (four at once nearly took the PC down, 2026-12-17: docs/testing.md): ONE JVM at a time, below-normal
# priority, vsync on, half the cores, and nothing starts under MIN_FREE_MB of free RAM. MAX_JVM=2 is the ceiling and has
# to be asked for. Ctrl+C or a stop takes the JVMs down too.
set -u
cd "$(dirname "$0")/.."
mode=${1:-shards}; shift || true
. tools/one-game.sh; one_game; trap free_game EXIT; trap 'free_game; exit 130' INT TERM
./gradlew cityLauncher --offline -q || exit 1
mapfile -t L < build/city-launch.txt
JAVA="${L[0]}"; read -r -a JVM <<< "${L[1]}"; CP="${L[2]}"

# the snapshot: the game's own classes and resources copied once for this launch and the engine jar
snap="build/snap/$(date +%s)-$$"
mkdir -p "$snap"
cp -r build/classes/java/main "$snap/classes"
cp -r build/resources/main "$snap/resources"
CP="$(SNAP="$snap" CP="$CP" python -c '
import os, re
cp, snap = os.environ["CP"], os.path.abspath(os.environ["SNAP"])
out = []
for part in re.split(r";", cp):
    norm = part.replace("\\", "/")
    if norm.endswith("build/classes/java/main"): part = os.path.join(snap, "classes")
    elif norm.endswith("build/resources/main"): part = os.path.join(snap, "resources")
    elif norm.endswith(".jar") and "/Astratto/build/libs/" in norm:
        import shutil
        part = shutil.copy2(part, snap)
    out.append(part)
print(";".join(out))')"
case "$CP" in *snap*) ;; *) echo "could not point the classpath at the snapshot: $CP" >&2; exit 1 ;; esac

specs=()
if [ "$mode" = shards ]; then
  N=${1:-3}
  for k in $(seq 1 "$N"); do specs+=("shard$k=@$k/$N"); done
else
  specs=("$@")
fi
mkdir -p build/logs
jobs_max=${MAX_JVM:-1}; [ "$jobs_max" -gt 2 ] && { echo "MAX_JVM capped at 2: more than that nearly killed the host"; jobs_max=2; }
cores=$(( $(nproc) / 2 )); [ "$cores" -lt 2 ] && cores=2
running() { local n=0 p; for p in "${pids[@]}"; do kill -0 "$p" 2>/dev/null && n=$((n+1)); done; echo $n; }
free_mb() { awk '/MemFree/ {print int($2/1024)}' /proc/meminfo; }
# the watchdog: load written down every five seconds, and the run killed before the host runs out of memory
LOAD="build/logs/host-load.log"
watch_host() {
  while sleep 5; do
    f=$(free_mb)
    echo "$(date +%T) ram_free_mb=$f gpu=$(nvidia-smi --query-gpu=utilization.gpu,memory.used,temperature.gpu --format=csv,noheader,nounits 2>/dev/null | tr -d ' ')" >> "$LOAD"
    if [ "$f" -lt "${KILL_FREE_MB:-2500}" ]; then echo "host down to $f MB free: stopping the run" | tee -a "$LOAD"; kill "$@" 2>/dev/null; fi
  done
}
trap '[ -n "${watcher:-}" ] && kill $watcher 2>/dev/null; free_game' EXIT
trap 'kill $(jobs -rp) 2>/dev/null; rm -rf "$snap"; free_game; exit 130' INT TERM
start=$(date +%s)
pids=()
for spec in "${specs[@]}"; do
  name="${spec%%=*}"; what="${spec#*=}"
  mkdir -p "build/city-shots-$name"
  if [ "${what:0:1}" = "@" ]; then env_kv=(CITY_SHARD="${what:1}"); else env_kv=(CITY_ONLY="$what"); fi
  while [ "$(running)" -ge "$jobs_max" ]; do sleep 2; done
  free=$(free_mb)
  if [ "$free" -lt "${MIN_FREE_MB:-5000}" ]; then echo "not starting $name: only $free MB of RAM free"; break; fi
  # hard stop: a JVM past its budget plus a minute's grace is killed (the run's own CITY_BUDGET stops it cleanly first)
  # (the engine only looks at whether NOVSYNC exists, so "0" still turns vsync off: leave the damn thing unset)
  [ -n "${CITY_NOVSYNC:-}" ] && env_kv+=(ASTRATTO_NOVSYNC=1)
  env -u ASTRATTO_NOVSYNC "${env_kv[@]}" ASTRATTO_JAVA_FALLBACK=0 \
    nice -n 10 timeout "$(( ${CITY_BUDGET:-270} + 60 ))" "$JAVA" "${JVM[@]}" -XX:ActiveProcessorCount=$cores -cp "$CP" rpg.Main --city --hidden --shots "$(pwd)/build/city-shots-$name" > "build/logs/$name.log" 2>&1 &
  pids+=($!)
  [ -n "${watcher:-}" ] && kill $watcher 2>/dev/null
  echo "== $(date '+%F %T') $name=$what" >> "$LOAD"; watch_host "${pids[@]}" & watcher=$!
  [ "$jobs_max" -gt 1 ] && [ ${#pids[@]} -lt ${#specs[@]} ] && sleep 15   # staggered: the world builds are the memory peak
done
fail=0
for p in "${pids[@]}"; do wait "$p" || fail=1; done
rm -rf "$snap"
echo "done in $(( $(date +%s) - start )) s"
for spec in "${specs[@]}"; do
  name="${spec%%=*}"
  echo "-- $name: $(grep 'checks passed' "build/logs/$name.log" || echo 'no result (crashed? see the log)')"
  grep '^  \[FAIL\]' "build/logs/$name.log" | cut -c1-240
  grep '^rerun the failed sections\|^budget of' "build/logs/$name.log"
done
exit $fail
