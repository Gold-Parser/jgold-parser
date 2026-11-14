#!/usr/bin/env bash
# Compiles and tests the project with plain javac (Maven is the primary build: see pom.xml / README).
#   ./build.sh          compile + run tests
#   ./build.sh run      compile + tests + demo
# The Pebble generator needs the Pebble jars. They are found through Maven (dependency:build-classpath) or, without
# Maven, from the colon-separated PEBBLE_CLASSPATH environment variable.
set -euo pipefail
cd "$(dirname "$0")"
if command -v javac >/dev/null 2>&1; then JAVAC=(javac --release 21); else JAVAC=(java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21); fi
rm -rf target && mkdir -p target/classes target/test-classes
if [ -n "${PEBBLE_CLASSPATH:-}" ]; then
  DEPS="$PEBBLE_CLASSPATH"
elif command -v mvn >/dev/null 2>&1; then
  mvn -q -B dependency:build-classpath -Dmdep.outputFile=target/classpath.txt >/dev/null
  DEPS="$(cat target/classpath.txt)"
else
  echo "Pebble jars not found: install Maven or set PEBBLE_CLASSPATH" >&2; exit 1
fi
"${JAVAC[@]}" -Xlint:all -cp "$DEPS" -d target/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/* target/classes/
"${JAVAC[@]}" -cp "target/classes:$DEPS" -d target/test-classes $(find src/test/java -name '*.java')
java -cp "target/classes:target/test-classes:$DEPS" com.goldparser.TestRunner
if [ "${1:-}" = "run" ]; then java -cp "target/classes:$DEPS" com.goldparser.demo.Main; fi
