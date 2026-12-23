#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
BT="${BT:-${ANDROID_HOME:-}/build-tools/35.0.0}"
PLATFORM="${PLATFORM:-${ANDROID_HOME:-}/platforms/android-35/android.jar}"
mkdir -p build
out=$(mktemp -d "$PWD/build/work.XXXXXX")
trap 'rm -rf "$out"' EXIT
if [[ -n "${COMPILER_DIR:-}" ]]; then
    std="$COMPILER_DIR/kotlin-stdlib.jar"
    compiler=(java -cp "$COMPILER_DIR/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler)
else
    std="${KOTLIN_HOME:?Set KOTLIN_HOME to kotlinc directory}/lib/kotlin-stdlib.jar"
    compiler=("$KOTLIN_HOME/bin/kotlinc")
fi
"${compiler[@]}" -no-stdlib -no-reflect -classpath "$PLATFORM:$std" -jvm-target 1.8 src/*.kt -d "$out/app.jar"
"$BT/aapt2" compile --dir res -o "$out/res.zip"
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml -o "$out/raw.apk" "$out/res.zip"
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output "$out" "$out/app.jar" "$std"
(cd "$out" && zip -q raw.apk classes*.dex)
"$BT/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
if [[ -n "${KEYSTORE:-}" ]]; then
    dest=build/RootCleanup.apk
    sign=(--ks "$KEYSTORE" --ks-key-alias "${KEY_ALIAS:-rootcleanup}")
else
    dest=build/RootCleanup-test.apk
    if [[ ! -f build/test.p12 ]]; then
        keytool -genkeypair -alias test -keystore build/test.p12 -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Root Cleanup Local Test"
    fi
    sign=(--ks build/test.p12 --ks-pass pass:android)
fi
"$BT/apksigner" sign "${sign[@]}" --out "$dest" "$out/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$dest"
"$BT/zipalign" -c 4 "$dest"
echo "$dest"
