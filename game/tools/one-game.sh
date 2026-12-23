# One game at a time, whoever's asking: the PC can't take two. Source it from game/, then: one_game; done with it: free_game
# First come, first served: a ticket each, kept fresh while its owner waits. tools/quick/queue.sh shows the line
front() {   # is this ticket next? Dead or forgotten ones ahead of it get binned
  local x now; now=$(date +%s)
  for x in build/snap/queue/*; do
    [ "$x" = "$1" ] && return 0
    [ -e "$x" ] || continue
    if ! kill -0 "${x##*-}" 2>/dev/null || [ $(( now - $(stat -c %Y "$x" 2>/dev/null || echo "$now") )) -gt 60 ]; then rm -f "$x"; continue; fi
    return 1
  done
  return 0
}
one_game() {
  mkdir -p build/snap/queue
  local t="build/snap/queue/$(date +%s%N)-$$"; echo "${name:-?}" > "$t"
  until front "$t" && mkdir build/snap/lock 2>/dev/null; do
    local o; o=$(cat build/snap/lock/pid 2>/dev/null)
    # left behind by a run that died: moved aside first, so two waiters can't both clear it
    if [ -n "$o" ] && ! kill -0 "$o" 2>/dev/null && mv build/snap/lock "build/snap/dead$$" 2>/dev/null; then rm -rf "build/snap/dead$$"; fi
    [ -e "$t" ] && touch "$t" || echo "${name:-?}" > "$t"
    sleep 1
  done
  echo $$ > build/snap/lock/pid; echo "${name:-?}" > build/snap/lock/name; rm -f "$t"
}
free_game() { [ "$(cat build/snap/lock/pid 2>/dev/null)" = "$$" ] && rm -rf build/snap/lock; }
