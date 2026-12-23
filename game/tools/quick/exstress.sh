#!/usr/bin/env bash
# EXSTRESS: go through a film. exstress.sh RUN = takes, marks and what looks broken. exstress.sh RUN TAKE FROM TO [EVERY] = strips in build/watch
# One core, on purpose: reviewing a film while somebody else's run was loading starved it until it timed out (ck1)
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt
"$(cygpath -u "${L[0]//\"/}")" -Xmx400m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -cp "build/tmp/jc;${L[2]//\"/}" astratto.exstress.Review "build/reels/$1.reel" "${@:2}"
