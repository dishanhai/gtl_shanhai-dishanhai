#!/usr/bin/env bash
# GTSH 源码与上游发行件分开。已有文件只读校验，校验失败不覆盖。
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../libs"

fetch() (
    local url="$1" hash="$2" jar="${1##*/}" tmp
    if [[ -e "$jar" || -L "$jar" ]]; then
        printf '%s  %s\n' "$hash" "$jar" | sha256sum --check - >&2
        return
    fi
    tmp="$(mktemp ".gtsh-download.XXXXXXXX")"
    trap 'rm -f -- "$tmp"' EXIT
    curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
        --retry 3 --connect-timeout 30 --max-time 180 --output "$tmp" "$url"
    printf '%s  %s\n' "$hash" "$tmp" | sha256sum --check - >&2
    ln -- "$tmp" "$jar"
)

releases=https://github.com/Dragonators/GTLAdditions/releases/download
fetch "$releases/v3.6.9Custom-fix1/gtladditions-3.6.9Custom-fix1.jar" \
    76b4f5ff90a394e092033929277ad02d2df5506fa78a13468aaf9c4386c41bdd
fetch 'https://raw.githubusercontent.com/Dragonators/GTLAdditions/00ea0b0e41da7cc328df24692960ffd87844cc25/libs/gtlcore-1.2.3.3-fix5.jar' \
    54be73b3527ba653487cba1caebdc8b00e24a87dfb19951c039be60c8e5ad453
# 仅供旧版输入谓词回归，不加入编译或运行类路径。
fetch "$releases/v3.6.9Custom/gtladditions-3.6.9Custom.jar" \
    bc146ff63595cbb1e81039e29001c37d7b44761f74ccb0c75190e0d581a13b15
