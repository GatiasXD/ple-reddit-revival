#!/bin/sh
set -eu
# Set ANDROID_SDK_ROOT, JAVA_HOME and PLE_SDK_JAR. SDK 1 class files are compile-only.
cd "$(dirname "$0")"
: "${ANDROID_SDK_ROOT:?Set Android SDK root}"
: "${JAVA_HOME:?Set JDK 17 home}"
: "${PLE_SDK_JAR:?Set the path to ProjectLegacy SDK 1 compile-only JAR}"
ANDROID_JAR="${ANDROID_JAR:-$ANDROID_SDK_ROOT/platforms/android-33/android.jar}"
D8="${D8:-$ANDROID_SDK_ROOT/build-tools/33.0.1/d8}"
mkdir -p build/classes build/dex
find src -name '*.java' > build/sources.txt
"$JAVA_HOME/bin/javac" -source 7 -target 7 -cp "$ANDROID_JAR:$PLE_SDK_JAR" -d build/classes @build/sources.txt
"$JAVA_HOME/bin/jar" cf build/tweak.jar -C build/classes .
"$D8" --min-api 19 --lib "$ANDROID_JAR" --classpath "$PLE_SDK_JAR" --output build/dex build/tweak.jar
python3 tools/package.py --key "${PLE_SIGNING_KEY:?Set private key file}" --output "${PLE_OUTPUT:-build/TwitterRevival_0.1.1.ple}"
