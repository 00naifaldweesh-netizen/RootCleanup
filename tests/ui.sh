#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
PLATFORM="${PLATFORM:-${ANDROID_HOME:?Set ANDROID_HOME}/platforms/android-35/android.jar}"
python3 tests/ui-deps.py
if [[ -n "${COMPILER_DIR:-}" ]]; then
    std="$COMPILER_DIR/kotlin-stdlib.jar"
    compiler=(java -cp "$COMPILER_DIR/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler)
else
    std="${KOTLIN_HOME:?Set KOTLIN_HOME}/lib/kotlin-stdlib.jar"
    compiler=("$KOTLIN_HOME/bin/kotlinc")
fi
mkdir -p build/ui/classes
"${compiler[@]}" -no-stdlib -no-reflect -classpath "$PLATFORM:$std" -jvm-target 1.8 src/*.kt -d build/ui/app.jar
cp_ui="build/ui/classes:build/ui/app.jar:$(printf "%s:" build/ui/deps/*.jar)$std:build/ui/sdk/android-all-instrumented-14-robolectric-10818077-i7.jar"
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -classpath "$cp_ui" -d build/ui/classes tests/QuestFlowTest.java
java -Drobolectric.offline=true -Drobolectric.dependency.dir="$PWD/build/ui/sdk" -cp "$cp_ui" org.junit.runner.JUnitCore org.questtools.rootcleanup.QuestFlowTest
