#!/usr/bin/env bash
set -euo pipefail

java_source="$(cd -- "$(dirname -- "$0")" && pwd)/GenesisEmblemProbe.java"
gradle_cache="$(cygpath -u "${GRADLE_USER_HOME:-$USERPROFILE/.gradle}")/caches/modules-2/files-2.1/org.lwjgl"
classpath=""
for module in lwjgl lwjgl-glfw lwjgl-opengl; do
    for jar in "$gradle_cache/$module"/3.3.1/*/"$module"-3.3.1{,-natives-windows}.jar; do
        if [[ -f "$jar" ]]; then
            classpath+="$(cygpath -am "$jar");"
        fi
    done
done
if [[ -z "$classpath" ]]; then
    echo "LWJGL 3.3.1 and Windows natives are required in the Gradle cache." >&2
    exit 1
fi
exec "${JAVA_HOME:?Set JAVA_HOME to JDK 21}/bin/java.exe" -cp "$classpath" "$(cygpath -am "$java_source")" "$@"
