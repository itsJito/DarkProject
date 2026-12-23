#!/usr/bin/env bash
# Join North's FIFO in the same MSYS process namespace. The parent owns the
# ticket for the whole child lifetime, never a Windows PID in the Bash queue.
set -u
cd "$(dirname "$0")/../../game" || exit 2
name="PARADISO-${1:?provide a pass name}"
shift
. tools/one-game.sh || exit 2
one_game || exit 3
compile=0
release() {
  if [ "$compile" = 1 ]; then rmdir build/snap/compile.lock; fi
  free_game
}
trap release EXIT
trap 'exit 130' INT TERM
if [ "${1:-}" = --compile ]; then
  shift
  for ((i=0; i<180; i++)); do
    if mkdir build/snap/compile.lock 2>/dev/null; then compile=1; break; fi
    sleep 1
  done
  if [ "$compile" = 0 ]; then echo "Compile busy for three minutes" >&2; exit 5; fi
fi
export PARADISO_QUEUE="$$"
"$@"
