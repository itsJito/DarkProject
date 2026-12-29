# Two games at the most (Howard, 29 December), and back to one by itself the moment the PC struggles: build/snap/slots says 1 or 2.
# The second slot is only for city.sh runs that set SHARE=1. Speed tests and everything else get the PC to themselves.
# Source it from game/, then: one_game; done with it: free_game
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
slots() { local n=1; { read -r n < build/snap/slots; } 2>/dev/null; [ "$n" = 2 ] && echo 2 || echo 1; }
one_slot() { echo 1 > build/snap/slots; echo "$(date +%H:%M:%S) back to one game: $*" | tee -a build/logs/slots.log; }
free_mb() { awk '/MemFree/ {print int($2/1024)}' /proc/meminfo; }
card_mb() { nvidia-smi --query-gpu=memory.free --format=csv,noheader,nounits 2>/dev/null | head -1 | tr -d '\r ' || echo 9999; }
dead_lock() { local o=""; { read -r o < "$1/pid"; } 2>/dev/null; if [ -n "$o" ] && ! kill -0 "$o" 2>/dev/null && mv "$1" "build/snap/dead$$" 2>/dev/null; then rm -rf "build/snap/dead$$"; fi; }
# first slot: free, and nobody in the second if we want to be alone. Second: the one in the first doesn't mind, and there's room for another
take() {
  LOCK=build/snap/lock
  if [ -n "$SHARE" ] || [ ! -d build/snap/lock2 ]; then mkdir $LOCK 2>/dev/null && return 0; fi
  [ -n "$SHARE" ] && [ "$(slots)" = 2 ] && [ -e build/snap/lock/shares ] && [ ! -d build/snap/lock2 ] || return 1
  # it's just started and hasn't taken its memory yet: give it a minute
  [ $(( $(date +%s) - $(stat -c %Y build/snap/lock/shares 2>/dev/null || date +%s) )) -ge 45 ] && [ "$(free_mb)" -ge 4300 ] && [ "$(card_mb)" -ge 1200 ] || return 1
  LOCK=build/snap/lock2; mkdir $LOCK 2>/dev/null
}
one_game() {
  mkdir -p build/snap/queue
  # FIRST=1 goes to the front of the line. For what the producers are waiting on, ask Hoodie before you use it
  local t="build/snap/queue/${FIRST:+0}$(date +%s%N)-$$"; echo "${name:-?}" > "$t"
  until front "$t" && take; do
    # Hoodie: this used to start half a dozen programs a second for everybody in the line, and it was our own speed tests that paid for it
    local w="" s=3; LOOKS=$(( ${LOOKS:-0} + 1 )); { read -r w < build/snap/lock/name; } 2>/dev/null; case "$w" in lag*) s=12;; esac
    # left behind by a run that died: moved aside first, so two waiters can't both clear it
    dead_lock build/snap/lock; dead_lock build/snap/lock2
    echo "${name:-?}" > "$t"
    sleep $s
  done
  echo $$ > $LOCK/pid; echo "${name:-?}" > $LOCK/name; [ -n "$SHARE" ] && touch $LOCK/shares; rm -f "$t"
}
# moved aside in one go, then binned: a half-deleted lock (somebody reading a file in it) has no owner and jams everybody
free_game() { local l=${LOCK:-build/snap/lock}; [ "$(cat $l/pid 2>/dev/null)" = "$$" ] || return 0; for _ in 1 2 3 4 5; do mv $l "build/snap/dead$$" 2>/dev/null && { rm -rf "build/snap/dead$$" 2>/dev/null; return 0; }; sleep 1; done; rm -f $l/name; rm -rf $l; }
