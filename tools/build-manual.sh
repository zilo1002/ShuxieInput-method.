#!/usr/bin/env bash
# 舒写手动构建脚本（不依赖 Gradle 守护进程）。
# 正常开发请用 ./gradlew assembleDebug；本脚本用于 Gradle 守护进程
# 无法通信的环境（如本地 socket 受限的沙箱）下打包 debug APK。
#
# 需要环境变量：
#   JAVA_HOME    JDK 17+
#   ANDROID_HOME Android SDK（platforms/android-35、build-tools/35.0.0）
#   KOTLINC_HOME Kotlin 编译器目录（含 bin/kotlinc、lib/kotlin-stdlib.jar）
set -euo pipefail

export PATH="$JAVA_HOME/bin:$PATH"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BUILD="$ROOT/app/build/manual"
AAPT2="$ANDROID_HOME/build-tools/35.0.0/aapt2"
D8="$ANDROID_HOME/build-tools/35.0.0/d8"
ZIPALIGN="$ANDROID_HOME/build-tools/35.0.0/zipalign"
APKSIGNER="$ANDROID_HOME/build-tools/35.0.0/apksigner"
ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
KOTLINC="$KOTLINC_HOME/bin/kotlinc"
STDLIB="$KOTLINC_HOME/lib/kotlin-stdlib.jar"

# 版本号统一从 app/build.gradle.kts 读，避免脚本与 Gradle 工程两处写死、改一处漂移
VERSION_CODE=$(grep -o 'versionCode = [0-9][0-9]*' "$ROOT/app/build.gradle.kts" | grep -o '[0-9][0-9]*$' || true)
VERSION_NAME=$(grep -o 'versionName = "[^"]*"' "$ROOT/app/build.gradle.kts" | grep -o '"[^"]*"' | tr -d '"' || true)
if [ -z "$VERSION_CODE" ] || [ -z "$VERSION_NAME" ]; then
  echo "无法从 app/build.gradle.kts 读取版本号" >&2
  exit 1
fi

# 保留已有 debug 签名，避免每次打包签名变化导致无法覆盖安装
KEYSTORE_BACKUP=""
if [ -f "$BUILD/debug.keystore" ]; then
  KEYSTORE_BACKUP="$(mktemp)"
  cp "$BUILD/debug.keystore" "$KEYSTORE_BACKUP"
fi
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"
if [ -n "$KEYSTORE_BACKUP" ]; then
  cp "$KEYSTORE_BACKUP" "$BUILD/debug.keystore"
  rm -f "$KEYSTORE_BACKUP"
fi

echo "== aapt2 compile/link =="
"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/res.zip"
# aapt2 需要 manifest 带 package；Gradle 工程里由 namespace 提供，这里临时注入
sed 's|<manifest |<manifest package="com.zilo1002.shuxie" |' \
  "$ROOT/app/src/main/AndroidManifest.xml" > "$BUILD/AndroidManifest.xml"
# 内置字体：仓库以 base64 文本存（快照推送只支持 UTF-8），构建时解码进 assets
mkdir -p "$BUILD/assets"
cp "$ROOT/app/src/main/assets/"* "$BUILD/assets/"
base64 -d "$ROOT/app/src/main/font/shuxie-sans.otf.b64" > "$BUILD/assets/shuxie-sans.otf"
"$AAPT2" link \
  -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$BUILD/AndroidManifest.xml" \
  -A "$BUILD/assets" \
  --java "$BUILD/gen" \
  --min-sdk-version 35 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  "$BUILD/res.zip"

echo "== kotlinc =="
find "$ROOT/app/src/main/java" -name '*.kt' > "$BUILD/sources.txt"
find "$BUILD/gen" -name '*.java' >> "$BUILD/sources.txt"
"$KOTLINC" @"$BUILD/sources.txt" \
  -classpath "$ANDROID_JAR" \
  -jvm-target 17 \
  -d "$BUILD/classes"
# R 类由 aapt2 生成，kotlinc 只读 Java 源码不产字节码，单独 javac
"$JAVA_HOME/bin/javac" -classpath "$ANDROID_JAR" -d "$BUILD/classes" \
  $(find "$BUILD/gen" -name '*.java')

echo "== d8 =="
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$D8" --release --min-api 35 --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" @"$BUILD/classes.txt" "$STDLIB"

echo "== 打包/对齐/签名 =="
cd "$BUILD/dex" && zip -q "$BUILD/unsigned.apk" classes*.dex
"$ZIPALIGN" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
if [ ! -f "$BUILD/debug.keystore" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$BUILD/debug.keystore" \
    -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$APKSIGNER" sign --ks "$BUILD/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --out "$BUILD/shuxie-v$VERSION_NAME-debug.apk" "$BUILD/aligned.apk"
"$APKSIGNER" verify --verbose "$BUILD/shuxie-v$VERSION_NAME-debug.apk" | head -5
echo "APK: $BUILD/shuxie-v$VERSION_NAME-debug.apk"
