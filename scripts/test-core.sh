#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -encoding UTF-8 -d "$OUT" src/main/java/dev/codetabs/core/*.java src/test/java/dev/codetabs/core/CoreTest.java
java -cp "$OUT" dev.codetabs.core.CoreTest
