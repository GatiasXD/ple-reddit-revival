#!/bin/sh
set -eu
cd "$(dirname "$0")"
: "${JAVA_HOME:?Set JDK home}"
: "${PLE_SDK_JAR:?Set SDK JAR}"
: "${JSON_ANDROID_JAR:?Set a JVM-compatible implementation of Android org.json}"
mkdir -p build/test
"$JAVA_HOME/bin/javac" -source 7 -target 7 -cp "build/classes:$PLE_SDK_JAR:$JSON_ANDROID_JAR" -d build/test tests/BridgeTest.java
"$JAVA_HOME/bin/java" -cp "build/classes:build/test:$PLE_SDK_JAR:$JSON_ANDROID_JAR" cl.revival.twitter.BridgeTest
