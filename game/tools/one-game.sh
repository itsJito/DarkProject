# One game at a time, whoever's asking: the PC can't take two. Source it from game/, then: one_game; done with it: free_game
# First come, first served: a ticket each, kept fresh while its owner waits. tools/quick/queue.sh shows the line
front() {   # is this ticket next? Dead or forgotten ones ahead of it get binned
  local x now; printf -v now '%(%s)T' -1
  for x in build/snap/queue/*; do
    [ "$x" = "$1" ] && return 0
    [ -e "$x" ] || continue
    # asking a file its age starts a program, so only the odd look does it
    if ! kill -0 "${x##*-}" 2>/dev/null || { [ $(( ${LOOKS:-0} % 8 )) = 0 ] && [ $(( now - $(stat -c %Y "$x" 2>/dev/null || echo "$now") )) -gt 60 ]; }; then rm -f "$x"; continue; fi
    return 1
  done
  return 0
}
one_game() {
  mkdir -p build/snap/queue
  local t="build/snap/queue/$(date +%s%N)-$$"; echo "${name:-?}" > "$t"
  until front "$t" && mkdir build/snap/lock 2>/dev/null; do
    # Hoodie: this used to start half a dozen programs a second for everybody in the line, and it was our own speed tests that paid for it
    local o="" w="" s=3; LOOKS=$(( ${LOOKS:-0} + 1 )); { read -r o < build/snap/lock/pid; read -r w < build/snap/lock/name; } 2>/dev/null
    case "$w" in lag*) s=12;; esac
    # left behind by a run that died: moved aside first, so two waiters can't both clear it
    if [ -n "$o" ] && ! kill -0 "$o" 2>/dev/null && mv build/snap/lock "build/snap/dead$$" 2>/dev/null; then rm -rf "build/snap/dead$$"; fi
    echo "${name:-?}" > "$t"
    sleep $s
  done
  echo $$ > build/snap/lock/pid; echo "${name:-?}" > build/snap/lock/name; rm -f "$t"
}
# moved aside in one go, then binned: a half-deleted lock (somebody reading a file in it) has no owner and jams everybody
free_game() { [ "$(cat build/snap/lock/pid 2>/dev/null)" = "$$" ] || return 0; for _ in 1 2 3 4 5; do mv build/snap/lock "build/snap/dead$$" 2>/dev/null && { rm -rf "build/snap/dead$$" 2>/dev/null; return 0; }; sleep 1; done; rm -f build/snap/lock/name; rm -rf build/snap/lock; }
