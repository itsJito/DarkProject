#!/usr/bin/env bash
# usage: poses.sh "hold:pistol,fire:pistol"   (compiles the edited rig files only, against the last full compile)
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt
B="$(dirname "$(cygpath -u "${L[0]//\"/}")")"; S="$(cygpath -m "$PWD/build/tmp/quick")"
CP="$(cygpath -w "$PWD/build/tmp/jc");${L[2]//\"/}"; mkdir -p $S/cls $S/out
"$B/javac" -proc:none -nowarn -encoding UTF-8 -d $S/cls -cp "$CP" tools/quick/src/rpg/render/PoseStudio.java src/main/java/rpg/render/{Rig,GunHolds}.java src/main/java/rpg/actor/Actor.java 2>&1 | grep -A3 error
"$B/java" -Xmx512m -Djava.awt.headless=true -cp "$S/cls;$CP" rpg.render.PoseStudio $S/out "$1" 2>&1 | head -20
