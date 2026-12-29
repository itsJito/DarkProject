#!/usr/bin/env bash
# Who has the game, who's waiting, who's compiling
cd "$(dirname "$0")/../.."; now=$(date +%s)
[ -d build/snap/lock ] && echo "playing: $(cat build/snap/lock/name 2>/dev/null || echo '?') for $(( now - $(stat -c %Y build/snap/lock) )) s" || echo "playing: nobody"
[ -d build/snap/lock2 ] && echo "playing too: $(cat build/snap/lock2/name 2>/dev/null) for $(( now - $(stat -c %Y build/snap/lock2) )) s"
echo "games at once: $(cat build/snap/slots 2>/dev/null || echo 1), $(awk '/MemFree/ {print int($2/1024)}' /proc/meminfo) MB free"; tail -1 build/logs/slots.log 2>/dev/null
for x in build/snap/queue/*; do [ -e "$x" ] || continue; kill -0 "${x##*-}" 2>/dev/null && echo "waiting: $(cat "$x")" || echo "stopped: $(cat "$x") (skips itself)"; done
[ -d build/snap/compile.lock ] && echo "compiling: for $(( now - $(stat -c %Y build/snap/compile.lock) )) s"; true
