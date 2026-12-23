#!/usr/bin/env bash
# usage: props.sh "bed:0,bed:1"   (run compile.sh first; picture lands in build/tmp/quick/out/props.png)
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt
B="$(dirname "$(cygpath -u "${L[0]//\"/}")")"; S="$(cygpath -m "$PWD/build/tmp/quick")"; CP="$(cygpath -w "$PWD/build/tmp/jc");${L[2]//\"/}"; mkdir -p $S/pcls $S/out
"$B/javac" -proc:none -nowarn -encoding UTF-8 -d $S/pcls -cp "$CP" tools/quick/src/rpg/render/PropStudio.java 2>&1 | grep -A3 error
"$B/java" -Xmx512m -Djava.awt.headless=true -cp "$S/pcls;$CP" rpg.render.PropStudio $S/out/props.png "$1" 2>&1 | head -20
