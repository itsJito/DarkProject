#!/usr/bin/env bash
# faces.sh [shapes,moods,beards,crowd]   heads on a sheet in build/watch, no game needed. Compiles the head files on the side, not into everybody's build
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt; B="$(dirname "$(cygpath -u "${L[0]//\"/}")")"; S=build/tmp/quick/faces; mkdir -p $S build/watch
CP="$(cygpath -w "$PWD/build/tmp/jc");${L[2]//\"/}"; R=src/main/java/rpg
"$B/javac" -proc:none -nowarn -encoding UTF-8 -d $S -cp "$CP" tools/quick/src/rpg/render/FaceStudio.java $R/render/{FaceShape,Faces,Skin,CharModel,Meshes,Gfx}.java $R/actor/Appearance.java 2>&1 | grep -A3 error && exit 1
"$B/java" -Xmx512m -Djava.awt.headless=true -cp "$S;$CP" rpg.render.FaceStudio build/watch "${1:-shapes,moods,beards,crowd}" 2>&1 | head -20
