#!/usr/bin/env bash
# test.sh Class1,Class2 : runs unit tests with the edited classes, no Gradle
cd "$(dirname "$0")/../.."; mapfile -t L < build/city-launch.txt
B="$(dirname "$(cygpath -u "${L[0]//\"/}")")"; S="$(cygpath -m "$PWD/build/tmp/quick")"
J=""; for d in org.junit.jupiter org.junit.platform org.opentest4j org.apiguardian; do for f in $(find ~/.gradle/caches/modules-2/files-2.1/$d -name '*.jar' ! -name '*sources*'); do J="$J;$(cygpath -w $f)"; done; done
# David: the data comes from the source now, a test was readin' last week's copy
CP="$(cygpath -w "$PWD/build/tmp/jc");$(cygpath -w "$PWD/src/main/resources");${L[2]//\"/}$J"; mkdir -p $S/tcls; F=(); A=(); for c in ${1//,/ }; do f=$(find src/test/java -name "$c.java"); F+=("$f"); n=${f#src/test/java/}; n=${n%.java}; A+=("${n//\//.}"); done
"$B/javac" -proc:none -nowarn -encoding UTF-8 -d $S/tcls -cp "$CP" tools/quick/src/UT.java "${F[@]}" 2>&1 | grep -A3 error
"$B/java" -Xmx768m -Djava.awt.headless=true -cp "$S/tcls;$CP" UT "${A[@]}" 2>&1 | tail -${2:-30}
