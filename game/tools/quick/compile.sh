#!/usr/bin/env bash
# RenderCommands is in here because the engine jar is older than South's weather command. Out again once the jar is new.
# Compiles what changed since last time into build/tmp/jc. Add "all" for a full compile. Not while Gradle is compiling.
cd "$(dirname "$0")/../.."
[ "$1" = all ] && rm -rf build/tmp/jc
if [ ! -d build/tmp/jc ]; then
  mapfile -t L < build/city-launch.txt; mkdir -p build/tmp/jc; find src/main/java ../Astratto/java/src/main/java/astratto/skaletech ../Astratto/java/src/main/java/astratto/terrain ../Astratto/java/src/main/java/astratto/exstress ../Astratto/java/src/main/java/astratto/cam ../Astratto/java/src/main/java/astratto/bridge/RenderCommands.java ../Astratto/java/src/main/java/astratto/render/Shaders.java -name "*.java" > build/tmp/jc.txt; touch build/tmp/jc.next
  o=$("$(dirname "$(cygpath -u "${L[0]//\"/}")")/javac" -proc:none -nowarn -encoding UTF-8 -d build/tmp/jc -cp "${L[2]//\"/}" @build/tmp/jc.txt 2>&1 | grep -A3 "error"); [ -n "$o" ] && { echo "$o" | head -40; exit 1; }
  mv build/tmp/jc.next build/tmp/jc/.stamp; echo "compiled everything"; exit 0
fi
cd "$(dirname "$0")/../.." 2>/dev/null; true; mapfile -t L < build/city-launch.txt; D=build/tmp/jc
[ -f $D/.stamp ] || touch -d "$(stat -c %y $D/rpg/render/Rig.class)" $D/.stamp
mapfile -t F < <(find src/main/java ../Astratto/java/src/main/java/astratto/skaletech ../Astratto/java/src/main/java/astratto/terrain ../Astratto/java/src/main/java/astratto/exstress ../Astratto/java/src/main/java/astratto/cam ../Astratto/java/src/main/java/astratto/bridge/RenderCommands.java ../Astratto/java/src/main/java/astratto/render/Shaders.java -name '*.java' -newer $D/.stamp); [ ${#F[@]} = 0 ] && { echo "nothing changed"; exit 0; }
touch $D/.next; o=$("$(dirname "$(cygpath -u "${L[0]//\"/}")")/javac" -proc:none -nowarn -encoding UTF-8 -d $D -cp "$(cygpath -w $PWD/$D);${L[2]//\"/}" "${F[@]}" 2>&1 | grep -A3 "error"); [ -n "$o" ] && { echo "$o" | head -40; exit 1; }
mv $D/.next $D/.stamp; echo "compiled ${#F[@]}: ${F[*]##*/}"
