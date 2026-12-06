#!/bin/sh
DIR=$(cd "$(dirname "$0")" && pwd)
if [ -z "${JAVA_HOME:-}" ]; then
  echo "Set JAVA_HOME to a JDK 17 installation." >&2
  exit 1
fi
exec "$JAVA_HOME/bin/java" -classpath "$DIR/gradle/wrapper/gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain "$@"
