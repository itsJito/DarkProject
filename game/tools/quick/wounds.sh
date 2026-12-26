#!/usr/bin/env bash
# Adam: wounds.sh [out.png] (STUDIO=Stump for torn limbs) : holes and stains up close without the game. Compiles what draws them into its own folder.
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt
B="$(dirname "$(cygpath -u "${L[0]//\"/}")")"; S="$(cygpath -m "$PWD/build/tmp/wounds")"
CP="$(cygpath -w "$PWD/build/tmp/jc");${L[2]//\"/}"; mkdir -p $S
"$B/javac" -proc:none -nowarn -encoding UTF-8 -d $S -cp "$CP" tools/quick/src/rpg/render/{Wound,Stump}Studio.java src/main/java/rpg/render/{Wounds,Stump,Skin,CharModel}.java src/main/java/rpg/actor/{Blood,Injuries}.java 2>&1 | grep -A3 error
"$B/java" -Xmx512m -XX:ActiveProcessorCount=2 -Djava.awt.headless=true -cp "$S;$CP" "rpg.render.${STUDIO:-Wound}Studio" "$(cygpath -m "${1:-$PWD/build/tmp/quick/out/wounds.png}")" 2>&1 | head -20
