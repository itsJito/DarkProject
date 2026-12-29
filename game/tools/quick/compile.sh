#!/usr/bin/env bash
# RenderCommands, AstrattoNative and script are in here because the engine jar is older than they are. Out again once the jar is new.
# Compiles what changed since last time into build/tmp/jc. Add "all" for a full compile. Not while Gradle is compiling.
cd "$(dirname "$0")/../.."
# Hoodie: one compile at a time, or two people swap each other's stamps. Whoever's caller already holds the game's compile lock isn't held up by this one
C=build/snap/javac.lock; mkdir -p build/snap; for i in $(seq 120); do mkdir $C 2>/dev/null && { echo $$ > $C/pid; break; }; o=$(cat $C/pid 2>/dev/null); [ -n "$o" ] && ! kill -0 "$o" 2>/dev/null && rm -rf $C; sleep 1; done
[ "$(cat $C/pid 2>/dev/null)" = $$ ] || { echo "somebody's been compiling for two minutes, not starting"; exit 5; }; trap 'rm -rf build/snap/javac.lock' EXIT
[ "$1" = all ] && rm -rf build/tmp/jc
# the missions first, they don't need the game to be right. KMPYLR says what's wrong and where
bash tools/quick/skript.sh hold || exit 1
missions() { local R=src/main/resources/data f; for f in commands.json lines.json main.ask; do [ -f $R/$f.new ] && mv $R/$f.new $R/$f; done; true; }
# the engine's in the jar too, but that one's from before SERVELLO. Whatever's next to the classes gets found first
engine() { local E=../Astratto/native/bin/windows-x64/astratto.dll T=build/tmp/jc/astratto/natives/windows-x64; [ -d build/tmp/jc ] && ! cmp -s $E $T/astratto.dll && { mkdir -p $T; cp $E $T/astratto.dll && echo "engine copied"; }; true; }; trap 'engine; rm -rf build/snap/javac.lock' EXIT
if [ ! -d build/tmp/jc ]; then
  mapfile -t L < build/city-launch.txt; mkdir -p build/tmp/jc; find src/main/java ../Astratto/java/src/main/java -name "*.java" > build/tmp/jc.txt; touch build/tmp/jc.next
  o=$("$(dirname "$(cygpath -u "${L[0]//\"/}")")/javac" -proc:none -nowarn -encoding UTF-8 -d build/tmp/jc -cp "${L[2]//\"/}" @build/tmp/jc.txt 2>&1 | grep -A3 "error"); [ -n "$o" ] && { echo "$o" | head -40; exit 1; }
  mv build/tmp/jc.next build/tmp/jc/.stamp; missions; echo "compiled everything"; exit 0
fi
cd "$(dirname "$0")/../.." 2>/dev/null; true; mapfile -t L < build/city-launch.txt; D=build/tmp/jc
[ -f $D/.stamp ] || touch -d "$(stat -c %y $D/rpg/render/Rig.class)" $D/.stamp
mapfile -t F < <(find src/main/java ../Astratto/java/src/main/java -name '*.java' -newer $D/.stamp); [ ${#F[@]} = 0 ] && { missions; echo "nothing changed"; exit 0; }
touch $D/.next; o=$("$(dirname "$(cygpath -u "${L[0]//\"/}")")/javac" -proc:none -nowarn -encoding UTF-8 -d $D -cp "$(cygpath -w $PWD/$D);${L[2]//\"/}" "${F[@]}" 2>&1 | grep -A3 "error"); [ -n "$o" ] && { echo "$o" | head -40; exit 1; }
mv $D/.next $D/.stamp; missions; echo "compiled ${#F[@]}: ${F[*]##*/}"
