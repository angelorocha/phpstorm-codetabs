#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -encoding UTF-8 -d "$OUT" src/main/java/dev/codetabs/core/*.java src/main/java/dev/codetabs/ide/ViewToolbar.java src/main/java/dev/codetabs/ide/git/*.java src/test/java/dev/codetabs/core/*.java src/test/java/dev/codetabs/ide/ViewToolbarTest.java
java -cp "$OUT" dev.codetabs.core.CoreTest
java -cp "$OUT" dev.codetabs.core.SemanticProviderTest
java -cp "$OUT" dev.codetabs.core.GitChangeTest
java -cp "$OUT" dev.codetabs.core.GitChangeRequestsTest
java -cp "$OUT" dev.codetabs.core.GitNativeProbeTest

java -cp "$OUT" dev.codetabs.core.GitNativeRangesTest

java -cp "$OUT" dev.codetabs.core.NativeTopicAccessTest

java -cp "$OUT" dev.codetabs.core.NativeRecoveryTest
