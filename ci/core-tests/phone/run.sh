#!/bin/bash
# Bamboo's own plan, sleep, alarm, study and check-in code on a pretended phone. A whole day passes in a moment.
# Needs only Java and the Gradle of this project: the Kotlin compiler lies inside Gradle's own folder.
#   ci/core-tests/phone/run.sh            all tests; known open bugs are listed but do not fail the run
#   KNOWN=strict ci/core-tests/phone/run.sh   known open bugs fail the run too
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="${BAMBOO_ROOT:-$(cd "$HERE/../../.." && pwd)}"
OUT="${OUT:-$ROOT/build/core-tests/phone}"
MAIN="$ROOT/bamboo/src/main/java/com/riziuzi/bamboo"
LIB="${GRADLE_LIB:-}"
if [ -z "$LIB" ]; then
  for d in "${GRADLE_USER_HOME:-$HOME/.gradle}"/wrapper/dists/gradle-*/*/gradle-*/lib /opt/gradle*/lib; do [ -d "$d" ] && ls "$d"/kotlin-compiler-embeddable-*.jar >/dev/null 2>&1 && LIB="$d" && break; done
fi
[ -n "$LIB" ] || { echo "No Gradle found. Run ./gradlew --version once."; exit 2; }
rm -rf "$OUT/src" "$OUT/report"; mkdir -p "$OUT/src" "$OUT/report"; [ -n "${OUT##$ROOT/build/*}" ] || echo "*" > "$OUT/.gitignore"  # never committed
unset JAVA_TOOL_OPTIONS
# 1. A copy of the app's code whose clock is the pretended one. Nothing else in it is changed.
while read -r f; do
  [ -n "$f" ] && [ "${f#\#}" = "$f" ] || continue
  mkdir -p "$OUT/src/$(dirname "$f")"
  sed -E -e 's/System\.currentTimeMillis\(\)/fake.Clock.now()/g' \
    -e 's/(java\.time\.)?LocalDate\.now\(/fake.Clock.date(/g' -e 's/(java\.time\.)?LocalDateTime\.now\(/fake.Clock.dateTime(/g' -e 's/(java\.time\.)?LocalTime\.now\(/fake.Clock.time(/g' \
    -e 's/(java\.time\.)?ZonedDateTime\.now\(/fake.Clock.zoned(/g' -e 's/(java\.time\.)?Instant\.now\(\)/fake.Clock.instant()/g' \
    -e 's/\b(kotlinx\.coroutines\.)?Dispatchers\.(Default|IO|Main)(\.immediate)?/fake.PhoneDispatcher/g' -e 's/(import android\.app\.NotificationManager)\.INTER/\1.Companion.INTER/' -e 's/\b(kotlinx\.coroutines\.)?MainScope\(\)/kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + fake.PhoneDispatcher)/g' \
    "$MAIN/$f" > "$OUT/src/$f"
done < "$HERE/files.txt"
# The numbers of pictures, sounds and pages that Android's own build would give.
{ echo "package com.riziuzi.bamboo"; echo "object R {"; for k in raw drawable id layout bool string array; do echo "  object $k {"; { grep -rhoE "\\bR\\.$k\\.[a-z_0-9]+" "$OUT/src" || true; } | sort -u | awk -F. '{print "    const val " $3 " = " NR}'; echo "  }"; done; echo "}"; } > "$OUT/src/R.kt"
CP="$(ls "$LIB"/kotlin-stdlib-[0-9]*.jar "$LIB"/kotlinx-coroutines-core-jvm-*.jar "$LIB"/junit-4*.jar "$LIB"/hamcrest-core-*.jar 2>/dev/null | tr '\n' ':' || true)"
KC="$(ls "$LIB"/kotlin-*.jar "$LIB"/kotlinx-coroutines-core-jvm-*.jar "$LIB"/trove4j-*.jar "$LIB"/annotations-*.jar 2>/dev/null | tr '\n' ':' || true)"
J="java -Xmx2g -cp $KC org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 17 -Xskip-metadata-version-check -opt-in=kotlinx.coroutines.InternalCoroutinesApi -opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi -module-name bamboo"
# The app is compiled again only when something in it changed; the cases are always compiled.
STAMP="$(cat $(find "$OUT/src" "$HERE/fake" "$HERE/stub" -name '*.kt' | sort) | sha1sum)"
if [ "$(cat "$OUT/stamp" 2>/dev/null)" != "$STAMP" ]; then
  rm -rf "$OUT/app" "$OUT/stamp"; mkdir -p "$OUT/app"
  echo "Compiling $(find "$OUT/src" -name '*.kt' | wc -l) files of the app"
  $J -cp "$CP" -d "$OUT/app" "$OUT/src" "$HERE/fake" "$HERE/stub"
  echo "$STAMP" > "$OUT/stamp"
fi
rm -rf "$OUT/tests"; mkdir -p "$OUT/tests"
$J -Xfriend-paths="$OUT/app" -cp "$OUT/app:$CP" -d "$OUT/tests" "$HERE/tests"
# How the page tests start the same phone as the other half of the pages.
printf '%s\n' "$OUT/tests:$OUT/app:$CP" > "$OUT/classpath"
[ "${BUILD_ONLY:-}" = 1 ] && exit 0
java -Xmx1g -Duser.timezone=Asia/Kolkata -cp "$OUT/tests:$OUT/app:$CP" tests.RunKt "$OUT/report" "${KNOWN:-list}" "$HERE/../known-open.txt" "${ONLY:-}"
