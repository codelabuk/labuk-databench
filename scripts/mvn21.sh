#!/usr/bin/env sh
# Runs Maven with JDK 21 for this project only (the system default JDK is left alone).
#   scripts/mvn21.sh install        DATABENCH_JAVA_HOME=/path/to/jdk-21 scripts/mvn21.sh test
set -e
JH="${DATABENCH_JAVA_HOME:-}"
if [ -z "$JH" ]; then
  for c in "/c/Program Files/Java/jdk-21" "/usr/lib/jvm/java-21-openjdk" "/usr/lib/jvm/java-21-openjdk-amd64" "/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"; do
    [ -x "$c/bin/java" ] && JH="$c" && break
  done
fi
[ -n "$JH" ] || { echo "JDK 21 not found - set DATABENCH_JAVA_HOME" >&2; exit 1; }
cd "$(dirname "$0")/.."
JAVA_HOME="$JH" exec mvn "$@"
