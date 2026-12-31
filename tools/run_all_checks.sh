#!/usr/bin/env bash
# 一条命令跑完全部检查：配置校验 → 版本/注册表一致性 → Gradle 单测与 APK
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "== 1/5 配置与内容校验 =="
python tools/validate_content.py
echo "== 2/5 校验器回归测试 =="
python -m unittest discover -s tools -p "test_*.py" -t tools
echo "== 3/5 版本号镜像一致性 =="
python tools/sync_version.py --check
echo "== 4/5 内容包注册表一致性 =="
python tools/sync_registry.py --check

export JAVA_HOME="${JAVA_HOME:-$LOCALAPPDATA/Android/jdk-17.0.20.1+1}"
export ANDROID_HOME="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
GRADLE_BIN="$USERPROFILE/.gradle/wrapper/dists/gradle-8.5-bin/5hry6tgzq0wontdz18qo6fdj9/gradle-8.5/bin"
export PATH="$GRADLE_BIN:$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

echo "== 5/5 Gradle 单元测试 + debug APK =="
gradle testDebugUnitTest assembleDebug --no-daemon
echo "ALL CHECKS PASSED"
