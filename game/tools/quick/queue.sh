#!/usr/bin/env bash
# Who has the game, who's waiting, who's compiling
cd "$(dirname "$0")/../.."; now=$(date +%s)
[ -d build/snap/lock ] && echo "playing: $(cat build/snap/lock/name 2>/dev/null || echo '?') for $(( now - $(stat -c %Y build/snap/lock) )) s" || echo "playing: nobody"
for x in build/snap/queue/*; do [ -e "$x" ] || continue; kill -0 "${x##*-}" 2>/dev/null && echo "waiting: $(cat "$x")" || echo "stopped: $(cat "$x") (skips itself)"; done
[ -d build/snap/compile.lock ] && echo "compiling: for $(( now - $(stat -c %Y build/snap/compile.lock) )) s"; true
