#!/bin/sh
# Reuse the project's CLI and a Node runtime already downloaded by Gradle.
# No global npm installation and no shell-profile changes.
set -eu
project_root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
if ! command -v node >/dev/null 2>&1; then
    node_bin=""
    for candidate in "$HOME"/.gradle/nodejs/node-v24*/bin; do
        if [ -x "$candidate/node" ]; then node_bin="$candidate"; fi
    done
    if [ -z "$node_bin" ]; then
        echo 'Node.js 24 is not available. Install Node.js or run the project Gradle Node setup first.' >&2
        exit 1
    fi
    PATH="$node_bin:$PATH"
    export PATH
fi
cli="$project_root/firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js"
if [ ! -f "$cli" ]; then
    echo 'Project Firebase CLI is missing. Run npm ci in firebase-tests first.' >&2
    exit 1
fi
cd "$project_root"
exec node "$cli" "$@"
