#!/usr/bin/env bash
# 候选系统性审计门禁：每版自检必须跑，不过不许打包交付。
# 需要 JAVA_HOME（JDK 17+）与 KOTLINC_HOME（kotlinc 目录）。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BUILD="$(mktemp -d)"
trap 'rm -rf "$BUILD"' EXIT
"$KOTLINC_HOME/bin/kotlinc" -J-Xmx1536m \
  "$ROOT/app/src/main/java/com/zilo1002/shuxie/engine/Lexicon.kt" \
  "$ROOT/app/src/main/java/com/zilo1002/shuxie/engine/PinyinEngine.kt" \
  "$ROOT/app/src/main/java/com/zilo1002/shuxie/engine/AssociationLogic.kt" \
  "$ROOT/tools/AuditMain.kt" \
  -jvm-target 17 -d "$BUILD/classes"
"$JAVA_HOME/bin/java" -Xmx1536m \
  -cp "$BUILD/classes:$KOTLINC_HOME/lib/kotlin-stdlib.jar" \
  audit.AuditMainKt "$ROOT/app/src/main/assets"
