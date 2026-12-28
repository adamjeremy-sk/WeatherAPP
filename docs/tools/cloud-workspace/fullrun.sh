#!/bin/bash
# whole suite in two parts, then release build and formatting
cd /home/claude/weatherapp; L=/home/claude/out/logs/full; R=app/build/test-results/testDebugUnitTest; rm -rf $L /home/claude/out/full-results; mkdir -p $L /home/claude/out/full-results; unset RECORDED SHOTS_DIR TEST_CLOCK_SHIFT TEST_TZ
P=com.weatherapp.libre; A=(); B=()
for d in app/src/test/java/com/weatherapp/libre/*/; do A+=(--tests "$P.$(basename $d).*"); done
for f in $(grep -lE "@Test" app/src/test/java/com/weatherapp/libre/*.kt); do for c in $(grep -oP "^(internal )?class \K\w+" $f); do grep -qE "class $c\b.*Test|class \w*Test" <<< "class $c" && B+=(--tests "$P.$c"); done; done
echo "${#A[@]} ${#B[@]}" > $L/filters
/home/claude/gwclean :app:testDebugUnitTest "${A[@]}" --continue > $L/a.txt 2>&1; echo "exit=$?" >> $L/a.txt; cp $R/*.xml /home/claude/out/full-results/
/home/claude/gwclean :app:testDebugUnitTest "${B[@]}" --continue > $L/b.txt 2>&1; echo "exit=$?" >> $L/b.txt; cp $R/*.xml /home/claude/out/full-results/
/home/claude/gwclean :theme-engine:testDebugUnitTest :app:assembleRelease spotlessCheck > $L/c.txt 2>&1; echo "exit=$?" >> $L/c.txt; echo done > $L/done
