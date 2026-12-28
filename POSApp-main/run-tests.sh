#!/usr/bin/env sh
# Compile the app and its JUnit tests, then run every test.
# Usage: ./run-tests.sh            (from this directory)
set -e
cd "$(dirname "$0")"

JUNIT=lib/test/junit-platform-console-standalone-1.11.4.jar
SQLITE=lib/sqlite-jdbc-3.49.1.0.jar
OUT=build/test-classes

rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -cp "$SQLITE:$JUNIT" -d "$OUT" src/*.java test/*.java
java --enable-native-access=ALL-UNNAMED -jar "$JUNIT" execute \
    --class-path "$OUT:$SQLITE" \
    --scan-class-path "$OUT" \
    --disable-banner \
    --details=tree
