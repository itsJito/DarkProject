#!/usr/bin/env bash
# usage: fight.sh "jab:1.15,overhand:1.3:guard"   (move : how far apart : guard up. Strips land in build/tmp/quick/out)
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt
B="$(dirname "$(cygpath -u "${L[0]//\"/}")")"; S="$(cygpath -m "$PWD/build/tmp/quick")"
CP="$(cygpath -w "$PWD/build/tmp/jc");${L[2]//\"/}"; mkdir -p $S/fight $S/out
"$B/javac" -proc:none -nowarn -encoding UTF-8 -d $S/fight -cp "$CP" tools/quick/src/dark/melee/Spar.java tools/quick/src/rpg/render/FightStudio.java src/main/java/dark/melee/*.java src/main/java/rpg/render/Rig.java src/main/java/rpg/actor/Actor.java 2>&1 | grep -A3 error
"$B/java" -Xmx512m -Djava.awt.headless=true -cp "$S/fight;$CP" rpg.render.FightStudio $S/out "$1" 2>&1 | head -30
