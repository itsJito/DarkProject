#!/usr/bin/env bash
# AstrattoSkript to main.ask, only when something changed: everything in src/main/missions, main.skript first
#   skript.sh            ours, live straight away       skript.sh hold       leaves it for compile.sh to hand over
#   skript.sh examples   John's six examples, for CITY_ONLY=storyExamples. The game itself never sees those
cd "$(dirname "$0")/../.."; M=src/main/missions; R=src/main/resources/data; K=../Astratto/tools/askript
if [ "$1" = examples ]; then
  T=$K/tests/example; mkdir -p build/tmp/askript; exec python $K/kmpylr.py $T "../Asset Queue"/AstrattoSkriptExample*.txt -o build/tmp/askript/examples.ask --commands $M/commands.json --commands $T/more.json --text $T/text
fi
[ -f $R/main.ask ] && [ -f $R/lines.json ] && [ -z "$(find $M $K/kmpylr.py $K/opcodes.json -newer $R/main.ask -type f | head -1)" ] && exit 0
python $K/kmpylr.py $M -o $R/main.ask.new --commands $M/commands.json --text $M/text --lines $R/lines.json.new --strict || { rm -f $R/main.ask.new $R/lines.json.new; exit 1; }
cp $M/commands.json $R/commands.json.new
# Hoodie: "hold" leaves them there and compile.sh hands them over once the game compiles too. I put a new command in before the code for it and five runs died
[ "$1" = hold ] || { mv $R/commands.json.new $R/commands.json; mv $R/lines.json.new $R/lines.json; mv $R/main.ask.new $R/main.ask; }; echo "missions compiled"
