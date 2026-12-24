#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build
if [[ -n "${COMPILER_DIR:-}" ]]; then
    std="$COMPILER_DIR/kotlin-stdlib.jar"
    compiler=(java -cp "$COMPILER_DIR/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler)
else
    std="${KOTLIN_HOME:?Set KOTLIN_HOME to kotlinc directory}/lib/kotlin-stdlib.jar"
    compiler=("$KOTLIN_HOME/bin/kotlinc")
fi
"${compiler[@]}" -no-stdlib -no-reflect -classpath "$std" -jvm-target 1.8 \
  src/Deep.kt src/Result.kt src/Flow.kt src/Restart.kt src/RootTest.kt src/SessionLog.kt tests/Results.kt -d build/tests.jar
java -cp "build/tests.jar:$std" org.questtools.rootcleanup.ResultsKt
python3 tests/check.py "${1:-build/RootCleanup-test.apk}"
