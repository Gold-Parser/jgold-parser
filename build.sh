#!/usr/bin/env bash
# Compiles, tests and (optionally) runs the demo using only the JDK (17+).
#   ./build.sh          compile + run tests
#   ./build.sh run      compile + tests + demo
set -euo pipefail
cd "$(dirname "$0")"
# Compile at Java 17 language level so newer-only features cannot sneak in.
if command -v javac >/dev/null 2>&1; then JAVAC=(javac --release 17); else JAVAC=(java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17); fi
rm -rf target && mkdir -p target/classes target/test-classes
"${JAVAC[@]}" -Xlint:all -d target/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/* target/classes/
"${JAVAC[@]}" -cp target/classes -d target/test-classes $(find src/test/java -name '*.java')
java -cp target/classes:target/test-classes com.goldparser.TestRunner
if [ "${1:-}" = "run" ]; then java -cp target/classes com.goldparser.demo.Main; fi
