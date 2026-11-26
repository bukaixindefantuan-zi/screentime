#!/usr/bin/env bash
# 不使用 Gradle 的构建脚本：javac -> d8 -> aapt -> zipalign -> apksigner
set -euo pipefail
cd "$(dirname "$0")/.."

: "${ANDROID_JAR:?请设置 ANDROID_JAR 指向 android.jar（见 docs/BUILDING.md）}"
: "${D8_JAR:?请设置 D8_JAR 指向 d8.jar（见 docs/BUILDING.md）}"

CODE=${CODE:-1}
NAME=${NAME:-0.1.0}
OUT=${OUT:-build}

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

echo "==> javac"
javac --release 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$OUT/classes" \
      $(find app/src -name '*.java')

echo "==> d8"
java -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 26 --lib "$ANDROID_JAR" \
     --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

echo "==> aapt"
# aapt 以清单里的版本号为准，先生成一份带目标版本的临时清单
sed -e "s/android:versionCode=\"[0-9]*\"/android:versionCode=\"$CODE\"/" \
    -e "s/android:versionName=\"[^\"]*\"/android:versionName=\"$NAME\"/" \
    app/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
aapt package -f -M "$OUT/AndroidManifest.xml" -S app/res -I "$ANDROID_JAR" \
     -F "$OUT/base.apk" --min-sdk-version 26 --target-sdk-version 33
(cd "$OUT/dex" && aapt add -f ../base.apk classes.dex >/dev/null)

zipalign -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

if [[ -n "${KEYSTORE:-}" ]]; then
  echo "==> apksigner"
  apksigner sign --ks "$KEYSTORE" \
    ${KS_PASS:+--ks-pass "pass:$KS_PASS"} \
    ${KEY_PASS:+--key-pass "pass:$KEY_PASS"} \
    --out "$OUT/ScreenTime-$NAME.apk" "$OUT/aligned.apk"
  apksigner verify "$OUT/ScreenTime-$NAME.apk"
  echo "OK: $OUT/ScreenTime-$NAME.apk"
else
  cp "$OUT/aligned.apk" "$OUT/ScreenTime-$NAME-unsigned.apk"
  echo "未签名：$OUT/ScreenTime-$NAME-unsigned.apk（设置 KEYSTORE 可签名）"
fi
