#!/usr/bin/env bash
set -euo pipefail

project="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
shared="$(dirname -- "$project")"
ui="$shared/SH-Better-UI"
common="$shared/SH-Common-Lib/forge-1.20.1"

case "${1:-}" in
    ''|--dependencies-only) ;;
    *) printf '%s\n' "Unknown build option: $1" >&2; exit 2 ;;
esac

gradle() { bash "$project/gradlew" "$@"; }

# Use the same pinned local libraries as GTSH. SHBUI treats these as build
# dependencies, not files to bundle into its output.
mkdir -p "$ui/libs"
cp "$project/libs/kotlinforforge-4.12.0-all.jar" \
   "$project/libs/ldlib-forge-1.20.1-1.0.33.b.jar" "$ui/libs/"

gradle --no-daemon --console=plain -I "$project/.github/shbui-forge-mixin-mappings.gradle" \
    -p "$ui" devJar releaseJar
gradle --no-daemon --console=plain -p "$common" build
shopt -s nullglob
ui_dev=("$ui"/build/libs/sh_better_ui-*-dev.jar)
ui_runtime=("$ui"/build/libs/sh_better_ui-forge-1.20.1-*.jar)
common_runtime=()
for jar in "$common"/build/libs/sh-common-lib-forge-1.20.1-*.jar; do
    if [[ ${jar##*/} =~ ^sh-common-lib-forge-1\.20\.1-[0-9]+\.[0-9]+\.[0-9]+\.jar$ ]]; then
        common_runtime+=("$jar")
    fi
done
if (( ${#ui_dev[@]} != 1 || ${#ui_runtime[@]} != 1 || ${#common_runtime[@]} != 1 )); then
    printf '%s\n' 'Expected exactly one JAR of each dependency role in the CI checkouts.' >&2
    exit 1
fi
if [[ ${1:-} == --dependencies-only ]]; then
    printf '%s\n' "${ui_dev[0]}" "${ui_runtime[0]}" "${common_runtime[0]}"
    exit 0
fi
deps=("-PshBetterUiJar=${ui_dev[0]}" "-PshCommonLibJar=${common_runtime[0]}")
gradle --no-daemon --console=plain --continue -p "$project" "${deps[@]}" \
    -PgtStructureBackend=FULL_NATIVE fullTest
gradle --no-daemon --console=plain -p "$project" "${deps[@]}" \
    -PgtStructureBackend=BUILD_NATIVE assemble releaseJar originalResourcesJar

# Select the reobfuscated release, never the raw, dev or sources JAR.
version="$(sed -n 's/^mod_version=//p' "$project/gradle.properties" | tr -d '\r')"
archive="$project/build/libs/gt_shanhai-${version}.jar"
gradle --no-daemon --console=plain -p "$project" "${deps[@]}" verifyModJar "-PshanhaiVerifyJar=$archive"

mkdir -p "$project/build/ci-artifacts"
cp "$archive" "$project/build/ci-artifacts/"
original="$project/build/libs/gt_shanhai-${version}-original-resources.jar"
gradle --no-daemon --console=plain -p "$project" "${deps[@]}" verifyModJar "-PshanhaiVerifyJar=$original"
mkdir -p "$project/build/ci-original-artifacts"
cp "$original" "$project/build/ci-original-artifacts/"
write_manifest() (
    archive_for_manifest="$1"
    printf 'loader=Forge 1.20.1\nstatus=regression-passed\nclient_smoke=not-run\n'
    printf 'jar=%s\n' "${archive_for_manifest##*/}"
    read -r jar_hash _ < <(sha256sum -- "$archive_for_manifest")
    printf 'sha256=%s\n' "$jar_hash"
    printf 'gtsh_ref=%s\nshbui_ref=%s\nshclib_ref=%s\n' \
        "$(git -C "$project" rev-parse HEAD)" "$(git -C "$ui" rev-parse HEAD)" "$(git -C "$common" rev-parse HEAD)"
    cd -- "$shared"
    for jar in "$archive_for_manifest" "${ui_dev[0]}" "${ui_runtime[0]}" "${common_runtime[0]}"; do
        sha256sum -- "${jar#"$shared/"}"
    done
)
write_manifest "$archive" > "$project/build/ci-artifacts/build-manifest.txt"
write_manifest "$original" > "$project/build/ci-original-artifacts/build-manifest.txt"
